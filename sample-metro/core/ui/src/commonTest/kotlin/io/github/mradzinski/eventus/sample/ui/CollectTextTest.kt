package io.github.mradzinski.eventus.sample.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import app.cash.turbine.test
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class CollectTextTest {

    @Test
    fun `the text the state already has is not reported again`() = runTest {
        val search = TextFieldState(initialText = "dentist")

        search.textChanges { "dentist" }.test {
            search.type("dentists")

            awaitItem() shouldBe "dentists"
        }
    }

    @Test
    fun `a text the state does not have yet is reported at once`() = runTest {
        val search = TextFieldState(initialText = "dentist")

        search.textChanges { "" }.test {
            awaitItem() shouldBe "dentist"
        }
    }

    @Test
    fun `typing back to the text the state has is reported`() = runTest {
        val search = TextFieldState(initialText = "")

        search.textChanges { "" }.test {
            search.type("a")
            awaitItem() shouldBe "a"

            search.type("")

            awaitItem() shouldBe ""
        }
    }

    private fun TextFieldState.type(text: String) {
        setTextAndPlaceCursorAtEnd(text)
        Snapshot.sendApplyNotifications()
    }
}
