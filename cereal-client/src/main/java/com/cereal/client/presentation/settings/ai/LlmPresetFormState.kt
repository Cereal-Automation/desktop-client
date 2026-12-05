package com.cereal.client.presentation.settings.ai

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.interactor.settings.ai.ListLlmModelsInteractor
import com.cereal.client.application.interactor.settings.ai.SaveLlmProviderConfigInteractor
import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.domain.model.llm.LlmModel
import com.cereal.client.presentation.view.UiText
import com.cereal.client.presentation.view.fields.state.StringTextFieldState

/**
 * The preset tiles and connection fields rendered by [LlmPresetForm]. Hosts (Settings → AI, the Home
 * setup card) own one, add their own primary action, and build interactor params from it. Connection only:
 * each task setup picks its own model.
 */
class LlmPresetFormState(
    initial: LlmPreset? = null,
) {
    /** The chosen preset; null means none picked (no saved connection). */
    private val _preset = mutableStateOf<LlmPreset?>(null)
    val preset: State<LlmPreset?> = _preset

    private val _customBaseUrl = mutableStateOf(false)

    /**
     * Presets with a fixed host hide the base URL; a saved connection whose base URL differs from its preset's
     * (e.g. Anthropic behind a proxy) shows it, so it can be seen and edited.
     */
    val customBaseUrl: State<Boolean> = _customBaseUrl

    val baseUrlState = StringTextFieldState()
    val apiKeyState = StringTextFieldState()

    init {
        select(initial)
    }

    /**
     * Switching preset resets the base URL to the preset's and clears the key, so a key is never sent to another
     * provider's host, even between presets of the same provider type. Returns false (and changes nothing) when
     * [preset] is already selected.
     */
    fun select(preset: LlmPreset?): Boolean {
        if (preset == _preset.value) return false
        _preset.value = preset
        _customBaseUrl.value = false
        baseUrlState.text = preset?.baseUrl.orEmpty()
        apiKeyState.text = ""
        clearFieldErrors()
        return true
    }

    fun show(connection: LlmConnection) {
        val preset = LlmPreset.of(connection)
        _preset.value = preset
        _customBaseUrl.value = connection.baseUrl.value != preset.baseUrl
        baseUrlState.text = connection.baseUrl.value
        apiKeyState.text = connection.apiKey?.reveal().orEmpty()
    }

    fun connectionParams(): ListLlmModelsInteractor.Params? = _preset.value?.let { ListLlmModelsInteractor.Params(it.provider, baseUrlState.text, apiKeyState.text) }

    fun saveParams(): SaveLlmProviderConfigInteractor.Params? = _preset.value?.let { SaveLlmProviderConfigInteractor.Params(it.provider, baseUrlState.text, apiKeyState.text) }

    fun showError(
        field: LlmConnection.Field,
        message: String?,
    ) = fieldState(field).showError(message)

    fun clearFieldErrors() {
        LlmConnection.Field.entries.forEach { fieldState(it).resetValidationErrors() }
    }

    private fun fieldState(field: LlmConnection.Field) =
        when (field) {
            LlmConnection.Field.BASE_URL -> baseUrlState
            LlmConnection.Field.API_KEY -> apiKeyState
        }
}

/** Where the form's model list stands. */
sealed interface ModelListState {
    /** No valid connection yet: no preset, no key on a keyed preset, or an invalid base URL. */
    data object Idle : ModelListState

    /** A load is waiting out the debounce or running. */
    data object Loading : ModelListState

    /** [models] newest first; undated ones last, in the provider's order. */
    data class Loaded(
        val models: List<LlmModel>,
    ) : ModelListState

    /** The load failed with [error]; [message] is the reason, as Test connection words it. */
    data class Failed(
        val error: Exception,
    ) : ModelListState {
        val message: UiText get() = connectionFailureMessage(error)
    }
}
