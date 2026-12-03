package io.github.mradzinski.eventus.sample.data

import io.github.mradzinski.eventus.sample.domain.ServerStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class InMemoryServerStatus : ServerStatus {

    override val available: StateFlow<Boolean>
        field = MutableStateFlow(true)

    override fun setAvailable(available: Boolean) {
        this.available.value = available
    }
}
