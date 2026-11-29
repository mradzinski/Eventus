package io.github.mradzinski.eventus.internal

import io.github.mradzinski.eventus.UiEffect
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** The effects of one router, held until a collector takes them. */
internal class Effects<F : UiEffect> {

    /**
     * An effect that was handed to a collector which was cancelled before it could receive it comes
     * back through `onUndeliveredElement` and is put in the channel again, so the next collector gets it.
     */
    private val channel: Channel<F> = Channel(
        capacity = Channel.UNLIMITED,
        onUndeliveredElement = { effect -> putBack(effect) },
    )

    /**
     * The effects in the order they were emitted. Each is delivered once, to one collector, and those
     * emitted while nothing collects are kept for the next collector.
     */
    val flow: Flow<F> = channel.receiveAsFlow()

    /** It never suspends and never fails. */
    fun emit(effect: F) {
        channel.trySend(effect)
    }

    private fun putBack(effect: F) {
        channel.trySend(effect)
    }
}
