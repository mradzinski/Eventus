package io.github.mradzinski.eventus.sample.tasklist

import io.github.mradzinski.eventus.UiEvent
import io.github.mradzinski.eventus.sample.domain.Task

/** Everything the task list can tell its view model. Each event has one handler in `handlers`. */
sealed interface TaskListEvent : UiEvent {

    /** Sent once, by the view model, when it is created. */
    data object OnScreenOpened : TaskListEvent

    data class OnSearchChange(val query: String) : TaskListEvent

    data object OnRefresh : TaskListEvent

    data class OnTaskDoneChange(val taskId: Long, val done: Boolean) : TaskListEvent

    data class OnTaskClick(val taskId: Long) : TaskListEvent

    data object OnAddClick : TaskListEvent

    /** The user swiped the task with [taskId] away. */
    data class OnTaskSwipe(val taskId: Long) : TaskListEvent

    /** The user asked to get the deleted [task] back. */
    data class OnUndoClick(val task: Task) : TaskListEvent
}
