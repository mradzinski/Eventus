package io.github.mradzinski.eventus

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import kotlin.coroutines.Continuation
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.test.Test
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.runTest

/** A run that was replaced and whose work, which cannot be cancelled, then fails, failed after its cancel. */
class ReplacedRunWorkFailureTest {

    private val uncaught = mutableListOf<Throwable>()
    private val handled = mutableListOf<Throwable>()
    private val waiting = mutableListOf<Continuation<Unit>>()

    @Test
    fun `a replaced run whose work fails is raised as a failure after its cancel`() = runTest {
        val router = EventRouter(
            scope = backgroundScope + CoroutineExceptionHandler { _, error -> uncaught += error },
            initialState = TestState(),
            handlers = listOf(UncancellableWorkHandler()),
            errorHandler = { _, error, _, _ -> handled += error },
            observer = null,
        )

        router.onEvent(Run("c"))
        testScheduler.runCurrent()
        router.onEvent(Run("ca"))
        testScheduler.runCurrent()
        waiting
            .first()
            .resumeWithException(IllegalStateException("offline"))
        testScheduler.runCurrent()

        uncaught.map { it.message } shouldContainExactly listOf("An event failed after it was cancelled: Run(id=c)")
        uncaught.map { it.cause?.message } shouldContainExactly listOf("offline")
        handled.shouldBeEmpty()
    }

    /** Waits for work that cannot be cancelled, such as a callback API. */
    private inner class UncancellableWorkHandler : EventHandler<Run, TestEvent, TestState, TestEffect> {

        override val eventType = Run::class
        override val strategy = DispatchStrategy.Latest<Run>()

        override suspend fun handle(
            event: Run,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            suspendCoroutine { waiting += it }
        }
    }
}
