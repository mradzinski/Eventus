package io.github.mradzinski.eventus.ksp

/**
 * The event handlers that implement `EventHandler` itself. That type says nothing about which screen a
 * handler belongs to, so whatever fills a view model's `handlers`, a container or the app's own code, cannot
 * ask for the handlers of one screen. Reported the same way whether the module generates a Koin module, Metro
 * bindings or nothing.
 */
internal fun Scan.directHandlerProblems(): List<Problem> = handlers
    .filter { it.isDirect }
    .sortedBy { it.declaration.displayName }
    .map { it.directProblem() }

private fun Handler.directProblem(): Problem = Problem(
    message = "${declaration.displayName} implements EventHandler directly, which does not say whose event " +
        "handler it is. Declare a handler interface that extends EventHandler, and implement that.",
    symbol = declaration,
)
