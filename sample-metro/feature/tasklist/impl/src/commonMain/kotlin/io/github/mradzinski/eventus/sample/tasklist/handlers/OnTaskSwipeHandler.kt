package io.github.mradzinski.eventus.sample.tasklist.handlers

import io.github.mradzinski.eventus.DispatchStrategy
import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.domain.TaskRepository
import io.github.mradzinski.eventus.sample.tasklist.TaskListEffect
import io.github.mradzinski.eventus.sample.tasklist.TaskListEffect.ShowTaskDeleted
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent.OnTaskSwipe
import io.github.mradzinski.eventus.sample.tasklist.TaskListHandler
import io.github.mradzinski.eventus.sample.tasklist.TaskListUiState

/**
 * Deletes a task. The row goes at once, and comes back if the delete could not be done, but none of that
 * is done here: the list on screen is what the repository holds, so the repository is the one that
 * removes the row early and takes that back. Once the task is gone, the user can put it back.
 *
 * The strategy is `Concurrent`. The row is gone after the swipe, so there is no second swipe of the same
 * task to replace, and a delete that is still being saved must not make another row's delete wait.
 */
class OnTaskSwipeHandler(private val tasks: TaskRepository) : TaskListHandler<OnTaskSwipe> {

    override val eventType = OnTaskSwipe::class
    override val strategy = DispatchStrategy.Concurrent

    override suspend fun handle(
        event: OnTaskSwipe,
        state: UiStateStore<TaskListUiState>,
        forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
    ) {
        val deleted = tasks.delete(event.taskId)

        forwarder.emit(ShowTaskDeleted(deleted))
    }
}
