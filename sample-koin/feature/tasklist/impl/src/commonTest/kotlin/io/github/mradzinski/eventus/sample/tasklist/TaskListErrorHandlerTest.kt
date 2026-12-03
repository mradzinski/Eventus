package io.github.mradzinski.eventus.sample.tasklist

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.domain.ServerUnavailableException
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent.OnRefresh
import io.github.mradzinski.eventus.sample.ui.FailureReason
import io.github.mradzinski.eventus.test.runEventHandlerTest
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class TaskListErrorHandlerTest {

    @Test
    fun `it tells the user why and leaves the state alone`() = runEventHandlerTest(
        handler = FailingHandler(ServerUnavailableException()),
        initialState = TaskListUiState(),
        errorHandler = TaskListErrorHandler(),
    ) {
        dispatch(OnRefresh)

        state shouldBe TaskListUiState()
        effects shouldContainExactly listOf(TaskListEffect.ShowFailure(FailureReason.ServerUnavailable))
    }

    @Test
    fun `an error it does not know becomes an unknown failure`() = runEventHandlerTest(
        handler = FailingHandler(IllegalStateException("boom")),
        initialState = TaskListUiState(),
        errorHandler = TaskListErrorHandler(),
    ) {
        dispatch(OnRefresh)

        effects shouldContainExactly listOf(TaskListEffect.ShowFailure(FailureReason.Unknown))
    }

    /** An event handler that only fails, so the test is about what the error handler does with the failure. */
    private class FailingHandler(private val error: Throwable) : TaskListHandler<OnRefresh> {

        override val eventType = OnRefresh::class

        override suspend fun handle(
            event: OnRefresh,
            state: UiStateStore<TaskListUiState>,
            forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
        ): Unit = throw error
    }
}
