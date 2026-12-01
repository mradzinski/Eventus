package io.github.mradzinski.eventus.sample.tasklist

import io.github.mradzinski.eventus.UiState
import io.github.mradzinski.eventus.sample.domain.Task
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/**
 * What the task list shows.
 *
 * @property query What the list is filtered by: what the search box held when the user stopped typing.
 * The box holds its own text while the user types, so that is not here.
 * @property refreshing True while a refresh the user asked for is under way.
 * @property content The tasks, or that they have not arrived yet.
 */
data class TaskListUiState(
    val query: String = "",
    val refreshing: Boolean = false,
    val content: Content = Content.Loading,
) : UiState {

    /** The list is either still loading or loaded, and never both. */
    sealed interface Content {

        /** Nothing has arrived yet. Not the same as having no tasks. */
        data object Loading : Content

        /** @property tasks Every task there is, before the search filters them. It can be empty. */
        data class Loaded(val tasks: ImmutableList<Task>) : Content
    }
}

/** The tasks to list: the loaded ones whose title contains [TaskListUiState.query]. */
fun TaskListUiState.Content.Loaded.matching(query: String): ImmutableList<Task> {
    if (query.isBlank()) return tasks

    return tasks
        .filter { it.title.contains(query, ignoreCase = true) }
        .toImmutableList()
}
