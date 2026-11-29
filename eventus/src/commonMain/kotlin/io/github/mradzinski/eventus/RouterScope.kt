package io.github.mradzinski.eventus

import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Creates a coroutine scope for a view model and its [EventRouter].
 *
 * Handlers started in it run on the main thread, right away when the event is sent from the main
 * thread, and one of them failing does not cancel the others. Where there is no main dispatcher, such as
 * a JVM app without a module that provides one, the scope has no dispatcher of its own and handlers run on
 * `Dispatchers.Default`, as in any coroutine scope without a dispatcher.
 *
 * Whoever creates the scope must cancel it. A view model does that by passing the scope to its
 * `ViewModel(scope)` constructor, which cancels it when the view model is cleared.
 */
public fun routerScope(): CoroutineScope {
    val dispatcher = try {
        // On the JVM a main dispatcher that is missing is still handed out, and only fails when it is
        // used. Asking it whether it would dispatch is the first thing a coroutine does with it, so it
        // is asked here, where the failure can be turned into the fallback.
        Dispatchers.Main.immediate.also { it.isDispatchNeeded(EmptyCoroutineContext) }
    } catch (_: NotImplementedError) {
        // Native platforms without a main dispatcher.
        EmptyCoroutineContext
    } catch (_: IllegalStateException) {
        // The JVM without a module that provides the main dispatcher.
        EmptyCoroutineContext
    }

    return CoroutineScope(SupervisorJob() + dispatcher)
}
