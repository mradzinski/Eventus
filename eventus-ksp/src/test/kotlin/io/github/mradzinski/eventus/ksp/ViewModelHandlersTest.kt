package io.github.mradzinski.eventus.ksp

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.test.Test

private const val IN_APP_SCOPE = "$METRO_REQUEST(dev.zacsweers.metro.AppScope::class)"

/**
 * A view model says whose event handlers it takes in its constructor, and a container gives it the
 * handlers that implement that interface. The processor checks each view model against that: every event
 * it routes has a handler among them, and no handler goes to two view models. A handler class outside
 * that interface is never reported as such.
 */
class ViewModelHandlersTest {

    private val startUnderAClass = allListHandlers.replace(
        "class OnStartHandler : ListHandler<ListEvent.OnStart>",
        "class OnStartHandler : Base<ListEvent.OnStart>()",
    ) + "\n\nabstract class Base<E : ListEvent> : $EVENT_HANDLER<E, ListState, ListEffect>"

    private val startUncovered =
        "app.ListViewModel routes app.ListEvent.OnStart and takes the event handlers of ListHandler, and none " +
            "of them handles that event. Give it an event handler that implements ListHandler, or take it out " +
            "of the type that ListViewModel routes."

    @Test
    fun `a screen whose handlers all implement the interface its view model takes builds`() {
        compile(listScreen, allListHandlers, listViewModel).problems.shouldBeEmpty()
        compile(listScreen, allListHandlers, listViewModel, koinModuleRequest).problems.shouldBeEmpty()

        val withMetro = compile(metroListScreen, allListHandlers, listViewModel)

        withMetro.problems.shouldBeEmpty()
        withMetro.succeeded shouldBe true
    }

    @Test
    fun `an event whose only handler is under a base class has none in its view model`() {
        compile(listScreen, startUnderAClass, listViewModel).problems shouldContainExactly listOf(startUncovered)
        compile(metroListScreen, startUnderAClass, listViewModel).problems shouldContainExactly listOf(startUncovered)

        compile(listScreen, startUnderAClass, listViewModel, koinModuleRequest).problems shouldContainExactly
            listOf(startUncovered)
    }

    @Test
    fun `an event whose only handler is under another interface has none in its view model`() {
        val handlers = allListHandlers.replace(
            "class OnStartHandler : ListHandler<ListEvent.OnStart>",
            "class OnStartHandler : OtherHandler<ListEvent.OnStart>",
        ) + "\n\ninterface OtherHandler<E : ListEvent> : $EVENT_HANDLER<E, ListState, ListEffect>"

        compile(listScreen, handlers, listViewModel, koinModuleRequest).problems shouldContainExactly
            listOf(startUncovered)

        compile(metroListScreen, handlers, listViewModel).problems shouldContainExactly listOf(startUncovered)
    }

    @Test
    fun `a handler with a base class beside the view model's interface builds and is bound to both by Koin`() {
        val handlers = allListHandlers.replace(
            "class OnStartHandler : ListHandler<ListEvent.OnStart>",
            "class OnStartHandler : Base<ListEvent.OnStart>(), ListHandler<ListEvent.OnStart>",
        ) + "\n\nabstract class Base<E : ListEvent> : $EVENT_HANDLER<E, ListState, ListEffect>"

        val compiled = compile(listScreen, handlers, listViewModel, koinModuleRequest)

        compiled.problems.shouldBeEmpty()

        compiled.koinModule.shouldNotBeNull() shouldContain
            "{ app.OnStartHandler() } binds arrayOf<kotlin.reflect.KClass<*>>(app.Base::class, app.ListHandler::class)"

        compileWithGeneratedKoinModule(listScreen, handlers, listViewModel).succeeded shouldBe true
    }

    @Test
    fun `handlers under narrower interfaces of the one the view model takes build`() {
        val handlers = """
            interface LoggedHandler<E : ListEvent> : ListHandler<E>

            interface RowHandler<E : ListEvent.Row> : ListHandler<E>

            class OnStartHandler : LoggedHandler<ListEvent.OnStart> ${handlerBody("ListEvent.OnStart")}

            class OnSearchHandler : ListHandler<ListEvent.OnSearch> ${handlerBody("ListEvent.OnSearch")}

            class RowClickHandler : LoggedHandler<ListEvent.Row.Click>, RowHandler<ListEvent.Row.Click> ${handlerBody(
            "ListEvent.Row.Click",
        )}
        """.trimIndent()

        compile(listScreen, handlers, listViewModel, koinModuleRequest).problems.shouldBeEmpty()
        compileWithGeneratedKoinModule(listScreen, handlers, listViewModel).succeeded shouldBe true

        val withMetro = compile(metroListScreen, handlers, listViewModel)

        withMetro.problems.shouldBeEmpty()
        withMetro.succeeded shouldBe true
    }

    @Test
    fun `two screens under one interface the whole app shares build, each with its own bindings`() {
        val withKoin = compile(twoScreens(annotation = ""), koinModuleRequest)
        val withMetro = compile(twoScreens(annotation = IN_APP_SCOPE))

        withKoin.problems.shouldBeEmpty()
        withMetro.problems.shouldBeEmpty()
        withMetro.succeeded shouldBe true
        withMetro.metroBindings shouldHaveSize 2
    }

    @Test
    fun `an event whose only handler is under the interface the whole app shares has none in its view model`() {
        val source = twoScreens(annotation = IN_APP_SCOPE).replace(
            "class OnSaveHandler : EditorHandler<EditorEvent.OnSave>",
            "class OnSaveHandler : AppHandler<EditorEvent.OnSave, EditorState, AppEffect>",
        )

        val expected = listOf(
            "app.EditorViewModel routes app.EditorEvent.OnSave and takes the event handlers of EditorHandler, " +
                "and none of them handles that event. Give it an event handler that implements EditorHandler, " +
                "or take it out of the type that EditorViewModel routes.",
        )

        compile(source).problems shouldContainExactly expected
        compile(source.replace(IN_APP_SCOPE, ""), koinModuleRequest).problems shouldContainExactly expected
    }

    @Test
    fun `a handler under the interfaces that two view models take fails the build`() {
        val second = """
            interface PickerHandler<E : ListEvent> : $EVENT_HANDLER<E, ListState, ListEffect>

            class PickerViewModel(
                handlers: Collection<PickerHandler<*>>,
                router: io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect>,
            ) : io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect> by router
        """.trimIndent()

        val handlers = listOf("OnStart", "OnSearch", "Row.Click").fold(allListHandlers) { source, event ->
            source.replace(
                "ListHandler<ListEvent.$event>",
                "ListHandler<ListEvent.$event>, PickerHandler<ListEvent.$event>",
            )
        }

        val problems = compile(listScreen, handlers, listViewModel, second, koinModuleRequest).problems

        problems shouldContainExactly listOf("OnSearchHandler", "OnStartHandler", "RowClickHandler").map { handler ->
            "app.$handler would be given to more than one view model: app.ListViewModel takes the event " +
                "handlers of ListHandler and app.PickerViewModel those of PickerHandler, and it implements both. " +
                "An event handler goes to the view models of one handler interface: implement only one of them."
        }
    }

    @Test
    fun `a view model whose state is named through a type alias builds`() {
        val viewModel = """
            typealias TheState = ListState

            class ListViewModel(
                handlers: Collection<ListHandler<*>>,
                router: io.github.mradzinski.eventus.EventRouter<ListEvent, TheState, ListEffect>,
            ) : io.github.mradzinski.eventus.EventRouter<ListEvent, TheState, ListEffect> by router
        """.trimIndent()

        compile(listScreen, allListHandlers, viewModel).problems.shouldBeEmpty()
    }

    @Test
    fun `a view model with a second constructor that names the same interface builds`() {
        val viewModel = """
            class ListViewModel internal constructor(
                handlers: Collection<ListHandler<*>>,
                router: io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect>,
                tag: String,
            ) : io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect> by router {

                constructor(
                    handlers: Set<@JvmSuppressWildcards ListHandler<*>>,
                    router: io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect>,
                ) : this(handlers, router, tag = "injected")
            }
        """.trimIndent()

        compile(listScreen, allListHandlers, viewModel, koinModuleRequest).problems.shouldBeEmpty()
        compile(listScreen, startUnderAClass, viewModel).problems shouldContainExactly listOf(startUncovered)
    }

    @Test
    fun `a view model that takes its handlers as plain EventHandler fails the build`() {
        val viewModel = """
            class ListViewModel(
                handlers: Collection<$EVENT_HANDLER<*, ListState, ListEffect>>,
                router: io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect>,
            ) : io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect> by router
        """.trimIndent()

        val expected = listOf(
            "app.ListViewModel takes its event handlers as EventHandler, which does not say whose they are, so " +
                "they cannot be checked against the events it routes. Declare a handler interface that " +
                "extends EventHandler, and take the event handlers of that interface.",
        )

        compile(listScreen, allListHandlers, viewModel).problems shouldContainExactly expected
        compile(metroListScreen, allListHandlers, viewModel).problems shouldContainExactly expected
        compile(listScreen, allListHandlers, viewModel, koinModuleRequest).problems shouldContainExactly expected
    }

    @Test
    fun `a view model that takes plain EventHandler through a type alias fails the build too`() {
        val viewModel = """
            typealias ListHandlers = Set<$EVENT_HANDLER<*, ListState, ListEffect>>

            class ListViewModel(
                handlers: ListHandlers,
                router: io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect>,
            ) : io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect> by router
        """.trimIndent()

        compile(listScreen, allListHandlers, viewModel).problems shouldHaveSize 1
    }

    // Such a class is given no handlers, so there is nothing of it to check.
    @Test
    fun `a class that wraps another router and takes no handlers is left alone`() {
        val wrapper = """
            class LoggedRouter(
                router: io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect>,
            ) : io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect> by router
        """.trimIndent()

        compile(listScreen, allListHandlers, wrapper).problems.shouldBeEmpty()
        compile(listScreen, allListHandlers, listViewModel, wrapper).problems.shouldBeEmpty()
    }

    @Test
    fun `a handler under two interfaces that both ask for Metro bindings fails the build`() {
        val narrow = """
            $IN_APP_SCOPE
            interface NarrowHandler<E : ListEvent> : ListHandler<E>
        """.trimIndent()

        val handlers = allListHandlers.replace(
            "class OnStartHandler : ListHandler<ListEvent.OnStart>",
            "class OnStartHandler : NarrowHandler<ListEvent.OnStart>",
        )

        compile(metroListScreen, handlers, narrow).problems shouldContainExactly listOf(
            "app.OnStartHandler is under more than one handler interface that asks for Metro bindings: " +
                "app.ListHandler and app.NarrowHandler. It would be in the bindings of each, and an event handler " +
                "goes into one set of bindings. Annotate only one of them, or implement only one of them.",
        )
    }

    /**
     * Two screens with a state each, their handler interfaces under one generic interface of the app,
     * and a view model for each that takes the handlers of its own interface.
     */
    private fun twoScreens(annotation: String): String = """
        package app

        import io.github.mradzinski.eventus.EventHandler
        import io.github.mradzinski.eventus.EventRouter
        import io.github.mradzinski.eventus.ScreenStore
        import io.github.mradzinski.eventus.UiEffect
        import io.github.mradzinski.eventus.UiEvent
        import io.github.mradzinski.eventus.UiState

        data object ListState : UiState

        data object EditorState : UiState

        sealed interface AppEffect : UiEffect

        sealed interface ListEvent : UiEvent { data object OnRefresh : ListEvent }

        sealed interface EditorEvent : UiEvent {
            data object OnOpen : EditorEvent
            data object OnSave : EditorEvent
        }

        interface AppHandler<E : UiEvent, S : UiState, F : UiEffect> : EventHandler<E, S, F>

        $annotation
        interface ListHandler<E : ListEvent> : AppHandler<E, ListState, AppEffect>

        $annotation
        interface EditorHandler<E : EditorEvent> : AppHandler<E, EditorState, AppEffect>

        class OnRefreshHandler : ListHandler<ListEvent.OnRefresh> {
            override val eventType = ListEvent.OnRefresh::class
            override suspend fun handle(event: ListEvent.OnRefresh, store: ScreenStore<ListState, AppEffect>) = Unit
        }

        class OnOpenHandler : EditorHandler<EditorEvent.OnOpen> {
            override val eventType = EditorEvent.OnOpen::class
            override suspend fun handle(event: EditorEvent.OnOpen, store: ScreenStore<EditorState, AppEffect>) = Unit
        }

        class OnSaveHandler : EditorHandler<EditorEvent.OnSave> {
            override val eventType = EditorEvent.OnSave::class
            override suspend fun handle(event: EditorEvent.OnSave, store: ScreenStore<EditorState, AppEffect>) = Unit
        }

        class ListViewModel(
            handlers: Collection<ListHandler<*>>,
            router: EventRouter<ListEvent, ListState, AppEffect>,
        ) : EventRouter<ListEvent, ListState, AppEffect> by router

        class EditorViewModel(
            handlers: Collection<EditorHandler<*>>,
            router: EventRouter<EditorEvent, EditorState, AppEffect>,
        ) : EventRouter<EditorEvent, EditorState, AppEffect> by router
    """.trimIndent()
}
