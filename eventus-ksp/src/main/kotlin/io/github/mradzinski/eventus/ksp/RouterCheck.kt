package io.github.mradzinski.eventus.ksp

import com.google.devtools.ksp.symbol.KSClassDeclaration

/**
 * A router accepts every event of its type, and throws for one it was given no handler for. The handlers
 * it can be given are those that name its event type as their router's, which the compiler checks. So an
 * event whose handler names another event type can never be handled by this router: its type is wider
 * than what it handles.
 *
 * An event with no handler at all is left to the missing-handler check, which already reports it.
 */
internal fun Router.widerTypeProblem(handlers: List<Handler>, handled: Set<String>): Problem? {
    val event = event ?: return null
    val foreign = eventsOfOtherScreens(handlers, handled)

    if (foreign.isEmpty()) return null

    return Problem(
        message = "${declaration.displayName} routes every ${event.displayName}, but it can never handle " +
            "${foreign.joinToString()}: their event handlers name another event type as their router's. Give " +
            "the events that ${declaration.simpleName.asString()} handles a sealed type of their own inside " +
            "${event.simpleName.asString()} and route that type, or correct the event type those event handlers name.",
        symbol = declaration,
    )
}

/** The events this router routes whose handlers all name another event type as their router's, in name order. */
internal fun Router.eventsOfOtherScreens(handlers: List<Handler>, handled: Set<String>): List<String> {
    val event = event ?: return emptyList()

    val own = handlers
        .filter { it.routedType.isSameAs(event) }
        .mapNotNull { it.routableEvent?.displayName }

    return event
        .concreteEvents()
        .map { it.displayName }
        .filter { it in handled && it !in own }
        .sorted()
}

/** An unknown type is taken as the same: the check reports only what it is sure of. */
private fun KSClassDeclaration?.isSameAs(other: KSClassDeclaration): Boolean =
    this == null || displayName == other.displayName

/** The event classes a router of this type accepts. */
internal fun KSClassDeclaration.concreteEvents(): List<KSClassDeclaration> = when {
    isSealed -> leaves()
    isAbstract -> emptyList()
    else -> listOf(this)
}
