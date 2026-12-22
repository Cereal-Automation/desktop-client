package com.cereal.client.presentation.home

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.agent.isAiBrowserAgent
import com.cereal.client.application.interactor.agent.GetPreviousRunModelsInteractor
import com.cereal.client.application.interactor.agent.GoalRunFormPrefill
import com.cereal.client.application.interactor.agent.NoNotificationChannelsException
import com.cereal.client.application.interactor.agent.PrefillGoalRunFormInteractor
import com.cereal.client.application.interactor.agent.StartGoalRunInteractor
import com.cereal.client.application.interactor.script.GetScriptConfigDefinitionInteractor
import com.cereal.client.application.interactor.script.GetScriptsInteractor
import com.cereal.client.application.interactor.script.GetSdkVersionInteractor
import com.cereal.client.application.interactor.settings.ai.ListSavedConnectionModelsInteractor
import com.cereal.client.application.interactor.task.StartAllTasksInScriptPackageInstanceInteractor
import com.cereal.client.domain.model.llm.LlmModelId
import com.cereal.client.domain.model.script.ScriptConfigurationValues
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.script.configuration.ConfigItemType
import com.cereal.client.domain.model.script.configuration.ConfigurationItem
import com.cereal.client.domain.model.script.configuration.ScriptConfigurationItemDefinition
import com.cereal.client.domain.model.script.entry
import com.cereal.client.domain.model.script.entryIds
import com.cereal.client.domain.model.script.entryName
import com.cereal.client.domain.model.script.isClientUpdateRequired
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.error.handleFailureOrElse
import com.cereal.client.presentation.settings.ai.ModelFieldState
import com.cereal.client.presentation.settings.ai.ModelListLoader
import com.cereal.client.presentation.tasks.script.overview.ScriptEntryOption
import com.cereal.client.presentation.tasks.script.overview.configuration.RawScriptConfigValues
import com.cereal.client.presentation.tasks.script.overview.configuration.model.ConfigurationItemsFormSection
import com.cereal.client.presentation.tasks.script.overview.configuration.validate
import com.cereal.client.presentation.view.fields.state.FormFieldState
import com.cereal.sdk.statemodifier.ScriptConfig
import com.cereal.sdk.statemodifier.Visibility
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.swiftzer.semver.SemVer

/** What fills the composer slot on Home: the first state in [homeComposerSlot]'s order that matches. */
sealed interface HomeComposerSlot {
    /** The installed scripts or the AI provider aren't read yet: nothing shows, so no wrong card flashes. */
    data object Loading : HomeComposerSlot

    /** The installed scripts couldn't be read, e.g. offline: a card with Try again. */
    data object LoadFailed : HomeComposerSlot

    data object NotInstalled : HomeComposerSlot

    data object UpdateRequired : HomeComposerSlot

    data object Composer : HomeComposerSlot

    /** No AI provider configured: the "connect an AI model" card, over a greyed-out composer. */
    data object NoAiProvider : HomeComposerSlot
}

/** Ordered checks; the first match wins. */
fun homeComposerSlot(
    agent: ScriptPackage?,
    sdkVersion: SemVer,
    hasAiProvider: Boolean,
): HomeComposerSlot =
    when {
        agent == null -> HomeComposerSlot.NotInstalled
        agent.isClientUpdateRequired(sdkVersion) -> HomeComposerSlot.UpdateRequired
        !hasAiProvider -> HomeComposerSlot.NoAiProvider
        else -> HomeComposerSlot.Composer
    }

/**
 * Whether Home shows this field: one the run needs a value for. That is a field the script marks
 * [Visibility.VisibleRequired] right now, or any non-null one not [Visibility.Hidden], prefilled with its
 * default when it has one. Nullable fields, and fields in a collapsed section (the script's advanced
 * settings, such as the agent's step and cost caps), stay behind More options.
 */
fun ScriptConfigurationItemDefinition.isShownOnHome(config: ScriptConfig): Boolean =
    when (stateModifier?.getVisibility(config)) {
        Visibility.Hidden -> false
        Visibility.VisibleRequired -> true
        else -> !isNullable && section?.collapsed != true
    }

/**
 * Field types Home renders inline, and lists whose row fields are all such types (Sign-in secrets);
 * files, proxies and datasets need the generic form's dialogs.
 */
private val ScriptConfigurationItemDefinition.isRenderableOnHome: Boolean
    get() =
        when (val type = type) {
            is ConfigItemType.ListConfigItem -> type.items.all { it.isRenderableOnHome }

            ConfigItemType.StringConfigItem,
            ConfigItemType.SecretConfigItem,
            ConfigItemType.IntConfigItem,
            ConfigItemType.FloatConfigItem,
            ConfigItemType.DoubleConfigItem,
            ConfigItemType.BooleanConfigItem,
            is ConfigItemType.EnumConfigItem,
            -> true

            else -> false
        }

sealed interface HomeDialog {
    data object NoNotificationChannelsWarning : HomeDialog

    /**
     * The agent's generic script config form, prefilled from the composer. [startOnCreate] when Start fell
     * back to it, so launching the form still leaves a running goal run.
     */
    data class MoreOptions(
        val prefill: GoalRunFormPrefill,
        val startOnCreate: Boolean,
    ) : HomeDialog
}

/** Home's composer slot and the goal composer. The AI setup card and the install card have their own ViewModels. */
@Suppress("LongParameterList")
class HomeViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val getScriptsInteractor: GetScriptsInteractor,
    private val getSdkVersionInteractor: GetSdkVersionInteractor,
    private val getScriptConfigDefinitionInteractor: GetScriptConfigDefinitionInteractor,
    private val prefillGoalRunFormInteractor: PrefillGoalRunFormInteractor,
    private val startGoalRunInteractor: StartGoalRunInteractor,
    private val startAllTasksInScriptPackageInstanceInteractor: StartAllTasksInScriptPackageInstanceInteractor,
    private val errorResolver: ErrorResolver,
    listSavedConnectionModelsInteractor: ListSavedConnectionModelsInteractor,
    private val getPreviousRunModelsInteractor: GetPreviousRunModelsInteractor,
) {
    private val _slot = mutableStateOf<HomeComposerSlot>(HomeComposerSlot.Loading)
    val slot: State<HomeComposerSlot> = _slot

    /** The selected entry's form: Home renders [composerFields] of it. Null until the definition loads. */
    private val _composerForm = mutableStateOf<ConfigurationItemsFormSection?>(null)
    val composerForm: State<ConfigurationItemsFormSection?> = _composerForm

    /** The agent's entries for the composer's picker: its variants in manifest order, or its default entry without them. */
    val entryOptions = mutableStateOf<List<ScriptEntryOption>>(emptyList())
    val selectedEntry = mutableStateOf<ScriptEntryOption?>(null)

    // One form per entry, so switching back keeps what was typed there; rebuilt when the agent updates.
    private val forms = mutableMapOf<String?, ConfigurationItemsFormSection>()

    /** The selected entry's AI model field; null for an agent that doesn't declare `llm`. Kept across runs. */
    private val _modelField = mutableStateOf<ModelFieldState?>(null)
    val modelField: State<ModelFieldState?> = _modelField

    // One per entry, like [forms]: each entry recommends its own models. All share one model list.
    private val modelFields = mutableMapOf<String?, ModelFieldState>()
    private val modelList = ModelListLoader(scope, dispatcherProvider, listSavedConnectionModelsInteractor)

    // Each entry's previous run's model: a new field starts on it, as on Edit.
    private var previousModels = emptyMap<String?, LlmModelId>()

    /** The agent version [entryOptions], [forms] and [modelFields] were built for; null before the first. */
    private var entriesVersionCode: Long? = null

    val dialog = mutableStateOf<HomeDialog?>(null)
    val isStarting = mutableStateOf(false)
    private var isOpeningMoreOptions = false

    /** The task a start just launched: the screen opens Tasks on it. */
    private val _startedTaskId = mutableStateOf<String?>(null)
    val startedTaskId: State<String?> = _startedTaskId
    val errorAction = errorResolver.errorAction

    private var agent: ScriptPackage? = null

    /** Set once the installed scripts have loaded; the slot stays [HomeComposerSlot.Loading] until then. */
    private var clientSdk: SemVer? = null

    /** Whether an AI provider is configured; null until known, which keeps the slot [HomeComposerSlot.Loading]. */
    private var hasAiProvider: Boolean? = null

    init {
        loadAgent()
    }

    /** Try again on the [HomeComposerSlot.LoadFailed] card. */
    fun onRetryLoad() {
        if (_slot.value != HomeComposerSlot.LoadFailed) return
        _slot.value = HomeComposerSlot.Loading
        loadAgent()
    }

    private fun loadAgent() {
        scope.launch(dispatcherProvider.io) {
            var sdkVersion: SemVer? = null
            getSdkVersionInteractor(Interactor.None()) { result ->
                when (result) {
                    is SuspendableResult.Success -> {
                        sdkVersion = result.value
                    }

                    is SuspendableResult.Failure -> {
                        onLoadFailed(result.error)
                    }
                }
            }
            val clientSdk = sdkVersion ?: return@launch
            getScriptsInteractor(Interactor.None()).collectLatest { result ->
                when (result) {
                    is SuspendableResult.Success -> showAgent(result.value.firstOrNull { it.isAiBrowserAgent }, clientSdk)
                    is SuspendableResult.Failure -> onLoadFailed(result.error)
                }
            }
        }
    }

    private suspend fun showAgent(
        installed: ScriptPackage?,
        clientSdk: SemVer,
    ) {
        val rebuild = withContext(dispatcherProvider.main) { onScriptsLoaded(installed, clientSdk) }
        if (installed == null || !rebuild) return
        // Read here, off the main thread: a newer emission cancels a read that's gone stale.
        val previousModels = previousRunModels(installed)
        withContext(dispatcherProvider.main) { onAgentUpdated(installed, previousModels) }
    }

    private suspend fun onLoadFailed(error: Exception) {
        withContext(dispatcherProvider.main) {
            errorResolver.setError(error)
            // Once loaded, what's on screen still works.
            if (clientSdk == null) _slot.value = HomeComposerSlot.LoadFailed
        }
    }

    /**
     * Shows [installed] in the slot; true when it's new or updated, so its entries need rebuilding. Its old forms are
     * dropped now: until [onAgentUpdated] the composer is detached and Start has nothing to use.
     */
    private fun onScriptsLoaded(
        installed: ScriptPackage?,
        clientSdk: SemVer,
    ): Boolean {
        val rebuild = installed != null && installed.manifest.versionCode != entriesVersionCode
        agent = installed
        if (rebuild) {
            forms.clear()
            modelFields.clear()
            modelList.detachAll()
            _composerForm.value = null
            _modelField.value = null
        }
        this.clientSdk = clientSdk
        updateSlot()
        return rebuild
    }

    /** Each entry's previous run's model; unreadable previous runs only cost the preselection. */
    private suspend fun previousRunModels(agent: ScriptPackage): Map<String?, LlmModelId> {
        var models = emptyMap<String?, LlmModelId>()
        getPreviousRunModelsInteractor(GetPreviousRunModelsInteractor.Params(agent)) { result ->
            (result as? SuspendableResult.Success)?.let { models = it.value }
        }
        return models
    }

    /** Fed from Home's AI provider state: whether a provider is configured now. */
    fun onAiProviderChanged(configured: Boolean) {
        // A connection set up or changed since the fields loaded: list its models.
        if (configured && hasAiProvider != null) modelList.reload()
        hasAiProvider = configured
        updateSlot()
    }

    private fun updateSlot() {
        val sdk = clientSdk ?: return
        val hasAiProvider = hasAiProvider ?: return
        _slot.value = homeComposerSlot(agent, sdk, hasAiProvider)
    }

    /**
     * A newly installed or updated agent: rebuild its entries and forms, staying on the picked entry while it exists.
     * The model fields start on [previousModels].
     */
    private fun onAgentUpdated(
        agent: ScriptPackage,
        previousModels: Map<String?, LlmModelId>,
    ) {
        val options = agent.entryIds.map { ScriptEntryOption(it, agent.entryName(it)) }
        this.previousModels = previousModels
        entriesVersionCode = agent.manifest.versionCode
        entryOptions.value = options
        selectEntry(options.firstOrNull { it.variantId == selectedEntry.value?.variantId } ?: options.first())
    }

    /** Shows [option]'s form, loading it the first time that entry is picked. */
    fun selectEntry(option: ScriptEntryOption) {
        val agent = agent ?: return
        selectedEntry.value = option
        _composerForm.value = forms[option.variantId]
        _modelField.value =
            modelFields[option.variantId] ?: ModelFieldState
                .forEntry(
                    agent,
                    option.variantId,
                    savedModel = previousModels[option.variantId],
                    modelList = modelList,
                )?.also { modelFields[option.variantId] = it }
        if (_composerForm.value == null) loadComposerForm(agent, option.variantId)
    }

    private fun loadComposerForm(
        agent: ScriptPackage,
        variantId: String?,
    ) {
        scope.launch(dispatcherProvider.io) {
            getScriptConfigDefinitionInteractor(
                GetScriptConfigDefinitionInteractor.Params(agent, scriptPackageInstance = null, variantId = variantId),
            ) { result ->
                withContext(dispatcherProvider.main) {
                    result.handleFailureOrElse(errorResolver) { definition ->
                        // The agent updated while this loaded: its forms were rebuilt, so this one is stale.
                        if (this@HomeViewModel.agent?.manifest?.versionCode != agent.manifest.versionCode) return@handleFailureOrElse
                        // Home has no import dialog, so its fields offer no import.
                        val form = ConfigurationItemsFormSection(definition.mainConfiguration, onImportFile = null).apply { applyStateModifiers() }
                        forms[variantId] = form
                        // The user may have picked another entry while this one loaded.
                        if (selectedEntry.value?.variantId == variantId) _composerForm.value = form
                    }
                }
            }
        }
    }

    /** The fields Home has to show, in the script's order, rendered or not. Reads the form's state, so it follows edits. */
    private fun requiredFields(): List<Pair<ConfigurationItem, FormFieldState<*, *>>> {
        val form = _composerForm.value ?: return emptyList()
        val config = RawScriptConfigValues(form.getScriptConfigurationValues())
        return form.configurationItemToFieldState.entries
            .filter { it.key.definition.isShownOnHome(config) }
            .sortedBy { it.key.definition.position }
            .map { it.toPair() }
    }

    /** What the composer renders: the required fields of a type Home can show. */
    fun composerFields(): List<Pair<ConfigurationItem, FormFieldState<*, *>>> = requiredFields().filter { (item, _) -> item.definition.isRenderableOnHome }

    /** Only the live composer starts runs: never the greyed one under the AI setup card. */
    private fun canStart(): Boolean = _slot.value == HomeComposerSlot.Composer && hasAiProvider == true

    fun onStart() {
        val agent = agent
        val form = _composerForm.value
        if (agent == null || form == null || !canStart()) return
        val required = requiredFields()
        val rendered = required.filter { (item, _) -> item.definition.isRenderableOnHome }
        // Validate every shown field and the model (no short-circuit), so each one shows its own error.
        val modelValid = _modelField.value?.validate() ?: true
        if (!(rendered.map { (_, state) -> state.validate() } + modelValid).all { it }) return
        // A required field Home can't render, or an invalid one it doesn't show: the generic form shows every
        // field, so let the user fix it there.
        val values = form.getScriptConfigurationValues()
        val shown = rendered.map { (item, _) -> item.definition.key }.toSet()
        val unrendered = required.size != rendered.size
        val invalidHidden =
            agent
                .entry(selectedEntry.value?.variantId)
                .configuration
                .validate(values)
                .any { it.key !in shown }
        if (unrendered || invalidHidden) {
            openMoreOptions(agent, startOnCreate = true)
        } else {
            startGoalRun(agent, ignoreMissingNotificationChannels = false)
        }
    }

    fun onNoNotificationChannelsWarningAccepted() {
        dialog.value = null
        agent?.let { startGoalRun(it, ignoreMissingNotificationChannels = true) }
    }

    fun onDialogDismissed() {
        dialog.value = null
    }

    fun onMoreOptions() {
        val agent = agent ?: return
        if (!canStart()) return
        openMoreOptions(agent, startOnCreate = false)
    }

    /** The generic form created [instance]; when Start fell back to the form, run it right away. */
    fun onMoreOptionsInstanceCreated(instance: ScriptPackageInstance) {
        val startOnCreate = (dialog.value as? HomeDialog.MoreOptions)?.startOnCreate == true
        if (!startOnCreate) return
        scope.launch(dispatcherProvider.io) {
            startAllTasksInScriptPackageInstanceInteractor(StartAllTasksInScriptPackageInstanceInteractor.Params(instance)) { result ->
                withContext(dispatcherProvider.main) { result.handleFailureOrElse(errorResolver) { _startedTaskId.value = it.firstOrNull() } }
            }
        }
    }

    private fun openMoreOptions(
        agent: ScriptPackage,
        startOnCreate: Boolean,
    ) {
        // A double click would open it twice, and could create the Default group twice.
        if (isOpeningMoreOptions) return
        val configuration = configuration() ?: return
        isOpeningMoreOptions = true
        scope.launch(dispatcherProvider.io) {
            prefillGoalRunFormInteractor(PrefillGoalRunFormInteractor.Params(agent, configuration, selectedEntry.value?.variantId, model())) { result ->
                withContext(dispatcherProvider.main) {
                    isOpeningMoreOptions = false
                    result.handleFailureOrElse(errorResolver) { prefill ->
                        dialog.value = HomeDialog.MoreOptions(prefill, startOnCreate)
                    }
                }
            }
        }
    }

    private fun startGoalRun(
        agent: ScriptPackage,
        ignoreMissingNotificationChannels: Boolean,
    ) {
        // A second click can land before the disabled button renders.
        if (isStarting.value) return
        val configuration = configuration() ?: return
        isStarting.value = true
        scope.launch(dispatcherProvider.io) {
            startGoalRunInteractor(
                StartGoalRunInteractor.Params(agent, configuration, ignoreMissingNotificationChannels, selectedEntry.value?.variantId, model()),
            ) { result ->
                withContext(dispatcherProvider.main) {
                    isStarting.value = false
                    if (result is SuspendableResult.Failure && result.error is NoNotificationChannelsException) {
                        dialog.value = HomeDialog.NoNotificationChannelsWarning
                    } else {
                        result.handleFailureOrElse(errorResolver) { _startedTaskId.value = it.firstOrNull() }
                    }
                }
            }
        }
    }

    /** Every value of the form: what the composer shows plus the defaults it keeps. */
    private fun configuration(): ScriptConfigurationValues? = _composerForm.value?.getScriptConfigurationValues()

    private fun model(): String? = _modelField.value?.model()
}
