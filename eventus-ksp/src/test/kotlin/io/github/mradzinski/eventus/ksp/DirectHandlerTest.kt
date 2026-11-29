package io.github.mradzinski.eventus.ksp

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import kotlin.test.Test

/**
 * An event handler that implements `EventHandler` itself fails the build, with the same error whether the
 * module asks for a Koin module, for Metro bindings or for nothing.
 */
class DirectHandlerTest {

    private val startDirectly = allListHandlers.replace(
        "class OnStartHandler : ListHandler<ListEvent.OnStart>",
        "class OnStartHandler : $EVENT_HANDLER<ListEvent.OnStart, ListEvent, ListState, ListEffect>",
    )

    private val startReported = listOf(implementsDirectly(handler = "app.OnStartHandler"))

    @Test
    fun `an event handler that implements EventHandler directly fails the build in every setup`() {
        val reported = problemsInEverySetup(startDirectly)

        reported.forEach { it shouldContainExactly startReported }
    }

    @Test
    fun `a view model that takes the event handlers of the screen adds no second error`() {
        val reported = problemsInEverySetup(startDirectly, listViewModel)

        reported.forEach { it shouldContainExactly startReported }
    }

    @Test
    fun `an event handler written for a state of its own fails the build like any other`() {
        val other = """
            data class OtherState(val count: Int = 0) : io.github.mradzinski.eventus.UiState

            data object OnOther : io.github.mradzinski.eventus.UiEvent

            class OnOtherHandler : $EVENT_HANDLER<OnOther, OnOther, OtherState, ListEffect> {
                override val eventType = OnOther::class
                override suspend fun handle(
                    event: OnOther,
                    state: io.github.mradzinski.eventus.UiStateStore<OtherState>,
                    forwarder: io.github.mradzinski.eventus.EventForwarder<OnOther, ListEffect>,
                ) = Unit
            }
        """.trimIndent()

        val reported = problemsInEverySetup(allListHandlers, other)

        reported.forEach { it shouldContainExactly listOf(implementsDirectly(handler = "app.OnOtherHandler")) }
    }

    @Test
    fun `two event handlers that implement EventHandler directly are reported in name order`() {
        val handlers = startDirectly.replace(
            "class RowClickHandler : ListHandler<ListEvent.Row.Click>",
            "class RowClickHandler : $EVENT_HANDLER<ListEvent.Row.Click, ListEvent, ListState, ListEffect>",
        )

        val expected = listOf(
            implementsDirectly(handler = "app.OnStartHandler"),
            implementsDirectly(handler = "app.RowClickHandler"),
        )

        val reported = problemsInEverySetup(handlers)

        reported.forEach { it shouldContainExactly expected }
    }

    @Test
    fun `an event handler under an abstract class of the app is not reported`() {
        val handlers = allListHandlers.replace(
            "class OnStartHandler : ListHandler<ListEvent.OnStart>",
            "class OnStartHandler : Base<ListEvent.OnStart>()",
        ) + "\n\nabstract class Base<E : ListEvent> : $EVENT_HANDLER<E, ListEvent, ListState, ListEffect>"

        val reported = problemsInEverySetup(handlers)

        reported.forEach { it.shouldBeEmpty() }
    }

    /** What the processor reports for [sources] with nothing generated, with a Koin module and with Metro bindings. */
    private fun problemsInEverySetup(vararg sources: String): List<List<String>> = listOf(
        compile(listScreen, *sources).problems,
        compile(listScreen, *sources, koinModuleRequest).problems,
        compile(metroListScreen, *sources).problems,
    )
}
