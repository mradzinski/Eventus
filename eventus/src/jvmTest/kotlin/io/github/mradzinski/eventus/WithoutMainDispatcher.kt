package io.github.mradzinski.eventus

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess
import kotlinx.coroutines.cancel

private const val HANDLER_TIMEOUT_SECONDS = 10L

/**
 * A small app with a router in [routerScope]. [RouterScopeWithoutMainDispatcherTest] runs it in a Java
 * process of its own, on a class path that has no main dispatcher: the tests' own class path has the one
 * of `kotlinx-coroutines-test`, so a test cannot see what an app without one gets.
 */
fun main() {
    val handled = CountDownLatch(1)
    val scope = routerScope()

    val router = EventRouter<TestEvent, TestState, TestEffect>(
        scope = scope,
        initialState = TestState(),
        handlers = listOf(CountsDownHandler(handled)),
    )

    router.onEvent(Tick)

    val ran = handled.await(HANDLER_TIMEOUT_SECONDS, TimeUnit.SECONDS)

    scope.cancel()

    println(if (ran) "handled" else "not handled")

    exitProcess(if (ran) 0 else 1)
}

private class CountsDownHandler(private val handled: CountDownLatch) :
    EventHandler<Tick, TestEvent, TestState, TestEffect> {

    override val eventType = Tick::class

    override suspend fun handle(
        event: Tick,
        state: TestStore,
        forwarder: TestForwarder,
    ) {
        println("ran on ${Thread.currentThread().name}")
        handled.countDown()
    }
}
