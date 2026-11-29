package io.github.mradzinski.eventus.ksp

/**
 * The event handlers that implement `EventHandler` itself. A container that finds classes by their class,
 * as Koin does, cannot tell the handlers of one router from those of another under that type, so the
 * handler interface is the type that whatever fills a view model's `handlers` is asked for. Reported the
 * same way whether the module generates a Koin module, Metro bindings or nothing.
 */
internal fun Scan.directHandlerProblems(): List<Problem> = handlers
    .filter { it.isDirect }
    .sortedBy { it.declaration.displayName }
    .map { it.directProblem() }

private fun Handler.directProblem(): Problem = Problem(
    message = "${declaration.displayName} implements EventHandler directly. An event handler implements a " +
        "handler interface: declare one that extends EventHandler, and implement that.",
    symbol = declaration,
)
