package com.cereal.client.presentation.tasks

import com.cereal.client.domain.model.task.TaskStatus
import fixtures.TasksScreenWorld
import fixtures.errored
import fixtures.idle
import fixtures.running
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.test.assertIs

/** The Tasks screen's view settings survive leaving and re-entering it, plus Stop all and Restart failed feedback. */
@OptIn(ExperimentalCoroutinesApi::class)
class TasksScreenSessionViewModelTest {
    private val world = TasksScreenWorld(StandardTestDispatcher())

    private fun settle() = world.dispatcher.scheduler.advanceUntilIdle()

    private fun TasksViewModel.filled() = assertIs<TaskViewState.ListState.Filled>(listState.value)

    @Test
    fun `filters, search, collapsed setups and the selected task come back on the next visit`() =
        runTest {
            val work = world.group("Work")
            world.setup("alpha", null, running(), idle(), name = "Alpha")
            world.setup("beta", work, running(), name = "Beta")
            val session = TasksScreenSession()
            val first = world.viewModel(session).also { settle() }

            first.onStatusFilterSelected(TaskFilter.RUNNING)
            first.onGroupFilterSelected(work.id)
            first.onNameQueryChanged("bet")
            first.onSetupExpandToggled("alpha")
            first.onTaskClicked(world.tasksRepository.getTask("beta-task-1")!!)
            first.dispose()

            val second = world.viewModel(session).also { settle() }
            val state = second.filled()

            assertEquals(TaskFilter.RUNNING, state.chips.single { it.active }.filter)
            assertEquals(work.id, state.groupFilter?.selectedGroupId)
            assertEquals("bet", second.nameQuery.value)
            assertEquals("beta-task-1", second.selectedTask.value?.id)
            assertTrue("alpha" in session.collapsedSetupIds.value)
            second.dispose()
        }

    @Test
    fun `a fresh session starts unfiltered`() =
        runTest {
            world.setup("alpha", null, running(), name = "Alpha")
            val viewModel = world.viewModel().also { settle() }

            assertEquals(
                TaskFilter.ALL,
                viewModel
                    .filled()
                    .chips
                    .single { it.active }
                    .filter,
            )
            assertEquals("", viewModel.nameQuery.value)
            assertNull(viewModel.selectedTask.value)
            viewModel.dispose()
        }

    @Test
    fun `stop all asks first when more than one task runs`() =
        runTest {
            val setup = world.setup("multi", null, running(), running(), name = "Multi")
            val viewModel = world.viewModel().also { settle() }

            viewModel.stopAllTasks(setup.id)

            val dialog = assertIs<TaskViewState.DialogState.ConfirmStopAll>(viewModel.dialogState.value)
            assertEquals(2, dialog.runningCount)
            viewModel.dispose()
        }

    @Test
    fun `stop all with one running task stops without asking`() =
        runTest {
            val setup = world.setup("one", null, running(), idle(), name = "One")
            val viewModel = world.viewModel().also { settle() }

            viewModel.stopAllTasks(setup.id)

            assertIs<TaskViewState.DialogState.Hidden>(viewModel.dialogState.value)
            viewModel.dispose()
        }

    @Test
    fun `restart failed reports how many tasks it restarted`() =
        runTest {
            val setup = world.setup("failing", null, errored(), errored(), idle(), name = "Failing")
            val viewModel = world.viewModel().also { settle() }

            viewModel.onSetupMenuOptionSelected(setup.id, SetupMenuOption.RESTART_FAILED)
            settle()

            assertEquals(2, viewModel.restartedFailedCount.value)
            viewModel.onRestartFeedbackShown()
            assertNull(viewModel.restartedFailedCount.value)
            assertTrue(
                world.tasksRepository
                    .getTask("failing-task-1")!!
                    .statusHistory
                    .any { it is TaskStatus.Running },
            )
            viewModel.dispose()
        }
}
