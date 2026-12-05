package com.cereal.client.application.interactor.llm

import com.cereal.client.domain.model.exception.LlmCallException
import com.cereal.client.domain.model.llm.LlmCompletionRequest
import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.domain.model.llm.LlmMessage
import com.cereal.client.domain.model.llm.LlmProviderType
import com.cereal.client.domain.model.llm.LlmToolChoice
import com.cereal.client.domain.model.llm.LlmUserPart
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryLlmProviderConfigRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryLlmProvider
import fixtures.aScriptPackageInstance
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class CompleteLlmRequestInteractorTest {
    private val configRepository = InMemoryLlmProviderConfigRepository()
    private val scriptInstanceRepository = InMemoryScriptInstanceRepository()
    private val llmProvider = InMemoryLlmProvider()
    private val interactor = CompleteLlmRequestInteractor(configRepository, scriptInstanceRepository, llmProvider)

    private val setup = aScriptPackageInstance(id = "setup-1", packageName = "com.example.agent")
    private val params =
        CompleteLlmRequestInteractor.Params(
            scriptPackageInstanceId = setup.id,
            request =
                LlmCompletionRequest(
                    system = null,
                    messages = listOf(LlmMessage.User(listOf(LlmUserPart.Text("Hi")))),
                    tools = emptyList(),
                    toolChoice = LlmToolChoice.AUTO,
                    responseSchemaJson = null,
                    maxTokens = 1024,
                ),
        )

    private suspend fun connect() = configRepository.save(LlmConnection.of(LlmProviderType.ANTHROPIC, "https://api.anthropic.com/v1", "sk-test"))

    @Test
    fun `uses the task setup's model with the saved connection`() =
        runTest {
            connect()
            scriptInstanceRepository.seed(listOf(setup.copy(model = "claude-opus-5-5")))

            val completion = interactor.run(params)

            val call = llmProvider.requests.single()
            assertEquals("claude-opus-5-5", call.model)
            assertEquals("https://api.anthropic.com/v1", call.connection.baseUrl.value)
            assertEquals("claude-opus-5-5", completion.model)
        }

    @Test
    fun `reads the task setup's model fresh on every call`() =
        runTest {
            connect()
            scriptInstanceRepository.seed(listOf(setup.copy(model = "claude-opus-5-5")))
            interactor.run(params)

            scriptInstanceRepository.updateScriptPackageInstance(setup.copy(model = "claude-haiku-5-5"))
            interactor.run(params)

            assertEquals(listOf("claude-opus-5-5", "claude-haiku-5-5"), llmProvider.requests.map { it.model })
        }

    @Test
    fun `no connection throws NotConfigured before any call`() =
        runTest {
            scriptInstanceRepository.seed(listOf(setup.copy(model = "claude-opus-5-5")))

            assertThrows<LlmCallException.NotConfigured> { interactor.run(params) }

            assertTrue(llmProvider.requests.isEmpty())
        }

    @Test
    fun `no model on the task setup throws NotConfigured before any call`() =
        runTest {
            connect()
            scriptInstanceRepository.seed(listOf(setup))

            val error = assertThrows<LlmCallException.NotConfigured> { interactor.run(params) }

            assertEquals("No AI model is set for this task setup. Stop the task, then use Edit to pick one.", error.message)
            assertTrue(llmProvider.requests.isEmpty())
        }

    @Test
    fun `a task setup that no longer exists throws NotConfigured before any call`() =
        runTest {
            connect()

            val error = assertThrows<LlmCallException.NotConfigured> { interactor.run(params) }

            assertEquals("This task setup no longer exists. Stop the task.", error.message)
            assertTrue(llmProvider.requests.isEmpty())
        }
}
