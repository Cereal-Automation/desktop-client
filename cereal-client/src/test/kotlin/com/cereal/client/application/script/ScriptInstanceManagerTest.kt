package com.cereal.client.application.script

import com.cereal.client.application.task.TaskManager
import com.cereal.client.domain.model.ScopeLinker
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryTasksRepository
import fixtures.aScriptInstance
import fixtures.aScriptPackageInstance
import fixtures.aTask
import io.mockk.coEvery
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ScriptInstanceManagerTest {
    private val taskManager = mockk<TaskManager>(relaxed = true)
    private val scopeLinker = mockk<ScopeLinker>(relaxed = true)
    private val tasksRepository = InMemoryTasksRepository()
    private val scriptInstances = InMemoryScriptInstanceRepository()
    private val manager = ScriptInstanceManager(taskManager, tasksRepository, scriptInstances, scopeLinker)

    @Test
    fun `reloadScriptInstance leaves nothing on the old script version`() =
        runTest {
            val setup = aScriptPackageInstance("setup", "com.a")
            scriptInstances.seed(listOf(setup))
            val started = aTask("started", aScriptInstance(setup), running = false)
            val neverStarted = started.copy(id = "never-started", statusHistory = emptyList())
            tasksRepository.addAllTasks(listOf(started, neverStarted))
            coEvery { taskManager.stopTasksForUpdate(setup) } returns setOf("started")

            assertEquals(setOf("started"), manager.reloadScriptInstance(setup))

            coVerifyOrder {
                taskManager.stopTasksForUpdate(setup)
                scopeLinker.closeScopes(started)
                scopeLinker.closeScopes(neverStarted)
                taskManager.restoreTasks(setup)
            }
            // A started task is stored and replaced by the restore; one that never started has to be created again.
            assertNotNull(tasksRepository.getTask("started"))
            assertNull(tasksRepository.getTask("never-started"))
        }
}
