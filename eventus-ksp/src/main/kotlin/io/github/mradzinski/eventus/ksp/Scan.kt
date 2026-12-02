package io.github.mradzinski.eventus.ksp

import com.google.devtools.ksp.getConstructors
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.Modifier

/** A class that implements `EventHandler` and can be created: not abstract, not an interface. */
internal class Handler(
    val declaration: KSClassDeclaration,
    /** The event class it handles, or null when its event type is not one known class. */
    val event: KSClassDeclaration?,
    /** The event type its router routes, which it names itself, or null when that is not one known class. */
    val routedType: KSClassDeclaration?,
    /** Every way from it to `EventHandler`: the types in between, nearest first. Empty for a direct one. */
    val ways: List<List<KSClassDeclaration>>,
) {

    /** Every type between it and `EventHandler`, on any of its ways, nearest first. */
    val through: List<KSClassDeclaration> = ways
        .flatten()
        .distinctBy { it.displayName }

    /** Whether [type] is on one of its ways to `EventHandler`. */
    fun reaches(type: KSClassDeclaration): Boolean = through.any { it.displayName == type.displayName }
}

/** A class that implements `EventRouter`, as a view model does by delegation. */
internal class Router(
    val declaration: KSClassDeclaration,
    /** The event type it routes, or null when that is not one known class. */
    val event: KSClassDeclaration?,
    /** The handler interfaces whose handlers it takes, as in `handlers: Collection<ListHandler<*>>`. */
    val takes: List<KSClassDeclaration> = emptyList(),
)

/** What the processor found in the sources of one Gradle module. */
internal class Scan(
    val handlers: List<Handler>,
    val errorHandlers: List<KSClassDeclaration>,
    val routers: List<Router>,
    /** The sealed event types declared in this module that are not inside another sealed event type. */
    val eventRoots: List<KSClassDeclaration>,
)

// `EventHandler<E, RE, S, F>`: the second type is the event type that the handler's router routes.
private const val ROUTED_TYPE_ARGUMENT = 1

internal fun Resolver.scan(): Scan {
    val classes = getAllFiles()
        .flatMap { it.declarations }
        .flatMap { it.withNestedClasses() }
        .toList()

    val creatable = classes.filter { it.isCreatable() }

    return Scan(
        handlers = creatable.mapNotNull { it.toHandler() },
        errorHandlers = creatable.filter { it.isSubtypeOf(ERROR_HANDLER) },
        routers = creatable.mapNotNull { it.toRouter() },
        eventRoots = classes.filter { it.isEventRoot() },
    )
}

internal val KSClassDeclaration.isSealed: Boolean get() = Modifier.SEALED in modifiers

internal val KSClassDeclaration.isAbstract: Boolean
    get() = classKind == ClassKind.INTERFACE || Modifier.ABSTRACT in modifiers || isSealed

internal val KSDeclaration.displayName: String get() = qualifiedName?.asString() ?: simpleName.asString()

/** The full name as Kotlin source writes it: a part that is a keyword, such as `in`, goes in backticks. */
internal val KSDeclaration.sourceName: String get() = displayName.toSourceName()

/** A dotted name, such as a package, with each part that needs it in backticks. */
internal fun String.toSourceName(): String = split('.')
    .joinToString(separator = ".") { part ->
        if (part in HARD_KEYWORDS || !part.matches(PLAIN_NAME)) "`$part`" else part
    }

private val PLAIN_NAME = Regex("[\\p{L}_][\\p{L}\\p{Nd}_]*")

// The words Kotlin never takes as a name. Soft keywords, such as `data` and `value`, need no backticks.
private val HARD_KEYWORDS = setOf(
    "as",
    "break",
    "class",
    "continue",
    "do",
    "else",
    "false",
    "for",
    "fun",
    "if",
    "in",
    "interface",
    "is",
    "null",
    "object",
    "package",
    "return",
    "super",
    "this",
    "throw",
    "true",
    "try",
    "typealias",
    "typeof",
    "val",
    "var",
    "when",
    "while",
)

/**
 * The constructor the generated code calls: the primary one, or the first one written out, as a class with no
 * primary constructor has at least one. Null for an object, which is used as it is.
 */
internal val KSClassDeclaration.constructorToCall: KSFunctionDeclaration?
    get() = if (classKind == ClassKind.OBJECT) null else primaryConstructor ?: getConstructors().first()

private fun KSDeclaration.withNestedClasses(): Sequence<KSClassDeclaration> {
    if (this !is KSClassDeclaration) return emptySequence()

    return sequenceOf(this) + declarations.flatMap { it.withNestedClasses() }
}

/**
 * Whether the generated code can create it. An `expect` class cannot: each target's run also sees its
 * `actual`, or the class an `actual typealias` names, and that is the one created.
 */
private fun KSClassDeclaration.isCreatable(): Boolean {
    val isClassOrObject = classKind == ClassKind.CLASS || classKind == ClassKind.OBJECT

    return isClassOrObject && !isAbstract && !isExpect
}

private fun KSClassDeclaration.toHandler(): Handler? {
    val paths = pathsTo(EVENT_HANDLER)
    val path = paths.firstOrNull() ?: return null

    val event = path.supertype.arguments
        .firstOrNull()
        ?.toClassType()

    val routedType = path.supertype.arguments
        .getOrNull(ROUTED_TYPE_ARGUMENT)
        ?.toClassType()

    return Handler(
        declaration = this,
        event = event?.declaration,
        routedType = routedType?.declaration,
        ways = paths.map { it.through },
    )
}

private fun KSClassDeclaration.toRouter(): Router? {
    val path = pathTo(EVENT_ROUTER) ?: return null

    val event = path.supertype.arguments
        .firstOrNull()
        ?.toClassType()

    return Router(
        declaration = this,
        event = event?.declaration,
        takes = handlerInterfacesTaken(),
    )
}

/**
 * The handler interfaces named as a type argument of a constructor parameter. That is how a view model
 * says whose handlers it wants, and the type by which a container looks them up. An abstract class that
 * handlers extend counts as one: it says whose they are in the same way.
 */
private fun KSClassDeclaration.handlerInterfacesTaken(): List<KSClassDeclaration> = typesTaken()
    .filter { it.isAbstract && it.isSubtypeOf(EVENT_HANDLER) }
    .filterNot { it.displayName == EVENT_HANDLER }
    .distinctBy { it.displayName }

/** The classes a constructor parameter names as a type argument: `ListHandler` in `Collection<ListHandler<*>>`. */
private fun KSClassDeclaration.typesTaken(): List<KSClassDeclaration> = getConstructors()
    .flatMap { it.parameters }
    .flatMap { parameter -> parameter.type.resolve().toClassType()?.arguments.orEmpty() }
    .mapNotNull { it?.toClassType()?.declaration }
    .toList()

private fun KSClassDeclaration.isEventRoot(): Boolean {
    if (!isSealed || !isSubtypeOf(UI_EVENT)) return false

    // Only a sealed parent that is an event type itself makes this type a part of it. A sealed parent
    // that is something else, such as a marker for analytics, does not.
    val parents = superTypes.mapNotNull { it.resolve().toClassType() }

    val isInsideAnEventType = parents.any { it.declaration.isSealed && it.declaration.isSubtypeOf(UI_EVENT) }

    return !isInsideAnEventType
}
