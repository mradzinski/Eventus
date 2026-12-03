package io.github.mradzinski.eventus.sample.testing

import io.github.mradzinski.eventus.sample.domain.ServerStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeServerStatus(available: Boolean = true) : ServerStatus {

    override val available: StateFlow<Boolean>
        field = MutableStateFlow(available)

    override fun setAvailable(available: Boolean) {
        this.available.value = available
    }
}
