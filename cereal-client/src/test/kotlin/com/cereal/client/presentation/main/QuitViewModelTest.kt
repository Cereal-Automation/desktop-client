package com.cereal.client.presentation.main

import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.interactor.task.CountRunningTasksInteractor
import com.cereal.client.application.interactor.task.StopTasksForQuitInteractor
import com.cereal.client.application.task.TaskManager
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryTasksRepository
import fixtures.aTask
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class QuitViewModelTest {
    private val tasksRepository = InMemoryTasksRepository()
    private val taskManager = mockk<TaskManager>(relaxed = true)

    private fun TestScope.viewModel(): QuitViewModel {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return QuitViewModel(
            scope = this,
            dispatcherProvider = CoroutinesDispatcherProvider(dispatcher, dispatcher, dispatcher),
            countRunningTasksInteractor = CountRunningTasksInteractor(tasksRepository),
            stopTasksForQuitInteractor = StopTasksForQuitInteractor(taskManager),
        )
    }

    @Test
    fun `closing without running tasks exits without asking`() =
        runTest {
            tasksRepository.addTask(aTask("idle", "com.example", running = false))
            val viewModel = viewModel()

            viewModel.onCloseRequest()
            advanceUntilIdle()

            assertNull(viewModel.confirmRunningTasks.value)
            assertTrue(viewModel.readyToExit.value)
        }

    @Test
    fun `closing with running tasks asks, and keeps them running when dismissed`() =
        runTest {
            tasksRepository.addTask(aTask("running", "com.example", running = true))
            val viewModel = viewModel()

            viewModel.onCloseRequest()
            advanceUntilIdle()
            assertEquals(1, viewModel.confirmRunningTasks.value)

            viewModel.onDismiss()
            advanceUntilIdle()

            assertNull(viewModel.confirmRunningTasks.value)
            assertFalse(viewModel.readyToExit.value)
            coVerify(exactly = 0) { taskManager.stopTasksForQuit() }
        }

    @Test
    fun `confirming stops the tasks and then exits`() =
        runTest {
            tasksRepository.addTask(aTask("running", "com.example", running = true))
            val viewModel = viewModel()

            viewModel.onCloseRequest()
            advanceUntilIdle()
            viewModel.onConfirm()
            advanceUntilIdle()

            coVerify(exactly = 1) { taskManager.stopTasksForQuit() }
            assertTrue(viewModel.readyToExit.value)
        }
}
