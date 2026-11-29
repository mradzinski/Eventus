package io.github.mradzinski.eventus.ksp

import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.Modifier

/** One screen whose handlers are contributed to the Metro graph of [scope], a fully qualified name. */
internal class MetroBindings(
    val screen: KSClassDeclaration,
    val scope: String,
    val handlers: List<Handler>,
)

/** The Metro bindings the module asks for and asks for correctly, and what is wrong with the others. */
internal class MetroBindingsRequest(val bindings: List<MetroBindings>, val problems: List<Problem>)

internal fun Resolver.metroBindingsRequest(scan: Scan): MetroBindingsRequest {
    val screens = getSymbolsWithAnnotation(METRO_ANNOTATION)
        .filterIsInstance<KSClassDeclaration>()
        .sortedBy { it.displayName }
        .toList()

    val problems = screens.flatMap { it.metroProblems(scan) } + scan.underSeveralOf(screens)
    val broken = problems.map { it.symbol }

    // A screen with nothing to contribute gets no container: Metro then reports the missing set itself.
    val bindings = screens
        .filterNot { screen -> screen in broken || scan.handlersOf(screen).any { it.declaration in broken } }
        .mapNotNull { it.toMetroBindings(scan) }

    return MetroBindingsRequest(bindings = bindings, problems = problems)
}

private fun KSClassDeclaration.toMetroBindings(scan: Scan): MetroBindings? {
    val scope = scope() ?: return null
    val handlers = scan.handlersOf(this)

    if (handlers.isEmpty()) return null

    return MetroBindings(
        screen = this,
        scope = scope.declaration.displayName,
        handlers = handlers,
    )
}

/** The handlers the router can call that implement this interface, in name order so every target agrees. */
private fun Scan.handlersOf(screen: KSClassDeclaration): List<Handler> = handlers
    .filter { it.isRoutable() && it.reaches(screen) }
    .sortedBy { it.declaration.displayName }

private fun KSClassDeclaration.metroProblems(scan: Scan): List<Problem> {
    val private = scan
        .handlersOf(this)
        .map { it.declaration }
        .filter { Modifier.PRIVATE in it.modifiers }
        .map { it.privateProblem(generated = "the generated Metro bindings") }

    return listOfNotNull(notHandlerInterfaceProblem(), privateScreenProblem(), unknownScopeProblem()) + private
}

/**
 * The handlers under more than one of the [annotated] interfaces, as when one of two annotated interfaces
 * extends the other. Such a handler would be in the bindings of each.
 */
private fun Scan.underSeveralOf(annotated: List<KSClassDeclaration>): List<Problem> = handlers
    .sortedBy { it.declaration.displayName }
    .mapNotNull { handler ->
        val names = annotated
            .filter { handler.reaches(it) }
            .map { it.displayName }

        if (names.size < 2) return@mapNotNull null

        Problem(
            message = "${handler.declaration.displayName} is under more than one handler interface that asks " +
                "for Metro bindings: ${names.dropLast(1).joinToString()} and ${names.last()}. It would be in the " +
                "bindings of each, and an event handler goes into one set of bindings. Annotate only one of " +
                "them, or implement only one of them.",
            symbol = handler.declaration,
        )
    }

private fun KSClassDeclaration.notHandlerInterfaceProblem(): Problem? {
    if (classKind == ClassKind.INTERFACE && isSubtypeOf(EVENT_HANDLER)) return null

    return Problem(
        message = "$displayName must be an interface that extends EventHandler: @ContributesEventHandlers goes " +
            "on a handler interface.",
        symbol = this,
    )
}

private fun KSClassDeclaration.privateScreenProblem(): Problem? {
    if (Modifier.PRIVATE !in modifiers) return null

    return Problem(
        message = "$displayName is private, so the generated Metro bindings cannot name it. Make it internal.",
        symbol = this,
    )
}

private fun KSClassDeclaration.unknownScopeProblem(): Problem? {
    if (scope() != null) return null

    return Problem(
        message = "The scope that $displayName gives to @ContributesEventHandlers is not a known class.",
        symbol = this,
    )
}

/** The class given as the scope, or null when it does not resolve. */
private fun KSClassDeclaration.scope(): KSType? {
    val annotation = annotations.first { it.annotationType.resolve().declaration.displayName == METRO_ANNOTATION }

    val scope = annotation.arguments.firstOrNull()?.value as? KSType

    return scope?.takeUnless { it.isError }
}
