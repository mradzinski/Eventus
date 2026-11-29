# Keeping work running

Eventus knows nothing about a UI. An event is something that happened and must be handled. Not every
event handler changes the state. For example: the handler of an analytics event might only report
the event. So nothing in the router starts or stops because a screen is shown or hidden.

A handler that does not return by itself, such as one that collects a flow, runs until the router's
scope is cancelled. In a view model, that is when the view model is cleared. Send its event once, from
the view model, when it is created:

```kotlin
sealed interface TaskListEvent : UiEvent {

    data object OnScreenOpened : TaskListEvent
}

class OnScreenOpenedHandler(
    private val tasks: TaskRepository,
) : TaskListHandler<OnScreenOpened> {

    override val eventType = OnScreenOpened::class
    override val strategy = DispatchStrategy.Latest<OnScreenOpened>()   // sent again, it starts over; it never runs twice

    override suspend fun handle(
        event: OnScreenOpened,
        state: UiStateStore<TaskListUiState>,
        forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
    ) {
        tasks.observeTasks().collect { loaded -> state.update { it.copy(tasks = loaded) } }
    }
}

class TaskListViewModel(/* … */) : ViewModel(scope), EventRouter</* … */> by EventRouter(/* … */) {

    init {
        onEvent(TaskListEvent.OnScreenOpened)
    }
}
```

The handler then has the lifecycle of the view model: it starts when the view model is created and is
cancelled when the view model is cleared.

If such a handler fails, it has ended, and nothing starts it again by itself. The failure reaches the
screen's `ErrorHandler` like any other. To start over, send the event again, for example from a retry
button.

## Stopping work while the UI is hidden

You need nothing to clean up: every handler is cancelled with the view model. This part is only for
work that must pause sooner, while the view model is still alive but its screen is hidden. A view
model outlives a hidden screen, for example when the app is in the background, and some sources are
too costly to leave open that long: location, a socket, polling.

The router cannot know that the screen is hidden, so the UI notifies it, with an ordinary event of
your own. One event that carries the new visibility, handled with `Latest`, is enough: each new event
cancels the run before it.

```kotlin
data class OnVisibilityChange(val visible: Boolean) : ChatEvent

class OnVisibilityChangeHandler(
    private val socket: ChatSocket,
) : ChatHandler<OnVisibilityChange> {

    override val eventType = OnVisibilityChange::class
    override val strategy = DispatchStrategy.Latest<OnVisibilityChange>()

    override suspend fun handle(
        event: OnVisibilityChange,
        state: UiStateStore<ChatUiState>,
        forwarder: EventForwarder<ChatEvent, ChatEffect>,
    ) {
        if (!event.visible) return   // the run that was reading the socket is already cancelled

        socket.messages().collect { message -> state.update { it.copy(messages = it.messages + message) } }
    }
}
```

The UI sends that event when it becomes visible and when it stops being visible. In Compose:

```kotlin
LifecycleStartEffect(viewModel) {
    viewModel.onEvent(ChatEvent.OnVisibilityChange(visible = true))

    onStopOrDispose { viewModel.onEvent(ChatEvent.OnVisibilityChange(visible = false)) }
}
```

With the optional [Compose helpers](using-the-compose-helpers.md), that block is one call:

```kotlin
viewModel.notifyVisibility { visible -> ChatEvent.OnVisibilityChange(visible) }
```

---

[Back to the README](../README.md#documentation)
