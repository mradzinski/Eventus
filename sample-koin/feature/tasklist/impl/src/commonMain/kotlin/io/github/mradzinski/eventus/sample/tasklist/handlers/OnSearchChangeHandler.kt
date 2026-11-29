package io.github.mradzinski.eventus.sample.tasklist.handlers

import io.github.mradzinski.eventus.DispatchStrategy
import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.tasklist.TaskListEffect
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent
import io.github.mradzinski.eventus.sample.tasklist.TaskListEvent.OnSearchChange
import io.github.mradzinski.eventus.sample.tasklist.TaskListHandler
import io.github.mradzinski.eventus.sample.tasklist.TaskListUiState
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/**
 * Filters the list once the user pauses. `Latest` cancels the wait of the previous keystroke, so only
 * the last one filters.
 *
 * The search box holds its own text, so there is nothing to show here while the user types.
 */
class OnSearchChangeHandler : TaskListHandler<OnSearchChange> {

    override val eventType = OnSearchChange::class
    override val strategy = DispatchStrategy.Latest<OnSearchChange>()

    override suspend fun handle(
        event: OnSearchChange,
        state: UiStateStore<TaskListUiState>,
        forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
    ) {
        delay(SEARCH_DEBOUNCE)

        state.update { it.copy(query = event.query.trim()) }
    }

    internal companion object {
        val SEARCH_DEBOUNCE = 300.milliseconds
    }
}
