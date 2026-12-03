package io.github.mradzinski.eventus.sample.data

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.github.mradzinski.eventus.sample.domain.ServerStatus
import io.github.mradzinski.eventus.sample.domain.ServerUnavailableException
import io.github.mradzinski.eventus.sample.domain.Task
import io.github.mradzinski.eventus.sample.domain.TaskNotFoundException
import io.github.mradzinski.eventus.sample.domain.TaskRepository
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Keeps the tasks in memory and behaves like an app in front of a slow server.
 *
 * It holds two copies. [server] is what the server has: a call reaches it after [latency], and not at
 * all while the server is down. [tasks] is what the app shows, and the only copy anyone observes.
 * Most calls change both once the server has answered. [setDone], [delete] and [restore] are different:
 * they change what the app shows first, so the change appears the moment it is made, and take it back if
 * the server refuses. When it accepts, they change what the app shows once more, because a [refresh]
 * that was under way meanwhile may have put its older copy there.
 */
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
@Inject
class InMemoryTaskRepository(private val serverStatus: ServerStatus, private val latency: Duration = DEFAULT_LATENCY) :
    TaskRepository {

    private val tasks = MutableStateFlow(SAMPLE_TASKS)

    /** What the server has. Only touched from the main thread, like everything in this sample. */
    private var server: List<Task> = SAMPLE_TASKS

    /** The last id given out. It only grows, so a new task never takes the id of a deleted one. */
    private var lastId: Long = SAMPLE_TASKS.maxOf { it.id }

    override fun observeTasks(): Flow<List<Task>> = tasks

    override suspend fun refresh() {
        reachServer()

        tasks.value = server
    }

    override suspend fun task(id: Long): Task {
        reachServer()

        return server.firstOrNull { it.id == id } ?: throw TaskNotFoundException(id)
    }

    override suspend fun save(
        id: Long?,
        title: String,
        notes: String,
    ): Task {
        reachServer()

        val existing = server.firstOrNull { it.id == id }

        val saved = Task(
            id = id ?: nextId(),
            title = title,
            notes = notes,
            done = existing?.done ?: false,
        )

        server = server.withSaved(saved)
        tasks.update { it.withSaved(saved) }

        return saved
    }

    override suspend fun setDone(id: Long, done: Boolean) {
        // Shown at once: everyone observing the tasks sees the tick before the server has heard of it.
        tasks.update { it.withDone(id, done) }

        try {
            reachServer()
        } catch (error: ServerUnavailableException) {
            // The server never got it. Show what the server has, which is also right when several
            // changes to the same task were waiting.
            val confirmed = server.firstOrNull { it.id == id }?.done ?: !done

            tasks.update { it.withDone(id, confirmed) }

            throw error
        }

        server = server.withDone(id, done)

        // A refresh that began before this call may have ended in between and shown its older copy.
        tasks.update { it.withDone(id, done) }
    }

    override suspend fun delete(id: Long): Task {
        val deleted = tasks.value.firstOrNull { it.id == id } ?: throw TaskNotFoundException(id)

        // Gone at once: the row leaves the list before the server has heard of it.
        tasks.update { current -> current.filterNot { it.id == id } }

        try {
            reachServer()
        } catch (error: ServerUnavailableException) {
            // The server never got it. Show what the server has, which is also right when several
            // changes to the same task were waiting.
            val confirmed = server.firstOrNull { it.id == id }

            if (confirmed != null) {
                tasks.update { it.withRestored(confirmed) }
            }

            throw error
        }

        server = server.filterNot { it.id == id }

        // A refresh that began before this call may have ended in between and shown its older copy.
        tasks.update { current -> current.filterNot { it.id == id } }

        return deleted
    }

    override suspend fun restore(task: Task) {
        // Back at once, in its old place: the list is in id order.
        tasks.update { it.withRestored(task) }

        try {
            reachServer()
        } catch (error: ServerUnavailableException) {
            // The server never got it. Show what the server has.
            val confirmed = server.firstOrNull { it.id == task.id }

            tasks.update { current ->
                if (confirmed == null) {
                    current.filterNot { it.id == task.id }
                } else {
                    current.withRestored(confirmed)
                }
            }

            throw error
        }

        server = server.withRestored(task)

        // A refresh that began before this call may have ended in between and shown its older copy.
        tasks.update { it.withRestored(task) }
    }

    private suspend fun reachServer() {
        delay(latency)

        if (!serverStatus.available.value) throw ServerUnavailableException()
    }

    private fun nextId(): Long = ++lastId

    private companion object {

        val DEFAULT_LATENCY = 600.milliseconds

        val SAMPLE_TASKS = listOf(
            Task(id = 1L, title = "Book the dentist", notes = "Ask for a morning slot.", done = false),
            Task(id = 2L, title = "Renew the passport", notes = "It expires in March.", done = false),
            Task(id = 3L, title = "Water the plants", notes = "", done = true),
            Task(id = 4L, title = "Plan the team offsite", notes = "Three options by Friday.", done = false),
        )
    }
}

/** This list with [saved] in the place of the task it replaces, or at the end when it is new. */
private fun List<Task>.withSaved(saved: Task): List<Task> {
    val index = indexOfFirst { it.id == saved.id }

    if (index < 0) return this + saved

    return toMutableList().apply { this[index] = saved }
}

/** This list with [task] before the first task with a larger id, or in the place of the same id. */
private fun List<Task>.withRestored(task: Task): List<Task> {
    val same = indexOfFirst { it.id == task.id }

    if (same >= 0) return toMutableList().apply { this[same] = task }

    val larger = indexOfFirst { it.id > task.id }

    if (larger < 0) return this + task

    return toMutableList().apply { add(larger, task) }
}

private fun List<Task>.withDone(id: Long, done: Boolean): List<Task> = map { task ->
    if (task.id == id) {
        task.copy(done = done)
    } else {
        task
    }
}
