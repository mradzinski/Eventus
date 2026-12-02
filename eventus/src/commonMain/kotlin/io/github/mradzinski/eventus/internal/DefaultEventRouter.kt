package io.github.mradzinski.eventus.internal

import io.github.mradzinski.eventus.Dispatch
import io.github.mradzinski.eventus.ErrorHandler
import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.EventHandler
import io.github.mradzinski.eventus.EventRouter
import io.github.mradzinski.eventus.RouterObserver
import io.github.mradzinski.eventus.RouterTrace
import io.github.mradzinski.eventus.UiEffect
import io.github.mradzinski.eventus.UiEvent
import io.github.mradzinski.eventus.UiState
import io.github.mradzinski.eventus.UiStateStore
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.reflect.KClass
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The router behind the public `EventRouter` function. Its behavior is documented there. */
internal class DefaultEventRouter<E : UiEvent, S : UiState, F : UiEffect>(
    scope: CoroutineScope,
    initialState: S,
    handlers: Collection<EventHandler<*, E, S, F>>,
    private val errorHandler: ErrorHandler<E, S, F>?,
    observer: RouterObserver<E>? = null,
) : EventRouter<E, S, F> {

    private val store = UiStateStore(initialState)

    private val emitted = Effects<F>()

    override val state: StateFlow<S>
        get() = store.flow

    override val effects: Flow<F>
        get() = emitted.flow

    private val handlers: Map<KClass<*>, EventHandler<*, E, S, F>> = handlers
        .groupBy { it.eventType }
        .mapValues { (type, registered) ->
            check(registered.size == 1) {
                "Multiple handlers registered for ${type.simpleName}: ${registered.map { it::class.simpleName }}"
            }

            registered.single()
        }

    /**
     * Where every handler runs. The supervisor job makes each run fail on its own, whatever job the
     * caller's scope has, and is what lets a run's exception reach the error handler.
     */
    private val scope = CoroutineScope(scope.coroutineContext + SupervisorJob(parent = scope.coroutineContext[Job]))

    /**
     * Guards [active], [version], [lastNumber] and the queue of [reports]. It is only ever held to
     * read or change them: no strategy, no handler, no error handler, no observer and no completion
     * callback runs while it is held.
     */
    private val lock = SynchronizedObject()

    /** Every run that is running or waiting to run, oldest first. A run leaves the list when it ends. */
    private val active = mutableListOf<ActiveRun<E>>()

    /** Changes with every change of [active], so a decision made on an older list can be told apart. */
    private var version = 0

    /** The number given to the last event that was dispatched. Only counted for an observer. */
    private var lastNumber = 0L

    /** Null without an observer: the router then numbers nothing and builds no report. */
    private val reports: ReportQueue<E>? = observer?.let {
        // An observer that throws is a mistake in the code, like a strategy that throws: it fails in the
        // scope as an uncaught error. Once the scope is cancelled the failure is dropped.
        ReportQueue(
            observer = it,
            lock = lock,
            onFailure = { trace, error ->
                this.scope.launch { throw IllegalStateException("The observer failed for: $trace", error) }
            },
        )
    }

    /** How many runs the router is keeping track of. Only for the test that checks nothing is retained. */
    internal val trackedRunCount: Int
        get() = synchronized(lock) { active.size }

    /** The forwarder every event handler receives when there is no observer. */
    private val sharedForwarder = RouterForwarder(effects = emitted, onDispatch = ::dispatch)

    /** A job that has already ended, returned for an event that was ignored. */
    private val notRun: Job = Job().also { it.complete() }

    override fun onEvent(event: E) {
        dispatch(event)
    }

    override fun EventRouter<E, S, F>.updateState(transform: (S) -> S) {
        store.update(transform)
    }

    private fun dispatch(event: E): Job {
        val handler = handlerFor(event)

        // A strategy is the app's code, so it is asked outside the lock, and asked again when the
        // active events changed while it was deciding.
        while (true) {
            val seen = synchronized(lock) { Snapshot(events = active.map { it.event }, version = version) }

            val dispatch = decide(event, handler, seen.events) ?: return notRun

            carryOut(event, handler, dispatch, seen.version)?.let { return it }
        }
    }

    private fun handlerFor(event: E): EventHandler<E, E, S, F> {
        // The handler was registered under the event's own class, so it accepts the event.
        @Suppress("UNCHECKED_CAST")
        val handler = handlers[event::class] as EventHandler<E, E, S, F>?

        return checkNotNull(handler) { "No handler registered for ${event::class.simpleName}" }
    }

    /**
     * Asks the strategy of [handler] what to do with [event]. A strategy that throws is a mistake in
     * the code, not a failure of the work: the event does not run, and the failure goes to the scope
     * as an uncaught error, never to the error handler.
     */
    private fun decide(
        event: E,
        handler: EventHandler<E, E, S, F>,
        active: List<UiEvent>,
    ): Dispatch? {
        // Everything thrown is caught, an Error such as the one of TODO() too, to be thrown again where it
        // does not land in the caller of onEvent.
        @Suppress("TooGenericExceptionCaught")
        return try {
            handler.strategy.decide(event, active)
        } catch (error: Throwable) {
            val message = "The strategy of ${handler::class.simpleName} failed for ${event::class.simpleName}"

            scope.launch { throw IllegalStateException(message, error) }

            null
        }
    }

    /**
     * Does what [dispatch] says, unless the active events changed since the strategy saw them.
     *
     * @return The job of the event, which has already ended for an ignored one. Null when the active
     * events changed, and the strategy must be asked again.
     */
    private fun carryOut(
        event: E,
        handler: EventHandler<E, E, S, F>,
        dispatch: Dispatch,
        version: Int,
    ): Job? {
        val namedEvents = dispatch.namedEvents()
        var named = emptyList<ActiveRun<E>>()
        var batch: ArrayList<RouterTrace<E>>? = null

        val run = synchronized(lock) {
            if (this.version != version) return null

            // By equality, so two equal events that are both active are both named. Most answers name none.
            if (namedEvents.isNotEmpty()) named = active.filter { it.event in namedEvents }

            // Numbered and queued under the lock, so decisions are reported in the order they were made.
            val number = if (reports == null) 0 else ++lastNumber

            batch = reports?.queue(RouterTrace.Dispatched(event, number, dispatch, named.map { it.number }))

            if (dispatch is Dispatch.Ignore) return@synchronized null
            if (dispatch is Dispatch.Replace) named.forEach { it.replacedBy = it.replacedBy ?: number }

            ActiveRun(event, number).also { run ->
                // It waits for the runs it was told to wait for, and for the runs it replaces to end.
                run.waitsFor = named
                run.job = newRun(run, handler)

                active += run

                this.version++
            }
        }

        reports?.deliver(batch)

        if (run == null) return notRun

        run.job.invokeOnCompletion { cause -> end(run, cause) }

        if (dispatch is Dispatch.Replace) named.forEach { it.job.cancel() }

        run.job.start()

        return run.job
    }

    /**
     * Creates the job of [run] without starting it, so that no handler code runs while the lock is
     * held. It first waits for the runs before it to end: see [ActiveRun.awaitEarlierRuns].
     */
    private fun newRun(run: ActiveRun<E>, handler: EventHandler<E, E, S, F>): Job {
        val forwarder = forwarderOf(run)

        return scope.launch(context = errorContext(run), start = CoroutineStart.LAZY) {
            run.awaitEarlierRuns()

            reports?.let { reports ->
                reports.deliver(
                    synchronized(lock) {
                        reports.queue(RouterTrace.Started(run.event, run.number))
                    },
                )
            }

            try {
                handler.handle(run.event, store, forwarder)
            } catch (@Suppress("TooGenericExceptionCaught") error: Throwable) {
                throw whatEnds(run, error, forwarder)
            }
        }
    }

    /**
     * What the run of an event handler that threw [error] ends with, after the error handler has seen it.
     *
     * A run that was already cancelled, such as one a newer event replaced, is reported as cancelled.
     * Whatever it throws after that, from a `finally` or from work that could not be cancelled, goes to the
     * scope as an uncaught error, and the error handler does not see it. Every other failure is the error
     * handler's to see, whatever its type.
     */
    private suspend fun whatEnds(
        run: ActiveRun<E>,
        error: Throwable,
        forwarder: EventForwarder<E, F>,
    ): Throwable {
        if (error is CancellationException) return error

        if (!currentCoroutineContext().isActive) {
            val message = "An event failed after it was cancelled: ${run.event}"

            scope.launch { throw IllegalStateException(message, error) }

            return CancellationException(message)
        }

        if (errorHandler == null) return error

        run.handled = error
        run.errorHandlerFailure = failureOf { errorHandler.handle(run.event, error, store, forwarder) }

        return error
    }

    /**
     * The forwarder that the handler of [run] and the error handler receive. It dispatches events to this
     * router. With an observer each run gets its own, so each effect can be reported with the event it
     * came from.
     */
    private fun forwarderOf(run: ActiveRun<E>): EventForwarder<E, F> {
        val reports = reports ?: return sharedForwarder

        return RouterForwarder(effects = emitted, onDispatch = ::dispatch) { effect ->
            val report = RouterTrace.EffectEmitted(run.event, run.number, effect)

            reports.deliver(
                synchronized(lock) { reports.queue(report) },
            )
        }
    }

    /**
     * Without an error handler a failure goes to the exception handler of the scope. With one, the
     * failure it has handled ends here. A failure of the error handler itself is a mistake in the code:
     * it fails in the scope as an uncaught error, while the run still ends with the event handler's own
     * failure, which is what its report shows.
     */
    private fun errorContext(run: ActiveRun<E>): CoroutineContext {
        if (errorHandler == null) return EmptyCoroutineContext

        return CoroutineExceptionHandler { _, error ->
            val failure = run.errorHandlerFailure

            // The failure the error handler has handled ends here.
            if (error === run.handled && failure == null) return@CoroutineExceptionHandler

            // What the error handler threw is raised with the failure it was handling attached, so neither
            // hides the other. Any other failure of the run never reached the error handler.
            val uncaught = IllegalStateException("The error handler failed for: ${run.event}", failure ?: error)

            if (failure != null) uncaught.addSuppressed(error)

            scope.launch { throw uncaught }
        }
    }

    /** Forgets [run] and reports how it ended, under one lock so that the two cannot be told apart. */
    private fun end(run: ActiveRun<E>, cause: Throwable?) {
        val batch = synchronized(lock) {
            active.remove(run)
            version++

            reports?.queue(run.ended(cause, scopeIsActive = scope.isActive))
        }

        reports?.deliver(batch)
    }

    /** A run that is running or waiting. Its [job] is set, and [replacedBy] changed, under the lock. */
    private class ActiveRun<E : UiEvent>(val event: E, val number: Long) {

        lateinit var job: Job

        /** The number of the first event whose strategy replaced this run, if any. */
        var replacedBy: Long? = null

        /** The failure of this run that was given to the error handler, set before the job ends. */
        var handled: Throwable? = null

        /** What the error handler itself threw while handling it, if anything. */
        var errorHandlerFailure: Throwable? = null

        /**
         * The runs that have to end before this one starts: those its strategy said to wait for, and
         * those it replaces. Set under the lock, before the job exists.
         */
        var waitsFor: List<ActiveRun<E>> = emptyList()

        /**
         * Waits until the runs in [waitsFor] have ended, however they ended.
         *
         * A replaced run is cancelled, and cancelling a coroutine only asks it to stop: it still has
         * to get to run its `finally`. Starting the newer run before that would let the older one write
         * to the state last, so this does what `collectLatest` does with its previous block and waits.
         *
         * The runs are let go of first. A run that never returns, such as one that observes, would
         * otherwise keep the run before it, which keeps the one before that.
         */
        suspend fun awaitEarlierRuns() {
            val earlier = waitsFor

            waitsFor = emptyList()

            earlier.forEach { it.job.join() }
        }

        /** The report of how this run ended, from the [cause] its job completed with. */
        fun ended(cause: Throwable?, scopeIsActive: Boolean): RouterTrace<E> = when (cause) {
            null -> RouterTrace.Completed(event, number)
            is CancellationException -> RouterTrace.Cancelled(event, number, reason(scopeIsActive))
            else -> RouterTrace.Failed(event, number, cause)
        }

        private fun reason(scopeIsActive: Boolean): RouterTrace.Cancelled.Reason {
            val replacedBy = replacedBy

            return when {
                replacedBy != null -> RouterTrace.Cancelled.Reason.ReplacedBy(replacedBy)
                scopeIsActive -> RouterTrace.Cancelled.Reason.ByHandler
                else -> RouterTrace.Cancelled.Reason.ScopeCancelled
            }
        }
    }

    private class Snapshot(val events: List<UiEvent>, val version: Int)
}

/** The events that this answer names: those to wait for, or those to replace. */
private fun Dispatch.namedEvents(): Set<UiEvent> = when (this) {
    is Dispatch.Run -> emptySet()
    is Dispatch.Ignore -> emptySet()
    is Dispatch.WaitFor -> events.toSet()
    is Dispatch.Replace -> events.toSet()
}

/**
 * Runs [block] and returns what it threw, or null. A cancellation is not a failure and goes on: the error
 * handler is cancelled with its event.
 */
private suspend fun failureOf(block: suspend () -> Unit): Throwable? {
    @Suppress("TooGenericExceptionCaught")
    return try {
        block()

        null
    } catch (failure: Throwable) {
        if (failure is CancellationException) throw failure

        failure
    }
}
