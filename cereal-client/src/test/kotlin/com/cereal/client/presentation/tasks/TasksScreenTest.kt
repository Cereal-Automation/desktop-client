package com.cereal.client.presentation.tasks

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.cereal.client.application.agent.AI_BROWSER_AGENT_PACKAGE
import com.cereal.client.domain.model.diagnostics.RunTrace
import com.cereal.client.domain.model.proxy.Proxy
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.configuration.ConfigValue
import com.cereal.client.domain.model.task.JobTask
import com.cereal.client.domain.model.task.ScriptPackageGroup
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.domain.provider.FailureReportProvider
import com.cereal.client.domain.repository.DiagnosticsSharingRepository
import com.cereal.client.domain.repository.RunTraceRepository
import com.cereal.client.domain.repository.ScriptInstanceRepository
import com.cereal.client.domain.repository.TasksRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryFailureReportProvider
import com.cereal.client.presentation.group.GroupNameDialog
import fixtures.aScriptInstance
import fixtures.aScriptPackage
import fixtures.aScriptPackageInstance
import fixtures.aScriptPackageRequiring
import kotlinx.coroutines.runBlocking
import org.koin.java.KoinJavaComponent
import testutil.runScreenTest
import testutil.setScreenContent
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime

/** Renders [TasksScreen] on in-memory repositories. */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class, ExperimentalTime::class)
class TasksScreenTest {
    @Test
    fun rendersTasksPaneWithEmptyState() =
        runScreenTest {
            setScreenContent { TasksScreen() }

            // The list state is resolved asynchronously from flows, so wait for it to settle.
            waitUntil { onAllNodesWithText("No task setups yet").fetchSemanticsNodes().isNotEmpty() }

            onAllNodesWithText("Tasks")[0].assertIsDisplayed()
            // Nothing to count yet; the empty state says so.
            onNodeWithText("0 setups", substring = true).assertDoesNotExist()
            onNodeWithText("New group").assertIsDisplayed()
            onAllNodesWithText("New task setup")[0].assertIsDisplayed()
            onNodeWithText("or describe a goal on Home").assertIsDisplayed()
        }

    @Test
    fun enterCreatesAGroupWithATrimmedNameAndABlankNameCannotBeSubmitted() =
        runScreenTest {
            val submitted = mutableListOf<String>()
            setScreenContent { GroupNameDialog(onConfirmClicked = { submitted += it }, onDismissRequest = {}) }

            onNodeWithText("Create").assertIsNotEnabled()
            onNode(hasSetTextAction()).performTextInput("   ")
            onNode(hasSetTextAction()).performImeAction()
            onNodeWithText("Create").assertIsNotEnabled()
            assertEquals(emptyList<String>(), submitted)

            onNode(hasSetTextAction()).performTextInput("Work ")
            onNode(hasSetTextAction()).performImeAction()
            assertEquals(listOf("Work"), submitted)
        }

    /** The action handler's failures must reach the screen's own error dialog. */
    @Test
    fun anInvalidGroupNameShowsWhyItWasRejected() =
        runScreenTest {
            setScreenContent { TasksScreen() }
            onNodeWithText("New group").performClick()
            waitUntil { onAllNodesWithText("Create").fetchSemanticsNodes().isNotEmpty() }

            onNode(hasSetTextAction()).performTextInput("Sneakers/EU")
            onNodeWithText("Create").performClick()

            waitUntil { onAllNodesWithText("Name can only contain", substring = true).fetchSemanticsNodes().isNotEmpty() }
        }

    @Test
    fun aNarrowSetupRowKeepsItsMenuInView() =
        runScreenTest {
            seedOneSetup()
            setScreenContent { Box(Modifier.requiredWidth(400.dp)) { TasksScreen() } }
            waitUntil { onAllNodesWithText("Sold out").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("2 tasks").assertDoesNotExist()
            // The group label's "···" comes first, then the setup's.
            onAllNodesWithContentDescription("More options")[1].assertIsDisplayed()
        }

    @Test
    fun rendersASeededTaskSetupAsASectionWithItsRows() =
        runScreenTest {
            seedOneSetup()

            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Watching stock").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("·  1 setup · 2 tasks").assertIsDisplayed()
            onNodeWithText("DEFAULT · 1").assertIsDisplayed()
            onNodeWithText("Test").assertIsDisplayed()
            onNodeWithText("1 running").assertIsDisplayed()
            onNodeWithText("1 failed").assertIsDisplayed()
            onNodeWithText("Watching stock").assertIsDisplayed()
            onNodeWithText("Sold out").assertIsDisplayed()
            // No bottom Output panel; a task's output lives in the inspector, which is closed until a row is clicked.
            onNodeWithText("Output").assertDoesNotExist()
            onNodeWithText("Task #2").assertDoesNotExist()
        }

    @Test
    fun aSetupMissingARequiredFieldNamesItInAWarning() =
        runScreenTest {
            seedOneSetup(definition = aScriptPackageRequiring("com.example.monitor", "Max price"))

            setScreenContent { TasksScreen() }

            waitUntil { onAllNodesWithContentDescription("Max price", substring = true).fetchSemanticsNodes().isNotEmpty() }
        }

    @Test
    fun aSetupWithAllItsFieldsHasNoWarning() =
        runScreenTest {
            seedOneSetup()

            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Watching stock").fetchSemanticsNodes().isNotEmpty() }

            onAllNodesWithContentDescription("Check these settings", substring = true).assertCountEquals(0)
        }

    @Test
    fun clickingARowOpensTheInspectorAndClickingItAgainClosesIt() =
        runScreenTest {
            seedOneSetup()
            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Sold out").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("Sold out").performClick()
            waitUntil { onAllNodesWithText("Task #2").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("LATEST MESSAGE").assertIsDisplayed()
            onNodeWithText("Restart").assertIsDisplayed()
            onNodeWithText("LOG").assertIsDisplayed()
            onNodeWithText("None yet").assertExists()
            // Task #2 has no proxy or dataset row of its own, so there are no task values to show.
            onNodeWithText("TASK VALUES").assertDoesNotExist()

            onAllNodesWithText("Sold out")[0].performClick()
            waitUntil { onAllNodesWithText("Task #2").fetchSemanticsNodes().isEmpty() }
        }

    @Test
    fun theInspectorShowsATasksOwnValues() =
        runScreenTest {
            seedOneSetup()
            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Watching stock").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("Watching stock").performClick()
            waitUntil { onAllNodesWithText("Task #1").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("TASK VALUES").assertIsDisplayed()
            // Once on the row, once in the inspector.
            assertEquals(2, onAllNodesWithText("proxy: 127.0.0.1:8080").fetchSemanticsNodes().size)
        }

    @Test
    fun inANarrowPaneTheInspectorTakesTheListsPlaceUntilClosed() =
        runScreenTest {
            seedOneSetup()
            setScreenContent { Box(Modifier.requiredWidth(700.dp)) { TasksScreen() } }
            waitUntil { onAllNodesWithText("Sold out").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("Sold out").performClick()
            waitUntil { onAllNodesWithText("Task #2").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Watching stock").assertDoesNotExist()
            assertEquals(700.dp, onNodeWithTag(TASK_INSPECTOR_TEST_TAG).getUnclippedBoundsInRoot().width)

            onNodeWithContentDescription("Close").performClick()
            waitUntil { onAllNodesWithText("Watching stock").fetchSemanticsNodes().isNotEmpty() }
        }

    @Test
    fun closingTheInspectorHidesIt() =
        runScreenTest {
            seedOneSetup()
            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Watching stock").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("Watching stock").performClick()
            waitUntil { onAllNodesWithText("Task #1").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Stop").assertIsDisplayed()

            onNodeWithContentDescription("Close").performClick()
            waitUntil { onAllNodesWithText("Task #1").fetchSemanticsNodes().isEmpty() }
        }

    @Test
    fun clickingAnywhereOnASetupRowCollapsesAndExpandsIt() =
        runScreenTest {
            seedOneSetup()
            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Sold out").fetchSemanticsNodes().isNotEmpty() }

            // The task count is plain text on the row, away from the chevron and the name.
            onNodeWithText("2 tasks").performClick()
            waitUntil { onAllNodesWithText("Sold out").fetchSemanticsNodes().isEmpty() }

            onNodeWithText("2 tasks").performClick()
            waitUntil { onAllNodesWithText("Sold out").fetchSemanticsNodes().isNotEmpty() }
        }

    @Test
    fun aSetupWithOneTaskIsASingleRowThatOpensTheInspector() =
        runScreenTest {
            seedOneSetup(taskCount = 1)
            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Watching stock").fetchSemanticsNodes().isNotEmpty() }

            // No task row: no task number, no setup counts, no chevron.
            onNodeWithText("#1").assertDoesNotExist()
            onNodeWithText("1 task").assertDoesNotExist()
            onNodeWithContentDescription("Collapse").assertDoesNotExist()

            onNodeWithText("Test").performClick()
            waitUntil { onAllNodesWithText("Task #1").fetchSemanticsNodes().isNotEmpty() }
        }

    @Test
    fun theInspectorTakesAThirdOfTheWidthButNoLessThanItsMinimum() {
        assertEquals(500.dp, inspectorWidthWhenScreenIs(1500.dp))
        assertEquals(InspectorMinWidth, inspectorWidthWhenScreenIs(900.dp))
    }

    private fun inspectorWidthWhenScreenIs(screenWidth: Dp): Dp {
        var width = 0.dp
        runScreenTest {
            seedOneSetup()
            setScreenContent { Box(Modifier.requiredWidth(screenWidth)) { TasksScreen() } }
            waitUntil { onAllNodesWithText("Sold out").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("Sold out").performClick()
            waitUntil { onAllNodesWithTag(TASK_INSPECTOR_TEST_TAG).fetchSemanticsNodes().isNotEmpty() }
            width = onNodeWithTag(TASK_INSPECTOR_TEST_TAG).getUnclippedBoundsInRoot().width
        }
        return width
    }

    @Test
    fun aSetupsEditEntryIsDisabledWhileItsTasksRun() =
        runScreenTest {
            seedOneSetup()
            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Watching stock").fetchSemanticsNodes().isNotEmpty() }

            // The group label's "···" comes first, then the setup's.
            onAllNodesWithContentDescription("More options")[1].performClick()
            waitUntil { onAllNodesWithText("Edit").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("Edit").assertIsNotEnabled()
            onNodeWithText("View full configuration").assertIsEnabled()
        }

    @Test
    fun aGroupLabelsMenuOffersNewTaskSetupRenameAndDelete() =
        runScreenTest {
            seedOneSetup()
            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("DEFAULT · 1").fetchSemanticsNodes().isNotEmpty() }

            onAllNodesWithContentDescription("More options")[0].performClick()
            waitUntil { onAllNodesWithText("Rename").fetchSemanticsNodes().isNotEmpty() }

            // The header's button is the first "New task setup"; the menu adds a second.
            assertEquals(2, onAllNodesWithText("New task setup").fetchSemanticsNodes().size)
            onNodeWithText("Delete").assertIsDisplayed()
        }

    @Test
    fun anAgentTasksRecentChecksOfferReportingAWrongResult() =
        runScreenTest {
            val sharing = KoinJavaComponent.get<DiagnosticsSharingRepository>(DiagnosticsSharingRepository::class.java)
            val uploads = KoinJavaComponent.get<FailureReportProvider>(FailureReportProvider::class.java) as InMemoryFailureReportProvider
            seedAgentTaskWithChecks()
            setScreenContent { TasksScreen() }
            waitUntil { onAllNodesWithText("Watching the Jordans").fetchSemanticsNodes().isNotEmpty() }

            onNodeWithText("Watching the Jordans").performClick()
            waitUntil { onAllNodesWithText("RECENT CHECKS").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("In stock").assertExists()
            onNodeWithText("Checkout crashed").assertExists()
            // Only the ok check offers it; the failed one goes out on its own.
            assertEquals(1, onAllNodesWithText("Report wrong result").fetchSemanticsNodes().size)

            onNodeWithText("Report wrong result").performScrollTo().performClick()
            waitUntil { onAllNodesWithTag(REPORT_NOTE_TEST_TAG).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("What should have happened?").assertExists()
            onNodeWithTag(REPORT_NOTE_TEST_TAG).performTextInput("x".repeat(600))
            onNodeWithText("500 / 500").assertExists()
            onNodeWithText("Send report").performClick()

            waitUntil { onAllNodesWithText("Reported").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Report wrong result").assertDoesNotExist()
            val report = uploads.uploads.single()
            assertEquals("flagged", report.outcome)
            assertEquals("x".repeat(500), report.note)

            // Share diagnostics off hides the whole section the next time the task is opened.
            sharing.setEnabled(false)
            onAllNodesWithText("Watching the Jordans")[0].performClick()
            waitUntil { onAllNodesWithText("RECENT CHECKS").fetchSemanticsNodes().isEmpty() }
            onAllNodesWithText("Watching the Jordans")[0].performClick()
            waitUntil { onAllNodesWithText("Task #1").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("RECENT CHECKS").assertDoesNotExist()
        }

    /** One AI browser agent task ("Watching the Jordans") with an ok and a failed check of the same goal run. */
    private fun seedAgentTaskWithChecks() =
        runBlocking {
            val group = KoinJavaComponent.get<TasksRepository>(TasksRepository::class.java).createScriptInstanceGroup(ScriptPackageGroup.createDefault())
            val setup = aScriptPackageInstance("agent", AI_BROWSER_AGENT_PACKAGE)
            val main = aScriptInstance(setup)
            KoinJavaComponent.get<ScriptInstanceRepository>(ScriptInstanceRepository::class.java).addScriptPackageInstance(group.id, setup, main)
            val now = Clock.System.now()
            KoinJavaComponent.get<TasksRepository>(TasksRepository::class.java).addAllTasks(
                listOf(
                    JobTask(
                        id = "agent-task",
                        scriptInstance = main,
                        configuration = emptyMap(),
                        statusHistory = listOf(TaskStatus.Running("Watching the Jordans", now)),
                        createdAt = now,
                    ),
                ),
            )
            val traces = KoinJavaComponent.get<RunTraceRepository>(RunTraceRepository::class.java)
            listOf("ok" to "In stock", "crash" to "Checkout crashed").forEachIndexed { index, (outcome, label) ->
                val trace =
                    RunTrace(
                        id = "trace-$index",
                        taskId = "agent-task",
                        key = "check-$index",
                        runId = "run-1",
                        outcome = outcome,
                        label = label,
                        notable = false,
                        learned = false,
                        sizeBytes = 1,
                        receivedAt = now + index.milliseconds,
                    )
                traces.add(trace, ByteArray(1))
            }
        }

    /**
     * One setup in the default group: task 1 running ("Watching stock") on its own proxy, task 2 failed ("Sold out")
     * with no values of its own. With [taskCount] 1, only task 1.
     */
    private fun seedOneSetup(
        taskCount: Int = 2,
        definition: ScriptPackage = aScriptPackage("com.example.monitor"),
    ) = runBlocking {
        val group = KoinJavaComponent.get<TasksRepository>(TasksRepository::class.java).createScriptInstanceGroup(ScriptPackageGroup.createDefault())
        val setup = aScriptPackageInstance("setup-1", "com.example.monitor", definition)
        val main = aScriptInstance(setup)
        KoinJavaComponent.get<ScriptInstanceRepository>(ScriptInstanceRepository::class.java).addScriptPackageInstance(group.id, setup, main)
        val now = Clock.System.now()
        KoinJavaComponent.get<TasksRepository>(TasksRepository::class.java).addAllTasks(
            listOf("Watching stock", "Sold out").take(taskCount).mapIndexed { index, message ->
                JobTask(
                    id = "task-${index + 1}",
                    scriptInstance = main,
                    configuration =
                        if (index == 0) {
                            mapOf("proxy" to ConfigValue.ProxyValue(Proxy(UUID.randomUUID(), "127.0.0.1", 8080, null, null)))
                        } else {
                            emptyMap()
                        },
                    statusHistory = listOf(if (index == 0) TaskStatus.Running(message, now) else TaskStatus.Error(message, timestamp = now)),
                    createdAt = now + index.milliseconds,
                )
            },
        )
    }
}
