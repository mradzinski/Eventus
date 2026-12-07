# Changelog

What changed in each version of Eventus, newest first. Versions follow
[semantic versioning](https://semver.org).

## 1.0.1 (2026-12-07)

### Fixed

- **`eventus-ksp` generated code that could not compile for a handler with a private constructor.** The
  build failed inside the generated Koin module or Metro bindings, with no Eventus message. It now
  fails with "The constructor of … is private, so the generated Koin module cannot call it. Make the
  constructor internal." With Metro the message names the generated Metro bindings, and a protected
  constructor is reported the same way.

- **`eventus-ksp` generated code that could not compile in a package with a Kotlin keyword in its
  name**, such as `` `in`.app ``. Names in the generated code now put such parts in backticks.

- **A replaced run whose work failed after the cancel was reported as a failed cleanup.** Under
  `Latest`, work that cannot be cancelled, such as a callback API, can fail after a newer event
  replaced it. The uncaught error now says "An event failed after it was cancelled: …", which also
  covers a `finally` that throws. Nothing else changes: the error handler is still not called.

- **`eventus-ksp` reported an `expect` handler and its `actual` as two handlers of one event.** Each
  target's build sees both. It now counts the `actual`, or the class an `actual typealias` names, and
  the generated code creates that class. The same holds for an `expect` view model or error handler.

## 1.0.0 (2026-12-01)

### Added

- **`updateState`, for a view model that is moved to Eventus one function at a time.** Inside a view
  model that implements `EventRouter`, a function that is not an event yet changes the state with
  `updateState { it.copy(name = name) }`. From other code, `viewModel.updateState { }` does not
  compile, and the function is left out of the framework that Swift sees. A change made with it has
  no dispatch strategy, no error handler and no report. See "Migrating a view model gradually" in the
  docs. A class that implements `EventRouter` by hand must implement it.

### Fixed

- **The generated Koin module lost an event handler on JavaScript and Wasm** when two screens had an
  event handler class of the same simple name, such as `OnScreenOpenedHandler`. Koin knows a class by
  its simple name on those platforms, so one definition replaced the other and the screen failed with
  "No handler registered for …" when it opened. `eventus-ksp` now names each event handler's factory
  after the handler's full name.

- **An observer or a dispatch strategy that throws an `Error`**, such as a failed assertion or `TODO()`,
  no longer breaks the router. Before, `onEvent` threw to its caller, the event could stay active forever
  and reports stopped. Now it is an uncaught error in the router's scope, as an `Exception` already was.

- **`routerScope()` crashed on the first event on a JVM with no main dispatcher**, where the docs promised
  a fallback. It now falls back: event handlers run on `Dispatchers.Default` there.

- **`runEventHandlerTest` let a failure pass unnoticed** when the test had read `failures` before the
  failure happened. A failure recorded after the last read now fails the test. A test that starts to
  fail after this was hiding a failing event handler.

- **Under `Latest`, a replaced run could write to the state after the newer run had**, when its work
  was on another dispatcher: an optimistic change ended on the older value, and cleanup in a `finally`
  (a loading flag, say) landed on top of the newer run's state. A strategy that replaces a run now
  cancels it and lets it end before the newer run starts, as `collectLatest` does. Work that can be
  cancelled ends at once, so nothing waits; work that cannot holds the newer run back until it is done.

- **`eventus-ksp` did not check a sealed event type that also had a sealed parent that is not an event**,
  such as a marker for analytics. Its events could lack a handler and the build passed.

- **`eventus-ksp` let a view model route an event that none of the handlers it takes handles.** A view
  model that takes `handlers: Collection<TaskListHandler<*>>` can only be given handlers that implement
  `TaskListHandler`, and when none of them handled one of its events, the screen failed when the event
  was sent. It is now a build error that names the view model and the event.

- **`eventus-ksp` reported a view model whose state is named through a type alias** as routing events it
  can never handle. It no longer does.

- **The generated Koin module bound an event handler to its base class only** when the handler extended
  a base class and implemented its screen's handler interface beside it, so the view model did not get
  it. Such a handler is now bound to every type between it and `EventHandler`.

- **With Metro, an event handler that takes an `internal` type in its constructor under a public handler
  interface failed inside the generated code**, with Kotlin's "exposes its parameter type" error. The
  processor now reports it with a message of its own: make the type public, or make the handler
  interface internal.

- **When an error handler threw, the report of the event showed the error handler's exception** and
  the event handler's own failure was lost. `RouterTrace.Failed.error` is now always what the event
  handler threw. The uncaught "The error handler failed for …" error has the error handler's exception
  as its cause and the event handler's failure as a suppressed exception.

- **A cancelled event whose cleanup threw was given to the error handler and reported as failed.** A
  run that is cancelled, such as one a newer event replaces, and then throws from a `finally` is now
  reported as cancelled, and the error handler is not called. What the cleanup threw is raised as an
  uncaught error in the router's scope: "A cancelled event failed in its cleanup: …".

- **An event handler nested in a `private` class or object passed the processor's check and failed
  inside generated code.** The check now looks at every enclosing class, with a generated Koin module
  and with Metro bindings alike.

- **With Metro, a handler interface nested in an `internal` class or object got a public binding
  container that did not compile.** The interface is internal there, so its container now is too.

- **On JavaScript and Wasm, two error handlers of the same simple name in one Gradle module shared one
  definition in the generated Koin module**, so one was given where the other was asked for. The
  processor now fails the build for it, on every target: rename one of them.

- **`eventus-ksp` crashed when a nested handler interface and a top-level one, both asking for Metro
  bindings, had names that run together**, such as `Screens.Rows` and `ScreensRows`. The container of a
  nested interface now has an underscore between the names: `EventusScreens_RowsBindings`.

- **`eventus-ksp` crashed when `@ContributesEventHandlers` was used through a type alias.** It now
  works like the annotation itself.

- **An effect handed back by a collector that was cancelled went to the end of the line**, so effects
  1, 2, 3 could arrive as 2, 3, 1 when the UI stopped collecting at the moment an effect arrived. A
  handed-back effect is now the first one the next collector gets.

### Changed

- **An event handler now names the event type of its router: `EventHandler<E, RE, S, F>`.** `RE` is the
  type the screen's router routes, and `E` is one of its events. **This is a breaking change.** In an app
  that gives each screen a handler interface, one line per screen changes:
  `interface TaskListHandler<E : TaskListEvent> : EventHandler<E, TaskListEvent, TaskListUiState, TaskListEffect>`.
  The compiler now rejects what could only fail at run time before: an event handler under the handler
  interfaces of two screens, a router given the event handlers of another screen, and an event handler
  that dispatches another screen's event.

- **`ScreenStore` is replaced by two types, and `handle` takes both.** `UiStateStore<S>` holds the state:
  `current`, `update`, `updateOptimistically`, and `flow` where `ScreenStore` had `state`.
  `EventForwarder<E, F>` sends things out: `emit` for an effect and `dispatch` for another event of the
  screen. **This is a breaking change.** An event handler is now
  `handle(event, state: UiStateStore<S>, forwarder: EventForwarder<RE, F>)`, and an error handler is
  `handle(event, error, state, forwarder)`, so a lambda error handler takes four parameters. In a handler,
  `store.update` becomes `state.update`, `store.current` becomes `state.current`, `store.emit` becomes
  `forwarder.emit` and `store.dispatch` becomes `forwarder.dispatch`.

- **`UiStateStore` has no public constructor.** A test no longer creates a store and calls `handle`
  itself: test an event handler, and an error handler, with `runEventHandlerTest`.

- **`runEventHandlerTest` takes the event handlers of one screen**, and `dispatch` in its block accepts
  every event of that screen. An event whose handler is not in the test now compiles and throws
  "No handler registered for …", as in the app. Its `errorHandler` parameter is the screen's
  `ErrorHandler<E, S, F>`.

- **`eventus-ksp` no longer fails the build for an event handler that implements `EventHandler` directly
  when a Koin module or Metro bindings are requested.** The handler names the event type of its router,
  so the compiler checks what a router can be given. A view model that takes the event handlers of a
  handler interface is still checked: an event whose only event handler is outside that interface fails
  the build.

- **`eventus-ksp` tells the event handlers of one view model from those of another by the event type
  each handler names**, no longer by their state and effect types. Two screens with the same state and
  effect types are no longer mixed up.

- **`eventus-koin` and `eventus-metro` are now one artifact, `eventus-annotations`.** It holds both
  annotations, `@EventusKoinModule` and `@ContributesEventHandlers`, in the packages they had. Replace
  the dependency line; no import changes. The two old artifacts get no further versions.

- **The docs and both samples let a text field hold its own text**, in a `TextFieldState`, as Android's
  guide asks. The screen's state no longer drives a text field. A form sends nothing while the user types:
  its Save event carries the text, and the handler records what it refuses as typed errors that the screen
  shows until the text is fixed. A search box sends what the user typed, as the debouncing recipe shows,
  including text the field restored after the app was killed.

- **Both sample apps run in a browser**, on Wasm and on JavaScript, next to Android, iOS and desktop.

- **`eventus-ksp` fails the build for a type inside a sealed event type that is neither sealed nor
  final**: an interface, an abstract class or an open class. The events below such a type were never
  checked for a handler. **This can fail a build that passed before.** Make the type `sealed`, or final
  if it is an event itself.

## 1.0.0-rc03 (2026-11-26)

### Added

- **An event handler can dispatch another event.** `store.dispatch(OnCartRefresh)` hands an event of
  the same screen to the router, from an event handler or from the screen's `ErrorHandler`. The event is
  handled like any other: by its own event handler, under its own dispatch strategy, with its own
  reports. `dispatch` returns the `Job` that handles the event, so `store.dispatch(…).join()` waits
  for it. See [dispatching an event from a handler](docs/dispatching-an-event-from-a-handler.md).

- **Effects in the router's reports.** A router with an `observer` now reports each effect at the
  moment it is emitted, with the event it came from: `#3 OnSaveClick emitted Close`. That includes
  an effect the screen's `ErrorHandler` emits for a failed event. The UI still gets every effect.
  See [logging events](docs/logging-events.md).

- **`eventus-test`, a new artifact for testing event handlers.** One function,
  `runEventHandlerTest`, runs one event handler or several through a router inside a coroutine test.
  In its block a test dispatches events with `dispatch`, moves the clock with `advanceBy`, waits for
  work on another thread with `awaitIdle`, and reads `state`, `states`, `effects`, `reports` and `failures`.
  A failure the test never reads fails the test, and a test that runs out of time names the events
  still being handled. It depends on `kotlinx-coroutines-test` only and works beside any other
  testing tool. See [testing](docs/testing.md).

- **A build error for an event handler that Metro would leave out.** With
  `@ContributesEventHandlers`, a handler that implements `EventHandler` directly, and not the
  annotated interface of its screen, now fails the build. Before, the build passed and the screen
  threw when that event was sent.

### Changed

- **`ErrorHandler.handle` is a suspending function.** An error handler can now wait, for example for
  an event it dispatched: `store.dispatch(OnSignOut).join()`. A class that implements `ErrorHandler` must add
  `suspend` to its `handle`; an error handler written as a lambda needs no change. The error handler
  runs in the coroutine of the event that failed, so that event stays active until it returns. An
  error handler that throws fails in the router's scope as an uncaught error.

- `RouterTrace` has a new report, `EffectEmitted`. A `when` that lists every report and has no
  `else` no longer compiles until it lists the new one. A one-line observer, such as
  `observer = { println(it) }`, needs no change.

## 1.0.0-rc02 (2026-11-23)

### Added

- **Metro support.** `eventus-ksp` generates the Metro bindings of a screen's event handlers from
  one annotation on the screen's handler interface, `@ContributesEventHandlers(AppScope::class)`.
  The view model injects `Set<TaskListHandler<*>>`, and the event handler classes take no
  annotation. It works in multiplatform modules and in modules with a single platform, and across
  Gradle modules. Written for and tested with Metro 1.6.0. See [checking and wiring event handlers
  at build time](docs/checking-and-wiring-event-handlers-at-build-time.md#generating-the-metro-bindings).
- `eventus-metro`: a new artifact that holds that annotation and nothing else.
- **A build-time check of a view model's event type.** `eventus-ksp` now fails the build when a class
  that implements `EventRouter` routes a wider type than it can handle: for example, a view model
  that routes a whole feature's event type while other view models handle parts of it. Before, such
  a view model threw when it was sent one of those events. See [several view models in one
  feature](docs/key-concepts.md#several-view-models-in-one-feature).

## 1.0.0-rc01 (2026-11-22)

The first release. It is a release candidate: the API is meant to stay as it is, and this version
is for trying it in real apps before 1.0.0.

### What the library does

- **Routes each UI event of a screen to its own event handler class.** A view model implements
  `EventRouter` by delegation and extends nothing from the library.
- **Keeps the screen's state and effects in one store**, which the router creates and passes to
  every event handler. State is one immutable value in a `StateFlow`. Each effect is delivered once.
- **Decides what happens when events overlap, with a dispatch strategy for each event handler.**
  Four are ready-made: `Concurrent`, `Latest`, `Sequential` and `DropIfAlreadyRunning`. Each of the
  last three names the events it looks at: the handler's own event, a type that several events
  share, or a type and a key for each item of a list. A strategy can also be a function of your own.
- **Sends every failure of an event handler to one `ErrorHandler`** for the screen.
- **Updates the state optimistically in one call**, and puts it back if the work fails.
- **Reports what it does with each event** to an optional `RouterObserver`: what ran, what was
  ignored, what was replaced and how each run ended. One line of code gives a log.
- **Lives as long as the scope it is given.** In a view model, a rotation does not interrupt a
  running event.

### The artifacts

- `eventus`: the library. It depends on `kotlinx.coroutines` and `atomicfu`.
- `eventus-ksp`: an optional symbol processor. It fails the build when an event has no handler class or
  more than one, and it can generate the Koin module of a module's handlers.
- `eventus-koin`: the annotation that asks `eventus-ksp` for that Koin module.
- `eventus-compose`: optional helpers for a Compose UI. `collectEffects` performs a router's effects
  while the screen is started, and `notifyVisibility` tells the router when the screen is visible.

### Requirements

- Kotlin 2.4.21 or newer.
- Targets: `android` (minSdk 24), `jvm`, `iosArm64`, `iosSimulatorArm64`, `iosX64`, `js` and `wasmJs`.
  `eventus-compose` has all of them except `iosX64`.

### For AI agents

The [guide for AI agents](AGENT-USAGE.md) is one file with what an agent needs to use the library, and
skills it can save.
