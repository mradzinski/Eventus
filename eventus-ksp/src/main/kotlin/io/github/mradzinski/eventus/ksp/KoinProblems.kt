package io.github.mradzinski.eventus.ksp

import com.google.devtools.ksp.symbol.KSClassDeclaration

/** The classes the generated Koin module would have to create and cannot name. */
internal fun Scan.koinProblems(): List<Problem> {
    val registered = handlers.map { it.declaration } + errorHandlers

    val private = registered.mapNotNull { it.privateProblem(generated = "the generated Koin module") }

    return private + sameNameProblems()
}

/**
 * The error handlers that share a simple name with another one. An event handler's factory has a name of
 * its own, but an error handler is asked for by its class alone, and on JavaScript and Wasm Koin knows a
 * class by its simple name. There, one of two such definitions replaces the other.
 */
private fun Scan.sameNameProblems(): List<Problem> = errorHandlers
    .sortedBy { it.displayName }
    .groupBy { it.simpleName.asString() }
    .values
    .flatMap { sameName ->
        sameName
            .drop(1)
            .map { it.sameNameProblem(first = sameName.first()) }
    }

private fun KSClassDeclaration.sameNameProblem(first: KSClassDeclaration): Problem = Problem(
    message = "${first.displayName} and $displayName are two error handlers with the same simple name. On " +
        "JavaScript and Wasm, Koin knows a class by its simple name, so the generated Koin module would give " +
        "one where the other is asked for. Rename one of them.",
    symbol = this,
)
