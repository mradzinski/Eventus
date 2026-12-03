package io.github.mradzinski.eventus.sample.taskeditor.handlers

import io.github.mradzinski.eventus.sample.domain.ServerUnavailableException
import io.github.mradzinski.eventus.sample.taskeditor.TITLE_MAX_LENGTH
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEffect
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorEvent.OnSaveClick
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error.ErrorType.MISSING_TITLE
import io.github.mradzinski.eventus.sample.taskeditor.TaskEditorUiState.Editing.Error.ErrorType.TITLE_TOO_LONG
import io.github.mradzinski.eventus.sample.testing.FakeTaskRepository
import io.github.mradzinski.eventus.sample.testing.task
import io.github.mradzinski.eventus.test.runEventHandlerTest
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf

class OnSaveClickHandlerTest {

    private val tasks = FakeTaskRepository()

    @Test
    fun `it saves the trimmed text and asks to close the editor`() = runEventHandlerTest(
        handler = OnSaveClickHandler(tasks),
        initialState = TaskEditorUiState.Editing(taskId = 7L, title = "Dentist"),
    ) {
        dispatch(OnSaveClick(title = " Dentist at nine ", notes = " Morning "))

        tasks.tasks.value shouldContainExactly listOf(task(id = 7L, title = "Dentist at nine", notes = "Morning"))
        effects shouldContainExactly listOf(TaskEditorEffect.Close)
    }

    @Test
    fun `it shows progress only while it saves`() = runEventHandlerTest(
        handler = OnSaveClickHandler(tasks),
        initialState = TaskEditorUiState.Editing(taskId = null),
    ) {
        dispatch(OnSaveClick(title = "Dentist", notes = ""))

        states shouldContainExactly listOf(
            TaskEditorUiState.Editing(taskId = null, saving = false),
            TaskEditorUiState.Editing(taskId = null, saving = true),
            TaskEditorUiState.Editing(taskId = null, saving = false),
        )
    }

    @Test
    fun `without a title it warns and saves nothing`() = runEventHandlerTest(
        handler = OnSaveClickHandler(tasks),
        initialState = TaskEditorUiState.Editing(taskId = 7L, title = "Dentist"),
    ) {
        dispatch(OnSaveClick(title = "  ", notes = "Morning"))

        state shouldBe
            TaskEditorUiState.Editing(taskId = 7L, title = "Dentist", errors = persistentListOf(Error(MISSING_TITLE)))
        tasks.tasks.value.shouldBeEmpty()
        effects.shouldBeEmpty()
    }

    @Test
    fun `a title longer than the limit warns and saves nothing`() = runEventHandlerTest(
        handler = OnSaveClickHandler(tasks),
        initialState = TaskEditorUiState.Editing(taskId = null),
    ) {
        dispatch(OnSaveClick(title = "a".repeat(TITLE_MAX_LENGTH + 1), notes = ""))

        state shouldBe TaskEditorUiState.Editing(taskId = null, errors = persistentListOf(Error(TITLE_TOO_LONG)))
        tasks.tasks.value.shouldBeEmpty()
    }

    @Test
    fun `a title at the limit is saved without the spaces around it`() = runEventHandlerTest(
        handler = OnSaveClickHandler(tasks),
        initialState = TaskEditorUiState.Editing(taskId = null),
    ) {
        val title = "a".repeat(TITLE_MAX_LENGTH)

        dispatch(OnSaveClick(title = " $title ", notes = ""))

        tasks.tasks.value.single().title shouldBe title
    }

    @Test
    fun `a save with a title clears the error of a refused one`() = runEventHandlerTest(
        handler = OnSaveClickHandler(tasks),
        initialState = TaskEditorUiState.Editing(taskId = null, errors = persistentListOf(Error(MISSING_TITLE))),
    ) {
        dispatch(OnSaveClick(title = "Dentist", notes = ""))

        state shouldBe TaskEditorUiState.Editing(taskId = null)
    }

    @Test
    fun `a save that fails leaves the form open as it was`() = runEventHandlerTest(
        handler = OnSaveClickHandler(tasks),
        initialState = TaskEditorUiState.Editing(taskId = null),
    ) {
        tasks.failure = ServerUnavailableException()

        dispatch(OnSaveClick(title = "Dentist", notes = ""))

        failures.single().shouldBeInstanceOf<ServerUnavailableException>()
        state shouldBe TaskEditorUiState.Editing(taskId = null)
        effects.shouldBeEmpty()
    }

    @Test
    fun `it does nothing while the form is not shown`() = runEventHandlerTest(
        handler = OnSaveClickHandler(tasks),
        initialState = TaskEditorUiState.Loading,
    ) {
        dispatch(OnSaveClick(title = "Dentist", notes = ""))

        state shouldBe TaskEditorUiState.Loading
        tasks.tasks.value.shouldBeEmpty()
    }
}
