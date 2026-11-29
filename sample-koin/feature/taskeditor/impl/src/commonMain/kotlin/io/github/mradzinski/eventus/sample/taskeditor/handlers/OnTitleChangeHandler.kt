package io.github.mradzinski.eventus.sample.taskeditor.handlers

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEffect
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent.OnTitleChange
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorHandler
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState
import io.github.mradzinski.eventus.sample.taskeditor.updateEditing

class OnTitleChangeHandler : TaskEditorHandler<OnTitleChange> {

    override val eventType = OnTitleChange::class

    override suspend fun handle(
        event: OnTitleChange,
        state: UiStateStore<TaskEditorUiState>,
        forwarder: EventForwarder<TaskEditorEvent, TaskEditorEffect>,
    ) {
        state.updateEditing { it.copy(title = event.title, titleMissing = false) }
    }
}
