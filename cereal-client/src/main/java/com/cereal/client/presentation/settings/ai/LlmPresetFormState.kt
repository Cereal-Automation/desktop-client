package com.cereal.client.presentation.settings.ai

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.interactor.settings.ai.ConnectLlmProviderInteractor
import com.cereal.client.application.interactor.settings.ai.ListLlmModelsInteractor
import com.cereal.client.domain.model.llm.LlmConnection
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

    /** Keys typed for presets the user switched away from, so clicking back doesn't lose them. Memory only. */
    private val typedKeys = mutableMapOf<LlmPreset, String>()

    init {
        select(initial)
    }

    /**
     * Switching preset resets the base URL to the preset's and shows the key last typed for that preset (none at
     * first), so a key is never sent to another provider's host, even between presets of the same provider type.
     * Selecting null (Remove) forgets every typed key. Returns false (and changes nothing) when [preset] is
     * already selected.
     */
    fun select(preset: LlmPreset?): Boolean {
        if (preset == _preset.value) return false
        _preset.value?.let { typedKeys[it] = apiKeyState.text }
        if (preset == null) typedKeys.clear()
        _preset.value = preset
        _customBaseUrl.value = false
        baseUrlState.text = preset?.baseUrl.orEmpty()
        apiKeyState.text = preset?.let { typedKeys[it] }.orEmpty()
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

    fun saveParams(): ConnectLlmProviderInteractor.Params? = _preset.value?.let { ConnectLlmProviderInteractor.Params(it.provider, baseUrlState.text, apiKeyState.text) }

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
