package com.cereal.client.application.interactor.script

import com.cereal.client.application.exception.CerealException
import com.cereal.client.application.exception.ClientUpdateRequiredException
import com.cereal.client.application.script.ScriptManager
import com.cereal.client.application.task.TaskManager
import com.cereal.client.domain.model.script.Release
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryTasksRepository
import fixtures.aScriptInstance
import fixtures.aScriptPackage
import fixtures.aScriptPackageInstance
import fixtures.aScriptPackageRequiring
import fixtures.aTask
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class UpdateScriptInteractorTest {
    private val release = Release(versionName = "1.0.2", versionCode = 2, releaseNotes = null)
    private val scriptRepository = InMemoryScriptRepository().apply { seed(listOf(aScriptPackage("com.a"))) }
    private val tasksRepository = InMemoryTasksRepository()
    private val scriptManager = mockk<ScriptManager>(relaxed = true)
    private val taskManager = mockk<TaskManager>(relaxed = true)
    private val interactor = UpdateScriptInteractor(scriptRepository, scriptManager, tasksRepository, taskManager)

    private fun updateStops(vararg taskIds: String) {
        coEvery { scriptManager.updateScript(any(), any()) } returns taskIds.toSet()
    }

    @Test
    fun `run should restart only the tasks the update stopped when restart is on`() =
        runTest {
            // t2 was running when the update was asked for, but finished before the download did.
            tasksRepository.addAllTasks(listOf(aTask("t1", "com.a", running = false), aTask("t2", "com.a", running = false)))
            updateStops("t1")

            val result = interactor.run(UpdateScriptInteractor.Params("com.a", release, restartTasks = true))

            coVerify(exactly = 1) { scriptManager.updateScript(any(), release) }
            coVerify(exactly = 1) { taskManager.startTask("t1", any()) }
            coVerify(exactly = 0) { taskManager.startTask("t2", any()) }
            assertEquals(UpdateScriptInteractor.Result(stoppedTasks = 1, notRestartedTasks = 0), result)
        }

    @Test
    fun `run should leave the stopped tasks stopped when restart is off`() =
        runTest {
            tasksRepository.addTask(aTask("t1", "com.a", running = false))
            updateStops("t1")

            val result = interactor.run(UpdateScriptInteractor.Params("com.a", release, restartTasks = false))

            coVerify(exactly = 1) { scriptManager.updateScript(any(), release) }
            coVerify(exactly = 0) { taskManager.startTask(any(), any()) }
            assertEquals(1, result.notRestartedTasks)
            assertEquals(0, result.restartedTasks)
        }

    @Test
    fun `run should keep a task stopped with the reason when it can't start on the new version`() =
        runTest {
            tasksRepository.addAllTasks(listOf(aTask("ok", "com.a", running = false), aTask("full", "com.a", running = false)))
            updateStops("full", "ok")
            coEvery { taskManager.startTask("full", any()) } throws CerealException("You can run at most 1 tasks at the same time.")

            val result = interactor.run(UpdateScriptInteractor.Params("com.a", release, restartTasks = true))

            assertEquals(UpdateScriptInteractor.Result(stoppedTasks = 2, notRestartedTasks = 1), result)
            val status = tasksRepository.getTask("full")?.status
            assertTrue(status is TaskStatus.Idle && status.message.orEmpty().startsWith("Not restarted after the script update.")) {
                "Expected the reason on the task, was $status"
            }
        }

    @Test
    fun `run should still restart the other tasks when one fails unexpectedly`() =
        runTest {
            tasksRepository.addAllTasks(listOf(aTask("broken", "com.a", running = false), aTask("ok", "com.a", running = false)))
            updateStops("broken", "ok")
            coEvery { taskManager.startTask("broken", any()) } throws IllegalStateException("script bug")

            val result = interactor.run(UpdateScriptInteractor.Params("com.a", release, restartTasks = true))

            coVerify(exactly = 1) { taskManager.startTask("ok", any()) }
            assertEquals(UpdateScriptInteractor.Result(stoppedTasks = 2, notRestartedTasks = 1), result)
        }

    @Test
    fun `run should not start a task whose setup no longer fits the new version`() =
        runTest {
            // The setup lacks a value for a field the script needs.
            val setup = aScriptPackageInstance("pkg-needs", "com.a").copy(definition = aScriptPackageRequiring("com.a", "Product URL"))
            tasksRepository.addTask(aTask("needs", aScriptInstance(setup), running = false))
            updateStops("needs")

            val result = interactor.run(UpdateScriptInteractor.Params("com.a", release, restartTasks = true))

            coVerify(exactly = 0) { taskManager.startTask("needs", any()) }
            assertEquals(1, result.notRestartedTasks)
            assertTrue(tasksRepository.getTask("needs")?.status is TaskStatus.Idle)
        }

    @Test
    fun `run should throw when the script is no longer installed`() =
        runTest {
            assertThrows<CerealException> {
                interactor.run(UpdateScriptInteractor.Params("com.gone", release, restartTasks = true))
            }
            coVerify(exactly = 0) { scriptManager.updateScript(any(), any()) }
        }

    @Test
    fun `run should not touch the tasks when the update fails`() =
        runTest {
            tasksRepository.addTask(aTask("t1", "com.a", running = true))
            coEvery { scriptManager.updateScript(any(), any()) } throws ClientUpdateRequiredException("9.0.0")

            assertThrows<CerealException> {
                interactor.run(UpdateScriptInteractor.Params("com.a", release, restartTasks = true))
            }
            coVerify(exactly = 0) { taskManager.startTask(any(), any()) }
        }
}
