package io.github.mradzinski.eventus.ksp

import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSNode
import com.google.devtools.ksp.symbol.Modifier

/** Something that fails the build, reported at [symbol]. */
internal class Problem(val message: String, val symbol: KSNode)

/**
 * What the router would only find out at run time: an event nobody handles, an event with two handlers, and
 * a handler the router can never call.
 */
internal fun Scan.routingProblems(): List<Problem> {
    val handlersByEvent = handlers
        .mapNotNull { handler -> handler.routableEvent?.let { event -> event.displayName to handler } }
        .groupBy(keySelector = { it.first }, valueTransform = { it.second })

    val unroutable = handlers.mapNotNull { it.unroutableProblem() }

    val duplicates = handlersByEvent.flatMap { (event, sameEvent) ->
        sameEvent
            .drop(1)
            .map { it.duplicateProblem(event = event, first = sameEvent.first()) }
    }

    val missing = eventRoots
        .flatMap { it.leaves() }
        .filterNot { it.displayName in handlersByEvent }
        .map { it.missingHandlerProblem() }

    val handled = handlersByEvent.keys

    val uncheckable = eventRoots
        .flatMap { it.uncheckableProblems(root = it) }
        .sortedBy { it.message }

    val wider = routers.mapNotNull { it.widerTypeProblem(handlers, handled) }

    return unroutable + duplicates + missing + uncheckable + wider
}

/** The router matches an event by its exact class, so only a handler of one concrete class is ever called. */
internal fun Handler.isRoutable(): Boolean = routableEvent != null

/** The event this handler is called for, or null when the router can never call it. */
internal val Handler.routableEvent: KSClassDeclaration? get() = event?.takeUnless { it.isAbstract }

/**
 * The generated code is in another file, so it cannot name a class that is private, nor one inside a
 * private class or object, nor call a constructor that is private or protected. Null when it can.
 */
internal fun KSClassDeclaration.privateProblem(generated: String): Problem? {
    val hidden = generateSequence<KSDeclaration>(this) { it.parentDeclaration }
        .firstOrNull { Modifier.PRIVATE in it.modifiers }
        ?: return constructorProblem(generated)

    val message = if (hidden == this) {
        "$displayName is private, so $generated cannot create it. Make it internal."
    } else {
        "$displayName is inside ${hidden.displayName}, which is private, so $generated cannot create it. " +
            "Make ${hidden.displayName} internal."
    }

    return Problem(message = message, symbol = this)
}

/** The concrete event classes of a sealed type, including those of the sealed types nested in it. */
internal fun KSClassDeclaration.leaves(): List<KSClassDeclaration> = getSealedSubclasses()
    .flatMap { subclass ->
        when {
            subclass.isSealed -> subclass.leaves()
            subclass.canBeExtended -> emptyList()
            else -> listOf(subclass)
        }
    }
    .toList()

/**
 * For a type that is not sealed: whether it is open to subclasses the processor cannot list, as an
 * interface, an abstract class and an open class are.
 */
private val KSClassDeclaration.canBeExtended: Boolean
    get() = isAbstract || Modifier.OPEN in modifiers

/**
 * The types inside a sealed event type that are neither sealed nor final. The events below such a type
 * cannot be listed, so none of them would be checked for a handler.
 */
private fun KSClassDeclaration.uncheckableProblems(root: KSClassDeclaration): List<Problem> = getSealedSubclasses()
    .flatMap { subclass ->
        when {
            subclass.isSealed -> subclass.uncheckableProblems(root)
            subclass.canBeExtended -> listOf(subclass.uncheckableProblem(root))
            else -> emptyList()
        }
    }
    .toList()

private fun KSClassDeclaration.uncheckableProblem(root: KSClassDeclaration): Problem {
    val inside = "$displayName is inside the sealed event type ${root.displayName}"

    // An interface cannot be final, so sealed is the one thing it can become.
    val message = if (classKind == ClassKind.INTERFACE) {
        "$inside but is not sealed, so the events below it cannot be checked. Make it sealed."
    } else {
        "$inside but is neither sealed nor final, so the events below it cannot be checked. Make it sealed, " +
            "or final if it is an event itself."
    }

    return Problem(message = message, symbol = this)
}

private fun Handler.unroutableProblem(): Problem? {
    if (isRoutable()) return null

    val reason = if (event == null) {
        "its event type is not one known class"
    } else {
        "${event.displayName} is sealed or abstract"
    }

    return Problem(
        message = "${declaration.displayName} is never called: $reason. The router sends an event to the " +
            "handler of its exact class, so a handler must name one concrete event class.",
        symbol = declaration,
    )
}

private fun Handler.duplicateProblem(event: String, first: Handler): Problem = Problem(
    message = "$event has two handlers: ${first.declaration.displayName} and " +
        "${declaration.displayName}. An event has exactly one handler.",
    symbol = declaration,
)

private fun KSClassDeclaration.missingHandlerProblem(): Problem = Problem(
    message = "No handler for $displayName. Add a class that implements EventHandler for it.",
    symbol = this,
)

/** The problem is reported at the class, so the bindings of its screen are left out like those of a private class. */
private fun KSClassDeclaration.constructorProblem(generated: String): Problem? {
    val modifiers = constructorToCall?.modifiers ?: return null

    val visibility = when {
        Modifier.PRIVATE in modifiers -> "private"
        Modifier.PROTECTED in modifiers -> "protected"
        else -> return null
    }

    return Problem(
        message = "The constructor of $displayName is $visibility, so $generated cannot call it. " +
            "Make the constructor internal.",
        symbol = this,
    )
}
