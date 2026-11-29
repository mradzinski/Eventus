package io.github.mradzinski.eventus

import kotlin.reflect.KClass

/**
 * Handles one event type of one screen.
 *
 * A handler holds the logic for its event: it calls the app's repositories or use cases, updates the
 * state and emits effects. It keeps nothing about the screen itself. The state comes in with each call,
 * as the [UiStateStore] of the screen, next to the [EventForwarder] that takes what the handler sends
 * out, so a handler's constructor takes only what the handler really depends on.
 *
 * Each screen has a handler interface, which names the screen's types once. Every handler of the screen
 * implements it, and the screen's view model takes the handlers of that interface:
 * ```
 * interface TaskListHandler<E : TaskListEvent> :
 *     EventHandler<E, TaskListEvent, TaskListUiState, TaskListEffect>
 *
 * class OnRefreshHandler(
 *     private val tasks: TaskRepository,
 * ) : TaskListHandler<OnRefresh> {
 *
 *     override val eventType = OnRefresh::class
 *     override val strategy = DispatchStrategy.DropIfAlreadyRunning<OnRefresh>()
 *
 *     override suspend fun handle(
 *         event: OnRefresh,
 *         state: UiStateStore<TaskListUiState>,
 *         forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
 *     ) {
 *         tasks.refresh()
 *         forwarder.emit(TaskListEffect.Refreshed)
 *     }
 * }
 * ```
 *
 * To report a failure, let it throw: the [EventRouter] passes it to the screen's [ErrorHandler].
 *
 * @param E The event this handler handles.
 * @param RE The event type that the handler's [EventRouter] routes, which [E] is one of. A router accepts
 * only handlers that name its own event type here.
 * @param S The state the handler reads and updates.
 * @param F The effects the handler can emit.
 */
public interface EventHandler<E : RE, RE : UiEvent, S : UiState, F : UiEffect> {

    /**
     * The event this handler handles. The router matches it against the exact class of each event, so
     * a handler for a parent type does not receive the events of its subtypes.
     */
    public val eventType: KClass<E>

    /**
     * What the router does with an event of this handler while other events are running or waiting.
     * The default runs every event at once.
     */
    public val strategy: DispatchStrategy<E>
        get() = DispatchStrategy.Concurrent

    /**
     * Handles [event]. It runs in the router's coroutine scope and is cancelled with it.
     *
     * @param state The state of the screen the event came from, to read and to update.
     * @param forwarder Emits an effect to the UI, or dispatches another event to the router.
     */
    public suspend fun handle(
        event: E,
        state: UiStateStore<S>,
        forwarder: EventForwarder<RE, F>,
    )
}
