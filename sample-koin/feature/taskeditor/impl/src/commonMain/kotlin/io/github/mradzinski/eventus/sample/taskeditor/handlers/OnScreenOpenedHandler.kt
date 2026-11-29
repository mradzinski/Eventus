package io.github.mradzinski.eventus.sample.taskeditor.handlers

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.domain.TaskRepository
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEffect
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent.OnScreenOpened
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorHandler
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState

/** Shows an empty form for a new task, or loads the task to edit. */
class OnScreenOpenedHandler(private val tasks: TaskRepository) : TaskEditorHandler<OnScreenOpened> {

    override val eventType = OnScreenOpened::class

    override suspend fun handle(
        event: OnScreenOpened,
        state: UiStateStore<TaskEditorUiState>,
        forwarder: EventForwarder<TaskEditorEvent, TaskEditorEffect>,
    ) {
        val taskId = event.taskId

        if (taskId == null) {
            state.update { TaskEditorUiState.Editing(taskId = null) }

            return
        }

        tasks.loadInto(state, taskId)
    }
}
