package io.github.mradzinski.eventus

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest

/** A view model that is moved to Eventus one function at a time changes the state with `updateState`. */
class UpdateStateTest {

    @Test
    fun `a view model changes the state its event handlers share`() = runTest {
        val handler = RunHandler(DispatchStrategy.Concurrent).also { it.gate.complete(Unit) }
        val viewModel = HalfMovedViewModel(scope = backgroundScope, handlers = listOf(handler))

        viewModel.onTitleChange("title")
        viewModel.onEvent(Run("a"))
        testScheduler.runCurrent()
        viewModel.onTitleChange("again")

        viewModel.state.value.log shouldContainExactly listOf("title", "start a", "end a", "again")
    }

    @Test
    fun `an event handler reads what the view model wrote`() = runTest {
        val seen = mutableListOf<List<String>>()

        val viewModel = HalfMovedViewModel(scope = backgroundScope, handlers = listOf(ReadHandler(seen)))

        viewModel.onTitleChange("title")
        viewModel.onEvent(Tick)
        testScheduler.runCurrent()

        seen shouldContainExactly listOf(listOf("title"))
    }

    @Test
    fun `a change made by the view model is not reported as an event`() = runTest {
        val reports = mutableListOf<RouterTrace<TestEvent>>()

        val viewModel = HalfMovedViewModel(
            scope = backgroundScope,
            handlers = emptyList(),
            observer = { reports += it },
        )

        viewModel.onTitleChange("title")
        testScheduler.runCurrent()

        reports.shouldBeEmpty()
    }

    /** `Run` and `Tick` are events already; the title is still a function of the view model. */
    private class HalfMovedViewModel(
        scope: CoroutineScope,
        handlers: Collection<TestHandler>,
        observer: RouterObserver<TestEvent>? = null,
    ) : EventRouter<TestEvent, TestState, TestEffect> by EventRouter(
        scope = scope,
        initialState = TestState(),
        handlers = handlers,
        observer = observer,
    ) {

        fun onTitleChange(title: String) = updateState { it.copy(log = it.log + title) }
    }

    private class ReadHandler(private val seen: MutableList<List<String>>) :
        EventHandler<Tick, TestEvent, TestState, TestEffect> {

        override val eventType = Tick::class

        override suspend fun handle(
            event: Tick,
            state: TestStore,
            forwarder: TestForwarder,
        ) {
            seen += state.current.log
        }
    }
}
