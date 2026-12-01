package io.github.mradzinski.eventus.sample.taskeditor

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error.ErrorType.MISSING_TITLE
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error.ErrorType.TITLE_TOO_LONG
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

class TaskEditorFieldsTest {

    @Test
    fun `an empty title shows no warning before a save is refused`() {
        val fields = fields(title = "")

        fields.titleError shouldBe null
    }

    @Test
    fun `a save refused for a title of only spaces shows the missing title warning`() {
        val fields = fields(title = "  ", errors = persistentListOf(Error(MISSING_TITLE)))

        fields.titleError shouldBe MISSING_TITLE
    }

    @Test
    fun `the missing title warning goes as soon as the user types a title`() {
        val fields = fields(title = "", errors = persistentListOf(Error(MISSING_TITLE)))

        fields.title.setTextAndPlaceCursorAtEnd("Dentist")

        fields.titleError shouldBe null
    }

    @Test
    fun `the missing title warning comes back once the user deletes the title again`() {
        val fields = fields(title = "", errors = persistentListOf(Error(MISSING_TITLE)))

        fields.title.setTextAndPlaceCursorAtEnd("Dentist")
        fields.title.setTextAndPlaceCursorAtEnd("")

        fields.titleError shouldBe MISSING_TITLE
    }

    @Test
    fun `the too long warning goes once the title is back within the limit`() {
        val fields = fields(title = "a".repeat(TITLE_MAX_LENGTH + 1), errors = persistentListOf(Error(TITLE_TOO_LONG)))

        fields.titleError shouldBe TITLE_TOO_LONG

        fields.title.setTextAndPlaceCursorAtEnd("a".repeat(TITLE_MAX_LENGTH))

        fields.titleError shouldBe null
    }

    private fun fields(title: String, errors: ImmutableList<Error> = persistentListOf()) = TaskEditorFields(
        title = TextFieldState(initialText = title),
        notes = TextFieldState(),
        errors = errors,
    )
}
