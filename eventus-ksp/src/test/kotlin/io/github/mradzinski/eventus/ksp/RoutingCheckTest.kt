package io.github.mradzinski.eventus.ksp

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import kotlin.test.Test

class RoutingCheckTest {

    @Test
    fun `a screen whose every event has a handler compiles`() {
        val compiled = compile(listScreen, allListHandlers)

        compiled.problems.shouldBeEmpty()
        compiled.succeeded shouldBe true
    }

    @Test
    fun `an event without a handler fails the build and is named`() {
        val handlers = listOf(
            listHandler(name = "OnStartHandler", event = "ListEvent.OnStart"),
            listHandler(name = "RowClickHandler", event = "ListEvent.Row.Click"),
        )

        val compiled = compile(listScreen, *handlers.toTypedArray())

        compiled.succeeded shouldBe false
        compiled.problems shouldContainExactly listOf(
            "No handler for app.ListEvent.OnSearch. Add a class that implements EventHandler for it.",
        )
    }

    @Test
    fun `an event of a nested sealed type without a handler fails the build`() {
        val handlers = listOf(
            listHandler(name = "OnStartHandler", event = "ListEvent.OnStart"),
            listHandler(name = "OnSearchHandler", event = "ListEvent.OnSearch"),
        )

        val compiled = compile(listScreen, *handlers.toTypedArray())

        compiled.problems shouldHaveSize 1
        compiled.problems.single() shouldStartWith "No handler for app.ListEvent.Row.Click."
    }

    @Test
    fun `a screen with no handler at all fails for each of its events`() {
        val compiled = compile(listScreen)

        compiled.problems shouldHaveSize 3
    }

    @Test
    fun `two handlers of one event fail the build`() {
        val second = listHandler(name = "AnotherOnStartHandler", event = "ListEvent.OnStart")
        val compiled = compile(listScreen, allListHandlers, second)

        compiled.problems shouldHaveSize 1
        compiled.problems.single() shouldStartWith "app.ListEvent.OnStart has two handlers"
        compiled.problems.single() shouldContain "app.OnStartHandler"
        compiled.problems.single() shouldContain "app.AnotherOnStartHandler"
    }

    @Test
    fun `a handler of a sealed event type fails the build`() {
        val handler = listHandler(name = "RowHandler", event = "ListEvent.Row")
        val compiled = compile(listScreen, allListHandlers, handler)

        compiled.problems shouldHaveSize 1
        compiled.problems.single() shouldStartWith "app.RowHandler is never called: app.ListEvent.Row is sealed"
    }

    @Test
    fun `events written as a sealed class are checked like those of a sealed interface`() {
        val screen = """
            package shop

            import io.github.mradzinski.eventus.EventHandler
            import io.github.mradzinski.eventus.EventForwarder
            import io.github.mradzinski.eventus.UiStateStore
            import io.github.mradzinski.eventus.UiEffect
            import io.github.mradzinski.eventus.UiEvent
            import io.github.mradzinski.eventus.UiState

            sealed class CartEvent : UiEvent {
                data object OnOpen : CartEvent()
                data class OnRemove(val id: Long) : CartEvent()
            }

            data object CartState : UiState
            sealed interface CartEffect : UiEffect
            typealias CartStore = UiStateStore<CartState>
            typealias CartForwarder = EventForwarder<CartEvent, CartEffect>

            interface CartHandler<E : CartEvent> : EventHandler<E, CartEvent, CartState, CartEffect>

            class OnOpenHandler : CartHandler<CartEvent.OnOpen> {
                override val eventType = CartEvent.OnOpen::class
                override suspend fun handle(event: CartEvent.OnOpen, state: CartStore, forwarder: CartForwarder) = Unit
            }

            class AnyCartEventHandler : CartHandler<CartEvent> {
                override val eventType = CartEvent::class
                override suspend fun handle(event: CartEvent, state: CartStore, forwarder: CartForwarder) = Unit
            }
        """.trimIndent()

        val compiled = compile(screen)
        val missing = compiled.problems.single { it.startsWith("No handler for") }
        val neverCalled = compiled.problems.single { it.startsWith("shop.AnyCartEventHandler") }

        compiled.succeeded shouldBe false
        compiled.problems shouldHaveSize 2
        missing shouldStartWith "No handler for shop.CartEvent.OnRemove."
        neverCalled shouldStartWith "shop.AnyCartEventHandler is never called: shop.CartEvent is sealed"
    }

    @Test
    fun `a handler whose event is a type parameter fails the build`() {
        val handler = """
            class AnyHandler<E : ListEvent>(override val eventType: kotlin.reflect.KClass<E>) : ListHandler<E> {
                override suspend fun handle(event: E, state: ListStore, forwarder: ListForwarder) = Unit
            }
        """.trimIndent()

        val compiled = compile(listScreen, allListHandlers, handler)

        compiled.problems shouldHaveSize 1
        compiled.problems.single() shouldStartWith "app.AnyHandler is never called: its event type is not one known"
    }

    @Test
    fun `an abstract handler is not a handler but the class that extends it is`() {
        val handlers = """
            abstract class BaseHandler<E : ListEvent> : ListHandler<E>

            class OnStartHandler : BaseHandler<ListEvent.OnStart>() ${handlerBody("ListEvent.OnStart")}

            class OnSearchHandler : BaseHandler<ListEvent.OnSearch>() ${handlerBody("ListEvent.OnSearch")}

            class RowClickHandler : BaseHandler<ListEvent.Row.Click>() ${handlerBody("ListEvent.Row.Click")}
        """.trimIndent()

        val compiled = compile(listScreen, handlers)

        compiled.problems.shouldBeEmpty()
        compiled.succeeded shouldBe true
    }

    @Test
    fun `a handler written through type aliases counts`() {
        val handlers = """
            typealias Handles<E> = ListHandler<E>
            typealias Search = ListEvent.OnSearch

            class OnStartHandler : Handles<ListEvent.OnStart> ${handlerBody("ListEvent.OnStart")}

            class OnSearchHandler : ListHandler<Search> ${handlerBody("ListEvent.OnSearch")}

            class RowClickHandler : Handles<ListEvent.Row.Click> ${handlerBody("ListEvent.Row.Click")}
        """.trimIndent()

        val compiled = compile(listScreen, handlers)

        compiled.problems.shouldBeEmpty()
        compiled.succeeded shouldBe true
    }

    @Test
    fun `a handler nested in another class counts`() {
        val handlers = """
            object ListHandlers {
                ${listHandler(name = "OnStartHandler", event = "ListEvent.OnStart")}

                ${listHandler(name = "OnSearchHandler", event = "ListEvent.OnSearch")}

                ${listHandler(name = "RowClickHandler", event = "ListEvent.Row.Click")}
            }
        """.trimIndent()

        val compiled = compile(listScreen, handlers)

        compiled.problems.shouldBeEmpty()
    }

    @Test
    fun `a sealed event type with a second sealed parent that is not an event is still checked`() {
        val events = """
            import io.github.mradzinski.eventus.UiEvent

            sealed interface Trackable

            sealed interface EditorEvent : UiEvent, Trackable {
                data object OnSave : EditorEvent
            }
        """.trimIndent()

        val compiled = compile(listScreen, allListHandlers, events)

        compiled.problems shouldContainExactly listOf(
            "No handler for app.EditorEvent.OnSave. Add a class that implements EventHandler for it.",
        )
    }

    @Test
    fun `a type inside a sealed event type that is neither sealed nor final fails the build`() {
        val events = """
            import io.github.mradzinski.eventus.UiEvent

            sealed interface EditorEvent : UiEvent {
                interface Field : EditorEvent
                data class OnTitle(val title: String) : Field
                abstract class Draft : EditorEvent
                class OnDraftSave : Draft()
                open class OnOpen : EditorEvent
                class OnOpenSpecial : OnOpen()
            }
        """.trimIndent()

        val compiled = compile(listScreen, allListHandlers, events)

        val neither = "but is neither sealed nor final, so the events below it cannot be checked. Make it sealed, " +
            "or final if it is an event itself."

        compiled.problems shouldContainExactly listOf(
            "app.EditorEvent.Draft is inside the sealed event type app.EditorEvent $neither",
            "app.EditorEvent.Field is inside the sealed event type app.EditorEvent but is not sealed, so the " +
                "events below it cannot be checked. Make it sealed.",
            "app.EditorEvent.OnOpen is inside the sealed event type app.EditorEvent $neither",
        )
    }

    // The compiler reports the unknown names itself; the processor must leave them to it and not fail.
    @Test
    fun `code that does not resolve is left to the compiler`() {
        val broken = """
            import io.github.mradzinski.eventus.UiEvent

            class BrokenHandler : Missing<ListEvent.OnStart>()

            class HalfBrokenHandler : ListHandler<Missing> ${handlerBody("ListEvent.OnStart")}

            sealed interface BrokenEvent : UiEvent, Missing
        """.trimIndent()

        val compiled = compile(listScreen, allListHandlers, broken)

        compiled.succeeded shouldBe false
        compiled.problems.none { it.startsWith("No handler for app.ListEvent") } shouldBe true
    }

    @Test
    fun `a sealed type that is not an event is left alone`() {
        val other = """
            sealed interface Shape {
                data object Circle : Shape
                data object Square : Shape
            }
        """.trimIndent()

        val compiled = compile(listScreen, allListHandlers, other)

        compiled.problems.shouldBeEmpty()
        compiled.succeeded shouldBe true
    }

    @Test
    fun `an event that is not part of a sealed type may have a handler and is not required to`() {
        val loose = """
            import io.github.mradzinski.eventus.EventHandler
            import io.github.mradzinski.eventus.UiEvent

            class Ping : UiEvent
            class Pong : UiEvent

            interface LooseHandler<E : UiEvent> : EventHandler<E, UiEvent, ListState, ListEffect>

            class PingHandler : LooseHandler<Ping> {
                override val eventType = Ping::class
                override suspend fun handle(
                    event: Ping,
                    state: ListStore,
                    forwarder: io.github.mradzinski.eventus.EventForwarder<UiEvent, ListEffect>,
                ) = Unit
            }
        """.trimIndent()

        val compiled = compile(listScreen, allListHandlers, loose)

        compiled.problems.shouldBeEmpty()
        compiled.succeeded shouldBe true
    }

    @Test
    fun `an expect handler and its actual are one handler`() {
        val actualHandler = "actual class RowClickHandler actual constructor() : ListHandler<ListEvent.Row.Click> " +
            handlerBody("ListEvent.Row.Click")

        val alone = compile(listScreen, otherListHandlers, EXPECT_ROW_CLICK_HANDLER, actualHandler)

        val withKoin = compile(
            listScreen,
            otherListHandlers,
            EXPECT_ROW_CLICK_HANDLER,
            actualHandler,
            koinModuleRequest,
        )

        val withMetro = compile(metroListScreen, otherListHandlers, EXPECT_ROW_CLICK_HANDLER, actualHandler)

        alone.problems.shouldBeEmpty()
        withKoin.problems.shouldBeEmpty()
        withMetro.problems.shouldBeEmpty()
    }

    @Test
    fun `an expect handler whose actual is a type alias is the class the alias names`() {
        val actualHandler = "actual typealias RowClickHandler = JvmRowClickHandler"
        val jvmHandler = listHandler(name = "JvmRowClickHandler", event = "ListEvent.Row.Click")

        val alone = compile(listScreen, otherListHandlers, EXPECT_ROW_CLICK_HANDLER, actualHandler, jvmHandler)

        val withKoin = compile(
            listScreen,
            otherListHandlers,
            EXPECT_ROW_CLICK_HANDLER,
            actualHandler,
            jvmHandler,
            koinModuleRequest,
        )

        val withMetro = compile(
            metroListScreen,
            otherListHandlers,
            EXPECT_ROW_CLICK_HANDLER,
            actualHandler,
            jvmHandler,
        )

        alone.problems.shouldBeEmpty()
        withKoin.problems.shouldBeEmpty()
        withMetro.problems.shouldBeEmpty()
        withKoin.koinModule.shouldNotBeNull() shouldContain
            "factory(named(\"app.JvmRowClickHandler\")) { app.JvmRowClickHandler() } bind app.ListHandler::class"
    }

    private val otherListHandlers = listOf(
        listHandler(name = "OnStartHandler", event = "ListEvent.OnStart"),
        listHandler(name = "OnSearchHandler", event = "ListEvent.OnSearch"),
    ).joinToString(separator = "\n\n")
}

private const val EXPECT_ROW_CLICK_HANDLER = "expect class RowClickHandler() : ListHandler<ListEvent.Row.Click>"
