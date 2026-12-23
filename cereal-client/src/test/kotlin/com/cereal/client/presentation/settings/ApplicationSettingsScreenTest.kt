package com.cereal.client.presentation.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.cereal.client.domain.model.app.StartAtSignIn
import com.cereal.client.domain.provider.StartAtSignInProvider
import com.cereal.client.domain.repository.DiagnosticsSharingRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryStartAtSignInProvider
import org.koin.java.KoinJavaComponent
import testutil.runScreenTest
import testutil.setScreenContent
import kotlin.test.Test
import kotlin.test.assertFalse

/**
 * Renders [ApplicationSettingsScreen] entirely on fake repositories. The settings screen depends on
 * repositories that previously had no fakes (ApplicationPreference / Notification / System), so this
 * is the headline case the harness unblocks.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class ApplicationSettingsScreenTest {
    @Test
    fun rendersSettingsSections() =
        runScreenTest {
            setScreenContent { ApplicationSettingsScreen() }

            onNodeWithText("General").assertIsDisplayed()
            onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Notifications"))
            onNodeWithText("Notifications").assertIsDisplayed()
        }

    @Test
    fun `the share diagnostics toggle starts on and flips the stored choice`() =
        runScreenTest {
            setScreenContent { ApplicationSettingsScreen() }
            val title = "Share diagnostics"
            onNode(hasScrollToNodeAction()).performScrollToNode(hasText(SHARE_DIAGNOSTICS_DESCRIPTION))
            onNodeWithText(SHARE_DIAGNOSTICS_DESCRIPTION).assertExists()
            val toggle = onNode(isToggleable() and hasContentDescription(title))

            toggle.assertIsOn()
            toggle.performClick()

            toggle.assertIsOff()
            waitUntil { !KoinJavaComponent.get<DiagnosticsSharingRepository>(DiagnosticsSharingRepository::class.java).isEnabled() }
            assertFalse(KoinJavaComponent.get<DiagnosticsSharingRepository>(DiagnosticsSharingRepository::class.java).isEnabled())
        }

    @Test
    fun `the start at sign-in toggle turns it on`() =
        runScreenTest {
            setScreenContent { ApplicationSettingsScreen() }
            val toggle = onNode(isToggleable() and hasContentDescription("when I sign in", substring = true))
            onNodeWithText("Resume after a restart", substring = true).assertExists()
            waitUntil { runCatching { toggle.assertIsEnabled() }.isSuccess }

            toggle.assertIsOff()
            toggle.performClick()

            waitUntil { startAtSignIn().status == StartAtSignIn.Enabled }
            waitUntil { runCatching { toggle.assertIsOn() }.isSuccess }
        }

    @Test
    fun `the start at sign-in toggle is locked while the computer's own settings turn it off`() =
        runScreenTest {
            startAtSignIn().status = StartAtSignIn.DisabledBySystem
            setScreenContent { ApplicationSettingsScreen() }

            waitUntil { onAllNodesWithText("startup settings have this turned off", substring = true).fetchSemanticsNodes().isNotEmpty() }

            onNode(isToggleable() and hasContentDescription("when I sign in", substring = true)).assertIsNotEnabled()
        }

    private fun startAtSignIn() = KoinJavaComponent.get<StartAtSignInProvider>(StartAtSignInProvider::class.java) as InMemoryStartAtSignInProvider

    private companion object {
        const val SHARE_DIAGNOSTICS_DESCRIPTION =
            "Sends the goals you give the AI agent and how each run went. When a check fails or you report it, " +
                "also sends what the agent saw on those pages, with passwords, form values and contact details " +
                "masked. Kept 30 days, used only to fix the agent."
    }
}
