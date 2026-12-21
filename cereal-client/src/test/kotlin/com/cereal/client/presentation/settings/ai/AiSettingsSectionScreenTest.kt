package com.cereal.client.presentation.settings.ai

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.cereal.client.domain.model.exception.LlmCallException
import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.domain.model.llm.LlmModel
import com.cereal.client.domain.model.llm.LlmProviderType
import com.cereal.client.domain.provider.LlmProvider
import com.cereal.client.domain.repository.LlmProviderConfigRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryLlmProvider
import com.cereal.client.presentation.settings.ApplicationSettingsScreen
import kotlinx.coroutines.runBlocking
import org.koin.java.KoinJavaComponent
import testutil.runScreenTest
import testutil.setScreenContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Settings → AI on the in-memory repository graph: the preset tiles, what the form shows for each,
 * and what Save persists after its connection check. Self-skips on headless CI via the screen harness.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class AiSettingsSectionScreenTest {
    private val repository: LlmProviderConfigRepository
        get() = KoinJavaComponent.get(LlmProviderConfigRepository::class.java)

    private val llmProvider: InMemoryLlmProvider
        get() = KoinJavaComponent.get(LlmProvider::class.java) as InMemoryLlmProvider

    private fun savedConfig(): LlmConnection? = runBlocking { repository.get() }

    private fun save(config: LlmConnection) = runBlocking { repository.save(config) }

    private fun ComposeUiTest.input(tag: String): SemanticsNodeInteraction = onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))

    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.awaitTag(tag: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.awaitSaved(predicate: (LlmConnection?) -> Boolean) = waitUntil(timeoutMillis = 5_000) { predicate(savedConfig()) }

    @Test
    fun settingsScreenShowsAiSectionAfterNotifications() =
        runScreenTest {
            setScreenContent { ApplicationSettingsScreen() }

            onNode(hasScrollAction()).performScrollToNode(hasText("Google Gemini"))
            onNodeWithText("AI").assertIsDisplayed()
        }

    @Test
    fun showsTheSixPresetTilesWithNoneSelected() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }

            listOf("Google Gemini", "Anthropic", "OpenAI", "OpenRouter", "Local model", "Other").forEach {
                onNodeWithText(it).assertIsDisplayed().assertIsNotSelected()
            }
            onNodeWithTag(AI_API_KEY_TAG).assertDoesNotExist()
        }

    @Test
    fun selectingAPresetShowsItsKeyLinkAndSavesItsBaseUrl() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }

            onNodeWithText("OpenRouter").performClick()

            onNodeWithText("OpenRouter").assertIsSelected()
            onNodeWithText("Get a key ↗").assertIsDisplayed()
            onNodeWithTag(AI_BASE_URL_TAG).assertDoesNotExist()

            input(AI_API_KEY_TAG).performTextInput("sk-or-1")
            onNodeWithText("Save").performClick()

            awaitSaved { it != null }
            assertEquals(
                LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "sk-or-1"),
                savedConfig(),
            )
        }

    @Test
    fun localShowsAServerFieldAndNoKeyField() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }

            onNodeWithText("Local model").performClick()

            onNodeWithText("Server").assertIsDisplayed()
            input(AI_BASE_URL_TAG).assertTextEquals("http://localhost:11434/v1")
            onNodeWithTag(AI_API_KEY_TAG).assertDoesNotExist()
            onNodeWithText("Get a key ↗").assertDoesNotExist()
        }

    @Test
    fun eachPresetShowsItsOwnSpendLimitHintAndLocalShowsNone() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }

            onNodeWithText("Google Gemini").performClick()
            onNodeWithText("Google Cloud Billing", substring = true).assertIsDisplayed()

            onNodeWithText("OpenAI").performClick()
            onNodeWithText("OpenAI usage limits", substring = true).assertIsDisplayed()
            onNodeWithText("Google Cloud Billing", substring = true).assertDoesNotExist()

            onNodeWithText("OpenRouter").performClick()
            onNodeWithText("OpenRouter keys", substring = true).assertIsDisplayed()

            onNodeWithText("Local model").performClick()
            onNodeWithText("spend limit", substring = true).assertDoesNotExist()
            onNodeWithText("OpenRouter keys", substring = true).assertDoesNotExist()
        }

    @Test
    fun presetsShowThePrivacyLine() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }

            onNodeWithText("Google Gemini").performClick()

            onNodeWithText("never pass through Cereal", substring = true).assertIsDisplayed()

            onNodeWithText("Anthropic").performClick()
            onNodeWithText("never pass through Cereal", substring = true).assertIsDisplayed()
        }

    @Test
    fun switchingBetweenPresetsOfTheSameTypeClearsTheKey() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }
            onNodeWithText("OpenAI").performClick()
            input(AI_API_KEY_TAG).performTextInput("sk-openai-1")

            onNodeWithText("Google Gemini").performClick()

            input(AI_API_KEY_TAG).assertTextEquals("")
            input(AI_API_KEY_TAG).performTextInput("gemini-key")
            onNodeWithText("Save").performClick()
            awaitSaved { it != null }
            assertEquals(
                LlmConnection.of(
                    LlmProviderType.OPENAI_COMPATIBLE,
                    "https://generativelanguage.googleapis.com/v1beta/openai",
                    "gemini-key",
                ),
                savedConfig(),
            )
        }

    @Test
    fun aSavedConfigOpensOnItsMatchingPreset() =
        runScreenTest {
            save(LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "http://localhost:1234/v1", ""))
            setScreenContent { AiSettingsSection() }

            awaitTag(AI_BASE_URL_TAG)
            onNodeWithText("Local model").assertIsSelected()
            input(AI_BASE_URL_TAG).assertTextEquals("http://localhost:1234/v1")
        }

    @Test
    fun aSavedConfigWithAnUnknownHostOpensOnOther() =
        runScreenTest {
            save(LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "https://proxy.example.com/v1", "k"))
            setScreenContent { AiSettingsSection() }

            awaitTag(AI_BASE_URL_TAG)
            onNodeWithText("Other").assertIsSelected()
            input(AI_BASE_URL_TAG).assertTextEquals("https://proxy.example.com/v1")
        }

    @Test
    fun anthropicBehindAProxyShowsItsBaseUrlAndSavesTheEdit() =
        runScreenTest {
            save(LlmConnection.of(LlmProviderType.ANTHROPIC, "https://proxy.example.com/v1", "sk-ant-1"))
            setScreenContent { AiSettingsSection() }
            awaitTag(AI_BASE_URL_TAG)

            onNodeWithText("Anthropic").assertIsSelected()
            input(AI_BASE_URL_TAG).assertTextEquals("https://proxy.example.com/v1")

            input(AI_BASE_URL_TAG).performTextReplacement("https://proxy2.example.com/v1")
            onNodeWithText("Save").performClick()

            awaitSaved { it?.baseUrl?.value == "https://proxy2.example.com/v1" }
            assertEquals(
                LlmConnection.of(LlmProviderType.ANTHROPIC, "https://proxy2.example.com/v1", "sk-ant-1"),
                savedConfig(),
            )
        }

    @Test
    fun anthropicOnItsOwnHostHidesTheBaseUrl() =
        runScreenTest {
            save(LlmConnection.of(LlmProviderType.ANTHROPIC, "https://api.anthropic.com/v1", "sk-ant-1"))
            setScreenContent { AiSettingsSection() }
            awaitTag(AI_API_KEY_TAG)

            onNodeWithTag(AI_BASE_URL_TAG).assertDoesNotExist()
        }

    @Test
    fun removeDeletesTheWholeConfigAfterConfirming() =
        runScreenTest {
            save(LlmConnection.of(LlmProviderType.ANTHROPIC, "https://api.anthropic.com/v1", "sk-ant-1"))
            setScreenContent { AiSettingsSection() }
            awaitTag(AI_API_KEY_TAG)

            onNodeWithText("Remove").performClick()
            awaitText("Remove the Anthropic connection? Tasks using AI will stop working.")
            assertNotNull(savedConfig(), "nothing is removed before confirming")

            onAllNodesWithText("Remove").onLast().performClick()

            awaitSaved { it == null }
            onNodeWithText("Anthropic").assertIsNotSelected()
        }

    @Test
    fun cancellingRemoveKeepsTheConfig() =
        runScreenTest {
            save(LlmConnection.of(LlmProviderType.ANTHROPIC, "https://api.anthropic.com/v1", "sk-ant-1"))
            setScreenContent { AiSettingsSection() }
            awaitTag(AI_API_KEY_TAG)

            onNodeWithText("Remove").performClick()
            awaitText("Tasks using AI will stop working.")
            onNodeWithText("Cancel").performClick()

            onNodeWithText("Tasks using AI will stop working.", substring = true).assertDoesNotExist()
            onNodeWithText("Anthropic").assertIsSelected()
            assertNotNull(savedConfig())
        }

    @Test
    fun saveIsDisabledWhileAConnectionTestRuns() =
        runScreenTest {
            llmProvider.listModelsLatencyMillis = 2_000
            setScreenContent { AiSettingsSection() }
            onNodeWithText("Anthropic").performClick()
            input(AI_API_KEY_TAG).performTextInput("sk-ant-1")

            onNodeWithText("Test connection").performClick()

            awaitText("Testing…")
            onNodeWithText("Save").assertIsNotEnabled()
            awaitText("Connected")
            onNodeWithText("Save").assertIsEnabled()
        }

    @Test
    fun switchingBackToAPresetRestoresTheKeyTypedForIt() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }
            onNodeWithText("OpenAI").performClick()
            input(AI_API_KEY_TAG).performTextInput("sk-openai-1")

            onNodeWithText("Anthropic").performClick()
            input(AI_API_KEY_TAG).assertTextEquals("")
            onNodeWithText("OpenAI").performClick()

            input(AI_API_KEY_TAG).assertTextEquals("sk-openai-1")
        }

    @Test
    fun enterInTheKeyFieldSaves() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }
            onNodeWithText("Anthropic").performClick()
            input(AI_API_KEY_TAG).performTextInput("sk-ant-1")

            input(AI_API_KEY_TAG).performImeAction()

            awaitSaved { it != null }
            assertEquals(LlmConnection.of(LlmProviderType.ANTHROPIC, "https://api.anthropic.com/v1", "sk-ant-1"), savedConfig())
        }

    @Test
    fun anthropicSaveWithoutKeyShowsAnErrorAndSavesNothing() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }
            onNodeWithText("Anthropic").performClick()

            onNodeWithText("Save").performClick()

            awaitText("This provider needs an API key.")
            assertNull(savedConfig())
        }

    @Test
    fun otherWithAnInvalidBaseUrlShowsAnError() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }
            onNodeWithText("Other").performClick()
            input(AI_BASE_URL_TAG).performTextInput("localhost:11434")

            onNodeWithText("Save").performClick()

            awaitText("Enter an http:// or https:// base URL.")
            assertNull(savedConfig())
        }

    @Test
    fun testConnectionReportsTheModelCount() =
        runScreenTest {
            llmProvider.models = listOf(LlmModel("claude-haiku-5-5"), LlmModel("claude-opus-5-5"))
            setScreenContent { AiSettingsSection() }
            onNodeWithText("Anthropic").performClick()
            input(AI_API_KEY_TAG).performTextInput("sk-ant-1")

            onNodeWithText("Test connection").performClick()

            awaitText("Connected · 2 models")
        }

    @Test
    fun thereIsNoModelFieldOnlyTheModelPerTaskLine() =
        runScreenTest {
            setScreenContent { AiSettingsSection() }

            onNodeWithText("Anthropic").performClick()

            onNodeWithText("You pick the model for each task setup when you add or edit it.").assertIsDisplayed()
            onNodeWithTag(AI_MODEL_TAG).assertDoesNotExist()
            onNodeWithText("Model").assertDoesNotExist()
        }

    @Test
    fun saveWithAFailingConnectionCheckShowsWhyAndSavesNothing() =
        runScreenTest {
            llmProvider.listModelsError = LlmCallException.Authentication()
            setScreenContent { AiSettingsSection() }
            onNodeWithText("Anthropic").performClick()
            input(AI_API_KEY_TAG).performTextInput("bad-key")

            onNodeWithText("Save").performClick()

            awaitText("Bad API key")
            assertNull(savedConfig())
        }
}
