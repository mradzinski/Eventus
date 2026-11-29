# Migrating a view model gradually

A view model written before Eventus usually keeps a `MutableStateFlow` and has one public function
for each thing the UI can do. You do not have to turn all of those functions into events at once.
Move one function at a time, and let the functions you have not moved yet change the state through
`updateState`.

`updateState` exists for that migration and for nothing else. New logic is an event with an event
handler.

## Contents

- [Starting with the router](#starting-with-the-router)
- [Moving one function](#moving-one-function)
- [What a change through `updateState` does not get](#what-a-change-through-updatestate-does-not-get)
- [What you can rely on](#what-you-can-rely-on)

## Starting with the router

Make the view model an `EventRouter` first, with the handler interface of its screen and no event
handlers yet. The state moves from the view model's own `MutableStateFlow` to the router, and every
function that changed it now calls `updateState`:

```kotlin
class ProfileViewModel(
    private val profiles: ProfileRepository,
    handlers: Collection<ProfileHandler<*>>,
    scope: CoroutineScope = routerScope(),
) : ViewModel(scope),
    EventRouter<ProfileEvent, ProfileUiState, ProfileEffect> by EventRouter(
        scope = scope,
        initialState = ProfileUiState(),
        handlers = handlers,
    ) {

    // Not moved yet: still a function of the view model.
    fun onNameChange(name: String) {
        updateState { it.copy(name = name) }
    }

    // Not moved yet either.
    fun onSaveClick() {
        viewModelScope.launch {
            updateState { it.copy(saving = true) }
            profiles.save(state.value.name)
            updateState { it.copy(saving = false) }
        }
    }
}
```

The UI is unchanged: it still reads `state` and calls the same functions.

## Moving one function

Turn a function into an event and an event handler, then delete the function. The event handler and
the functions that are left change the same state:

```kotlin
class OnSaveClickHandler(
    private val profiles: ProfileRepository,
) : ProfileHandler<ProfileEvent.OnSaveClick> {

    override val eventType = ProfileEvent.OnSaveClick::class
    override val strategy = DispatchStrategy.DropIfAlreadyRunning<ProfileEvent.OnSaveClick>()

    override suspend fun handle(
        event: ProfileEvent.OnSaveClick,
        state: UiStateStore<ProfileUiState>,
        forwarder: EventForwarder<ProfileEvent, ProfileEffect>,
    ) {
        state.update { it.copy(saving = true) }

        try {
            profiles.save(state.current.name)
        } finally {
            state.update { it.copy(saving = false) }
        }
    }
}
```

The UI now sends `onEvent(ProfileEvent.OnSaveClick)` where it called `onSaveClick()`. Repeat for the
next function. When the last one is gone, the view model has no body and nothing calls `updateState`.

## What a change through `updateState` does not get

A change made with `updateState` is not an event, so the router does none of its work for it:

- **No dispatch strategy.** Two calls run as the view model's own code runs them.
- **No error handler.** A failure in the function is the function's to catch.
- **No report.** A [`RouterObserver`](logging-events.md) is told nothing.
- **No test helper.** `runEventHandlerTest` tests event handlers. A function of the view model is
  tested through the view model.

Those are the reasons to finish the migration.

> [!TIP]
> **Do:** write anything new as an event with an event handler, also while old functions remain.
>
> ```kotlin
> data object OnDeleteClick : ProfileEvent
>
> class OnDeleteClickHandler(/* … */) : ProfileHandler<ProfileEvent.OnDeleteClick> { /* … */ }
> ```

> [!CAUTION]
> **Don't:** add a function that calls `updateState` to a view model.
>
> ```kotlin
> fun onDeleteClick() {
>     updateState { it.copy(deleting = true) }
> }
> ```

## What you can rely on

- **It is not among the functions the UI sees.** Inside the class that implements `EventRouter` it
  is called as `updateState { }`. From the UI, or any other code that holds the view model,
  `viewModel.updateState { }` does not compile. It is also left out of the framework that Swift sees.
- **It changes the state the event handlers share.** An event handler that runs afterward reads the
  new value, and the UI gets it from `state`.
- **It is atomic and safe to call from any thread**, like `update` in an event handler. The function
  you pass may run more than once, so it only computes the new state.

---

[Back to the README](../README.md#documentation)
