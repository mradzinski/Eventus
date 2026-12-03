package io.github.mradzinski.eventus.sample.app.handlers

import io.github.mradzinski.eventus.sample.app.AppEvent.OnServerDownChange
import io.github.mradzinski.eventus.sample.app.AppUiState
import io.github.mradzinski.eventus.sample.testing.FakeServerStatus
import io.github.mradzinski.eventus.test.runEventHandlerTest
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class OnServerDownChangeHandlerTest {

    private val serverStatus = FakeServerStatus()

    @Test
    fun `it takes the server down and brings it back`() = runEventHandlerTest(
        handler = OnServerDownChangeHandler(serverStatus),
        initialState = AppUiState(),
    ) {
        dispatch(OnServerDownChange(serverDown = true))

        serverStatus.available.value shouldBe false

        dispatch(OnServerDownChange(serverDown = false))

        serverStatus.available.value shouldBe true
    }
}
