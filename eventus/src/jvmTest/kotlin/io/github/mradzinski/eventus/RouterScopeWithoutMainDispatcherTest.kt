package io.github.mradzinski.eventus

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test

private const val PROCESS_TIMEOUT_SECONDS = 60L

class RouterScopeWithoutMainDispatcherTest {

    @Test
    fun `an event runs in the router scope of an app that has no main dispatcher`() {
        // The library that gives tests a main dispatcher is what an app does not have.
        val classPath = System
            .getProperty("java.class.path")
            .split(File.pathSeparator)
            .filterNot { "kotlinx-coroutines-test" in it }
            .joinToString(File.pathSeparator)

        val process = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/java").path,
            "-cp",
            classPath,
            "io.github.mradzinski.eventus.WithoutMainDispatcherKt",
        )
            .redirectErrorStream(true)
            .start()

        // The process prints a line or two, far less than its output buffer holds, so waiting first cannot
        // block it. One that does not end is stopped, so that reading its output ends too.
        val ended = process.waitFor(PROCESS_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        if (!ended) process.destroyForcibly()

        val output = process.inputStream
            .bufferedReader()
            .readText()

        ended shouldBe true
        // The whole line: "not handled" is what the process prints when the event did not run.
        output.lines() shouldContain "handled"
        // With no main dispatcher the scope has none, so the handler runs on the default one.
        output shouldContain "ran on DefaultDispatcher-worker"
        process.exitValue() shouldBe 0
    }
}
