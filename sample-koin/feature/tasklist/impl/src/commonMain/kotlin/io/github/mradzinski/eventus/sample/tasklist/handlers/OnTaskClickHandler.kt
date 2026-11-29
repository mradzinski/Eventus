package io.github.mradzinski.eventus.sample.tasklist.handlers

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.tasklist.TaskListEffect
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent.OnTaskClick
import io.github.mradzinski.eventus.sample.tasklist.TaskListHandler
import io.github.mradzinski.eventus.sample.tasklist.TaskListUiState

/** Navigation is an effect: the handler says where to go and passes only the task's id. */
class OnTaskClickHandler : TaskListHandler<OnTaskClick> {

    override val eventType = OnTaskClick::class

    override suspend fun handle(
        event: OnTaskClick,
        state: UiStateStore<TaskListUiState>,
        forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
    ) {
        forwarder.emit(TaskListEffect.OpenEditor(taskId = event.taskId))
    }
}
