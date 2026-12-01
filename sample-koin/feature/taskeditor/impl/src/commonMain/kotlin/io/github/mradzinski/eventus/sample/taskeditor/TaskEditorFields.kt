package io.github.mradzinski.eventus.sample.taskeditor

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.collections.immutable.ImmutableList

/**
 * The editor's text fields, and what the screen shows about their text while the user types. Typing sends
 * no event: the fields keep the text, and Save sends it.
 *
 * @property title The title field.
 * @property notes The notes field.
 */
internal class TaskEditorFields(
    val title: TextFieldState,
    val notes: TextFieldState,
    val errors: ImmutableList<TaskEditorUiState.Editing.Error>,
) {

    /** The error the title shows: one the last refused save found that the title still breaks, or null. */
    val titleError by derivedStateOf {
        errors.firstOrNull { it.type.appliesTo(title.text.toString()) }?.type
    }
}

/**
 * The editor's fields, starting from the task as it was loaded. They keep what the user types through a
 * configuration change and, where the screen's saved state is restored, through process death.
 */
@Composable
internal fun rememberTaskEditorFields(form: TaskEditorUiState.Editing): TaskEditorFields {
    val title = rememberTextFieldState(initialText = form.title)
    val notes = rememberTextFieldState(initialText = form.notes)

    return remember(title, notes, form.errors) {
        TaskEditorFields(title, notes, errors = form.errors)
    }
}
