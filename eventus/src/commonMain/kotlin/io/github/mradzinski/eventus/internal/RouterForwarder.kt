package io.github.mradzinski.eventus.internal

import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.UiEffect
import io.github.mradzinski.eventus.UiEvent
import kotlinx.coroutines.Job

/**
 * The forwarder that the handlers of one router receive. When [onEffect] is given it is told about each
 * effect before the effect is sent, which is how a router reports the event an effect came from.
 */
internal class RouterForwarder<E : UiEvent, F : UiEffect>(
    private val effects: Effects<F>,
    private val onDispatch: (E) -> Job,
    private val onEffect: ((F) -> Unit)? = null,
) : EventForwarder<E, F> {

    override fun emit(effect: F) {
        onEffect?.invoke(effect)
        effects.emit(effect)
    }

    override fun dispatch(event: E): Job = onDispatch(event)
}
