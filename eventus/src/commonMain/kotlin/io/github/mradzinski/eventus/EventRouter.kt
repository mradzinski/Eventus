package io.github.mradzinski.eventus

import io.github.mradzinski.eventus.internal.DefaultEventRouter
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * What a screen shows to its UI: the state to draw, the effects to perform and one way in for events.
 *
 * A view model implements it by delegating to the router that the [EventRouter] function creates, so
 * it extends no class of this library:
 * ```
 * class TaskListViewModel(
 *     scope: CoroutineScope = routerScope(),
 *     handlers: Collection<TaskListHandler<*>>,
 * ) : ViewModel(scope),
 *     EventRouter<TaskListEvent, TaskListUiState, TaskListEffect> by EventRouter(
 *         scope = scope,
 *         initialState = TaskListUiState.Loading,
 *         handlers = handlers,
 *     )
 * ```
 */
public interface EventRouter<E : UiEvent, S : UiState, F : UiEffect> {

    /** The state of the screen. It always has a value, and a new collector gets the latest one first. */
    public val state: StateFlow<S>

    /**
     * The effects of the screen. Each one is delivered once, to one collector. Effects emitted while
     * nothing collects are kept for the next collector.
     */
    public val effects: Flow<F>

    /**
     * Sends [event] to the handler registered for its exact class, which runs it as its
     * [DispatchStrategy] says. It returns at once and is safe to call from any thread.
     *
     * A strategy that throws does not throw from here: see [DispatchStrategy.decide].
     *
     * @throws IllegalStateException when the event has no registered handler.
     */
    public fun onEvent(event: E)

    /**
     * Replaces the state with the result of [transform], from inside the class that implements this
     * interface: a view model calls it as `updateState { it.copy(title = title) }` in a function of its
     * own. From other code, `viewModel.updateState { }` does not compile.
     *
     * It is for a view model that is being moved to Eventus one function at a time, so that a function
     * not yet turned into an event can still change the state the event handlers share. A change made
     * here is not an event: it has no [DispatchStrategy], no report, and a failure in [transform] does
     * not reach the [ErrorHandler]. Once every function is an event, nothing calls it.
     *
     * Like [UiStateStore.update], it is atomic and safe to call from any thread, and [transform] may run
     * more than once and must only compute the new value.
     */
    @OptIn(ExperimentalObjCRefinement::class)
    @HiddenFromObjC
    public fun EventRouter<E, S, F>.updateState(transform: (S) -> S)
}

/**
 * Creates the router of one screen.
 *
 * The router creates the screen's [UiStateStore] from [initialState] and passes it to every handler it
 * runs, with an [EventForwarder] for what the handler sends out. Handlers run in child coroutines of
 * [scope] and are cancelled with it: the router lives exactly as long as [scope] does and has nothing to
 * close. One handler failing does not cancel the others.
 *
 * While it lives, the router remembers only the events that are running or waiting to run, each until
 * its run ends. Which events wait, are cancelled or are ignored is decided by the [DispatchStrategy] of
 * each handler.
 *
 * @param scope Where the handlers run. A view model passes the scope it is closed with, for example
 * the one from [routerScope]. The router keeps a job in this scope until the scope is cancelled, so
 * pass a scope that gets cancelled, not one that something waits for: in a test, `backgroundScope`.
 * @param initialState The state the screen starts with.
 * @param handlers The handlers of the screen, one for each event type. Only handlers that name [E] as
 * the event type of their router are accepted.
 * @param errorHandler Receives every failure of a handler, with the event it was handling, the screen's
 * store and a forwarder, so it can emit an effect or update the state. Cancellation is never reported. When
 * this is null, a handler's exception is not caught: it reaches the `CoroutineExceptionHandler` of
 * [scope] or, without one, the platform's handler for uncaught exceptions.
 * @param observer Is told what the router does with each event, in order and one report at a time. See
 * [RouterObserver]. When this is null, the router does none of that work.
 * @throws IllegalStateException when two handlers are registered for the same event type.
 */
public fun <E : UiEvent, S : UiState, F : UiEffect> EventRouter(
    scope: CoroutineScope,
    initialState: S,
    handlers: Collection<EventHandler<*, E, S, F>>,
    errorHandler: ErrorHandler<E, S, F>? = null,
    observer: RouterObserver<E>? = null,
): EventRouter<E, S, F> = DefaultEventRouter(
    scope = scope,
    initialState = initialState,
    handlers = handlers,
    errorHandler = errorHandler,
    observer = observer,
)
