package io.github.mradzinski.eventus.sample.taskeditor.handlers

import io.github.mradzinski.eventus.DispatchStrategy
import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.domain.TaskRepository
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEffect
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent.OnSaveClick
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorHandler
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState
import io.github.mradzinski.eventus.sample.taskeditor.updateEditing

/**
 * Saves the form and leaves the editor. `DropIfAlreadyRunning` ignores a second tap while the save is under way.
 * A save that fails throws: the screen's error handler tells the user, and the form stays as it was.
 */
class OnSaveClickHandler(private val tasks: TaskRepository) : TaskEditorHandler<OnSaveClick> {

    override val eventType = OnSaveClick::class
    override val strategy = DispatchStrategy.DropIfAlreadyRunning<OnSaveClick>()

    override suspend fun handle(
        event: OnSaveClick,
        state: UiStateStore<TaskEditorUiState>,
        forwarder: EventForwarder<TaskEditorEvent, TaskEditorEffect>,
    ) {
        val form = state.current as? TaskEditorUiState.Editing ?: return

        if (form.title.isBlank()) {
            state.updateEditing { it.copy(titleMissing = true) }

            return
        }

        state.updateEditing { it.copy(saving = true) }

        try {
            tasks.save(
                id = form.taskId,
                title = form.title.trim(),
                notes = form.notes.trim(),
            )

            forwarder.emit(TaskEditorEffect.Close)
        } finally {
            state.updateEditing { it.copy(saving = false) }
        }
    }
}
