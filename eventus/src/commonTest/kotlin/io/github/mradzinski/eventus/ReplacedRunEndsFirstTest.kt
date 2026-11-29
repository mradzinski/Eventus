package io.github.mradzinski.eventus

import io.kotest.matchers.collections.shouldContainExactly
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

/**
 * A strategy that replaces a run, as `Latest` does, cancels it and lets it end before the newer run
 * starts, the way `collectLatest` treats its previous block. Whatever the replaced run does on its way
 * out (putting an optimistic change back, cleaning up in a `finally`) is therefore done before the
 * newer run does anything, wherever the replaced run's work was running.
 */
class ReplacedRunEndsFirstTest {

    @Test
    fun `a replaced run puts its optimistic change back before the newer run shows its own`() = runTest {
        val background = StandardTestDispatcher(testScheduler)
        val router = router(SaveHandler(work = { withContext(background) { awaitCancellation() } }))

        send(router, Run("1"), Run("2"))

        router.state.value.log shouldContainExactly listOf("show 1", "back 1", "show 2")
    }

    @Test
    fun `the cleanup of a replaced run is done before the newer run starts`() = runTest {
        val background = StandardTestDispatcher(testScheduler)
        val router = router(LoadHandler(work = { withContext(background) { awaitCancellation() } }))

        send(router, Run("1"), Run("2"))

        router.state.value.log shouldContainExactly listOf("loading 1", "not loading 1", "loading 2")
    }

    @Test
    fun `of three quick events the second never starts and the third waits for the first to end`() = runTest {
        val background = StandardTestDispatcher(testScheduler)
        val router = router(SaveHandler(work = { withContext(background) { awaitCancellation() } }))

        send(router, Run("1"))
        router.onEvent(Run("2"))
        router.onEvent(Run("3"))
        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("show 1", "back 1", "show 3")
    }

    @Test
    fun `a newer run waits for a replaced run that cannot be cancelled until that one has ended`() = runTest {
        val saved = CompletableDeferred<Unit>()

        val router = router(
            SaveHandler(work = { id -> if (id == "1") withContext(NonCancellable) { saved.await() } }),
        )

        send(router, Run("1"), Run("2"))

        router.state.value.log shouldContainExactly listOf("show 1")

        saved.complete(Unit)
        testScheduler.runCurrent()

        // The save that could not be cancelled went through, so its change stayed until the newer one.
        router.state.value.log shouldContainExactly listOf("show 1", "kept 1", "show 2", "kept 2")
    }

    // An app as it really runs: the handler starts while the event is being sent, as on the main
    // dispatcher, and its work is on another one.
    @Test
    fun `a newer run that could start at once still waits for the work of the replaced run to end`() = runTest {
        val background = StandardTestDispatcher(testScheduler)

        val router = router(
            handler = SaveHandler(work = { withContext(background) { awaitCancellation() } }),
            scope = backgroundScope + Dispatchers.Unconfined,
        )

        router.onEvent(Run("1"))
        testScheduler.runCurrent()
        router.onEvent(Run("2"))

        // The work of the first run has been told to stop and has not stopped yet.
        router.state.value.log shouldContainExactly listOf("show 1")

        testScheduler.runCurrent()

        router.state.value.log shouldContainExactly listOf("show 1", "back 1", "show 2")
    }

    // What a search box relies on: each keystroke's run waits in a `delay`, and the next one starts at once.
    @Test
    fun `a newer run starts while the event is being sent when the run it replaces is only waiting`() = runTest {
        val router = router(
            handler = LoadHandler(work = { delay(300.milliseconds) }),
            scope = backgroundScope + Dispatchers.Unconfined,
        )

        router.onEvent(Run("1"))
        router.onEvent(Run("2"))

        // Nothing was let run in between: the first run ended and the second started inside onEvent.
        router.state.value.log shouldContainExactly listOf("loading 1", "not loading 1", "loading 2")
    }

    private fun TestScope.router(
        handler: TestHandler,
        scope: CoroutineScope = backgroundScope,
    ): EventRouter<TestEvent, TestState, TestEffect> = EventRouter(
        scope = scope,
        initialState = TestState(),
        handlers = listOf(handler),
    )

    private fun TestScope.send(router: EventRouter<TestEvent, TestState, TestEffect>, vararg events: TestEvent) {
        events.forEach { event ->
            router.onEvent(event)
            testScheduler.runCurrent()
        }
    }

    /** Shows its change at once and does [work]; a newer run of the event replaces the one before. */
    private class SaveHandler(private val work: suspend (id: String) -> Unit) :
        EventHandler<Run, TestEvent, TestState, TestEffect> {

        override val eventType = Run::class
        override val strategy = DispatchStrategy.Latest<Run>()

        override suspend fun handle(
            event: Run,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            state.updateOptimistically(
                stateUpdate = { it.copy(log = it.log + "show ${event.id}") },
                stateIfFailed = { it.copy(log = it.log + "back ${event.id}") },
                work = { work(event.id) },
            )

            state.log("kept ${event.id}")
        }
    }

    /** Marks the screen as loading, does [work], and takes the mark off in a `finally`, as handlers do. */
    private class LoadHandler(private val work: suspend () -> Unit) :
        EventHandler<Run, TestEvent, TestState, TestEffect> {

        override val eventType = Run::class
        override val strategy = DispatchStrategy.Latest<Run>()

        override suspend fun handle(
            event: Run,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            state.log("loading ${event.id}")

            try {
                work()
            } finally {
                state.log("not loading ${event.id}")
            }
        }
    }
}
