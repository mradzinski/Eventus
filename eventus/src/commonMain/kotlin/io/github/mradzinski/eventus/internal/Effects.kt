package io.github.mradzinski.eventus.internal

import io.github.mradzinski.eventus.UiEffect
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The effects of one router, held until a collector takes them.
 *
 * The effects wait in a list, in the order they were emitted. What travels through the channel is a
 * ticket for "the next effect", one for each effect that waits, and a collector that receives a ticket
 * takes the first effect of the list. So the order never depends on which ticket arrives.
 */
internal class Effects<F : UiEffect> {

    private val lock = SynchronizedObject()

    /** The effects no collector has taken yet, oldest first. Guarded by [lock]. */
    private val waiting = ArrayDeque<F>()

    /**
     * One ticket for each effect in [waiting]. A ticket that was handed to a collector which was cancelled
     * before it could receive it comes back through `onUndeliveredElement` and is put in the channel again.
     * Its effect never left the list, so the next collector gets that effect first, ahead of the ones
     * emitted after it.
     */
    private val tickets: Channel<Unit> = Channel(
        capacity = Channel.UNLIMITED,
        onUndeliveredElement = { putBack() },
    )

    /**
     * The effects in the order they were emitted. Each is delivered once, to one collector, and those
     * emitted while nothing collects are kept for the next collector.
     */
    val flow: Flow<F> = tickets
        .receiveAsFlow()
        .map { next() }

    /** It never suspends and never fails. */
    fun emit(effect: F) {
        synchronized(lock) { waiting.addLast(effect) }

        tickets.trySend(Unit)
    }

    private fun next(): F = synchronized(lock) { waiting.removeFirst() }

    private fun putBack() {
        tickets.trySend(Unit)
    }
}
