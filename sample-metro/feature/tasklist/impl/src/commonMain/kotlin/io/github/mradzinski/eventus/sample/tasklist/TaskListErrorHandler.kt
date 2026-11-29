package io.github.mradzinski.eventus.sample.tasklist

import dev.zacsweers.metro.Inject
import io.github.mradzinski.eventus.ErrorHandler
import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.ui.toFailureReason

/**
 * What the task list does when one of its handlers fails: it tells the user why, once. This is the only
 * place of the screen that reads an exception, and where a real app would also log it.
 */
@Inject
class TaskListErrorHandler : ErrorHandler<TaskListEvent, TaskListUiState, TaskListEffect> {

    override suspend fun handle(
        event: TaskListEvent,
        error: Throwable,
        state: UiStateStore<TaskListUiState>,
        forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
    ) {
        forwarder.emit(TaskListEffect.ShowFailure(error.toFailureReason()))
    }
}
