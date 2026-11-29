package io.github.mradzinski.eventus.sample.tasklist.handlers

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.tasklist.TaskListEffect
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent.OnAddClick
import io.github.mradzinski.eventus.sample.tasklist.TaskListHandler
import io.github.mradzinski.eventus.sample.tasklist.TaskListUiState

class OnAddClickHandler : TaskListHandler<OnAddClick> {

    override val eventType = OnAddClick::class

    override suspend fun handle(
        event: OnAddClick,
        state: UiStateStore<TaskListUiState>,
        forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
    ) {
        forwarder.emit(TaskListEffect.OpenEditor(taskId = null))
    }
}
