package com.cereal.client.presentation.settings.ai

import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.settings.ai.ListSavedConnectionModelsInteractor
import com.cereal.client.application.interactor.settings.ai.SavedConnectionModels
import com.cereal.client.domain.model.llm.LlmModelId
import com.cereal.client.domain.model.script.ScriptFeature
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.entryRecommendedModels
import com.cereal.client.presentation.view.fields.state.StringTextFieldState
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The AI model of one task setup, as [ModelPicker] shows it: loads the saved connection's model list and holds
 * the pick. Shared by the script configuration screen and the Home goal composer.
 *
 * [savedModel] is the setup's model when there is one (edit, duplicate, the previous goal run): it's shown as is,
 * never replaced. Without one, the first of [recommendedIds] the provider offers is preselected. [editing] only
 * words the no-provider warning.
 */
class ModelFieldState(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val listSavedConnectionModelsInteractor: ListSavedConnectionModelsInteractor,
    val recommendedIds: List<LlmModelId>,
    private val savedModel: LlmModelId?,
    val editing: Boolean = false,
) {
    /** The picked model id; free text while the list failed to load. */
    val selection =
        StringTextFieldState(initialValue = savedModel.orEmpty(), onValueChange = {
            picked = true
            _missing.value = false
        })

    // Whether the user picked or typed since the field opened; a load then keeps their choice.
    private var picked = false

    private val _list = mutableStateOf<ModelListState>(ModelListState.Loading)

    /** [ModelListState.Idle] means no AI provider is set up. */
    val list: State<ModelListState> = _list

    private val _preset = mutableStateOf<LlmPreset?>(null)

    /** The saved connection's preset, for the Free badge and the provider's name; null without a provider. */
    val preset: State<LlmPreset?> = _preset

    private val _host = mutableStateOf<String?>(null)

    /** The saved connection's host, naming a provider no preset names. */
    val host: State<String?> = _host

    private val _missing = mutableStateOf(false)

    /** Save was tried without a model while one is needed: the field asks for a pick. */
    val missing: State<Boolean> = _missing

    private var loadJob: Job? = null

    /** Why the field can't be saved as it stands, or why nothing is preselected; null when there's nothing to say. */
    val warning: ModelFieldWarning? by derivedStateOf { warningFor(_list.value, selection.text.trim()) }

    init {
        load()
    }

    /** Loads the list again, e.g. after a failed load; also picks up a provider set up since. */
    fun retry() = load()

    /** The model to save: what's picked or typed, trimmed; null when empty. */
    fun model(): LlmModelId? = selection.text.trim().ifEmpty { null }

    /**
     * Whether Save may go ahead: always without a provider; otherwise a model must be picked and offered by the
     * loaded list (unchecked when the list failed, blocked while it loads). Marks the field when no model is
     * picked and no warning already says why.
     */
    fun validate(): Boolean {
        val list = _list.value
        val valid =
            when {
                list == ModelListState.Idle -> true
                model() == null -> false
                list is ModelListState.Loaded -> list.models.any { it.id == model() }
                list is ModelListState.Failed -> true
                else -> false
            }
        _missing.value = !valid && warning == null && model() == null
        return valid
    }

    /** Lists the saved connection's models; another call cancels a load still running. */
    private fun load() {
        loadJob?.cancel()
        _list.value = ModelListState.Loading
        loadJob =
            scope.launch(dispatcherProvider.io) {
                listSavedConnectionModelsInteractor(Interactor.None()) { result ->
                    withContext(dispatcherProvider.main) {
                        when (result) {
                            is SuspendableResult.Success -> loaded(result.value)
                            is SuspendableResult.Failure -> failed(result.error)
                        }
                    }
                }
            }
    }

    private fun loaded(result: SavedConnectionModels) {
        when (result) {
            SavedConnectionModels.None -> {
                _preset.value = null
                _host.value = null
                _list.value = ModelListState.Idle
                // Saved unchecked: there's no list to check it against.
                preselect(recommendedIds.firstOrNull())
            }

            is SavedConnectionModels.Listed -> {
                _preset.value = LlmPreset.of(result.provider, result.host)
                _host.value = result.host
                // Stable, and nulls sort lowest: newest first, undated last in API order.
                val models = result.models.sortedByDescending { it.created }
                preselect(recommendedIds.firstOrNull { id -> models.any { it.id == id } })
                _list.value = ModelListState.Loaded(models)
            }
        }
    }

    // Free text from here on: start it on the first recommendation, which a load would have checked.
    private fun failed(error: Exception) {
        preselect(recommendedIds.firstOrNull())
        _list.value = ModelListState.Failed(error)
    }

    /** Selects [id] (or nothing) unless the setup has a saved model or the user already picked. */
    private fun preselect(id: LlmModelId?) {
        if (picked || savedModel != null) return
        selection.text = id.orEmpty()
        // A Save tried while the list loaded asked for a pick: this is one.
        if (id != null) _missing.value = false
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

    companion object {
        /** The model field of [scriptPackage]'s entry [variantId]; null for a package that doesn't declare `llm`. */
        @Suppress("LongParameterList")
        fun forEntry(
            scriptPackage: ScriptPackage,
            variantId: String?,
            savedModel: LlmModelId?,
            scope: CoroutineScope,
            dispatcherProvider: CoroutinesDispatcherProvider,
            listSavedConnectionModelsInteractor: ListSavedConnectionModelsInteractor,
            editing: Boolean = false,
        ): ModelFieldState? =
            if (scriptPackage.manifest.declares(ScriptFeature.LLM)) {
                ModelFieldState(
                    scope = scope,
                    dispatcherProvider = dispatcherProvider,
                    listSavedConnectionModelsInteractor = listSavedConnectionModelsInteractor,
                    recommendedIds = scriptPackage.entryRecommendedModels(variantId),
                    savedModel = savedModel,
                    editing = editing,
                )
            } else {
                null
            }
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
        val recommendedIds: List<LlmModelId>,
    ) : ModelFieldWarning

    /** The selected [id] isn't in the provider's list: Save is blocked until an offered model is picked. */
    data class NotOffered(
        val id: LlmModelId,
    ) : ModelFieldWarning
}
