package io.github.mradzinski.eventus.sample.taskeditor

import io.github.mradzinski.eventus.UiState
import io.github.mradzinski.eventus.sample.ui.FailureReason
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The most characters a title can have, not counting spaces at either end. */
const val TITLE_MAX_LENGTH = 45

/** The editor shows exactly one of these at a time, so it cannot be loading and editing at once. */
sealed interface TaskEditorUiState : UiState {

    /** The task to edit has not arrived yet. */
    data object Loading : TaskEditorUiState

    /**
     * The form. Its text fields keep what the user types, and Save sends it.
     *
     * @property taskId The task being edited, or null while creating a new one.
     * @property title The title the title field starts with: the task's as it was loaded, or empty for a new task.
     * @property notes The notes the notes field starts with, the same way as [title].
     * @property done Whether the task is marked as done.
     * @property saving True while a save is under way.
     * @property errors What the last refused save found wrong. The screen shows each one while the field it is
     * about still has the problem, so it goes as soon as the user fixes the text.
     */
    data class Editing(
        val taskId: Long?,
        val title: String = "",
        val notes: String = "",
        val done: Boolean = false,
        val saving: Boolean = false,
        val errors: ImmutableList<Error> = persistentListOf(),
    ) : TaskEditorUiState {

        /**
         * Something the last refused save found wrong with the text.
         *
         * @property type The rule the text broke.
         */
        data class Error(val type: ErrorType) {

            /** A rule for the text, checked by Save and by the screen with the same code, so they never disagree. */
            enum class ErrorType(private val rule: (String) -> Boolean) {

                MISSING_TITLE({ it.isBlank() }),
                TITLE_TOO_LONG({ it.trim().length > TITLE_MAX_LENGTH }),
                ;

                /** True when [text] breaks this rule. */
                fun appliesTo(text: String): Boolean = rule(text)
            }
        }
    }

    /**
     * The task could not be loaded. It is state, not an effect: it stays on screen until the user retries.
     *
     * @property taskId The task that could not be loaded, to try again.
     * @property reason Why, in a form the screen can put into words.
     */
    data class LoadFailed(val taskId: Long, val reason: FailureReason) : TaskEditorUiState
}
