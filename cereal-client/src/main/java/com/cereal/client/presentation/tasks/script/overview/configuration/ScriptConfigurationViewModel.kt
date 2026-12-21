package com.cereal.client.presentation.tasks.script.overview.configuration

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.interactor.files.ReadCustomDatasetFileInteractor
import com.cereal.client.application.interactor.files.ReadListFileInteractor
import com.cereal.client.application.interactor.files.ReadProxyFileInteractor
import com.cereal.client.application.interactor.script.GetScriptConfigDefinitionInteractor
import com.cereal.client.application.interactor.script.GetScriptPackageInstancesByPackageNameInteractor
import com.cereal.client.domain.model.datasets.CustomDatasetGroup
import com.cereal.client.domain.model.datasets.DatasetType
import com.cereal.client.domain.model.proxy.ProxyGroup
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.script.configuration.ConfigItemType
import com.cereal.client.domain.model.script.configuration.ConfigSection
import com.cereal.client.domain.model.script.configuration.ConfigurationItem
import com.cereal.client.domain.model.script.configuration.ListRows
import com.cereal.client.domain.model.script.configuration.ScriptConfigurationItemDefinition
import com.cereal.client.domain.model.script.entryInstructions
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.error.handleFailureOrElse
import com.cereal.client.presentation.settings.ai.ModelFieldState
import com.cereal.client.presentation.settings.ai.ModelListLoader
import com.cereal.client.presentation.tasks.script.overview.configuration.model.ConfigurationItemsForm
import com.cereal.client.presentation.tasks.script.overview.configuration.model.ConfigurationItemsFormSection
import com.cereal.client.presentation.tasks.script.overview.configuration.model.FileImportConfig
import com.cereal.client.presentation.tasks.script.overview.configuration.model.NotificationOverridesForm
import com.cereal.client.presentation.util.InteractorRunner
import com.cereal.client.presentation.view.fields.state.DropDownFieldState
import com.cereal.client.presentation.view.fields.state.FormFieldState
import com.cereal.client.presentation.view.fields.state.ListFieldState
import com.cereal.sdk.statemodifier.Visibility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

// Constructor parameters are injected dependencies and screen arguments.
@Suppress("LongParameterList")
class ScriptConfigurationViewModel(
    private val scriptPackage: ScriptPackage,
    val initialScriptPackageInstance: ScriptPackageInstance?,
    /** The entry being configured; null is the package's default entry. */
    private val variantId: String? = null,
    /** Saves [initialScriptPackageInstance] in place; only words the model field's no-provider warning. */
    editing: Boolean = false,
    private val scope: CoroutineScope,
    private val errorResolver: ErrorResolver,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val getScriptConfigDefinitionInteractor: GetScriptConfigDefinitionInteractor,
    private val getScriptPackageInstancesByPackageNameInteractor: GetScriptPackageInstancesByPackageNameInteractor,
    private val readCustomDatasetFileInteractor: ReadCustomDatasetFileInteractor,
    private val readProxyFileInteractor: ReadProxyFileInteractor,
    private val readListFileInteractor: ReadListFileInteractor,
    /** The model list, shared with the screen's other entries' forms. */
    modelList: ModelListLoader,
) {
    val scriptConfigurationForm: MutableState<ConfigurationItemsForm?> = mutableStateOf(null)
    val notificationOverridesForm = NotificationOverridesForm()
    val showIndicatesRequiredFieldsHint = mutableStateOf(true)
    val errorAction = errorResolver.errorAction
    val fileImportConfig = mutableStateOf<FileImportConfig?>(null)
    val listReplaceConfirmation = mutableStateOf<ListReplaceConfirmation?>(null)
    val scriptInstructions: String? = scriptPackage.entryInstructions(variantId)
    val existingInstances: MutableState<List<ScriptPackageInstance>> = mutableStateOf(emptyList())

    /** The AI model field; null for a script that doesn't declare `llm`. */
    val modelField: ModelFieldState? =
        ModelFieldState.forEntry(
            scriptPackage,
            variantId,
            savedModel = initialScriptPackageInstance?.model,
            modelList = modelList,
            editing = editing,
        )

    // Not persisted: the view model is recreated per form open, so collapsed sections start closed every time.
    private val openedSections = mutableStateMapOf<String, Boolean>()

    /** Per collapsed section key, how many of its fields failed the last Save. */
    val sectionErrorCounts = mutableStateMapOf<String, Int>()

    private val interactorRunner = InteractorRunner(scope, dispatcherProvider, errorResolver)

    init {
        load()
        loadExistingInstances()
    }

    private fun loadExistingInstances() {
        val params =
            GetScriptPackageInstancesByPackageNameInteractor.Params(
                packageName = scriptPackage.manifest.packageName,
            )
        interactorRunner.launch(getScriptPackageInstancesByPackageNameInteractor, params) { instances ->
            // Copying settings only makes sense between instances of the same entry.
            existingInstances.value = instances.filter { it.variantId == variantId }
        }
    }

    /** A copy waiting on the user's confirmation because it would overwrite values they changed. */
    val copyFromConfirmation = mutableStateOf<ScriptPackageInstance?>(null)

    /** The setup the form was last copied from (or duplicates); the copy dropdown shows it. */
    var copiedFromInstanceId: String? = initialScriptPackageInstance?.id
        private set

    /** "Copy from existing script": applies at once, unless that would overwrite values the user changed. */
    fun copyFromInstance(scriptPackageInstance: ScriptPackageInstance) {
        if (hasUnsavedChanges()) {
            copyFromConfirmation.value = scriptPackageInstance
        } else {
            applyCopy(scriptPackageInstance)
        }
    }

    fun confirmCopyFrom() {
        copyFromConfirmation.value?.let(::applyCopy)
        copyFromConfirmation.value = null
    }

    fun cancelCopyFrom() {
        copyFromConfirmation.value = null
    }

    private fun applyCopy(scriptPackageInstance: ScriptPackageInstance) {
        scriptConfigurationForm.value?.applyConfigurationFromInstance(scriptPackageInstance)
        copiedFromInstanceId = scriptPackageInstance.id
    }

    // Every field's value as the form opened (defaults, or the duplicated/edited setup's values).
    private var initialFieldValues: List<Any?>? = null

    private fun currentFieldValues(): List<Any?>? = scriptConfigurationForm.value?.getAllFormFieldStates()?.map { it.fieldValue }

    /** Whether any field differs from how the form opened; closing then asks before discarding. */
    fun hasUnsavedChanges(): Boolean = initialFieldValues != null && currentFieldValues() != initialFieldValues

    /** The first invalid field after a blocked Start, for the form to scroll to and focus; see [onInvalidFieldRevealed]. */
    val invalidFieldToReveal = mutableStateOf<RevealRequest?>(null)

    fun onInvalidFieldRevealed() {
        invalidFieldToReveal.value = null
    }

    private fun load() {
        interactorRunner.launch(
            getScriptConfigDefinitionInteractor,
            GetScriptConfigDefinitionInteractor.Params(
                scriptPackage = scriptPackage,
                scriptPackageInstance = null,
                variantId = variantId,
            ),
        ) { result ->
            scriptConfigurationForm.value =
                ConfigurationItemsForm(
                    mainConfiguration = result.mainConfiguration,
                    childConfigurations = result.childConfigurations,
                ) { item, state, formSection ->
                    onImportClicked(item, state, formSection)
                }

            // Set initial state of fields.
            scriptConfigurationForm.value?.applyStateModifiers()

            // Apply values from initial instance if provided (for duplication).
            initialScriptPackageInstance?.let { instance ->
                scriptConfigurationForm.value?.applyConfigurationFromInstance(instance)
            }
            initialFieldValues = currentFieldValues()
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun onDatasetFileSelected(file: File) {
        when (val datasetType = fileImportConfig.value?.datasetType) {
            is DatasetType.Proxy -> {
                readProxyFile(
                    fileImportConfig.value?.formFieldState as DropDownFieldState<ProxyGroup>,
                    file,
                )
            }

            is DatasetType.Custom -> {
                readCustomDatasetFile(
                    datasetType.definitions,
                    fileImportConfig.value?.formFieldState as DropDownFieldState<CustomDatasetGroup>,
                    file,
                )
            }

            is DatasetType.ConfigList -> {
                readListFile(
                    datasetType.definitions,
                    fileImportConfig.value?.formFieldState as ListFieldState,
                    file,
                )
            }

            null -> {
                throw RuntimeException("File import config must be set in order to import files.")
            }
        }

        fileImportConfig.value = null
    }

    /** Applies the rows the user was warned about, replacing whatever the field currently holds. */
    fun confirmListReplace() {
        listReplaceConfirmation.value?.let { it.fieldState.replaceRows(it.rows) }
        listReplaceConfirmation.value = null
    }

    fun cancelListReplace() {
        listReplaceConfirmation.value = null
    }

    // Every check runs, so each failing field is marked at once; the first one on screen is then revealed.
    fun validate(): Boolean {
        val modelValid = modelField?.validate() ?: true
        val invalidFields = validateConfigurationForm()
        val overridesValid = validateNotificationOverrides()
        val firstInvalid: Any? =
            if (!modelValid) {
                modelField
            } else {
                fieldSections().flatMap { it.fields.values }.firstOrNull { it in invalidFields && it.isVisible.value }
            }
        firstInvalid?.let { invalidFieldToReveal.value = RevealRequest(it) }
        return modelValid && invalidFields.isEmpty() && overridesValid
    }

    /** The AI model the task setup saves; null for a script without `llm` or when none is picked. */
    fun model(): String? = modelField?.model()

    /** Unsectioned fields first, then each declared section in order; fields keep their definition order. */
    fun fieldSections(): List<FieldSection> =
        scriptConfigurationForm.value
            ?.getAllConfigurationItemWithFieldStates()
            .orEmpty()
            .entries
            .groupBy { it.key.definition.section }
            .entries
            .sortedBy { it.key?.order ?: -1 }
            .map { (section, fields) -> FieldSection(section, fields.associate { it.key to it.value }) }

    fun isSectionOpen(section: ConfigSection): Boolean = !section.collapsed || openedSections[section.key] == true

    fun toggleSection(section: ConfigSection) {
        openedSections[section.key] = !isSectionOpen(section)
    }

    private fun openCollapsedSectionsWithErrors() {
        sectionErrorCounts.clear()
        fieldSections().forEach { (section, fields) ->
            if (section?.collapsed != true) return@forEach
            val errors = fields.values.count { it.error != null }
            if (errors > 0) {
                sectionErrorCounts[section.key] = errors
                openedSections[section.key] = true
            }
        }
    }

    private fun validateNotificationOverrides(): Boolean = notificationOverridesForm.validate()

    private fun onImportClicked(
        item: ConfigurationItem,
        state: FormFieldState<*, *>,
        formSection: ConfigurationItemsFormSection,
    ) {
        fileImportConfig.value =
            FileImportConfig(
                datasetType =
                    when (val type = item.definition.type) {
                        ConfigItemType.ProxyConfigItem, ConfigItemType.ProxyGroupConfigItem -> {
                            DatasetType.Proxy
                        }

                        // The record's fields are shown in full: a field's state modifier is evaluated
                        // against its own row, so the script-level configuration cannot say which of
                        // them a given row will need.
                        is ConfigItemType.ListConfigItem -> {
                            DatasetType.ConfigList(type.items)
                        }

                        is ConfigItemType.GroupedConfigItem -> {
                            val configValues = formSection.getScriptConfigurationValues()
                            // Filter out the invisible fields.
                            val visibleItems =
                                type.items.filter {
                                    it.stateModifier?.getVisibility(RawScriptConfigValues(configValues)) != Visibility.Hidden
                                }
                            DatasetType.Custom(visibleItems)
                        }

                        else -> {
                            throw UnsupportedOperationException("${item.definition.type} isn't mapped to a dataset type.")
                        }
                    },
                configurationItem = item,
                formFieldState = state,
            )
    }

    fun onCloseImportFromFileDialog() {
        fileImportConfig.value = null
    }

    private fun readProxyFile(
        state: DropDownFieldState<ProxyGroup>,
        file: File,
    ) {
        scope.launch(dispatcherProvider.io) {
            val params =
                ReadProxyFileInteractor.Params(
                    file,
                    scriptPackage.manifest,
                )
            readProxyFileInteractor(params) { result ->
                result.handleFailureOrElse(errorResolver) {
                    // Append item to list of options and select it.
                    state.values.value = listOf(it.group) + state.values.value
                    state.onValueChange(it.group)
                }
            }
        }
    }

    private fun readCustomDatasetFile(
        definitions: List<ScriptConfigurationItemDefinition>,
        state: DropDownFieldState<CustomDatasetGroup>,
        file: File,
    ) {
        scope.launch(dispatcherProvider.io) {
            val params =
                ReadCustomDatasetFileInteractor.Params(
                    file,
                    scriptPackage.manifest,
                    definitions,
                )
            readCustomDatasetFileInteractor(params) { result ->
                result.handleFailureOrElse(errorResolver) {
                    // Append item to list of options and select it.
                    state.values.value = listOf(it.group) + state.values.value
                    state.onValueChange(it.group)
                }
            }
        }
    }

    /**
     * Reads the CSV into rows and applies them, asking first when the field already holds rows the
     * user entered — an import replaces the list rather than appending to it, so a mis-click would
     * otherwise silently discard typed work.
     */
    private fun readListFile(
        definitions: List<ScriptConfigurationItemDefinition>,
        state: ListFieldState,
        file: File,
    ) {
        scope.launch(dispatcherProvider.io) {
            val params = ReadListFileInteractor.Params(file, definitions)
            readListFileInteractor(params) { result ->
                result.handleFailureOrElse(errorResolver) {
                    val existingRowCount = state.enteredRowCount()
                    if (existingRowCount > 0) {
                        listReplaceConfirmation.value =
                            ListReplaceConfirmation(
                                fieldState = state,
                                rows = it.rows,
                                existingRowCount = existingRowCount,
                            )
                    } else {
                        state.replaceRows(it.rows)
                    }
                }
            }
        }
    }

    /** Validates every field; returns the ones that failed. */
    private fun validateConfigurationForm(): Set<FormFieldState<*, *>> {
        val form = scriptConfigurationForm.value ?: return emptySet()
        val invalid = form.getAllFormFieldStates().filterNot { it.validate() }.toSet()
        openCollapsedSectionsWithErrors()
        return invalid
    }

    /** A field to reveal: [target] is its form field state, or the [modelField]. New per request, so a repeat re-scrolls. */
    class RevealRequest(
        val target: Any,
    )

    data class FieldSection(
        val section: ConfigSection?,
        val fields: Map<ConfigurationItem, FormFieldState<*, *>>,
    )

    /**
     * A finished import waiting on the user's confirmation because applying it would replace rows they
     * already entered.
     */
    data class ListReplaceConfirmation(
        val fieldState: ListFieldState,
        val rows: ListRows,
        val existingRowCount: Int,
    ) {
        val importedRowCount: Int get() = rows.rows.size
    }
}
