package com.cereal.client.application.task

import com.cereal.client.application.interactor.notification.SendRestartNotificationInteractor
import com.cereal.client.domain.model.exception.InvalidScriptConfigurationException
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryApplicationPreferenceRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryTasksRepository
import fixtures.aScriptInstance
import fixtures.aScriptPackageInstance
import fixtures.aTask
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class TaskResumerTest {
    private val taskManager = mockk<TaskManager>(relaxed = true)
    private val tasksRepository = InMemoryTasksRepository()
    private val preferences = InMemoryApplicationPreferenceRepository()
    private val sendRestartNotification = mockk<SendRestartNotificationInteractor>(relaxed = true)

    private fun setup(
        id: String,
        resume: Boolean,
    ): ScriptPackageInstance = aScriptPackageInstance(id, "com.example.$id").copy(resumeAfterRestart = resume)

    private suspend fun interrupted(vararg setups: ScriptPackageInstance) {
        setups.forEach { tasksRepository.addTask(aTask(it.id, aScriptInstance(it), running = false)) }
        every { taskManager.takeInterruptedTaskIds() } returns setups.map { it.id }.toSet()
    }

    private suspend fun TestScope.resume() =
        TaskResumer(taskManager, tasksRepository, preferences, sendRestartNotification, TestScope(UnconfinedTestDispatcher(testScheduler)))
            .resumeInterruptedTasks()

    private fun verifyNotified(
        resumed: Int,
        needAttention: Int,
        stayedStopped: Int,
    ) = coVerify(exactly = 1) {
        sendRestartNotification(SendRestartNotificationInteractor.Params(resumed, needAttention, stayedStopped), any())
    }

    @Test
    fun `only setups that turned resume on start again`() =
        runTest {
            interrupted(setup("monitor", resume = true), setup("checkout", resume = false))

            resume()

            coVerify(exactly = 1) { taskManager.startTask("monitor", any()) }
            coVerify(exactly = 0) { taskManager.startTask("checkout", any()) }
            verifyNotified(resumed = 1, needAttention = 0, stayedStopped = 1)
        }

    @Test
    fun `nothing starts while the global setting is off`() =
        runTest {
            preferences.setResumeTasksEnabled(false)
            interrupted(setup("monitor", resume = true))

            resume()

            coVerify(exactly = 0) { taskManager.startTask(any(), any()) }
            verifyNotified(resumed = 0, needAttention = 0, stayedStopped = 1)
        }

    @Test
    fun `a task that can't start stays idle with the reason and the others still resume`() =
        runTest {
            interrupted(setup("broken", resume = true), setup("monitor", resume = true))
            coEvery { taskManager.startTask("broken", any()) } throws InvalidScriptConfigurationException()

            resume()

            coVerify(exactly = 1) { taskManager.startTask("monitor", any()) }
            val status = tasksRepository.getTask("broken")!!.status as TaskStatus.Idle
            assertContains(status.message.orEmpty(), "Couldn't resume after a restart.")
            verifyNotified(resumed = 1, needAttention = 1, stayedStopped = 0)
        }

    @Test
    fun `nothing is started or sent when no task was running`() =
        runTest {
            interrupted()

            resume()

            coVerify(exactly = 0) { taskManager.startTask(any(), any()) }
            coVerify(exactly = 0) { sendRestartNotification(any(), any()) }
            assertEquals(emptySet(), taskManager.takeInterruptedTaskIds())
        }
}
