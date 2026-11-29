package io.github.mradzinski.eventus.sample.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop

/**
 * Tells [onChange] what the user types into this text field.
 *
 * A text field holds its own text, in its [TextFieldState]: what is typed shows at once, whatever the
 * rest of the screen is doing. The screen's state does not drive the field. It only hears about the
 * text, here, to act on it: to search, or to have the form's values when the user saves.
 *
 * The text the field starts with is not reported. The screen's state is where it came from.
 */
@Composable
fun TextFieldState.collectText(onChange: (String) -> Unit) {
    val latestOnChange by rememberUpdatedState(onChange)

    LaunchedEffect(this) {
        snapshotFlow { text.toString() }
            .drop(1)
            .collect { latestOnChange(it) }
    }
}
