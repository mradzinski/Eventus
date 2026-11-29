package io.github.mradzinski.eventus.sample.taskeditor.handlers

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEffect
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent.OnNotesChange
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorHandler
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState
import io.github.mradzinski.eventus.sample.taskeditor.updateEditing

class OnNotesChangeHandler : TaskEditorHandler<OnNotesChange> {

    override val eventType = OnNotesChange::class

    override suspend fun handle(
        event: OnNotesChange,
        state: UiStateStore<TaskEditorUiState>,
        forwarder: EventForwarder<TaskEditorEvent, TaskEditorEffect>,
    ) {
        state.updateEditing { it.copy(notes = event.notes) }
    }
}
