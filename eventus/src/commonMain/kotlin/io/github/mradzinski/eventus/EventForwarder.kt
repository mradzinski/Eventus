package io.github.mradzinski.eventus

import kotlinx.coroutines.Job

/**
 * What a handler sends out: an effect to the UI, or another event to its router.
 *
 * An [EventRouter] hands one to every [EventHandler] it runs and to the screen's [ErrorHandler], next to
 * the [UiStateStore]. The store is for the state; everything that leaves a handler goes through here.
 *
 * Every member is safe to call from any thread.
 *
 * @param E The event type the router routes: the events this forwarder can dispatch.
 * @param F The effects this forwarder can emit.
 */
public interface EventForwarder<in E : UiEvent, in F : UiEffect> {

    /** Emits [effect] to the UI. It never suspends and never fails. */
    public fun emit(effect: F)

    /**
     * Dispatches [event] to the router, as the UI does with [EventRouter.onEvent].
     *
     * Use it when handling one event has to start another: an event handler that adds an item and then
     * refreshes the total, or an [ErrorHandler] that signs the user out.
     * ```
     * cart.add(event.item)
     *
     * forwarder.emit(CartEffect.OpenCart)
     * forwarder.dispatch(OnCartRefresh)
     * ```
     *
     * The event is handled as any other: by its own event handler, under its own [DispatchStrategy],
     * and with its own reports. This function does not wait for it. To wait until the event has been
     * handled to its end, join the job: `forwarder.dispatch(OnCartRefresh).join()`.
     *
     * Only an event that the router routes can be dispatched: another screen's event does not compile.
     *
     * @return The job that handles [event]. It has already completed when the strategy of the event
     * ignored it. It completes when the event has been handled, has failed or was cancelled.
     * @throws IllegalStateException when the router has no handler for [event], as from
     * [EventRouter.onEvent].
     */
    public fun dispatch(event: E): Job
}
