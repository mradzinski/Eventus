package io.github.mradzinski.eventus.sample.app.handlers

import io.github.mradzinski.eventus.DispatchStrategy
import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.app.AppEffect
import io.github.mradzinski.eventus.sample.app.AppEvent
import io.github.mradzinski.eventus.sample.app.AppEvent.OnAppStarted
import io.github.mradzinski.eventus.sample.app.AppHandler
import io.github.mradzinski.eventus.sample.app.AppUiState
import io.github.mradzinski.eventus.sample.domain.ServerStatus

/**
 * Keeps the switch showing whether the server is down. It never returns by itself, so it runs until the
 * view model is cleared. `Latest` means that sending the event again would start over, not observe twice.
 */
internal class OnAppStartedHandler(private val serverStatus: ServerStatus) : AppHandler<OnAppStarted> {

    override val eventType = OnAppStarted::class
    override val strategy = DispatchStrategy.Latest<OnAppStarted>()

    override suspend fun handle(
        event: OnAppStarted,
        state: UiStateStore<AppUiState>,
        forwarder: EventForwarder<AppEvent, AppEffect>,
    ) {
        serverStatus.available.collect { available ->
            state.update { it.copy(serverDown = !available) }
        }
    }
}
