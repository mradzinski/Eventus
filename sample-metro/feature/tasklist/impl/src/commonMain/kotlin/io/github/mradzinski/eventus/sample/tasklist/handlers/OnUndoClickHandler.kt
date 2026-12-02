package io.github.mradzinski.eventus.sample.tasklist.handlers

import io.github.mradzinski.eventus.DispatchStrategy
import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.domain.TaskRepository
import io.github.mradzinski.eventus.sample.tasklist.TaskListEffect
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent.OnUndoClick
import io.github.mradzinski.eventus.sample.tasklist.TaskListHandler
import io.github.mradzinski.eventus.sample.tasklist.TaskListUiState

/**
 * Puts a deleted task back. It shows again at once, in its old place, and goes away again if it could not
 * be saved, but none of that is done here: the repository is the one that shows the change early.
 *
 * The strategy is `Concurrent`. The task was gone from the list, so there is no second undo of it to
 * replace, and the undo of one task must not make another wait.
 */
class OnUndoClickHandler(private val tasks: TaskRepository) : TaskListHandler<OnUndoClick> {

    override val eventType = OnUndoClick::class
    override val strategy = DispatchStrategy.Concurrent

    override suspend fun handle(
        event: OnUndoClick,
        state: UiStateStore<TaskListUiState>,
        forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
    ) {
        tasks.restore(event.task)
    }
}
