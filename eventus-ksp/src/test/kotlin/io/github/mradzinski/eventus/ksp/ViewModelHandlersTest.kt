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

    private val startDirectly = allListHandlers.replace(
        "class OnStartHandler : ListHandler<ListEvent.OnStart>",
        "class OnStartHandler : $EVENT_HANDLER<ListEvent.OnStart, ListEvent, ListState, ListEffect>",
    )

    private val startUnderAClass = allListHandlers.replace(
        "class OnStartHandler : ListHandler<ListEvent.OnStart>",
        "class OnStartHandler : Base<ListEvent.OnStart>()",
    ) + "\n\nabstract class Base<E : ListEvent> : $EVENT_HANDLER<E, ListEvent, ListState, ListEffect>"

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
        ) + "\n\ninterface OtherHandler<E : ListEvent> : $EVENT_HANDLER<E, ListEvent, ListState, ListEffect>"

        compile(listScreen, handlers, listViewModel, koinModuleRequest).problems shouldContainExactly
            listOf(startUncovered)

        compile(metroListScreen, handlers, listViewModel).problems shouldContainExactly listOf(startUncovered)
    }

    @Test
    fun `two view models that route one event type are each checked against the handlers they take`() {
        val source = oneEventTypeForTwoViewModels(declaredAs = "interface", constructorCall = "")

        compile(source).problems shouldContainExactly eachMissesTheOther
        compile(source, koinModuleRequest).problems shouldContainExactly eachMissesTheOther
    }

    @Test
    fun `a view model that takes the handlers of an abstract class is checked in the same way`() {
        val source = oneEventTypeForTwoViewModels(declaredAs = "abstract class", constructorCall = "()")

        compile(source).problems shouldContainExactly eachMissesTheOther
        compile(source, koinModuleRequest).problems shouldContainExactly eachMissesTheOther
    }

    @Test
    fun `a handler with a base class beside the view model's interface builds and is bound to both by Koin`() {
        val handlers = allListHandlers.replace(
            "class OnStartHandler : ListHandler<ListEvent.OnStart>",
            "class OnStartHandler : Base<ListEvent.OnStart>(), ListHandler<ListEvent.OnStart>",
        ) + "\n\nabstract class Base<E : ListEvent> : $EVENT_HANDLER<E, ListEvent, ListState, ListEffect>"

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
    fun `two screens under one interface the whole app shares build and each has its own bindings`() {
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
            "class OnSaveHandler : AppHandler<EditorEvent.OnSave, EditorEvent, EditorState, AppEffect>",
        )

        val expected = listOf(
            "app.EditorViewModel routes app.EditorEvent.OnSave and takes the event handlers of EditorHandler, " +
                "and none of them handles that event. Give it an event handler that implements EditorHandler, " +
                "or take it out of the type that EditorViewModel routes.",
        )

        compile(source).problems shouldContainExactly expected
        compile(source.replace(IN_APP_SCOPE, ""), koinModuleRequest).problems shouldContainExactly expected
    }

    // Both interfaces name the same event type, so both view models route the same events: one handler
    // can serve each of them.
    @Test
    fun `event handlers under two handler interfaces of one event type build`() {
        val second = """
            interface PickerHandler<E : ListEvent> : $EVENT_HANDLER<E, ListEvent, ListState, ListEffect>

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

        compile(listScreen, handlers, listViewModel, second).problems.shouldBeEmpty()
        compile(listScreen, handlers, listViewModel, second, koinModuleRequest).problems.shouldBeEmpty()
        compile(metroListScreen, handlers, listViewModel, second).problems.shouldBeEmpty()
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

    // Its type admits only handlers that name ListEvent, so the compiler has checked what it can be given.
    @Test
    fun `a view model that takes its handlers as EventHandler itself builds in every setup`() {
        val viewModel = """
            class ListViewModel(
                handlers: Collection<$EVENT_HANDLER<*, ListEvent, ListState, ListEffect>>,
                router: io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect>,
            ) : io.github.mradzinski.eventus.EventRouter<ListEvent, ListState, ListEffect> by router
        """.trimIndent()

        compile(listScreen, allListHandlers, viewModel).problems.shouldBeEmpty()
        compile(metroListScreen, allListHandlers, viewModel).problems.shouldBeEmpty()
        compile(listScreen, allListHandlers, viewModel, koinModuleRequest).problems.shouldBeEmpty()
    }

    @Test
    fun `an event handler that implements EventHandler itself builds in every setup`() {
        compile(listScreen, startDirectly).problems.shouldBeEmpty()
        compile(metroListScreen, startDirectly).problems.shouldBeEmpty()
        compile(listScreen, startDirectly, koinModuleRequest).problems.shouldBeEmpty()
    }

    @Test
    fun `an event whose only handler implements EventHandler itself has none in its view model`() {
        compile(listScreen, startDirectly, listViewModel).problems shouldContainExactly listOf(startUncovered)
        compile(metroListScreen, startDirectly, listViewModel).problems shouldContainExactly listOf(startUncovered)

        compile(listScreen, startDirectly, listViewModel, koinModuleRequest).problems shouldContainExactly
            listOf(startUncovered)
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

    // Each set holds the classes that implement its interface, as the Koin module binds a handler to both.
    @Test
    fun `a handler under two interfaces that both ask for Metro bindings is in the bindings of each`() {
        val narrow = """
            $IN_APP_SCOPE
            interface NarrowHandler<E : ListEvent> : ListHandler<E>
        """.trimIndent()

        val handlers = allListHandlers.replace(
            "class OnStartHandler : ListHandler<ListEvent.OnStart>",
            "class OnStartHandler : NarrowHandler<ListEvent.OnStart>",
        )

        val withMetro = compile(metroListScreen, handlers, narrow)

        withMetro.problems.shouldBeEmpty()
        withMetro.succeeded shouldBe true
        withMetro.metroBindings shouldHaveSize 2
        withMetro.metroBindings.count { "app.OnStartHandler()" in it } shouldBe 2
        compile(listScreen, handlers, narrow.replace(IN_APP_SCOPE, ""), koinModuleRequest).problems.shouldBeEmpty()
    }

    private val eachMissesTheOther = listOf(
        "app.EditorViewModel routes app.TasksEvent.OnRefresh and takes the event handlers of EditorHandler, and " +
            "none of them handles that event. Give it an event handler that implements EditorHandler, or take " +
            "it out of the type that EditorViewModel routes.",
        "app.ListViewModel routes app.TasksEvent.OnSaveClick and takes the event handlers of ListHandler, and " +
            "none of them handles that event. Give it an event handler that implements ListHandler, or take it " +
            "out of the type that ListViewModel routes.",
    )

    /**
     * Two view models that both route `TasksEvent`, each with a state and a handler type of its own, and
     * one handler for each. So each view model accepts an event that only the other's handler handles.
     */
    private fun oneEventTypeForTwoViewModels(declaredAs: String, constructorCall: String): String = """
        package app

        import io.github.mradzinski.eventus.EventForwarder
        import io.github.mradzinski.eventus.EventHandler
        import io.github.mradzinski.eventus.EventRouter
        import io.github.mradzinski.eventus.UiEffect
        import io.github.mradzinski.eventus.UiEvent
        import io.github.mradzinski.eventus.UiState
        import io.github.mradzinski.eventus.UiStateStore

        data object ListState : UiState

        data object EditorState : UiState

        sealed interface TasksEffect : UiEffect

        sealed interface TasksEvent : UiEvent {
            data object OnRefresh : TasksEvent
            data object OnSaveClick : TasksEvent
        }

        $declaredAs ListHandler<E : TasksEvent> : EventHandler<E, TasksEvent, ListState, TasksEffect>

        $declaredAs EditorHandler<E : TasksEvent> : EventHandler<E, TasksEvent, EditorState, TasksEffect>

        class OnRefreshHandler : ListHandler<TasksEvent.OnRefresh>$constructorCall {
            override val eventType = TasksEvent.OnRefresh::class
            override suspend fun handle(
                event: TasksEvent.OnRefresh,
                state: UiStateStore<ListState>,
                forwarder: EventForwarder<TasksEvent, TasksEffect>,
            ) = Unit
        }

        class OnSaveClickHandler : EditorHandler<TasksEvent.OnSaveClick>$constructorCall {
            override val eventType = TasksEvent.OnSaveClick::class
            override suspend fun handle(
                event: TasksEvent.OnSaveClick,
                state: UiStateStore<EditorState>,
                forwarder: EventForwarder<TasksEvent, TasksEffect>,
            ) = Unit
        }

        class ListViewModel(
            handlers: Collection<ListHandler<*>>,
            router: EventRouter<TasksEvent, ListState, TasksEffect>,
        ) : EventRouter<TasksEvent, ListState, TasksEffect> by router

        class EditorViewModel(
            handlers: Collection<EditorHandler<*>>,
            router: EventRouter<TasksEvent, EditorState, TasksEffect>,
        ) : EventRouter<TasksEvent, EditorState, TasksEffect> by router
    """.trimIndent()

    /**
     * Two screens with a state each, their handler interfaces under one generic interface of the app,
     * and a view model for each that takes the handlers of its own interface.
     */
    private fun twoScreens(annotation: String): String = """
        package app

        import io.github.mradzinski.eventus.EventForwarder
        import io.github.mradzinski.eventus.EventHandler
        import io.github.mradzinski.eventus.EventRouter
        import io.github.mradzinski.eventus.UiEffect
        import io.github.mradzinski.eventus.UiEvent
        import io.github.mradzinski.eventus.UiState
        import io.github.mradzinski.eventus.UiStateStore

        data object ListState : UiState

        data object EditorState : UiState

        sealed interface AppEffect : UiEffect

        sealed interface ListEvent : UiEvent { data object OnRefresh : ListEvent }

        sealed interface EditorEvent : UiEvent {
            data object OnOpen : EditorEvent
            data object OnSave : EditorEvent
        }

        interface AppHandler<E : RE, RE : UiEvent, S : UiState, F : UiEffect> : EventHandler<E, RE, S, F>

        $annotation
        interface ListHandler<E : ListEvent> : AppHandler<E, ListEvent, ListState, AppEffect>

        $annotation
        interface EditorHandler<E : EditorEvent> : AppHandler<E, EditorEvent, EditorState, AppEffect>

        class OnRefreshHandler : ListHandler<ListEvent.OnRefresh> {
            override val eventType = ListEvent.OnRefresh::class
            override suspend fun handle(
                event: ListEvent.OnRefresh,
                state: UiStateStore<ListState>,
                forwarder: EventForwarder<ListEvent, AppEffect>,
            ) = Unit
        }

        class OnOpenHandler : EditorHandler<EditorEvent.OnOpen> {
            override val eventType = EditorEvent.OnOpen::class
            override suspend fun handle(
                event: EditorEvent.OnOpen,
                state: UiStateStore<EditorState>,
                forwarder: EventForwarder<EditorEvent, AppEffect>,
            ) = Unit
        }

        class OnSaveHandler : EditorHandler<EditorEvent.OnSave> {
            override val eventType = EditorEvent.OnSave::class
            override suspend fun handle(
                event: EditorEvent.OnSave,
                state: UiStateStore<EditorState>,
                forwarder: EventForwarder<EditorEvent, AppEffect>,
            ) = Unit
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
