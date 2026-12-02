package io.github.mradzinski.eventus.sample.testing

import io.github.mradzinski.eventus.sample.domain.Task
import io.github.mradzinski.eventus.sample.domain.TaskException
import io.github.mradzinski.eventus.sample.domain.TaskNotFoundException
import io.github.mradzinski.eventus.sample.domain.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A repository a test fills by hand. Set [failure] to make every call to the "server" throw it. */
class FakeTaskRepository(initial: List<Task> = emptyList()) : TaskRepository {

    val tasks = MutableStateFlow(initial)

    var failure: TaskException? = null

    var refreshCount = 0
        private set

    override fun observeTasks(): Flow<List<Task>> = tasks

    override suspend fun refresh() {
        failIfAsked()

        refreshCount++
    }

    override suspend fun task(id: Long): Task {
        failIfAsked()

        return tasks.value.firstOrNull { it.id == id } ?: throw TaskNotFoundException(id)
    }

    override suspend fun save(
        id: Long?,
        title: String,
        notes: String,
    ): Task {
        failIfAsked()

        val saved = Task(
            id = id ?: (tasks.value.size + 1L),
            title = title,
            notes = notes,
            done = false,
        )

        tasks.update { current -> current.filterNot { it.id == saved.id } + saved }

        return saved
    }

    override suspend fun setDone(id: Long, done: Boolean) {
        failIfAsked()

        tasks.update { current ->
            current.map { task ->
                if (task.id == id) {
                    task.copy(done = done)
                } else {
                    task
                }
            }
        }
    }

    override suspend fun delete(id: Long): Task {
        failIfAsked()

        val deleted = tasks.value.firstOrNull { it.id == id } ?: throw TaskNotFoundException(id)

        tasks.update { current -> current.filterNot { it.id == id } }

        return deleted
    }

    override suspend fun restore(task: Task) {
        failIfAsked()

        tasks.update { current ->
            val index = current.indexOfFirst { it.id > task.id }

            if (index < 0) {
                current + task
            } else {
                current.toMutableList().apply { add(index, task) }
            }
        }
    }

    private fun failIfAsked() {
        failure?.let { throw it }
    }
}

fun task(
    id: Long,
    title: String = "Task $id",
    notes: String = "",
    done: Boolean = false,
): Task = Task(id = id, title = title, notes = notes, done = done)
