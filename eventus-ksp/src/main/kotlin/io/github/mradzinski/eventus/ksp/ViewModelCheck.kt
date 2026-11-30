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
 * A view model that names no handler interface is left alone: one that takes its handlers as
 * `EventHandler` itself, whose type already admits only handlers that name its event type, and one that
 * takes no handlers at all, such as a class that wraps another router. Which interface a view model
 * takes is never guessed from the shape of the types.
 */
internal fun Scan.viewModelProblems(): List<Problem> = uncoveredEvents(handled = handledEvents())
    .map { it.problem() }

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
            .filter { it in handled }
            .map { event -> Uncovered(router, event) }
    }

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
