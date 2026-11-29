package io.github.mradzinski.eventus.ksp

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.test.Test

/**
 * An event handler belongs to one screen, and a router takes only the handlers of its own. The compiler
 * enforces both, because an event handler names the event type of its screen. These tests hold it to that.
 */
class OneScreenPerHandlerTest {

    /** A second screen with the same state and effects as the list, which is what once hid a shared handler. */
    private val editorScreen = """
        import io.github.mradzinski.eventus.EventHandler
        import io.github.mradzinski.eventus.UiEvent

        sealed interface EditorEvent : UiEvent {
            data object OnOpen : EditorEvent
        }

        interface EditorHandler<E : EditorEvent> : EventHandler<E, EditorEvent, ListState, ListEffect>

        class OnOpenHandler : EditorHandler<EditorEvent.OnOpen> ${handlerBody(
        "EditorEvent.OnOpen",
        routed = "EditorEvent",
    )}
    """.trimIndent()

    private val routers = """
        import io.github.mradzinski.eventus.EventRouter
        import kotlinx.coroutines.CoroutineScope

        fun listRouter(scope: CoroutineScope, handlers: Collection<LIST_HANDLERS>) =
            EventRouter<ListEvent, ListState, ListEffect>(
                scope = scope,
                initialState = ListState(),
                handlers = handlers,
            )
    """.trimIndent()

    @Test
    fun `a router given the handlers of its own screen compiles`() {
        val compiled = compile(listScreen, allListHandlers, routers.replace("LIST_HANDLERS", "ListHandler<*>"))

        compiled.problems.shouldBeEmpty()
        compiled.succeeded shouldBe true
    }

    @Test
    fun `a router given the handlers of another screen does not compile`() {
        val wrong = routers.replace("LIST_HANDLERS", "EditorHandler<*>")
        val compiled = compile(listScreen, allListHandlers, editorScreen, wrong)

        compiled.succeeded shouldBe false
        compiled.problems.shouldBeEmpty()
        compiled.output shouldContain "Argument type mismatch"
    }

    @Test
    fun `a router of a whole feature given the handlers of one of its screens does not compile`() {
        val feature = """
            import io.github.mradzinski.eventus.EventHandler
            import io.github.mradzinski.eventus.EventRouter
            import io.github.mradzinski.eventus.UiEvent
            import kotlinx.coroutines.CoroutineScope

            sealed interface TasksEvent : UiEvent {
                sealed interface Rows : TasksEvent { data object OnRefresh : Rows }
            }

            interface RowsHandler<E : TasksEvent.Rows> : EventHandler<E, TasksEvent.Rows, ListState, ListEffect>

            class OnRefreshHandler : RowsHandler<TasksEvent.Rows.OnRefresh> ${handlerBody(
            "TasksEvent.Rows.OnRefresh",
            routed = "TasksEvent.Rows",
        )}

            fun featureRouter(scope: CoroutineScope, handlers: Collection<RowsHandler<*>>) =
                EventRouter<TasksEvent, ListState, ListEffect>(
                    scope = scope,
                    initialState = ListState(),
                    handlers = handlers,
                )
        """.trimIndent()

        val compiled = compile(listScreen, allListHandlers, feature)

        compiled.succeeded shouldBe false
        compiled.problems.shouldBeEmpty()
        compiled.output shouldContain "Argument type mismatch"
    }

    @Test
    fun `a handler under the handler interfaces of two screens does not compile`() {
        val shared = """
            data object Shared : ListEvent, EditorEvent

            class SharedHandler : ListHandler<Shared>, EditorHandler<Shared> ${handlerBody("Shared")}
        """.trimIndent()

        val compiled = compile(listScreen, allListHandlers, editorScreen, shared)

        compiled.succeeded shouldBe false
        compiled.output shouldContain "inconsistent values"
    }

    @Test
    fun `a handler that dispatches an event of another screen does not compile`() {
        val dispatching = """
            class OnStartHandler : ListHandler<ListEvent.OnStart> {
                override val eventType = ListEvent.OnStart::class

                override suspend fun handle(event: ListEvent.OnStart, state: ListStore, forwarder: ListForwarder) {
                    forwarder.dispatch(EditorEvent.OnOpen)
                }
            }
        """.trimIndent()

        val others = allListHandlers.substringAfter("\n\n")
        val compiled = compile(listScreen, others, editorScreen, dispatching)

        compiled.succeeded shouldBe false
        compiled.problems.shouldBeEmpty()
        compiled.output shouldContain "Argument type mismatch"
    }

    @Test
    fun `a handler whose event is not an event of its screen does not compile`() {
        val stray = "class StrayHandler : ListHandler<EditorEvent.OnOpen> ${handlerBody("EditorEvent.OnOpen")}"

        val compiled = compile(listScreen, allListHandlers, editorScreen.substringBefore("class OnOpenHandler"), stray)

        compiled.succeeded shouldBe false
        compiled.output shouldContain "Type argument is not within its bounds"
    }
}
