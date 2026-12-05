package com.cereal.client.presentation.tasks.script.overview.configuration

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.interactor.script.GetScriptConfigDefinitionInteractor
import com.cereal.client.application.interactor.script.GetScriptPackageInstancesByPackageNameInteractor
import com.cereal.client.application.interactor.settings.ai.ListSavedConnectionModelsInteractor
import com.cereal.client.domain.model.exception.LlmCallException
import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.domain.model.llm.LlmModel
import com.cereal.client.domain.model.llm.LlmProviderType
import com.cereal.client.domain.model.script.ScriptFeature
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryLlmProviderConfigRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryLlmProvider
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.settings.ai.AI_MODEL_LIST_TAG
import com.cereal.client.presentation.settings.ai.AI_MODEL_OPEN_TAG
import com.cereal.client.presentation.settings.ai.AI_MODEL_SEARCH_TAG
import com.cereal.client.presentation.settings.ai.AI_MODEL_TAG
import com.github.kittinunf.result.coroutines.SuspendableResult
import fixtures.aScriptPackage
import fixtures.aScriptPackageInstance
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import testutil.runScreenTest
import testutil.setScreenContent
import java.io.IOException
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The configure screen's AI model field: the grouped list, the badges and each warning, rendered. */
@OptIn(ExperimentalTestApi::class)
class ScriptConfigurationViewAiModelTest {
    private val llmProvider =
        InMemoryLlmProvider(
            models =
                listOf(
                    LlmModel("openai/gpt-6-mini", displayName = "GPT-6 mini"),
                    LlmModel("qwen/qwen-4-32b:free", displayName = "Qwen 4 32B", pricedFree = true),
                    LlmModel("mistral/medium-4", displayName = "Mistral Medium 4"),
                ),
        )
    private var config: LlmConnection? = LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "key")

    private fun viewModel(
        recommended: List<String> = listOf("claude-haiku-5-5", "qwen/qwen-4-32b:free", "openai/gpt-6-mini"),
        saved: ScriptPackageInstance? = null,
        editing: Boolean = false,
    ): ScriptConfigurationViewModel {
        val script = aScriptPackage("com.example").let { it.copy(manifest = it.manifest.copy(features = setOf(ScriptFeature.LLM), recommendedModels = recommended)) }
        // Stubbed: the real one reflects over an SDK configuration class.
        val getDefinition = mockk<GetScriptConfigDefinitionInteractor>()
        coEvery { getDefinition(any(), any()) } coAnswers {
            secondArg<suspend (SuspendableResult<GetScriptConfigDefinitionInteractor.Result, Exception>) -> Unit>()(
                SuspendableResult.Success(GetScriptConfigDefinitionInteractor.Result(emptyList(), emptyMap())),
            )
        }
        return ScriptConfigurationViewModel(
            scriptPackage = script,
            initialScriptPackageInstance = saved,
            editing = editing,
            scope = CoroutineScope(Dispatchers.Unconfined),
            errorResolver = ErrorResolver(),
            dispatcherProvider = CoroutinesDispatcherProvider(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined),
            getScriptConfigDefinitionInteractor = getDefinition,
            getScriptPackageInstancesByPackageNameInteractor = GetScriptPackageInstancesByPackageNameInteractor(InMemoryScriptInstanceRepository()),
            readCustomDatasetFileInteractor = mockk(relaxed = true),
            readProxyFileInteractor = mockk(relaxed = true),
            readListFileInteractor = mockk(relaxed = true),
            listSavedConnectionModelsInteractor = ListSavedConnectionModelsInteractor(InMemoryLlmProviderConfigRepository(config), llmProvider),
        )
    }

    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.inField(text: String): SemanticsNodeInteraction = onNode(hasText(text) and hasAnyAncestor(hasTestTag(AI_MODEL_OPEN_TAG)), useUnmergedTree = true)

    private fun ComposeUiTest.input(tag: String): SemanticsNodeInteraction = onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))

    private fun ComposeUiTest.inList(text: String): SemanticsNodeInteraction = onNode(hasText(text) and hasAnyAncestor(hasTestTag(AI_MODEL_LIST_TAG)))

    @Test
    fun `the field is labelled and hinted, and preselects the first offered recommendation with Recommended before Free`() =
        runScreenTest {
            setScreenContent { ScriptConfigurationView(viewModel()) }
            awaitText("Qwen 4 32B")

            onNodeWithText("AI model").assertIsDisplayed()
            onNodeWithText("Used for every AI step of this task. Your provider is set in Settings → AI.").assertIsDisplayed()
            val recommended = inField("Recommended").getBoundsInRoot()
            val free = inField("Free").getBoundsInRoot()
            assertTrue(recommended.right <= free.left, "Recommended sits before Free")
        }

    @Test
    fun `the open list groups the offered recommendations in manifest order above all other models`() =
        runScreenTest {
            setScreenContent { ScriptConfigurationView(viewModel()) }
            awaitText("Qwen 4 32B")

            onNodeWithTag(AI_MODEL_OPEN_TAG).performClick()

            val top = { text: String -> inList(text).getBoundsInRoot().top }
            val order = listOf("Recommended for this script", "Qwen 4 32B", "GPT-6 mini", "All models", "Mistral Medium 4").map(top)
            assertTrue(order == order.sorted(), "rows in order: $order")
        }

    @Test
    fun `no headers when no recommendation is offered, and the warning names the ids and the provider`() =
        runScreenTest {
            setScreenContent { ScriptConfigurationView(viewModel(recommended = listOf("claude-haiku-5-5"))) }
            awaitText("None of this script's")

            onNodeWithText("None of this script's recommended models (claude-haiku-5-5) are offered by OpenRouter. Pick another to save.").assertIsDisplayed()
            inField("Pick a model").assertIsDisplayed()
            onNodeWithTag(AI_MODEL_OPEN_TAG).performClick()
            inList("All models").assertDoesNotExist()
        }

    @Test
    fun `a script without a recommendation says so`() =
        runScreenTest {
            setScreenContent { ScriptConfigurationView(viewModel(recommended = emptyList())) }

            awaitText("This script doesn't recommend a model. Pick one to save.")
        }

    @Test
    fun `a saved model the provider doesn't offer is shown with its warning`() =
        runScreenTest {
            val saved = aScriptPackageInstance("1", "com.example").copy(model = "gone-model")
            setScreenContent { ScriptConfigurationView(viewModel(saved = saved, editing = true)) }

            awaitText("gone-model isn't offered by OpenRouter. Pick another model to save.")
            inField("gone-model").assertIsDisplayed()
        }

    @Test
    fun `a failed list shows free text, the reason, the recommendations and Retry`() =
        runScreenTest {
            llmProvider.listModelsError = IOException("boom")
            setScreenContent { ScriptConfigurationView(viewModel()) }

            awaitText("This script recommends claude-haiku-5-5, qwen/qwen-4-32b:free, openai/gpt-6-mini.")
            onNodeWithText("Try again").assertIsDisplayed()
            onNode(hasText("claude-haiku-5-5") and hasAnyAncestor(hasTestTag(AI_MODEL_TAG))).assertIsDisplayed()
        }

    @Test
    fun `without a provider the field shows the first recommendation, disabled, with the setup warning`() =
        runScreenTest {
            config = null
            setScreenContent { ScriptConfigurationView(viewModel()) }

            awaitText("No AI provider is set up, so models can't be listed. Set one up in Settings → AI, then edit the task to pick a model.")
            awaitText("claude-haiku-5-5")
        }

    @Test
    fun `without a provider, editing says this task, and no recommendation shows No model`() =
        runScreenTest {
            config = null
            setScreenContent { ScriptConfigurationView(viewModel(recommended = emptyList(), saved = aScriptPackageInstance("1", "com.example"), editing = true)) }

            awaitText("then edit this task to pick a model.")
            awaitText("No model")
        }

    // The combobox itself (moved here from Settings → AI, which no longer has one).

    @Test
    fun `while the list loads the field shows Loading`() =
        runScreenTest {
            llmProvider.listModelsLatencyMillis = 60_000
            setScreenContent { ScriptConfigurationView(viewModel()) }

            awaitText("Loading models…")
            onNodeWithTag(AI_MODEL_OPEN_TAG).assertDoesNotExist()
        }

    @Test
    fun `search filters both groups by id and display name, and a pick closes the list`() =
        runScreenTest {
            val vm = viewModel()
            setScreenContent { ScriptConfigurationView(vm) }
            awaitText("Qwen 4 32B")

            onNodeWithTag(AI_MODEL_OPEN_TAG).performClick()
            input(AI_MODEL_SEARCH_TAG).performTextInput("MI")
            inList("GPT-6 mini").assertIsDisplayed()
            inList("Mistral Medium 4").assertIsDisplayed()
            inList("Qwen 4 32B").assertDoesNotExist()
            input(AI_MODEL_SEARCH_TAG).performTextReplacement("medium")
            inList("GPT-6 mini").assertDoesNotExist()
            inList("Mistral Medium 4").performClick()

            onNodeWithTag(AI_MODEL_LIST_TAG).assertDoesNotExist()
            inField("Mistral Medium 4").assertIsDisplayed()
            assertEquals("mistral/medium-4", vm.model())
        }

    @Test
    fun `the groups follow the offered recommendations, not the search`() =
        runScreenTest {
            setScreenContent { ScriptConfigurationView(viewModel()) }
            awaitText("Qwen 4 32B")

            onNodeWithTag(AI_MODEL_OPEN_TAG).performClick()
            input(AI_MODEL_SEARCH_TAG).performTextInput("medium")

            // No recommendation matches, yet the list stays grouped: the match sits under All models.
            inList("Qwen 4 32B").assertDoesNotExist()
            val top = { text: String -> inList(text).getBoundsInRoot().top }
            val order = listOf("Recommended for this script", "All models", "Mistral Medium 4").map(top)
            assertTrue(order == order.sorted(), "rows in order: $order")
        }

    @Test
    fun `dismissing the list clears the search`() =
        runScreenTest {
            setScreenContent { ScriptConfigurationView(viewModel()) }
            awaitText("Qwen 4 32B")

            onNodeWithTag(AI_MODEL_OPEN_TAG).performClick()
            input(AI_MODEL_SEARCH_TAG).performTextInput("medium")
            inList("GPT-6 mini").assertDoesNotExist()
            // A click outside dismisses the popup.
            onNodeWithText("AI model").performClick()
            onNodeWithTag(AI_MODEL_LIST_TAG).assertDoesNotExist()

            onNodeWithTag(AI_MODEL_OPEN_TAG).performClick()
            inList("GPT-6 mini").assertIsDisplayed()
        }

    @Test
    fun `local rows show the name over the id, a Free badge and the pull date`() =
        runScreenTest {
            config = LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "http://localhost:11434/v1", "")
            llmProvider.models = listOf(LlmModel("qwen3:8b", displayName = "Qwen3 8B", created = Instant.parse("2026-03-04T12:00:00Z")))
            setScreenContent { ScriptConfigurationView(viewModel(recommended = listOf("qwen3:8b"))) }
            awaitText("Qwen3 8B")

            inField("qwen3:8b").assertIsDisplayed()
            inField("Free").assertIsDisplayed()
            onNodeWithTag(AI_MODEL_OPEN_TAG).performClick()
            inList("Qwen3 8B").assertIsDisplayed()
            inList("qwen3:8b").assertIsDisplayed()
            inList("Free").assertIsDisplayed()
            inList("Pulled 2026-03-04").assertIsDisplayed()
        }

    @Test
    fun `on OpenRouter only priced-free models show Free, dates are plain, and an undated list shows no date`() =
        runScreenTest {
            llmProvider.models =
                listOf(
                    LlmModel("paid/model", created = Instant.parse("2026-02-01T12:00:00Z")),
                    LlmModel("free/model", created = Instant.parse("2026-01-01T12:00:00Z"), pricedFree = true),
                    LlmModel("undated/model"),
                )
            setScreenContent { ScriptConfigurationView(viewModel(recommended = emptyList())) }
            awaitText("doesn't recommend")

            onNodeWithTag(AI_MODEL_OPEN_TAG).performClick()
            onAllNodes(hasText("Free") and hasAnyAncestor(hasTestTag(AI_MODEL_LIST_TAG))).assertCountEquals(1)
            inList("2026-02-01").assertIsDisplayed()
            inList("2026-01-01").assertIsDisplayed()
            onNode(hasText("Pulled", substring = true)).assertDoesNotExist()
            // Newest first, undated last.
            val top = { text: String -> inList(text).getBoundsInRoot().top }
            val order = listOf("paid/model", "free/model", "undated/model").map(top)
            assertTrue(order == order.sorted(), "rows in order: $order")
        }

    @Test
    fun `a failed load falls back to free text and Retry reloads the list`() =
        runScreenTest {
            llmProvider.listModelsError = LlmCallException.Authentication()
            setScreenContent { ScriptConfigurationView(viewModel()) }

            awaitText("Try again")
            onNodeWithText("Bad API key", substring = true).assertIsDisplayed()
            input(AI_MODEL_TAG).performTextReplacement("typed-model")
            input(AI_MODEL_TAG).assertTextEquals("typed-model")

            llmProvider.listModelsError = null
            onNodeWithText("Try again").performClick()

            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(AI_MODEL_OPEN_TAG)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Try again").assertDoesNotExist()
            // The typed id is kept, and flagged when the list doesn't offer it.
            awaitText("typed-model isn't offered by OpenRouter. Pick another model to save.")
        }

    @Test
    fun `saving an emptied free-text model shows the error under the field`() =
        runScreenTest {
            llmProvider.listModelsError = IOException("down")
            val vm = viewModel()
            setScreenContent { ScriptConfigurationView(vm) }
            awaitText("Try again")

            input(AI_MODEL_TAG).performTextClearance()
            runOnIdle { assertFalse(vm.validate()) }

            awaitText("Pick a model to save.")
        }
}
