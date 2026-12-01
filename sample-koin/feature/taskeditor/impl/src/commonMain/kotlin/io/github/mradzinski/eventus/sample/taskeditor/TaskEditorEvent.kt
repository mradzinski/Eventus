package io.github.mradzinski.eventus.sample.taskeditor

import io.github.mradzinski.eventus.UiEvent

/** Everything the task editor can tell its view model. Each event has one handler in `handlers`. */
sealed interface TaskEditorEvent : UiEvent {

    /** Sent once by the view model, with the id of the task to edit or null for a new task. */
    data class OnScreenOpened(val taskId: Long?) : TaskEditorEvent

    data object OnRetryClick : TaskEditorEvent

    data class OnDoneChange(val done: Boolean) : TaskEditorEvent

    /** Sent with the text of the fields when the user taps Save. Typing sends nothing: the fields keep the text. */
    data class OnSaveClick(val title: String, val notes: String) : TaskEditorEvent

    data object OnBackClick : TaskEditorEvent
}
