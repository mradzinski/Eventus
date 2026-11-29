package io.github.mradzinski.eventus

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext

private const val ROUNDS = 300
private const val WAIT_SECONDS = 10L

/**
 * The shape of a real app: one thread for the router, as the main thread is, and the work of each event
 * on background threads. A second tap replaces the save of the first while that save is under way.
 */
class ReplacedRunOnThreadsTest {

    @Test
    fun `with the work on background threads the older change is put back before the newer one shows`() {
        val mainThread = Executors.newSingleThreadExecutor()
        val main = mainThread.asCoroutineDispatcher()

        try {
            repeat(ROUNDS) {
                val firstIsSaving = CountDownLatch(1)
                val secondIsSaving = CountDownLatch(1)
                val scope = CoroutineScope(SupervisorJob() + main)

                val handler = SaveOnBackgroundHandler { id ->
                    if (id == "1") firstIsSaving.countDown() else secondIsSaving.countDown()
                }

                val router = EventRouter<TestEvent, TestState, TestEffect>(
                    scope = scope,
                    initialState = TestState(),
                    handlers = listOf(handler),
                )

                mainThread.execute { router.onEvent(Run("1")) }
                firstIsSaving.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true
                mainThread.execute { router.onEvent(Run("2")) }
                secondIsSaving.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

                router.state.value.log shouldContainExactly listOf("show 1", "back 1", "show 2")

                scope.cancel()
            }
        } finally {
            mainThread.shutdown()
        }
    }

    /** Shows its change and saves on a background thread until it is replaced. */
    private class SaveOnBackgroundHandler(private val onSaving: (id: String) -> Unit) :
        EventHandler<Run, TestEvent, TestState, TestEffect> {

        override val eventType = Run::class
        override val strategy = DispatchStrategy.Latest<Run>()

        override suspend fun handle(
            event: Run,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            state.updateOptimistically(
                stateUpdate = { it.copy(log = it.log + "show ${event.id}") },
                stateIfFailed = { it.copy(log = it.log + "back ${event.id}") },
            ) {
                withContext(Dispatchers.Default) {
                    onSaving(event.id)

                    awaitCancellation()
                }
            }
        }
    }
}
