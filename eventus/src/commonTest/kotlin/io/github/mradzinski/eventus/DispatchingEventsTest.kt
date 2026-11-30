package io.github.mradzinski.eventus

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.test.runTest

/** Events that an event handler or an error handler dispatches with `EventForwarder.dispatch`. */
class DispatchingEventsTest {

    @Test
    fun `an event dispatched by an event handler is handled as an event of its own`() = runTest {
        val router = router(
            scope = backgroundScope,
            handlers = listOf(RunThen { _, forwarder -> forwarder.dispatch(Tick) }, TickHandler()),
        )

        router.onEvent(Run("a"))
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("start a", "end a", "tick")
    }

    @Test
    fun `joining the job waits until the dispatched event has been handled`() = runTest {
        val router = router(
            scope = backgroundScope,
            handlers = listOf(RunThen { _, forwarder -> forwarder.dispatch(Tick).join() }, TickHandler()),
        )

        router.onEvent(Run("a"))
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("start a", "tick", "end a")
    }

    @Test
    fun `a dispatched event follows its own strategy and an ignored one returns a job that has ended`() = runTest {
        val tick = TickHandler(strategy = DispatchStrategy.DropIfAlreadyRunning<Tick>(), gate = CompletableDeferred())

        val run = RunThen { state, forwarder ->
            val first = forwarder.dispatch(Tick)
            val second = forwarder.dispatch(Tick)

            state.log("first ended ${first.isCompleted}, second ended ${second.isCompleted}")
        }

        val router = router(scope = backgroundScope, handlers = listOf(run, tick))

        router.onEvent(Run("a"))
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("start a", "first ended false, second ended true", "end a")
    }

    @Test
    fun `an error handler dispatches an event`() = runTest {
        val router = router(
            scope = backgroundScope,
            handlers = listOf(BoomHandler(), TickHandler()),
            errorHandler = { _, _, _, forwarder -> forwarder.dispatch(Tick) },
        )

        router.onEvent(Boom)
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("tick")
    }

    @Test
    fun `an error handler waits for the event it dispatched`() = runTest {
        val router = router(
            scope = backgroundScope,
            handlers = listOf(BoomHandler(), TickHandler()),
            errorHandler = { _, _, state, forwarder ->
                forwarder.dispatch(Tick).join()
                state.log("handled")
            },
        )

        router.onEvent(Boom)
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("tick", "handled")
    }

    @Test
    fun `an error handler that is waiting is cancelled when its event is replaced`() = runTest {
        val router = router(
            scope = backgroundScope,
            handlers = listOf(BoomHandler(strategy = DispatchStrategy.Latest<Boom>())),
            errorHandler = { _, _, state, _ ->
                state.log("handling")

                try {
                    awaitCancellation()
                } finally {
                    state.log("stopped")
                }
            },
        )

        router.onEvent(Boom)
        testScheduler.runCurrent()
        router.onEvent(Boom)
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("handling", "stopped", "handling")
    }

    @Test
    fun `an error handler that throws fails in the scope and the screen keeps working`() = runTest {
        val uncaught = mutableListOf<Throwable>()

        val router = router(
            scope = backgroundScope + CoroutineExceptionHandler { _, error -> uncaught += error },
            handlers = listOf(BoomHandler(), TickHandler()),
            errorHandler = { _, _, _, _ -> error("bad error handler") },
        )

        router.onEvent(Boom)
        testScheduler.runCurrent()
        router.onEvent(Tick)
        testScheduler.runCurrent()

        uncaught.map { it.message } shouldContainExactly listOf("The error handler failed for: Boom")
        uncaught.map { it.cause?.message } shouldContainExactly listOf("bad error handler")
        router.state.value.log shouldContainExactly listOf("tick")
    }

    @Test
    fun `an error handler that throws does not hide the failure it was handling`() = runTest {
        val uncaught = mutableListOf<Throwable>()
        val reports = mutableListOf<RouterTrace<TestEvent>>()

        val router = router(
            scope = backgroundScope + CoroutineExceptionHandler { _, error -> uncaught += error },
            handlers = listOf(BoomHandler()),
            errorHandler = { _, _, _, _ -> error("bad error handler") },
            observer = { reports += it },
        )

        router.onEvent(Boom)
        testScheduler.runCurrent()

        val failed = reports
            .filterIsInstance<RouterTrace.Failed<TestEvent>>()
            .single()

        failed.error.message shouldBe "boom"
        uncaught.single().cause?.message shouldBe "bad error handler"
        uncaught.single().suppressedExceptions.map { it.message } shouldContainExactly listOf("boom")
    }

    @Test
    fun `a failure of work that an event handler started on its own still reaches the scope`() = runTest {
        val uncaught = mutableListOf<Throwable>()
        val handled = mutableListOf<Throwable>()

        val router = router(
            scope = backgroundScope + CoroutineExceptionHandler { _, error -> uncaught += error },
            handlers = listOf(
                RunThen { _, _ ->
                    supervisorScope {
                        launch { error("upload failed") }
                    }
                },
            ),
            errorHandler = { _, error, _, _ -> handled += error },
        )

        router.onEvent(Run("a"))
        testScheduler.runCurrent()

        handled.shouldBeEmpty()
        uncaught.map { it.cause?.message } shouldContainExactly listOf("upload failed")
    }

    @Test
    fun `dispatching an event that has no handler fails the event that dispatched it`() = runTest {
        val router = router(
            scope = backgroundScope,
            handlers = listOf(RunThen { _, forwarder -> forwarder.dispatch(Tick) }),
            errorHandler = { event, error, state, _ -> state.log("$event failed: ${error.message}") },
        )

        router.onEvent(Run("a"))
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf(
            "start a",
            "Run(id=a) failed: No handler registered for Tick",
        )
    }

    @Test
    fun `a dispatched event has reports of its own`() = runTest {
        val reports = mutableListOf<RouterTrace<TestEvent>>()

        val router = router(
            scope = backgroundScope,
            handlers = listOf(RunThen { _, forwarder -> forwarder.dispatch(Tick) }, TickHandler()),
            observer = { reports += it },
        )

        router.onEvent(Run("a"))
        testScheduler.runCurrent()

        val dispatched = reports
            .filterIsInstance<RouterTrace.Dispatched<TestEvent>>()
            .map { it.number to it.event }

        dispatched shouldContainExactly listOf(1L to Run("a"), 2L to Tick)
    }

    @Test
    fun `a dispatched event still runs when the event that dispatched it is replaced`() = runTest {
        val run = RunThen(strategy = DispatchStrategy.Latest<Run>()) { _, forwarder ->
            forwarder.dispatch(Tick)
            CompletableDeferred<Unit>().await()
        }

        val router = router(scope = backgroundScope, handlers = listOf(run, TickHandler()))

        router.onEvent(Run("a"))
        testScheduler.runCurrent()
        router.onEvent(Run("b"))
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("start a", "tick", "start b", "tick")
    }

    private fun router(
        scope: CoroutineScope,
        handlers: Collection<TestHandler>,
        errorHandler: ErrorHandler<TestEvent, TestState, TestEffect>? = null,
        observer: RouterObserver<TestEvent>? = null,
    ): EventRouter<TestEvent, TestState, TestEffect> = EventRouter(
        scope = scope,
        initialState = TestState(),
        handlers = handlers,
        errorHandler = errorHandler,
        observer = observer,
    )

    /** Logs both ends of its run and does [then] in between, with the store and the forwarder it was given. */
    private class RunThen(
        override val strategy: DispatchStrategy<Run> = DispatchStrategy.Concurrent,
        private val then: suspend (state: TestStore, forwarder: TestForwarder) -> Unit,
    ) : EventHandler<Run, TestEvent, TestState, TestEffect> {

        override val eventType = Run::class

        override suspend fun handle(
            event: Run,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            state.log("start ${event.id}")
            then(state, forwarder)
            state.log("end ${event.id}")
        }
    }

    /** Logs a tick, after [gate] when one is given. */
    private class TickHandler(
        override val strategy: DispatchStrategy<Tick> = DispatchStrategy.Concurrent,
        private val gate: CompletableDeferred<Unit>? = null,
    ) : EventHandler<Tick, TestEvent, TestState, TestEffect> {

        override val eventType = Tick::class

        override suspend fun handle(
            event: Tick,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            gate?.await()
            state.log("tick")
        }
    }
}
