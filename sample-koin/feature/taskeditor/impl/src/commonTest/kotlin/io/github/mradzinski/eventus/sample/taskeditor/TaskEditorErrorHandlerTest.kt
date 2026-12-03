package io.github.mradzinski.eventus.sample.taskeditor

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.domain.ServerUnavailableException
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent.OnSaveClick
import io.github.mradzinski.eventus.sample.ui.FailureReason
import io.github.mradzinski.eventus.test.runEventHandlerTest
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class TaskEditorErrorHandlerTest {

    private val form = TaskEditorUiState.Editing(taskId = 1L, title = "Dentist")

    @Test
    fun `it tells the user why and leaves the form as it is`() = runEventHandlerTest(
        handler = FailingHandler(ServerUnavailableException()),
        initialState = form,
        errorHandler = TaskEditorErrorHandler(),
    ) {
        dispatch(OnSaveClick(title = "Dentist", notes = ""))

        state shouldBe form
        effects shouldContainExactly listOf(TaskEditorEffect.ShowFailure(FailureReason.ServerUnavailable))
    }

    /** An event handler that only fails, so the test is about what the error handler does with the failure. */
    private class FailingHandler(private val error: Throwable) : TaskEditorHandler<OnSaveClick> {

        override val eventType = OnSaveClick::class

        override suspend fun handle(
            event: OnSaveClick,
            state: UiStateStore<TaskEditorUiState>,
            forwarder: EventForwarder<TaskEditorEvent, TaskEditorEffect>,
        ): Unit = throw error
    }
}
