package io.github.mradzinski.eventus

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

/** Guarantees the docs state that had no test of their own. */
class RouterGuaranteesTest {

    @Test
    fun `the cleanup of an event handler that fails runs before the error handler`() = runTest {
        val seenByErrorHandler = mutableListOf<List<String>>()

        val router = EventRouter<TestEvent, TestState, TestEffect>(
            scope = backgroundScope,
            initialState = TestState(),
            handlers = listOf(CleansUpThenFailsHandler()),
            errorHandler = { _, _, state, _ -> seenByErrorHandler += state.current.log },
        )

        router.onEvent(Boom)
        testScheduler.runCurrent()

        seenByErrorHandler shouldContainExactly listOf(listOf("working", "cleaned up"))
    }

    @Test
    fun `an observer that fails after the scope is cancelled is dropped and breaks nothing`() = runTest {
        val uncaught = mutableListOf<Throwable>()
        val seen = mutableListOf<RouterTrace<TestEvent>>()
        val job = Job()

        val scope = CoroutineScope(
            StandardTestDispatcher(testScheduler) + job + CoroutineExceptionHandler { _, error -> uncaught += error },
        )

        val router = EventRouter<TestEvent, TestState, TestEffect>(
            scope = scope,
            initialState = TestState(),
            handlers = listOf(ObserveHandler()),
            observer = { trace ->
                seen += trace

                if (trace is RouterTrace.Cancelled) error("the observer fails")
            },
        )

        router.onEvent(Observe("a"))
        testScheduler.runCurrent()
        job.cancel()
        testScheduler.runCurrent()

        seen.last() shouldBe RouterTrace.Cancelled(Observe("a"), 1, RouterTrace.Cancelled.Reason.ScopeCancelled)
        uncaught.shouldBeEmpty()
        router.state.value.log shouldContainExactly listOf("start a", "stop a")
    }

    private class CleansUpThenFailsHandler : EventHandler<Boom, TestEvent, TestState, TestEffect> {

        override val eventType = Boom::class

        override suspend fun handle(
            event: Boom,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            state.log("working")

            try {
                error("boom")
            } finally {
                state.log("cleaned up")
            }
        }
    }
}
