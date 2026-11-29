package io.github.mradzinski.eventus.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.mradzinski.eventus.EventForwarder
import io.github.mradzinski.eventus.EventHandler
import io.github.mradzinski.eventus.EventRouter
import io.github.mradzinski.eventus.UiEffect
import io.github.mradzinski.eventus.UiEvent
import io.github.mradzinski.eventus.UiState
import io.github.mradzinski.eventus.UiStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data object TestState : UiState

data class VisibilityChanged(val visible: Boolean, val tag: String = "") : UiEvent

data class Shown(val text: String) : UiEffect

/** A router that records the events it is sent, and whose effects a test emits with [emit]. */
class TestRouter : EventRouter<VisibilityChanged, TestState, Shown> {

    /** Holds the effects as a real router does. Its one event carries the effect to emit. */
    private val emitting = EventRouter<Emit, TestState, Shown>(
        scope = CoroutineScope(Dispatchers.Unconfined),
        initialState = TestState,
        handlers = listOf(EmitHandler()),
    )

    val events = mutableListOf<VisibilityChanged>()

    override val state: StateFlow<TestState>
        get() = emitting.state

    override val effects: Flow<Shown>
        get() = emitting.effects

    override fun onEvent(event: VisibilityChanged) {
        events += event
    }

    // The state of this screen has one value, so there is nothing to change.
    override fun EventRouter<VisibilityChanged, TestState, Shown>.updateState(transform: (TestState) -> TestState) =
        Unit

    /** Emits [effect] before it returns: the handler runs where it is called and never suspends. */
    fun emit(effect: Shown) {
        emitting.onEvent(Emit(effect))
    }

    private data class Emit(val effect: Shown) : UiEvent

    private class EmitHandler : EventHandler<Emit, Emit, TestState, Shown> {

        override val eventType = Emit::class

        override suspend fun handle(
            event: Emit,
            state: UiStateStore<TestState>,
            forwarder: EventForwarder<Emit, Shown>,
        ) {
            forwarder.emit(event.effect)
        }
    }
}

/** A lifecycle a test moves by hand, in place of the one a real screen gets from its platform. */
class TestLifecycleOwner(initialState: Lifecycle.State) : LifecycleOwner {

    // "Unsafe" only lifts the check that the state is changed on the main thread.
    private val registry = LifecycleRegistry.createUnsafe(this)

    override val lifecycle: Lifecycle
        get() = registry

    var state: Lifecycle.State
        get() = registry.currentState
        set(value) {
            registry.currentState = value
        }

    init {
        state = initialState
    }
}

/** Shows [content] as a screen whose lifecycle is [owner]. */
@Composable
fun Screen(owner: LifecycleOwner, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLifecycleOwner provides owner, content = content)
}
