package io.github.mradzinski.eventus.sample.tasklist.handlers

import io.github.mradzinski.eventus.Dispatch
import io.github.mradzinski.eventus.sample.domain.ServerUnavailableException
import io.github.mradzinski.eventus.sample.tasklist.TaskListEffect.ShowTaskDeleted
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent.OnTaskSwipe
import io.github.mradzinski.eventus.sample.tasklist.TaskListUiState
import io.github.mradzinski.eventus.sample.testing.FakeTaskRepository
import io.github.mradzinski.eventus.sample.testing.task
import io.github.mradzinski.eventus.test.runEventHandlerTest
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.test.Test

class OnTaskSwipeHandlerTest {

    private val tasks = FakeTaskRepository(initial = listOf(task(id = 1L), task(id = 2L)))
    private val handler = OnTaskSwipeHandler(tasks)

    @Test
    fun `it deletes the task and offers to undo`() = runEventHandlerTest(
        handler = handler,
        initialState = TaskListUiState(),
    ) {
        dispatch(OnTaskSwipe(taskId = 2L))

        tasks.tasks.value shouldContainExactly listOf(task(id = 1L))
        effects shouldContainExactly listOf(ShowTaskDeleted(task(id = 2L)))
    }

    @Test
    fun `a delete that cannot reach the server offers no undo and fails so the error handler can say why`() =
        runEventHandlerTest(
            handler = handler,
            initialState = TaskListUiState(),
        ) {
            tasks.failure = ServerUnavailableException()

            dispatch(OnTaskSwipe(taskId = 2L))

            failures.single().shouldBeInstanceOf<ServerUnavailableException>()
            effects.shouldBeEmpty()
        }

    @Test
    fun `swipes on different tasks run side by side`() {
        val dispatch = handler.strategy.decide(OnTaskSwipe(taskId = 2L), listOf(OnTaskSwipe(taskId = 1L)))

        dispatch shouldBe Dispatch.Run
    }
}
