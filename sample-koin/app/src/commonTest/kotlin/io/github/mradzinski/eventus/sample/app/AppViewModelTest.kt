package io.github.mradzinski.eventus.sample.app

import io.github.mradzinski.eventus.sample.app.handlers.OnAppStartedHandler
import io.github.mradzinski.eventus.sample.app.handlers.OnServerDownChangeHandler
import io.github.mradzinski.eventus.sample.testing.FakeServerStatus
import io.github.mradzinski.eventus.sample.testing.silentLogger
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** The view model as the UI uses it: events in, state out, with the real handlers behind it. */
class AppViewModelTest {

    private val serverStatus = FakeServerStatus(available = false)

    @Test
    fun `it shows whether the server is down without being asked`() = runTest {
        val viewModel = viewModel()

        testScheduler.runCurrent()

        viewModel.state.value.serverDown shouldBe true
    }

    @Test
    fun `it keeps following the setting for as long as it lives`() = runTest {
        val viewModel = viewModel()

        testScheduler.runCurrent()
        viewModel.onEvent(AppEvent.OnServerDownChange(serverDown = false))
        testScheduler.runCurrent()

        viewModel.state.value.serverDown shouldBe false
    }

    private fun TestScope.viewModel(): AppViewModel = AppViewModel(
        handlers = listOf(
            OnAppStartedHandler(serverStatus),
            OnServerDownChangeHandler(serverStatus),
        ),
        logger = silentLogger(),
        scope = backgroundScope,
    )
}
