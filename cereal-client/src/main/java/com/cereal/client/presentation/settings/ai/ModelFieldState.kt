package com.cereal.client.presentation.settings.ai

import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.settings.ai.ListSavedConnectionModelsInteractor
import com.cereal.client.application.interactor.settings.ai.SavedConnectionModels
import com.cereal.client.domain.model.llm.LlmModel
import com.cereal.client.domain.model.llm.LlmModelId
import com.cereal.client.domain.model.script.ScriptFeature
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.entryRecommendedModels
import com.cereal.client.presentation.view.UiText
import com.cereal.client.presentation.view.fields.state.StringTextFieldState
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the saved connection's model list stands. */
sealed interface ModelListState {
    /** No AI provider is set up. */
    data object Idle : ModelListState

    data object Loading : ModelListState

    /**
     * [models] newest first, undated ones last in the provider's order. [preset] and [host] are the saved
     * connection's, for the Free badge and the provider's name.
     */
    data class Loaded(
        val models: List<LlmModel>,
        val preset: LlmPreset,
        val host: String,
    ) : ModelListState

    /** The load failed with [error]; [message] is the reason, as Test connection words it. */
    data class Failed(
        val error: Exception,
    ) : ModelListState {
        val message: UiText get() = connectionFailureMessage(error)
    }
}

/**
 * The saved connection's model list, listed once per screen and shared by its model fields (one per entry), so
 * browsing entries doesn't list it again. Lists on the first field's [attach].
 */
class ModelListLoader(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val listSavedConnectionModelsInteractor: ListSavedConnectionModelsInteractor,
) {
    private val _list = mutableStateOf<ModelListState>(ModelListState.Loading)
    val list: State<ModelListState> = _list

    private val fields = mutableListOf<ModelFieldState>()
    private var loadJob: Job? = null

    /** [field] follows the list from now on, preselecting from it; the first one starts the load. */
    fun attach(field: ModelFieldState) {
        fields += field
        when {
            loadJob == null -> retry()
            _list.value != ModelListState.Loading -> field.onList(_list.value)
        }
    }

    /** Stops notifying the attached fields, e.g. once they're discarded; the list stays. */
    fun detachAll() = fields.clear()

    /** Lists the models again, e.g. after a failed load; also picks up a provider set up since. */
    fun retry() {
        loadJob?.cancel()
        _list.value = ModelListState.Loading
        loadJob =
            scope.launch(dispatcherProvider.io) {
                listSavedConnectionModelsInteractor(Interactor.None()) { result ->
                    withContext(dispatcherProvider.main) {
                        val list =
                            when (result) {
                                is SuspendableResult.Success -> result.value.toListState()
                                is SuspendableResult.Failure -> ModelListState.Failed(result.error)
                            }
                        // Preselect first, so the loaded list never shows without its pick.
                        fields.forEach { it.onList(list) }
                        _list.value = list
                    }
                }
            }
    }

    /** Like [retry], but only once a field has started a load: a screen without a model field lists nothing. */
    fun reload() {
        if (loadJob != null) retry()
    }

    private fun SavedConnectionModels.toListState(): ModelListState =
        when (this) {
            SavedConnectionModels.None -> {
                ModelListState.Idle
            }

            is SavedConnectionModels.Listed -> {
                // Stable, and nulls sort lowest: newest first, undated last in API order.
                ModelListState.Loaded(models.sortedByDescending { it.created }, LlmPreset.of(provider, host), host)
            }
        }
}

/**
 * The AI model of one task setup, as [ModelPicker] shows it: the pick, over a screen's shared [ModelListLoader].
 * Shared by the script configuration screen and the Home goal composer.
 *
 * [savedModel] is the setup's model when there is one (edit, duplicate, the previous goal run): it's shown as is,
 * never replaced. Without one, the first of [recommendedIds] the provider offers is preselected. [editing] only
 * words the no-provider warning.
 */
class ModelFieldState(
    private val modelList: ModelListLoader,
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

    /** [ModelListState.Idle] means no AI provider is set up. */
    val list: State<ModelListState> = modelList.list

    private val _missing = mutableStateOf(false)

    /** Save was tried without a model while one is needed: the field asks for a pick. */
    val missing: State<Boolean> = _missing

    /** Why the field can't be saved as it stands, or why nothing is preselected; null when there's nothing to say. */
    val warning: ModelFieldWarning? by derivedStateOf { warningFor(list.value, selection.text.trim()) }

    init {
        modelList.attach(this)
    }

    /** Lists the models again, for every field of the screen. */
    fun retry() = modelList.retry()

    /** The model to save: what's picked or typed, trimmed; null when empty. */
    fun model(): LlmModelId? = selection.text.trim().ifEmpty { null }

    /**
     * Whether Save may go ahead: always without a provider; otherwise a model must be picked and offered by the
     * loaded list (unchecked when the list failed, blocked while it loads). Marks the field when no model is
     * picked and no warning already says why.
     */
    fun validate(): Boolean {
        val list = list.value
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

    /** The list settled on [list]: preselect from it. */
    internal fun onList(list: ModelListState) {
        when (list) {
            is ModelListState.Loaded -> preselect(recommendedIds.firstOrNull { id -> list.models.any { it.id == id } })

            // Idle: saved unchecked, as there's no list to check it against. Failed: free text from here on, started
            // on the first recommendation, which a load would have checked.
            ModelListState.Idle, is ModelListState.Failed -> preselect(recommendedIds.firstOrNull())

            ModelListState.Loading -> Unit
        }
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
        fun forEntry(
            scriptPackage: ScriptPackage,
            variantId: String?,
            savedModel: LlmModelId?,
            modelList: ModelListLoader,
            editing: Boolean = false,
        ): ModelFieldState? =
            if (scriptPackage.manifest.declares(ScriptFeature.LLM)) {
                ModelFieldState(
                    modelList = modelList,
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
