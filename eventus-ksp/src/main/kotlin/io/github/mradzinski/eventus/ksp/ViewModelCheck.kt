package io.github.mradzinski.eventus.ksp

/**
 * What each view model will be given, checked against what it routes.
 *
 * A view model says whose event handlers it takes in its constructor, as in
 * `handlers: Collection<ListHandler<*>>`, and whatever fills that parameter, a container or the app's own
 * code, can only give it handlers that implement that interface. So the handlers it will be given are
 * known here, the way a container knows a binding where it is asked for. What is checked: every event the
 * view model routes has a handler among them. The view model's own type says it accepts the event, so
 * without one the router fails when the event is sent. This says nothing about a handler class outside
 * that interface: leaving a class out of it can be by design.
 *
 * A view model that takes its handlers as `EventHandler` itself is reported: the handler interface is the
 * type every container can be asked for, and the one this check goes by. A class that takes no handlers
 * at all, such as one that wraps another router, is left alone. Which interface a view model takes is
 * never guessed from the shape of the types.
 */
internal fun Scan.viewModelProblems(): List<Problem> {
    val uncovered = uncoveredEvents(handled = handledEvents()).map { it.problem() }

    return uncovered + plainHandlersProblems()
}

/** An event that [router] routes while none of the handlers it takes handles it. */
private class Uncovered(val router: Router, val event: String)

private fun Scan.uncoveredEvents(handled: Set<String>): List<Uncovered> = routers
    .filter { it.takes.isNotEmpty() }
    .sortedBy { it.declaration.displayName }
    .flatMap { router ->
        val given = handlersGivenTo(router).mapNotNull { it.routableEvent?.displayName }

        // Reported by the router check, with the remedy that fits: the view model routes too wide a type.
        val ofOtherScreens = router.eventsOfOtherScreens(handlers, handled)

        router.event
            ?.concreteEvents()
            .orEmpty()
            .map { it.displayName }
            .filter { it !in given && it !in ofOtherScreens }
            .sorted()
            .filterNot { isExplainedElsewhere(it) }
            .map { event -> Uncovered(router, event) }
    }

/**
 * Whether another check already reports why [event] has no handler here, so that one mistake gets one
 * line: no class handles it at all, or the one that does implements `EventHandler` directly and so is
 * among the handlers of no screen.
 */
private fun Scan.isExplainedElsewhere(event: String): Boolean = handlers
    .filter { it.routableEvent?.displayName == event }
    .all { it.isDirect }

/** The view models that take their handlers as `EventHandler` itself. */
private fun Scan.plainHandlersProblems(): List<Problem> = routers
    .filter { it.takesPlainHandlers }
    .sortedBy { it.declaration.displayName }
    .map { it.plainHandlersProblem() }

/** The concrete events of this module that a handler the router can call handles. */
private fun Scan.handledEvents(): Set<String> = handlers
    .mapNotNull { it.routableEvent?.displayName }
    .toSet()

private fun Scan.handlersGivenTo(router: Router): List<Handler> =
    handlers.filter { handler -> router.takes.any { handler.reaches(it) } }

private fun Uncovered.problem(): Problem {
    val viewModel = router.declaration.simpleName.asString()
    val taken = router.takes.map { it.simpleName.asString() }

    return Problem(
        message = "${router.declaration.displayName} routes $event and takes the event handlers of " +
            "${taken.joinToString(separator = " and ")}, and none of them handles that event. Give it an event " +
            "handler that implements ${taken.joinToString(separator = " or ")}, or take it out of the type that " +
            "$viewModel routes.",
        symbol = router.declaration,
    )
}

private fun Router.plainHandlersProblem(): Problem = Problem(
    message = "${declaration.displayName} takes its event handlers as EventHandler. A view model takes the event " +
        "handlers of a handler interface: declare one that extends EventHandler, and take those.",
    symbol = declaration,
)
