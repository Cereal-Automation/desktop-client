package com.cereal.client.presentation.tasks

import com.cereal.client.application.interactor.task.ObserveTasksInteractor
import com.cereal.client.application.interactor.task.UserInteractionDismissedInteractor
import com.cereal.client.presentation.error.ErrorResolver
import fixtures.TasksScreenWorld
import fixtures.running
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The app-wide holder of pending interactions: it follows the tasks on its own, no Tasks screen needed. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserInteractionsViewModelTest {
    private val world = TasksScreenWorld(StandardTestDispatcher())

    private fun viewModel() =
        UserInteractionsViewModel(
            world.dispatcherProvider,
            ObserveTasksInteractor(world.tasksRepository),
            UserInteractionDismissedInteractor(world.tasksRepository),
            ErrorResolver(),
        )

    private fun settle() = world.dispatcher.scheduler.advanceUntilIdle()

    @Test
    fun `lists a waiting task's interaction and drops it once finished`() =
        runTest {
            world.setup("setup", null, running(), running())
            world.awaitUserInput("setup-task-2")
            val viewModel = viewModel().also { settle() }

            assertEquals(listOf("setup-task-2"), viewModel.userInteractions.value.map { it.id.id })
            assertEquals(
                2,
                viewModel.userInteractions.value
                    .single()
                    .taskNumber,
            )

            viewModel.finishUserInteraction("setup-task-2")
            settle()

            assertTrue(viewModel.userInteractions.value.isEmpty())
        }

    @Test
    fun `each review bumps that task's request count`() {
        val viewModel = viewModel()

        viewModel.reviewConfirmation("t1")
        viewModel.reviewConfirmation("t1")

        assertEquals(2, viewModel.confirmationReviews["t1"])
    }
}
