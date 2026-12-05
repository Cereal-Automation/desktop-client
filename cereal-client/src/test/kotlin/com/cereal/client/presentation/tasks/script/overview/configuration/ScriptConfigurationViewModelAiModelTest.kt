package com.cereal.client.presentation.tasks.script.overview.configuration

import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.interactor.script.GetScriptConfigDefinitionInteractor
import com.cereal.client.application.interactor.script.GetScriptPackageInstancesByPackageNameInteractor
import com.cereal.client.application.interactor.settings.ai.ListSavedConnectionModelsInteractor
import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.domain.model.llm.LlmModel
import com.cereal.client.domain.model.llm.LlmProviderType
import com.cereal.client.domain.model.script.ScriptFeature
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryLlmProviderConfigRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryLlmProvider
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.settings.ai.ModelFieldWarning
import com.cereal.client.presentation.settings.ai.ModelListState
import com.github.kittinunf.result.coroutines.SuspendableResult
import fixtures.aScriptPackage
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ScriptConfigurationViewModelAiModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val dispatcherProvider = CoroutinesDispatcherProvider(dispatcher, dispatcher, dispatcher)
    private val llmProvider =
        InMemoryLlmProvider(
            models = listOf(LlmModel("openai/gpt-6-mini"), LlmModel("anthropic/claude-haiku-5.5"), LlmModel("qwen/qwen-4-32b:free")),
        )
    private var config: LlmConnection? = LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "key")

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun llmScript(
        recommended: List<String> = listOf("claude-haiku-5-5", "anthropic/claude-haiku-5.5", "openai/gpt-6-mini"),
        features: Set<ScriptFeature> = setOf(ScriptFeature.LLM),
    ): ScriptPackage = aScriptPackage("com.example").let { it.copy(manifest = it.manifest.copy(features = features, recommendedModels = recommended)) }

    private fun viewModel(
        scriptPackage: ScriptPackage = llmScript(),
        initialInstance: ScriptPackageInstance? = null,
        editing: Boolean = false,
        configRepository: InMemoryLlmProviderConfigRepository = InMemoryLlmProviderConfigRepository(config),
        settle: Boolean = true,
    ): ScriptConfigurationViewModel {
        // Stubbed: the real one reflects over an SDK configuration class.
        val getDefinition = mockk<GetScriptConfigDefinitionInteractor>()
        coEvery { getDefinition(any(), any()) } coAnswers {
            secondArg<suspend (SuspendableResult<GetScriptConfigDefinitionInteractor.Result, Exception>) -> Unit>()(
                SuspendableResult.Success(GetScriptConfigDefinitionInteractor.Result(emptyList(), emptyMap())),
            )
        }
        return ScriptConfigurationViewModel(
            scriptPackage = scriptPackage,
            initialScriptPackageInstance = initialInstance,
            editing = editing,
            scope = CoroutineScope(dispatcher),
            errorResolver = ErrorResolver(),
            dispatcherProvider = dispatcherProvider,
            getScriptConfigDefinitionInteractor = getDefinition,
            getScriptPackageInstancesByPackageNameInteractor = GetScriptPackageInstancesByPackageNameInteractor(InMemoryScriptInstanceRepository()),
            readCustomDatasetFileInteractor = mockk(relaxed = true),
            readProxyFileInteractor = mockk(relaxed = true),
            readListFileInteractor = mockk(relaxed = true),
            listSavedConnectionModelsInteractor = ListSavedConnectionModelsInteractor(configRepository, llmProvider),
        ).also { if (settle) dispatcher.scheduler.advanceUntilIdle() }
    }

    private fun savedSetup(model: String?) = fixtures.aScriptPackageInstance(id = "1", packageName = "com.example").copy(model = model)

    @Test
    fun `a script without llm has no model field`() {
        val viewModel = viewModel(llmScript(recommended = emptyList(), features = emptySet()))

        assertNull(viewModel.modelField)
        assertNull(viewModel.model())
    }

    @Test
    fun `a new setup preselects the first recommended model the provider offers, in manifest order`() {
        val viewModel = viewModel()

        assertEquals("anthropic/claude-haiku-5.5", viewModel.model())
        assertNull(viewModel.modelField!!.warning)
        assertTrue(viewModel.validate())
    }

    @Test
    fun `no recommended model offered leaves the field empty, warns with the ids and blocks Save until a pick`() {
        llmProvider.models = listOf(LlmModel("qwen/qwen-4-32b:free"))
        val viewModel = viewModel()
        val field = viewModel.modelField!!

        assertNull(viewModel.model())
        assertEquals(ModelFieldWarning.NoneOffered(listOf("claude-haiku-5-5", "anthropic/claude-haiku-5.5", "openai/gpt-6-mini")), field.warning)
        assertFalse(viewModel.validate())

        field.selection.onValueChange("qwen/qwen-4-32b:free")

        assertNull(field.warning)
        assertTrue(viewModel.validate())
        assertEquals("qwen/qwen-4-32b:free", viewModel.model())
    }

    @Test
    fun `a script without a recommendation warns and blocks Save until a pick`() {
        val viewModel = viewModel(llmScript(recommended = emptyList()))

        assertNull(viewModel.model())
        assertEquals(ModelFieldWarning.NoRecommendation, viewModel.modelField!!.warning)
        assertFalse(viewModel.validate())
    }

    @Test
    fun `a saved model the provider doesn't offer is shown, never replaced, and blocks Save`() {
        val viewModel = viewModel(initialInstance = savedSetup("gone-model"), editing = true)
        val field = viewModel.modelField!!

        assertEquals("gone-model", viewModel.model())
        assertEquals(ModelFieldWarning.NotOffered("gone-model"), field.warning)
        assertFalse(viewModel.validate())

        field.retry()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals("gone-model", viewModel.model())

        field.selection.onValueChange("openai/gpt-6-mini")
        assertTrue(viewModel.validate())
    }

    @Test
    fun `Save is blocked while the list loads, so a saved model the provider doesn't offer can't skip the check`() {
        val viewModel = viewModel(initialInstance = savedSetup("gone-model"), editing = true, settle = false)
        val field = viewModel.modelField!!

        assertEquals(ModelListState.Loading, field.list.value)
        assertFalse(viewModel.validate())
        // A model is set: nothing to ask for, only the load to wait for.
        assertFalse(field.missing.value)

        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(ModelFieldWarning.NotOffered("gone-model"), field.warning)
        assertFalse(viewModel.validate())
    }

    @Test
    fun `Save while the list loads asks for a model until the load preselects one`() {
        val viewModel = viewModel(settle = false)
        val field = viewModel.modelField!!

        assertFalse(viewModel.validate())
        assertTrue(field.missing.value)

        dispatcher.scheduler.advanceUntilIdle()
        assertEquals("anthropic/claude-haiku-5.5", viewModel.model())
        assertFalse(field.missing.value)
        assertTrue(viewModel.validate())
    }

    @Test
    fun `a saved model the provider offers is kept over the recommendation`() {
        val viewModel = viewModel(initialInstance = savedSetup("qwen/qwen-4-32b:free"), editing = true)

        assertEquals("qwen/qwen-4-32b:free", viewModel.model())
        assertNull(viewModel.modelField!!.warning)
        assertTrue(viewModel.validate())
    }

    @Test
    fun `a failed list turns the field into free text prefilled with the first recommended id`() {
        llmProvider.listModelsError = IOException("down")
        val viewModel = viewModel()
        val field = viewModel.modelField!!

        assertInstanceOf(ModelListState.Failed::class.java, field.list.value)
        assertEquals("claude-haiku-5-5", viewModel.model())
        assertNull(field.warning)
        // No offered-check without a list.
        assertTrue(viewModel.validate())

        field.selection.onValueChange(" ")
        assertFalse(viewModel.validate())
    }

    @Test
    fun `a failed list keeps the saved id when editing, and Retry loads the list`() {
        llmProvider.listModelsError = IOException("down")
        val viewModel = viewModel(initialInstance = savedSetup("openai/gpt-6-mini"), editing = true)
        val field = viewModel.modelField!!

        assertEquals("openai/gpt-6-mini", viewModel.model())

        llmProvider.listModelsError = null
        field.retry()
        dispatcher.scheduler.advanceUntilIdle()

        assertInstanceOf(ModelListState.Loaded::class.java, field.list.value)
        assertEquals("openai/gpt-6-mini", viewModel.model())
    }

    @Test
    fun `without a provider the field is disabled, Save is allowed and the first recommended id is saved`() {
        config = null
        val viewModel = viewModel()
        val field = viewModel.modelField!!

        assertEquals(ModelListState.Idle, field.list.value)
        assertEquals(ModelFieldWarning.NoProvider, field.warning)
        assertTrue(viewModel.validate())
        assertEquals("claude-haiku-5-5", viewModel.model())
        assertTrue(llmProvider.listModelsRequests.isEmpty())
    }

    @Test
    fun `without a provider or a recommendation no model is saved`() {
        config = null
        val viewModel = viewModel(llmScript(recommended = emptyList()))

        assertTrue(viewModel.validate())
        assertNull(viewModel.model())
    }

    @Test
    fun `the list is newest first with undated models last in API order`() {
        llmProvider.models =
            listOf(
                LlmModel("undated-a"),
                LlmModel("old", created = Instant.parse("2025-01-01T00:00:00Z")),
                LlmModel("undated-b"),
                LlmModel("new", created = Instant.parse("2026-01-01T00:00:00Z")),
            )
        val viewModel = viewModel()

        val loaded = viewModel.modelField!!.list.value as ModelListState.Loaded
        assertEquals(listOf("new", "old", "undated-a", "undated-b"), loaded.models.map { it.id })
    }

    @Test
    fun `a model the user picked is never replaced by a reload`() {
        val viewModel = viewModel()
        val field = viewModel.modelField!!
        field.selection.onValueChange("qwen/qwen-4-32b:free")

        field.retry()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals("qwen/qwen-4-32b:free", viewModel.model())
    }

    @Test
    fun `Retry picks up a provider set up since the field opened`() {
        val repository = InMemoryLlmProviderConfigRepository()
        val viewModel = viewModel(configRepository = repository)
        val field = viewModel.modelField!!
        assertEquals(ModelListState.Idle, field.list.value)

        runBlocking { repository.save(LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "key")) }
        field.retry()
        dispatcher.scheduler.advanceUntilIdle()

        assertInstanceOf(ModelListState.Loaded::class.java, field.list.value)
        assertNull(field.warning)
    }

    @Test
    fun `Retry while a load runs cancels it, so only the new one lands`() {
        llmProvider.listModelsLatencyMillis = 1_000
        val viewModel = viewModel()
        val field = viewModel.modelField!!
        dispatcher.scheduler.advanceTimeBy(500)
        llmProvider.models = listOf(LlmModel("second"))

        field.retry()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(2, llmProvider.listModelsRequests.size)
        assertEquals(listOf("second"), (field.list.value as ModelListState.Loaded).models.map { it.id })
    }
}
