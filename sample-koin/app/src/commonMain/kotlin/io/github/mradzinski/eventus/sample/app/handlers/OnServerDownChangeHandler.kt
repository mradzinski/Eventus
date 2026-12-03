package io.github.mradzinski.eventus.sample.app.handlers

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiStateStore
import io.github.mradzinski.eventus.sample.app.AppEffect
import io.github.mradzinski.eventus.sample.app.AppEvent
import io.github.mradzinski.eventus.sample.app.AppEvent.OnServerDownChange
import io.github.mradzinski.eventus.sample.app.AppHandler
import io.github.mradzinski.eventus.sample.app.AppUiState
import io.github.mradzinski.eventus.sample.domain.ServerStatus

/** The switch does not touch the state: `OnAppStartedHandler` observes the setting and shows it. */
internal class OnServerDownChangeHandler(private val serverStatus: ServerStatus) : AppHandler<OnServerDownChange> {

    override val eventType = OnServerDownChange::class

    override suspend fun handle(
        event: OnServerDownChange,
        state: UiStateStore<AppUiState>,
        forwarder: EventForwarder<AppEvent, AppEffect>,
    ) {
        serverStatus.setAvailable(!event.serverDown)
    }
}
