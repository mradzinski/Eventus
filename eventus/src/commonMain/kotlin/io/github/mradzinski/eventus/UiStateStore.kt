package io.github.mradzinski.eventus

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * The state of one screen.
 *
 * An [EventRouter] creates one store, keeps it for as long as the router lives and hands it to every
 * [EventHandler] it runs and to the screen's [ErrorHandler], so all of them read and write the same
 * state. It holds the state and nothing else: what a handler sends out, an effect or another event,
 * goes through the [EventForwarder]. The UI never receives the store: it reads [EventRouter.state].
 *
 * Every member is safe to call from any thread.
 */
public class UiStateStore<S : UiState> internal constructor(initialState: S) {

    /** The state as a flow. It always has a value, and a new collector gets the latest one first. */
    public val flow: StateFlow<S>
        field = MutableStateFlow(initialState)

    /** The state right now. */
    public val current: S
        get() = flow.value

    /**
     * Replaces the state with the result of [transform], which receives the current state.
     *
     * The replacement is atomic: when two handlers update at once, neither update is lost. For that
     * reason [transform] may run more than once and must only compute the new value.
     *
     * The state must be immutable. A new state that is equal to the current one is not emitted, so a
     * state that was changed in place (an item added to a list it already holds, for example) never
     * reaches the UI. Build a new value instead, with `copy`.
     */
    public fun update(transform: (S) -> S) {
        flow.update(transform)
    }

    /**
     * Changes the state at once, runs [work], and puts the state back if the work does not finish.
     *
     * Use it to show the result of an action before the action is done, so the user does not wait:
     * ```
     * state.updateOptimistically(
     *     stateUpdate = { it.copy(favorite = true) },
     *     stateIfFailed = { it.copy(favorite = false) },
     * ) {
     *     profiles.setFavorite(profileId, favorite = true)
     * }
     * ```
     *
     * [stateUpdate] and [stateIfFailed] only change what the screen shows; neither does any work.
     * The repository call, or whatever the action really is, goes in [work] and nowhere else.
     *
     * When [work] throws, the exception goes on to the caller after the state is put back, so a
     * handler that uses this still reports its failure to the screen's [ErrorHandler]. A [work] that is
     * cancelled counts as not finished: the state is put back as well. That includes a run that a
     * newer event replaces, as `Latest` does: the router lets the replaced run end before the newer one
     * starts, so the older change is put back first and the newer one is what stays.
     *
     * Use this for state that only this screen holds. If something else replaces the same part of the
     * state while [work] runs, such as a handler that observes a repository, it overwrites the change.
     * For data like that, let its owner (the repository) show the change early and take it back.
     *
     * @param stateUpdate Makes the state the screen shows at once. Runs right away, like [update].
     * @param stateIfFailed Makes the state the screen goes back to. Runs only if [work] throws or is
     * cancelled. It receives the state as it is at that moment, so undo only what [stateUpdate] did:
     * other changes made in the meantime are then kept.
     * @param work The action itself.
     * @return What [work] returns.
     */
    public suspend fun <T> updateOptimistically(
        stateUpdate: (S) -> S,
        stateIfFailed: (S) -> S,
        work: suspend () -> T,
    ): T {
        var finished = false

        update(stateUpdate)

        try {
            val result = work()

            finished = true

            return result
        } finally {
            // Also reached when the work is cancelled, which a `catch` for failures would have to spell out.
            if (!finished) update(stateIfFailed)
        }
    }
}
