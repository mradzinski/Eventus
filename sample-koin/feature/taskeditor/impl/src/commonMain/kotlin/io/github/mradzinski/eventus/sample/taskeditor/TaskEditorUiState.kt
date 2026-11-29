package io.github.mradzinski.eventus.sample.taskeditor

import io.github.mradzinski.eventus.UiState
import io.github.mradzinski.eventus.sample.ui.FailureReason

/** The editor shows exactly one of these at a time, so it cannot be loading and editing at once. */
sealed interface TaskEditorUiState : UiState {

    /** The task to edit has not arrived yet. */
    data object Loading : TaskEditorUiState

    /**
     * The form, as the user has filled it in so far.
     *
     * @property taskId The task being edited, or null while creating a new one.
     * @property title The title as the user last typed it, which is what Save writes. The field holds
     * the text it shows.
     * @property notes The notes as the user last typed them, kept the same way as [title].
     * @property done Whether the task is marked as done.
     * @property titleMissing True after an attempt to save without a title, until the title changes.
     * @property saving True while a save is under way.
     */
    data class Editing(
        val taskId: Long?,
        val title: String = "",
        val notes: String = "",
        val done: Boolean = false,
        val titleMissing: Boolean = false,
        val saving: Boolean = false,
    ) : TaskEditorUiState

    /**
     * The task could not be loaded. It is state, not an effect: it stays on screen until the user retries.
     *
     * @property taskId The task that could not be loaded, to try again.
     * @property reason Why, in a form the screen can put into words.
     */
    data class LoadFailed(val taskId: Long, val reason: FailureReason) : TaskEditorUiState
}
