package io.github.mradzinski.eventus

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** A run that was cancelled and then fails in its cleanup was cancelled: nothing the user did failed. */
class CancelledRunCleanupTest {

    private val uncaught = mutableListOf<Throwable>()
    private val handled = mutableListOf<Throwable>()
    private val reports = mutableListOf<RouterTrace<TestEvent>>()

    @Test
    fun `a replaced run whose cleanup throws is reported as cancelled and not given to the error handler`() = runTest {
        val router = router(errorHandler = { _, error, _, _ -> handled += error })

        router.onEvent(Run("a"))
        testScheduler.runCurrent()
        router.onEvent(Run("b"))
        testScheduler.runCurrent()

        handled.shouldBeEmpty()
        endOf(number = 1) shouldBe RouterTrace.Cancelled.Reason.ReplacedBy(number = 2)
    }

    @Test
    fun `the failure of the cleanup is raised as an uncaught error with the event it belongs to`() = runTest {
        val router = router(errorHandler = { _, error, _, _ -> handled += error })

        router.onEvent(Run("a"))
        testScheduler.runCurrent()
        router.onEvent(Run("b"))
        testScheduler.runCurrent()

        uncaught.map { it.message } shouldContainExactly listOf("A cancelled event failed in its cleanup: Run(id=a)")
        uncaught.map { it.cause?.message } shouldContainExactly listOf("cleanup of a")
    }

    @Test
    fun `it is the same without an error handler`() = runTest {
        val router = router(errorHandler = null)

        router.onEvent(Run("a"))
        testScheduler.runCurrent()
        router.onEvent(Run("b"))
        testScheduler.runCurrent()

        endOf(number = 1) shouldBe RouterTrace.Cancelled.Reason.ReplacedBy(number = 2)
        uncaught.map { it.cause?.message } shouldContainExactly listOf("cleanup of a")
    }

    private fun TestScope.router(
        errorHandler: ErrorHandler<TestEvent, TestState, TestEffect>?,
    ): EventRouter<TestEvent, TestState, TestEffect> = EventRouter(
        scope = backgroundScope + CoroutineExceptionHandler { _, error -> uncaught += error },
        initialState = TestState(),
        handlers = listOf(CleanupFailsHandler()),
        errorHandler = errorHandler,
        observer = { reports += it },
    )

    /** Why the run with [number] was cancelled, or null when it ended another way. */
    private fun endOf(number: Long): RouterTrace.Cancelled.Reason? = reports
        .filterIsInstance<RouterTrace.Cancelled<TestEvent>>()
        .singleOrNull { it.number == number }
        ?.reason

    /** Runs until it is replaced, and then fails while it cleans up. */
    private class CleanupFailsHandler : EventHandler<Run, TestEvent, TestState, TestEffect> {

        override val eventType = Run::class
        override val strategy = DispatchStrategy.Latest<Run>()

        override suspend fun handle(
            event: Run,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            try {
                awaitCancellation()
            } finally {
                error("cleanup of ${event.id}")
            }
        }
    }
}
