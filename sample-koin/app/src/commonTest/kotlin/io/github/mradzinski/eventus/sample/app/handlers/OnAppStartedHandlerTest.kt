package io.github.mradzinski.eventus.sample.app.handlers

import io.github.mradzinski.eventus.sample.app.AppEvent.OnAppStarted
import io.github.mradzinski.eventus.sample.app.AppUiState
import io.github.mradzinski.eventus.sample.testing.FakeServerStatus
import io.github.mradzinski.eventus.test.runEventHandlerTest
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class OnAppStartedHandlerTest {

    private val serverStatus = FakeServerStatus()

    @Test
    fun `it shows whether the server is down and follows each change`() = runEventHandlerTest(
        handler = OnAppStartedHandler(serverStatus),
        initialState = AppUiState(),
    ) {
        dispatch(OnAppStarted)

        state.serverDown shouldBe false

        serverStatus.setAvailable(false)

        state.serverDown shouldBe true
    }
}
