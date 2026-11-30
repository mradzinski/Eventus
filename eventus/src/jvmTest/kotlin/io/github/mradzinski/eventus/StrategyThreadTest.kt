package io.github.mradzinski.eventus

import io.kotest.matchers.shouldBe
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** A strategy is asked on the thread that sends the event, whatever dispatcher the router's scope has. */
class StrategyThreadTest {

    @Test
    fun `a strategy is asked on the thread that sent the event`() {
        val asked = AtomicReference<Thread>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        val strategy = DispatchStrategy<Run> { _, _ ->
            asked.set(Thread.currentThread())

            Dispatch.Run
        }

        val router = EventRouter<TestEvent, TestState, TestEffect>(
            scope = scope,
            initialState = TestState(),
            handlers = listOf(RunHandler(strategy)),
        )

        val sender = thread(name = "sender") { router.onEvent(Run("a")) }

        sender.join()
        scope.cancel()

        asked.get() shouldBe sender
    }
}
