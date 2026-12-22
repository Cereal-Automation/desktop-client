package com.cereal.client.presentation.feedback

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.cereal.client.presentation.theme.cerealColors
import com.cereal.client.presentation.theme.darkColorScheme
import testutil.runScreenTest
import testutil.setScreenContent
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Renders [feedbackView] with a visible [FeedbackAction.Success]. Asserts the snackbar shows the
 * message and the "Close" action label, and that the action's dismiss callback runs once the
 * snackbar has been shown.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class FeedbackViewTest {
    @Test
    fun rendersFeedbackSnackbarAndDismisses() =
        runScreenTest {
            var dismissed = false
            val message = "Your changes were saved"
            val feedbackAction =
                FeedbackAction.Success(message) { dismissed = true }

            setScreenContent { feedbackView(feedbackAction) }

            onNodeWithText(message).assertIsDisplayed()
            onNodeWithText("Close").assertIsDisplayed()

            onNodeWithText("Close").performClick()

            waitUntil { dismissed }
            assertTrue(dismissed, "Clicking Close should invoke the feedback action's dismiss callback")
        }

    @Test
    fun `success snackbar is green, not the accent`() = assertSnackbarColor(FeedbackAction.Success("Saved") {}, cerealColors.success)

    @Test
    fun `error snackbar uses the error color, not the accent`() = assertSnackbarColor(FeedbackAction.Error("Not saved") {}, darkColorScheme.error)

    private fun assertSnackbarColor(
        action: FeedbackAction,
        expected: Color,
    ) = runScreenTest {
        setScreenContent { feedbackView(action) }
        onNodeWithText("Close").assertIsDisplayed()
        mainClock.advanceTimeBy(500) // past the fade-in

        val colors = renderedColors()
        assertTrue(expected in colors)
        assertFalse(darkColorScheme.primary in colors)
    }

    private fun ComposeUiTest.renderedColors(): Set<Color> {
        val pixels = onRoot().captureToImage().toPixelMap()
        return buildSet {
            for (y in 0 until pixels.height step 2) for (x in 0 until pixels.width step 2) add(pixels[x, y])
        }
    }
}
