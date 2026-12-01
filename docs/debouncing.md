# Debouncing

To wait until the user has stopped typing, sliding or resizing before doing the expensive part, use
the `Latest` strategy and put a `delay` where the event handler should pause:

```kotlin
class OnSearchChangeHandler(
    private val tasks: TaskRepository,
) : TaskListHandler<OnSearchChange> {

    override val eventType = OnSearchChange::class
    override val strategy = DispatchStrategy.Latest<OnSearchChange>()

    override suspend fun handle(
        event: OnSearchChange,
        state: UiStateStore<TaskListUiState>,
        forwarder: EventForwarder<TaskListEvent, TaskListEffect>,
    ) {
        delay(300.milliseconds)                          // a new keystroke cancels the run here

        val results = tasks.search(event.query)          // only the last keystroke gets this far

        state.update { it.copy(query = event.query, results = results) }
    }
}
```

`Latest` is what makes the `delay` a debounce: each new event cancels the run that is still waiting,
so only the run of the last event reaches the code after the pause. If the search itself is still
under way when the next keystroke arrives, it is cancelled too, so an old result does not replace a
newer one. The router keeps no reference to a cancelled run, so the run and everything it held can
be collected as soon as it has stopped.

A cancelled run is let to end before the next one starts, so what it does on its way out cannot land
on top of what the newer run has written. A run that is waiting in `delay` ends at once, and so does
suspending work that can be cancelled, so the next keystroke's run starts right away.

Cancellation takes effect where the handler is suspended, so this relies on `tasks.search` being
cancellable, as suspending functions from coroutine-based libraries are. Work that cannot be
cancelled also holds the next run back until it is done. If `tasks.search` wraps
something that cannot be cancelled (a callback API, a blocking call), the call runs to its end, and
the old run then goes on and stores its stale result. Check before storing in that case:

```kotlin
val results = tasks.search(event.query)

currentCoroutineContext().ensureActive()   // stops here if a newer event has cancelled this run
state.update { it.copy(query = event.query, results = results) }
```

Two things to get right:

- **Use `Latest`, not the default.** With `Concurrent`, nothing cancels the earlier runs: every
  keystroke searches, just 300 ms late.
- **Let the text field hold its own text.** What the user types must show at once, so it does not
  wait for an event handler. The field keeps its text in a `TextFieldState`, and the screen sends the
  event handler what was typed:

```kotlin
@Composable
fun SearchBox(query: String, onEvent: (TaskListEvent) -> Unit) {
    val search = rememberTextFieldState(initialText = query)

    LaunchedEffect(search) {
        snapshotFlow { search.text.toString() }
            .dropWhile { it == query }   // the state already has the text the field starts with
            .collect { onEvent(TaskListEvent.OnSearchChange(it)) }
    }

    TextField(state = search, lineLimits = TextFieldLineLimits.SingleLine)
}
```

`dropWhile` leaves out the text the field starts with only when the state already has it. A search
the field restored after the app was stopped in the background is not in the new view model's
state, so it is sent.

The screen's state then holds what the results are for, not what the field shows. This is how
[Android's guide to text fields](https://developer.android.com/develop/ui/compose/text/user-input)
asks for it to be done: a `TextFieldState` holds the text, and the screen's state does not drive the
field.

> [!TIP]
> **Do:** give the field its own state, and send what the user typed.
>
> ```kotlin
> val search = rememberTextFieldState()
>
> TextField(state = search)
> ```

> [!CAUTION]
> **Don't:** show the text from the screen's state. Every keystroke then makes a round trip through
> an event handler before the field shows it.
>
> ```kotlin
> TextField(
>     value = state.query,
>     onValueChange = { onEvent(TaskListEvent.OnSearchChange(it)) },
> )
> ```

In a test the wait costs nothing, because the test moves its own clock. Check the state before the
pause and after it:

```kotlin
@Test
fun `it searches after the pause and not before`() = runEventHandlerTest(
    handler = OnSearchChangeHandler(tasks),
    initialState = TaskListUiState(),
) {
    dispatch(OnSearchChange("den"))

    state.results shouldBe emptyList()

    advanceBy(300.milliseconds)

    state.query shouldBe "den"
    state.results shouldBe listOf(dentist)
}
```

See [testing an event handler that waits](testing.md#testing-an-event-handler-that-waits).

For a button that must not act twice, debouncing is the wrong tool: it would make the first tap wait.
Use `DropIfAlreadyRunning`, which runs the first tap at once and ignores the rest until it has
finished.

---

[Back to the README](../README.md#documentation)
