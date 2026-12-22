package com.cereal.client.presentation.logs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.cereal.client.domain.model.artifact.Artifact
import com.cereal.client.domain.model.logging.LoggingEvent
import com.cereal.client.domain.model.logging.LoggingPriority
import testutil.runScreenTest
import testutil.setScreenContent
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The inspector's [TaskLogSection] and [TaskArtifactsSection]. */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class LogViewTest {
    private fun logEvent(
        priority: LoggingPriority,
        message: String,
    ) = LoggingEvent(
        priority = priority,
        tag = "test",
        message = message,
        timestamp = Date(0),
    )

    private val sampleEvents =
        listOf(
            logEvent(LoggingPriority.INFO, "info-line-message"),
            logEvent(LoggingPriority.WARNING, "warning-line-message"),
            logEvent(LoggingPriority.ERROR, "error-line-message"),
        )

    @OptIn(ExperimentalTime::class)
    private fun artifact(
        id: String,
        name: String = "$id.csv",
    ) = Artifact(
        id = id,
        taskId = "task",
        name = name,
        mimeType = "text/csv",
        sizeBytes = 10,
        createdAt = Instant.fromEpochMilliseconds(0),
    )

    @Test
    fun rendersEventsWithFilterAndControls() =
        runScreenTest {
            setScreenContent { TaskLogSection(events = sampleEvents, onClear = {}) }

            onNodeWithText("LOG").assertIsDisplayed()
            onNodeWithText("ALL").assertIsDisplayed()
            onNodeWithText("INFO").assertIsDisplayed()
            onNodeWithText("WARN").assertIsDisplayed()
            onNodeWithText("ERR").assertIsDisplayed()
            onNodeWithText("Auto-scroll").assertIsDisplayed()
            onNodeWithContentDescription("Copy all logs").assertExists()
            onNodeWithContentDescription("Clear").assertExists()

            onNodeWithText("info-line-message").assertExists()
            onNodeWithText("warning-line-message").assertExists()
            onNodeWithText("error-line-message").assertExists()
        }

    @Test
    fun showsNoOutputYetWhenEmpty() =
        runScreenTest {
            setScreenContent { TaskLogSection(events = emptyList(), onClear = {}) }

            onNodeWithText("No output yet").assertIsDisplayed()
        }

    @Test
    fun aFilterHidingEveryLineDoesNotClaimThereIsNoOutput() =
        runScreenTest {
            setScreenContent { TaskLogSection(events = listOf(logEvent(LoggingPriority.INFO, "info-line-message")), onClear = {}) }

            onNodeWithText("ERR").performClick()
            waitForIdle()

            onNodeWithText("No output yet").assertDoesNotExist()
            onNodeWithText("No lines match this filter").assertIsDisplayed()
        }

    @Test
    fun clickingClearInvokesCallback() =
        runScreenTest {
            var cleared = false
            setScreenContent { TaskLogSection(events = sampleEvents, onClear = { cleared = true }) }

            onNodeWithTag(CLEAR_BUTTON_TEST_TAG).performClick()

            assertTrue(cleared, "onClear callback should fire when the clear button is clicked")
        }

    @Test
    fun selectingErrorFilterHidesOtherPriorities() =
        runScreenTest {
            setScreenContent { TaskLogSection(events = sampleEvents, onClear = {}) }

            onNodeWithText("ERR").performClick()
            waitForIdle()

            onNodeWithText("error-line-message").assertExists()
            onNodeWithText("info-line-message").assertDoesNotExist()
            onNodeWithText("warning-line-message").assertDoesNotExist()
        }

    /** A full log drops its oldest line for each new one, so neither its size nor a line's index tells what's new. */
    private fun fullLog(newest: Int) = (newest - 499..newest).map { logEvent(LoggingPriority.INFO, "line $it").copy(timestamp = Date(it.toLong())) }

    @Test
    fun autoScrollFollowsAFullLog() =
        runScreenTest {
            var events by mutableStateOf(fullLog(newest = 1000))
            setScreenContent { TaskLogSection(events = events, onClear = {}) }
            waitForIdle()
            onNodeWithText("line 1000").assertIsDisplayed()

            events = fullLog(newest = 1040)
            waitForIdle()

            onNodeWithText("line 1040").assertIsDisplayed()
        }

    @Test
    fun aFullLogKeepsItsPlaceWithAutoScrollOff() =
        runScreenTest {
            var events by mutableStateOf(fullLog(newest = 1000))
            setScreenContent { TaskLogSection(events = events, onClear = {}) }
            onNodeWithText("Auto-scroll").performClick()
            onNode(hasScrollToIndexAction()).performScrollToIndex(200)
            onNodeWithText("line 701").assertIsDisplayed()

            events = fullLog(newest = 1040)
            waitForIdle()

            onNodeWithText("line 701").assertIsDisplayed()
        }

    @Test
    fun linesLoggedInTheSameMillisecondGetUniqueKeys() {
        val events = listOf(0L, 0L, 5L, 5L, 5L, 6L).map { logEvent(LoggingPriority.INFO, "same").copy(timestamp = Date(it)) }

        assertEquals(events.size, events.withKeys().distinctBy { it.key }.size)
    }

    @Test
    fun listsArtifactsAndDownloadsTheClickedOne() =
        runScreenTest {
            var downloaded: Artifact? = null
            val receipt = artifact("a", name = "receipt.csv")
            setScreenContent { TaskArtifactsSection(artifacts = listOf(receipt), onDownloadArtifact = { downloaded = it }) }

            onNodeWithText("ARTIFACTS").assertIsDisplayed()
            onNodeWithText("receipt.csv").assertIsDisplayed()
            onNodeWithContentDescription("Download").performClick()

            assertEquals(receipt, downloaded)
        }

    @Test
    fun showsNoneYetWithoutArtifacts() =
        runScreenTest {
            setScreenContent { TaskArtifactsSection(artifacts = emptyList(), onDownloadArtifact = {}) }

            onNodeWithText("None yet").assertIsDisplayed()
        }
}
