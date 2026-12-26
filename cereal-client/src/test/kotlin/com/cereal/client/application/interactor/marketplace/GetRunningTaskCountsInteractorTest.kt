package com.cereal.client.application.interactor.marketplace

import com.cereal.client.application.Interactor
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryTasksRepository
import fixtures.aTask
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GetRunningTaskCountsInteractorTest {
    @Test
    fun `emits the number of running tasks per package`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            tasksRepository.addAllTasks(
                listOf(
                    aTask("t1", "com.a", running = true),
                    aTask("t2", "com.a", running = true),
                    aTask("t5", "com.a", running = false),
                    aTask("t3", "com.b", running = false),
                    aTask("t4", "com.c", running = true),
                ),
            )

            val interactor = GetRunningTaskCountsInteractor(tasksRepository)
            val result = interactor.run(Interactor.None()).first()

            assertEquals(mapOf("com.a" to 2, "com.c" to 1), result)
        }

    @Test
    fun `emits an empty map when no tasks are running`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            tasksRepository.addAllTasks(
                listOf(
                    aTask("t1", "com.a", running = false),
                    aTask("t2", "com.b", running = false),
                ),
            )

            val interactor = GetRunningTaskCountsInteractor(tasksRepository)
            val result = interactor.run(Interactor.None()).first()

            assertEquals(emptyMap<String, Int>(), result)
        }
}
