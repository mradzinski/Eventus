package io.github.mradzinski.eventus.sample.tasklist

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mradzinski.eventus.sample.resources.Res
import io.github.mradzinski.eventus.sample.resources.task_list_search
import io.github.mradzinski.eventus.sample.ui.collectText
import org.jetbrains.compose.resources.stringResource

/** The box holds what the user types. The screen's state only has what the list is filtered by. */
@Composable
internal fun SearchBox(query: String, onEvent: (TaskListEvent) -> Unit) {
    val search = rememberTextFieldState(initialText = query)

    search.collectText(known = query) { onEvent(TaskListEvent.OnSearchChange(it)) }

    OutlinedTextField(
        state = search,
        label = { Text(stringResource(Res.string.task_list_search)) },
        lineLimits = TextFieldLineLimits.SingleLine,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
