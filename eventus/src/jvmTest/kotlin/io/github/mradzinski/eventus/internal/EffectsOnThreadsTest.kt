package io.github.mradzinski.eventus.internal

import io.github.mradzinski.eventus.Shown
import io.github.mradzinski.eventus.TestEffect
import io.kotest.matchers.collections.shouldContainExactly
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private const val ROUNDS = 300
private const val EFFECTS = 50
private const val TIMEOUT_MILLIS = 20_000L

/**
 * A collector on one thread that another thread keeps cancelling and starting again, as a screen does. No
 * effect may be lost or come out of order, whenever the cancellation lands.
 */
class EffectsOnThreadsTest {

    @Test
    fun `no effect is lost or reordered when collectors are cancelled from another thread`() = runBlocking {
        repeat(ROUNDS) { round ->
            val effects = Effects<TestEffect>()
            val received = CopyOnWriteArrayList<TestEffect>()
            val expected = List(EFFECTS) { Shown("$round-$it") }
            val scope = CoroutineScope(Dispatchers.Default)
            val emitter = scope.launch { expected.forEach(effects::emit) }

            // Recording is the first and only thing a collector does with an effect, so a collector that
            // is cancelled can never be in the middle of one: every effect must arrive.
            withTimeout(TIMEOUT_MILLIS) {
                while (received.size < EFFECTS) {
                    val collector = scope.launch { effects.flow.collect { received += it } }

                    Thread.yield()
                    collector.cancelAndJoin()
                }
            }

            emitter.join()

            received shouldContainExactly expected
        }
    }
}
