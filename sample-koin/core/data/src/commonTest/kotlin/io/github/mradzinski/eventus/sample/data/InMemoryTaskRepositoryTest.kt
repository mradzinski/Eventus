package io.github.mradzinski.eventus.sample.data

import io.github.mradzinski.eventus.sample.domain.ServerUnavailableException
import io.github.mradzinski.eventus.sample.domain.TaskNotFoundException
import io.github.mradzinski.eventus.sample.testing.FakeServerStatus
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class InMemoryTaskRepositoryTest {

    private val serverStatus = FakeServerStatus()
    private val repository = InMemoryTaskRepository(serverStatus)

    @Test
    fun `a task marked as done shows as done before the server has answered`() = runTest {
        launch { repository.setDone(id = FIRST_TASK, done = true) }
        testScheduler.runCurrent()

        shownAsDone(FIRST_TASK) shouldBe true

        testScheduler.advanceUntilIdle()

        shownAsDone(FIRST_TASK) shouldBe true
        repository.task(FIRST_TASK).done shouldBe true
    }

    @Test
    fun `a task marked as done while the server is down goes back and the call fails`() = runTest {
        serverStatus.setAvailable(false)

        launch {
            shouldThrow<ServerUnavailableException> { repository.setDone(id = FIRST_TASK, done = true) }
        }
        testScheduler.runCurrent()

        shownAsDone(FIRST_TASK) shouldBe true

        testScheduler.advanceUntilIdle()

        shownAsDone(FIRST_TASK) shouldBe false
    }

    @Test
    fun `two changes to one task that both fail leave what the server has`() = runTest {
        serverStatus.setAvailable(false)

        launch {
            shouldThrow<ServerUnavailableException> { repository.setDone(id = FIRST_TASK, done = true) }
        }
        launch {
            shouldThrow<ServerUnavailableException> { repository.setDone(id = FIRST_TASK, done = false) }
        }
        testScheduler.advanceUntilIdle()

        shownAsDone(FIRST_TASK) shouldBe false
    }

    @Test
    fun `a saved task keeps its place in the list`() = runTest {
        val before = repository
            .observeTasks()
            .first()

        repository.save(id = FIRST_TASK, title = "Renamed", notes = "")

        val after = repository
            .observeTasks()
            .first()

        after.map { it.id } shouldBe before.map { it.id }
        after.first().title shouldBe "Renamed"
    }

    @Test
    fun `a deleted task leaves the list before the server has answered`() = runTest {
        launch { repository.delete(FIRST_TASK) }
        testScheduler.runCurrent()

        shownIds() shouldBe listOf(2L, 3L, 4L)

        testScheduler.advanceUntilIdle()

        shownIds() shouldBe listOf(2L, 3L, 4L)
        shouldThrow<TaskNotFoundException> { repository.task(FIRST_TASK) }
    }

    @Test
    fun `a task deleted while the server is down comes back in its place and the call fails`() = runTest {
        serverStatus.setAvailable(false)

        launch {
            shouldThrow<ServerUnavailableException> { repository.delete(FIRST_TASK) }
        }
        testScheduler.runCurrent()

        shownIds() shouldBe listOf(2L, 3L, 4L)

        testScheduler.advanceUntilIdle()

        shownIds() shouldBe listOf(1L, 2L, 3L, 4L)
    }

    @Test
    fun `a restored task comes back in its old place`() = runTest {
        val before = repository
            .observeTasks()
            .first()

        val deleted = repository.delete(SECOND_TASK)

        repository.restore(deleted)

        val after = repository
            .observeTasks()
            .first()

        after shouldBe before
    }

    @Test
    fun `a task restored while the server is down goes away again and the call fails`() = runTest {
        val deleted = repository.delete(SECOND_TASK)

        serverStatus.setAvailable(false)

        launch {
            shouldThrow<ServerUnavailableException> { repository.restore(deleted) }
        }
        testScheduler.runCurrent()

        shownIds() shouldBe listOf(1L, 2L, 3L, 4L)

        testScheduler.advanceUntilIdle()

        shownIds() shouldBe listOf(1L, 3L, 4L)
    }

    @Test
    fun `a new task never takes the id of a deleted one`() = runTest {
        repository.delete(LAST_TASK)

        val saved = repository.save(id = null, title = "New", notes = "")

        saved.id shouldBe 5L
    }

    @Test
    fun `a task deleted while a refresh is under way stays deleted`() = runTest {
        launch { repository.refresh() }
        testScheduler.advanceTimeBy(100)
        testScheduler.runCurrent()

        launch { repository.delete(FIRST_TASK) }
        testScheduler.advanceUntilIdle()

        shownIds() shouldBe listOf(2L, 3L, 4L)
    }

    @Test
    fun `a task restored while a refresh is under way stays restored`() = runTest {
        val before = repository
            .observeTasks()
            .first()

        val deleted = repository.delete(SECOND_TASK)

        launch { repository.refresh() }
        testScheduler.advanceTimeBy(100)
        testScheduler.runCurrent()

        launch { repository.restore(deleted) }
        testScheduler.advanceUntilIdle()

        repository
            .observeTasks()
            .first() shouldBe before
    }

    @Test
    fun `a task marked as done while a refresh is under way stays done`() = runTest {
        launch { repository.refresh() }
        testScheduler.advanceTimeBy(100)
        testScheduler.runCurrent()

        launch { repository.setDone(id = FIRST_TASK, done = true) }
        testScheduler.advanceUntilIdle()

        shownAsDone(FIRST_TASK) shouldBe true
    }

    private suspend fun shownIds(): List<Long> = repository
        .observeTasks()
        .first()
        .map { it.id }

    private suspend fun shownAsDone(id: Long): Boolean = repository
        .observeTasks()
        .first()
        .first { it.id == id }
        .done

    private companion object {

        const val FIRST_TASK = 1L
        const val SECOND_TASK = 2L
        const val LAST_TASK = 4L
    }
}
