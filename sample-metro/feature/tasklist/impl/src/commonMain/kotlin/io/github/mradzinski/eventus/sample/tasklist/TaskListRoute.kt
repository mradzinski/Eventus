package io.github.mradzinski.eventus.sample.tasklist

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.github.mradzinski.eventus.compose.collectEffects
import io.github.mradzinski.eventus.sample.resources.Res
import io.github.mradzinski.eventus.sample.resources.task_list_deleted
import io.github.mradzinski.eventus.sample.resources.task_list_undo
import io.github.mradzinski.eventus.sample.ui.textResource
import org.jetbrains.compose.resources.getString

/**
 * The stateful half of the task list: it gets the view model, shows its state and performs the effects. The drawing is all in [TaskListScreen].
 *
 * @param serverDownSwitch The app's "Server down" switch, to show in the bar.
 * @param onOpenEditor Called to navigate to the editor, with the id of the task to edit or null for a new one.
 */
@Composable
fun TaskListRoute(
    serverDownSwitch: @Composable () -> Unit,
    onOpenEditor: (taskId: Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = metroViewModel<TaskListViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    viewModel.collectEffects { effect ->
        when (effect) {
            is TaskListEffect.OpenEditor -> onOpenEditor(effect.taskId)

            is TaskListEffect.ShowFailure -> snackbarHostState.showSnackbar(getString(effect.reason.textResource()))

            is TaskListEffect.ShowTaskDeleted -> {
                snackbarHostState.currentSnackbarData?.dismiss()

                val result = snackbarHostState.showSnackbar(
                    message = getString(Res.string.task_list_deleted),
                    actionLabel = getString(Res.string.task_list_undo),
                    duration = SnackbarDuration.Short,
                )

                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.onEvent(TaskListEvent.OnUndoClick(effect.task))
                }
            }
        }
    }

    TaskListScreen(
        state = state,
        onEvent = viewModel::onEvent,
        snackbarHostState = snackbarHostState,
        serverDownSwitch = serverDownSwitch,
        modifier = modifier,
    )
}
