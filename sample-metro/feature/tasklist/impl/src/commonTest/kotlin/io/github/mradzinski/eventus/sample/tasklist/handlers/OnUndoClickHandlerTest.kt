package io.github.mradzinski.eventus.sample.tasklist.handlers

import io.github.mradzinski.eventus.sample.domain.ServerUnavailableException
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent.OnUndoClick
import io.github.mradzinski.eventus.sample.tasklist.TaskListUiState
import io.github.mradzinski.eventus.sample.testing.FakeTaskRepository
import io.github.mradzinski.eventus.sample.testing.task
import io.github.mradzinski.eventus.test.runEventHandlerTest
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.test.Test

class OnUndoClickHandlerTest {

    private val tasks = FakeTaskRepository(initial = listOf(task(id = 1L)))
    private val handler = OnUndoClickHandler(tasks)

    @Test
    fun `it puts the task back`() = runEventHandlerTest(
        handler = handler,
        initialState = TaskListUiState(),
    ) {
        dispatch(OnUndoClick(task(id = 2L, done = true)))

        tasks.tasks.value shouldContainExactly listOf(task(id = 1L), task(id = 2L, done = true))
    }

    @Test
    fun `an undo that cannot reach the server fails so the error handler can say why`() = runEventHandlerTest(
        handler = handler,
        initialState = TaskListUiState(),
    ) {
        tasks.failure = ServerUnavailableException()

        dispatch(OnUndoClick(task(id = 2L)))

        failures.single().shouldBeInstanceOf<ServerUnavailableException>()
    }
}
