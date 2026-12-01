package io.github.mradzinski.eventus.sample.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.dropWhile

/**
 * Tells [onChange] what the user types into this text field, for a field whose text a handler needs while
 * the user types, such as a search box. A form does not use it: its fields keep their text, and the
 * submit event carries it.
 *
 * A text field holds its own text, in its [TextFieldState]: what is typed shows at once, whatever the
 * rest of the screen is doing. The screen's state does not drive the field.
 *
 * @param known The text the screen's state already has, such as the query the list is filtered by.
 */
@Composable
fun TextFieldState.collectText(known: String, onChange: (String) -> Unit) {
    val latestKnown by rememberUpdatedState(known)
    val latestOnChange by rememberUpdatedState(onChange)

    LaunchedEffect(this) {
        textChanges { latestKnown }.collect { latestOnChange(it) }
    }
}

/**
 * The text of this field as it changes. A first text equal to [known] is left out: the state already has
 * it. A different one is sent at once, such as a search the field restored after process death, which a new
 * view model does not know.
 */
internal fun TextFieldState.textChanges(known: () -> String): Flow<String> = snapshotFlow { text.toString() }
    .dropWhile { it == known() }
