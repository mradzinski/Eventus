package io.github.mradzinski.eventus.internal

import app.cash.turbine.test
import io.github.mradzinski.eventus.Shown
import io.github.mradzinski.eventus.TestEffect
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class EffectsTest {

    @Test
    fun `effects emitted before anything collects are all delivered in order`() = runTest {
        val emitted = Effects<TestEffect>()
        val effects = List(200) { Shown("effect $it") }

        effects.forEach(emitted::emit)

        emitted.flow.test {
            effects.forEach { awaitItem() shouldBe it }
        }
    }

    @Test
    fun `an effect handed to a collector that is cancelled before receiving it goes to the next one`() = runTest {
        val emitted = Effects<TestEffect>()
        val received = mutableListOf<TestEffect>()
        val collector = launch { emitted.flow.collect { received += it } }

        // The collector is now waiting. The effect resumes it, but it is cancelled before it runs again.
        testScheduler.runCurrent()
        emitted.emit(Shown("kept"))
        collector.cancel()
        testScheduler.runCurrent()

        received.shouldBeEmpty()
        emitted.flow.test {
            awaitItem() shouldBe Shown("kept")
        }
    }

    @Test
    fun `an effect is delivered once and never again to a later collector`() = runTest {
        val emitted = Effects<TestEffect>()

        emitted.emit(Shown("once"))

        emitted.flow.test {
            awaitItem() shouldBe Shown("once")
        }

        emitted.flow.test {
            expectNoEvents()
        }
    }
}
