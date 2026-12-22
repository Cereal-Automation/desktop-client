package com.cereal.client.presentation.home

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.FlowInteractor
import com.cereal.client.application.interactor.settings.ai.ConnectLlmProviderInteractor
import com.cereal.client.application.interactor.settings.ai.GetLlmProviderConfigInteractor
import com.cereal.client.domain.model.exception.InvalidLlmProviderConfigException
import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.settings.ai.LlmPreset
import com.cereal.client.presentation.settings.ai.LlmPresetFormState
import com.cereal.client.presentation.settings.ai.connectionFailureMessage
import com.cereal.client.presentation.view.UiText
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The connected AI provider as Home shows it: the provider only, since each task setup picks its model. */
data class AiProviderUiModel(
    val preset: LlmPreset,
)

sealed interface HomeAiProviderState {
    /** Not read yet. */
    data object Loading : HomeAiProviderState

    /** The saved connection couldn't be read. */
    data object Failed : HomeAiProviderState

    data object None : HomeAiProviderState

    data class Configured(
        val provider: AiProviderUiModel,
    ) : HomeAiProviderState
}

/**
 * Home's AI provider: read when Home opens (so a removal in Settings shows on return), and the setup
 * card's preset form and Connect when there is none.
 */
@OptIn(FlowPreview::class)
class HomeAiProviderViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val getLlmProviderConfigInteractor: GetLlmProviderConfigInteractor,
    private val connectLlmProviderInteractor: ConnectLlmProviderInteractor,
    private val errorResolver: ErrorResolver,
) {
    private val _state = mutableStateOf<HomeAiProviderState>(HomeAiProviderState.Loading)
    val state: State<HomeAiProviderState> = _state

    /** The setup card's preset form; Gemini's free tier is pre-selected. */
    val setup = LlmPresetFormState(initial = LlmPreset.GEMINI)

    private val _connectError = mutableStateOf<UiText?>(null)
    val connectError: State<UiText?> = _connectError

    private val _isConnecting = mutableStateOf(false)
    val isConnecting: State<Boolean> = _isConnecting
    private var connectJob: Job? = null

    val errorAction = errorResolver.errorAction

    init {
        load()
    }

    /** Try again after [HomeAiProviderState.Failed]. */
    fun onRetryLoad() {
        if (_state.value != HomeAiProviderState.Failed) return
        _state.value = HomeAiProviderState.Loading
        load()
    }

    private fun load() {
        scope.launch(dispatcherProvider.io) {
            val result = getLlmProviderConfigInteractor(FlowInteractor.None()).first()
            withContext(dispatcherProvider.main) {
                when (result) {
                    is SuspendableResult.Success -> {
                        show(result.value)
                    }

                    is SuspendableResult.Failure -> {
                        _state.value = HomeAiProviderState.Failed
                        errorResolver.setError(result.error)
                    }
                }
            }
        }
    }

    private fun show(connection: LlmConnection?) {
        _state.value = connection?.let { HomeAiProviderState.Configured(AiProviderUiModel(LlmPreset.of(it))) } ?: HomeAiProviderState.None
    }

    fun onSelectPreset(preset: LlmPreset) {
        if (!setup.select(preset)) return
        // A Connect still running is for the previous provider: its result doesn't belong under this one.
        connectJob?.cancel()
        _isConnecting.value = false
        _connectError.value = null
    }

    /** Tests the connection, then saves; nothing is saved when the test fails. */
    fun onConnect() {
        if (_isConnecting.value) return
        val params = setup.saveParams() ?: return
        setup.clearFieldErrors()
        _connectError.value = null
        _isConnecting.value = true
        connectJob =
            scope.launch(dispatcherProvider.io) {
                connectLlmProviderInteractor(params) { result ->
                    withContext(dispatcherProvider.main) {
                        _isConnecting.value = false
                        when (result) {
                            is SuspendableResult.Success -> {
                                show(result.value)
                            }

                            is SuspendableResult.Failure -> {
                                val error = result.error
                                if (error is InvalidLlmProviderConfigException) {
                                    setup.showError(error.field, error.message)
                                } else {
                                    _connectError.value = connectionFailureMessage(error)
                                }
                            }
                        }
                    }
                }
            }
    }
}
