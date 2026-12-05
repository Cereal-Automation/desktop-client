package com.cereal.client.presentation.settings.ai

import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.FlowInteractor
import com.cereal.client.application.interactor.settings.ai.GetLlmProviderConfigInteractor
import com.cereal.client.application.interactor.settings.ai.ListLlmModelsInteractor
import com.cereal.client.presentation.view.fields.state.StringTextFieldState
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The AI model of one task setup, as [ModelPicker] shows it: reads the saved connection, loads its model list,
 * and holds the pick. Shared by the script configuration screen and the Home goal composer.
 *
 * [savedModel] is the setup's model when there is one (edit, duplicate): it's shown as is, never replaced. Without
 * one, the first of [recommendedIds] the provider offers is preselected. [editing] only words the no-provider warning.
 */
@OptIn(FlowPreview::class)
class ModelFieldState(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val getLlmProviderConfigInteractor: GetLlmProviderConfigInteractor,
    private val listLlmModelsInteractor: ListLlmModelsInteractor,
    val recommendedIds: List<String>,
    private val savedModel: String?,
    val editing: Boolean = false,
) {
    /** The picked model id; free text while the list failed to load. */
    val selection =
        StringTextFieldState(initialValue = savedModel.orEmpty(), onValueChange = {
            picked = true
            it.resetValidationErrors()
        })

    // Whether the user picked or typed since the field opened; a load then keeps their choice.
    private var picked = false

    private val _list = mutableStateOf<ModelListState>(ModelListState.Loading)

    /** [ModelListState.Idle] means no AI provider is set up. */
    val list: State<ModelListState> = _list

    private val _preset = mutableStateOf<LlmPreset?>(null)

    /** The saved connection's preset, for the Free badge and the provider's name; null without a provider. */
    val preset: State<LlmPreset?> = _preset

    /** The saved connection's host, naming a provider no preset names. */
    var host: String? = null
        private set

    private var loadJob: Job? = null

    /** Why the field can't be saved as it stands, or why nothing is preselected; null when there's nothing to say. */
    val warning: ModelFieldWarning? by derivedStateOf { warningFor(_list.value, selection.text.trim()) }

    init {
        load()
    }

    /** Loads the list again, e.g. after a failed load; also picks up a provider set up since. */
    fun retry() = load()

    /** The model to save: what's picked or typed, trimmed; null when empty. */
    fun model(): String? = selection.text.trim().ifEmpty { null }

    /**
     * Whether Save may go ahead: always without a provider; otherwise a model must be picked and, once the list
     * is loaded, offered. Marks the field when it isn't.
     */
    fun validate(): Boolean {
        val list = _list.value
        val valid =
            when {
                list == ModelListState.Idle -> true
                model() == null -> false
                list is ModelListState.Loaded -> list.models.any { it.id == model() }
                else -> true
            }
        selection.showError(if (valid || warning != null) null else PICK_A_MODEL)
        return valid
    }

    /** Reads the saved connection, then lists its models; another call cancels a load still running. */
    private fun load() {
        loadJob?.cancel()
        _list.value = ModelListState.Loading
        loadJob =
            scope.launch(dispatcherProvider.io) {
                val config =
                    when (val result = getLlmProviderConfigInteractor(FlowInteractor.None()).first()) {
                        is SuspendableResult.Success -> result.value
                        is SuspendableResult.Failure -> return@launch withContext(dispatcherProvider.main) { failed(result.error) }
                    }
                if (config == null) {
                    withContext(dispatcherProvider.main) {
                        _preset.value = null
                        host = null
                        _list.value = ModelListState.Idle
                        // Saved unchecked: there's no list to check it against.
                        preselect(recommendedIds.firstOrNull())
                    }
                    return@launch
                }
                withContext(dispatcherProvider.main) {
                    _preset.value = LlmPreset.of(config)
                    host = config.baseUrl.host
                }
                val connection = config.connection
                val params = ListLlmModelsInteractor.Params(connection.provider, connection.baseUrl.value, connection.apiKey?.reveal().orEmpty())
                listLlmModelsInteractor(params) { result ->
                    withContext(dispatcherProvider.main) {
                        when (result) {
                            is SuspendableResult.Success -> {
                                // Stable, and nulls sort lowest: newest first, undated last in API order.
                                val models = result.value.sortedByDescending { it.created }
                                preselect(recommendedIds.firstOrNull { id -> models.any { it.id == id } })
                                _list.value = ModelListState.Loaded(models)
                            }

                            is SuspendableResult.Failure -> {
                                failed(result.error)
                            }
                        }
                    }
                }
            }
    }

    // Free text from here on: start it on the first recommendation, which a load would have checked.
    private fun failed(error: Exception) {
        preselect(recommendedIds.firstOrNull())
        _list.value = ModelListState.Failed(error)
    }

    /** Selects [id] (or nothing) unless the setup has a saved model or the user already picked. */
    private fun preselect(id: String?) {
        if (!picked && savedModel == null) selection.text = id.orEmpty()
    }

    private fun warningFor(
        list: ModelListState,
        id: String,
    ): ModelFieldWarning? =
        when (list) {
            ModelListState.Idle -> {
                ModelFieldWarning.NoProvider
            }

            is ModelListState.Loaded -> {
                when {
                    id.isNotEmpty() && list.models.none { it.id == id } -> ModelFieldWarning.NotOffered(id)
                    id.isNotEmpty() -> null
                    recommendedIds.isEmpty() -> ModelFieldWarning.NoRecommendation
                    recommendedIds.none { rec -> list.models.any { it.id == rec } } -> ModelFieldWarning.NoneOffered(recommendedIds)
                    else -> null
                }
            }

            else -> {
                null
            }
        }

    private companion object {
        const val PICK_A_MODEL = "Pick a model to save."
    }
}

/** What [ModelPicker] says under the model field. */
sealed interface ModelFieldWarning {
    /** No AI provider is set up: the field is disabled and Save allowed. */
    data object NoProvider : ModelFieldWarning

    /** The script recommends no model and none is picked. */
    data object NoRecommendation : ModelFieldWarning

    /** None of the script's [recommendedIds] is offered and none is picked. */
    data class NoneOffered(
        val recommendedIds: List<String>,
    ) : ModelFieldWarning

    /** The selected [id] isn't in the provider's list: Save is blocked until an offered model is picked. */
    data class NotOffered(
        val id: String,
    ) : ModelFieldWarning
}
