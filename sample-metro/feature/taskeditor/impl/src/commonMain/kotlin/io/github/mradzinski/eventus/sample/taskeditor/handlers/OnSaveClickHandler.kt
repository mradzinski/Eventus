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
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error.ErrorType.MISSING_TITLE
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error.ErrorType.TITLE_TOO_LONG
import io.github.mradzinski.eventus.sample.taskeditor.updateEditing
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/**
 * Saves the text the event carries and leaves the editor. A title that is missing or too long saves nothing:
 * the handler records the errors, which the screen shows on the field. `DropIfAlreadyRunning` ignores a
 * second tap while the save is under way. A save that fails throws: the screen's error handler tells the
 * user, and the form stays as it was.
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

        val errors = listOf(MISSING_TITLE, TITLE_TOO_LONG)
            .filter { it.appliesTo(event.title) }
            .map(::Error)
            .toImmutableList()

        if (errors.isNotEmpty()) {
            state.updateEditing { it.copy(errors = errors) }

            return
        }

        state.updateEditing { it.copy(saving = true, errors = persistentListOf()) }

        try {
            tasks.save(
                id = form.taskId,
                title = event.title.trim(),
                notes = event.notes.trim(),
            )

            forwarder.emit(TaskEditorEffect.Close)
        } finally {
            state.updateEditing { it.copy(saving = false) }
        }
    }
}
