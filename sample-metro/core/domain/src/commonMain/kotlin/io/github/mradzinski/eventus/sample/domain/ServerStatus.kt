package io.github.mradzinski.eventus.sample.domain

import kotlinx.coroutines.flow.StateFlow

/** Whether the server is available. The sample lets the user take it down, to see failures. */
interface ServerStatus {

    val available: StateFlow<Boolean>

    fun setAvailable(available: Boolean)
}
