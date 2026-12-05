package com.cereal.client.application.interactor.llm

import com.cereal.client.application.Interactor
import com.cereal.client.application.SensitiveParams
import com.cereal.client.application.exception.ScriptInstanceNotFoundException
import com.cereal.client.domain.model.exception.LlmCallException
import com.cereal.client.domain.model.llm.LlmCompletion
import com.cereal.client.domain.model.llm.LlmCompletionRequest
import com.cereal.client.domain.provider.LlmProvider
import com.cereal.client.domain.repository.LlmProviderConfigRepository
import com.cereal.client.domain.repository.ScriptInstanceRepository

/**
 * Makes one model call with the app-wide connection (Settings → AI) and the task setup's model, both read
 * fresh on every call so a saved change reaches the next call. Throws [LlmCallException.NotConfigured]
 * before any network call when no provider is set up, or the task setup is gone or has no model.
 *
 * The SDK bridge calls [run] directly: [invoke] would fold the typed [LlmCallException]s into a generic
 * failure.
 */
class CompleteLlmRequestInteractor(
    private val llmProviderConfigRepository: LlmProviderConfigRepository,
    private val scriptInstanceRepository: ScriptInstanceRepository,
    private val llmProvider: LlmProvider,
) : Interactor<LlmCompletion, CompleteLlmRequestInteractor.Params>() {
    override suspend fun run(params: Params): LlmCompletion {
        val connection = llmProviderConfigRepository.get() ?: throw LlmCallException.NotConfigured()
        val model =
            try {
                scriptInstanceRepository.getModel(params.scriptPackageInstanceId)
            } catch (_: ScriptInstanceNotFoundException) {
                // Deleted while its task runs: the script gets a typed failure, not a raw one.
                throw LlmCallException.NotConfigured(NO_SETUP)
            } ?: throw LlmCallException.NotConfigured(NO_MODEL)
        return try {
            llmProvider.complete(connection, model, params.request)
        } catch (e: LlmCallException.InvalidRequest) {
            // The task log names where the model is missing: fall back to the connection's host.
            if (e.missingModel == null || e.providerHost != null) throw e
            throw LlmCallException.InvalidRequest(e.message.orEmpty(), e.cause ?: e, e.missingModel, connection.baseUrl.host ?: connection.baseUrl.value)
        }
    }

    /** Sensitive: prompts and images are user/page content that must not reach Sentry. */
    data class Params(
        /** The task setup whose model the call uses. */
        val scriptPackageInstanceId: String,
        val request: LlmCompletionRequest,
    ) : SensitiveParams

    private companion object {
        const val NO_SETUP = "This task setup no longer exists. Stop the task."
        const val NO_MODEL = "No AI model is set for this task setup. Stop the task, then use Edit to pick one."
    }
}
