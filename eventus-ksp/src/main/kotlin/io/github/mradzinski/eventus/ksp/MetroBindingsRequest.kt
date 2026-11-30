package io.github.mradzinski.eventus.ksp

import com.google.devtools.ksp.getConstructors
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

    val problems = screens.flatMap { it.metroProblems(scan) }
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
        .mapNotNull { it.declaration.privateProblem(generated = "the generated Metro bindings") }

    return listOfNotNull(notHandlerInterfaceProblem(), privateScreenProblem(), unknownScopeProblem()) +
        private +
        exposedTypeProblems(scan)
}

/**
 * The handlers of a public interface whose constructor takes an internal type. The provider of such a
 * handler names the type in its signature, in a container as visible as the interface, so the generated
 * code would not compile. Metro's documentation does not cover a provider that is less visible than its
 * container, so none is generated and the build says what to change.
 */
private fun KSClassDeclaration.exposedTypeProblems(scan: Scan): List<Problem> {
    if (Modifier.INTERNAL in modifiers || Modifier.PRIVATE in modifiers) return emptyList()

    return scan
        .handlersOf(this)
        .mapNotNull { handler -> handler.declaration.exposedTypeProblem(screen = this) }
}

private fun KSClassDeclaration.exposedTypeProblem(screen: KSClassDeclaration): Problem? {
    if (classKind == ClassKind.OBJECT) return null

    val constructor = primaryConstructor ?: getConstructors().firstOrNull() ?: return null

    val internal = constructor.parameters
        .map { it.type.resolve() }
        .firstOrNull { it.namesInternalType() }
        ?: return null

    return Problem(
        message = "$displayName takes ${internal.toSource()} in its constructor, which is or holds an internal " +
            "type, and ${screen.displayName} is public, so the generated Metro bindings would expose that type. " +
            "Make the type public, or make ${screen.simpleName.asString()} internal.",
        symbol = this,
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
    // Through a type alias too: the annotation may have been given another name.
    val annotation = annotations.firstOrNull { annotation ->
        val type = annotation.annotationType
            .resolve()
            .toClassType()

        type?.declaration?.displayName == METRO_ANNOTATION
    }

    val scope = annotation?.arguments?.firstOrNull()?.value as? KSType

    return scope?.takeUnless { it.isError }
}
