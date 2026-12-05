package com.cereal.client.presentation.settings.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.view.CerealCircularProgressIndicator
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.CerealTextField
import com.cereal.client.presentation.view.SettingsTextInput
import com.cereal.client.presentation.view.announceChanges
import com.cereal.client.presentation.view.fields.FormField
import com.cereal.client.presentation.view.fields.state.StringTextFieldState
import com.cereal.client.presentation.view.text
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.ai_model_free
import com.cereal_automation.cereal_client.generated.resources.ai_model_group_all
import com.cereal_automation.cereal_client.generated.resources.ai_model_group_recommended
import com.cereal_automation.cereal_client.generated.resources.ai_model_loading
import com.cereal_automation.cereal_client.generated.resources.ai_model_no_provider_edit
import com.cereal_automation.cereal_client.generated.resources.ai_model_no_provider_new
import com.cereal_automation.cereal_client.generated.resources.ai_model_no_recommendation
import com.cereal_automation.cereal_client.generated.resources.ai_model_none
import com.cereal_automation.cereal_client.generated.resources.ai_model_none_offered
import com.cereal_automation.cereal_client.generated.resources.ai_model_not_offered
import com.cereal_automation.cereal_client.generated.resources.ai_model_not_offered_by
import com.cereal_automation.cereal_client.generated.resources.ai_model_open
import com.cereal_automation.cereal_client.generated.resources.ai_model_pick
import com.cereal_automation.cereal_client.generated.resources.ai_model_pulled
import com.cereal_automation.cereal_client.generated.resources.ai_model_recommended
import com.cereal_automation.cereal_client.generated.resources.ai_model_recommends
import com.cereal_automation.cereal_client.generated.resources.ai_model_retry
import com.cereal_automation.cereal_client.generated.resources.ai_model_search
import com.cereal_automation.cereal_client.generated.resources.ai_model_use_custom
import com.cereal_automation.cereal_client.generated.resources.ai_model_waiting_key
import com.cereal_automation.cereal_client.generated.resources.ai_model_waiting_server
import org.jetbrains.compose.resources.stringResource

internal const val AI_MODEL_TAG = "ai_model"
internal const val AI_MODEL_OPEN_TAG = "ai_model_open"
internal const val AI_MODEL_SEARCH_TAG = "ai_model_search"
internal const val AI_MODEL_LIST_TAG = "ai_model_list"
internal const val AI_MODEL_USE_CUSTOM_TAG = "ai_model_use_custom"

/**
 * The model field shared by Settings → AI and the Home connect card. It follows [LlmPresetFormState.modelList]:
 * disabled until the connection is usable, a spinner while loading, a searchable combobox once loaded, and
 * free text with the reason and Retry when the load failed. A pick writes [LlmPresetFormState.modelState], and
 * its error (e.g. no model on save) shows under the field in every state.
 */
@Composable
fun ModelPicker(form: LlmPresetFormState) {
    Box(Modifier.fillMaxWidth().testTag(AI_MODEL_TAG)) {
        when (val list = form.modelList.value) {
            ModelListState.Idle -> {
                // A keyed preset with its key filled in is waiting on a usable base URL instead.
                val waitingForKey = form.preset.value?.needsKey == true && form.apiKeyState.text.isBlank()
                FormField(textError = form.modelState.error) {
                    DisabledField(stringResource(if (waitingForKey) Res.string.ai_model_waiting_key else Res.string.ai_model_waiting_server))
                }
            }

            ModelListState.Loading -> {
                FormField(textError = form.modelState.error) {
                    DisabledField(stringResource(Res.string.ai_model_loading)) {
                        CerealCircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                    }
                }
            }

            is ModelListState.Loaded -> {
                val preset = form.preset.value
                val models = remember(list, preset) { list.models.map { it.toUiModel(preset) } }
                FormField(textError = form.modelState.error) {
                    ModelCombobox(models, pulled = preset == LlmPreset.LOCAL, selectedId = form.modelState.text, onPick = form.modelState::onValueChange)
                }
            }

            is ModelListState.Failed -> {
                FailedField(form.modelState, list, onRetry = form::retry)
            }
        }
    }
}

/**
 * The AI model field of a task setup (script configuration, Home goal composer), following [ModelFieldState]:
 * disabled without a provider, a spinner while loading, a combobox grouping the script's recommended models first
 * once loaded, and free text with the reason, the recommendations and Retry when the load failed. Its warning
 * (see [ModelFieldWarning]) shows under the field.
 */
@Composable
fun ModelPicker(field: ModelFieldState) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().testTag(AI_MODEL_TAG)) {
            when (val list = field.list.value) {
                ModelListState.Idle -> {
                    DisabledField(field.selection.text.ifEmpty { stringResource(Res.string.ai_model_none) })
                }

                ModelListState.Loading -> {
                    FormField(textError = field.selection.error) {
                        DisabledField(stringResource(Res.string.ai_model_loading)) {
                            CerealCircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                        }
                    }
                }

                is ModelListState.Loaded -> {
                    val preset = field.preset.value
                    val models = remember(list, preset) { list.models.map { it.toUiModel(preset) } }
                    FormField(textError = field.selection.error) {
                        ModelCombobox(
                            models,
                            pulled = preset == LlmPreset.LOCAL,
                            selectedId = field.selection.text,
                            onPick = field.selection::onValueChange,
                            recommendedIds = field.recommendedIds,
                            // A pick must be offered here, so neither a custom id nor the generic note applies.
                            allowCustom = false,
                        )
                    }
                }

                is ModelListState.Failed -> {
                    FailedField(field.selection, list, onRetry = field::retry, recommendedIds = field.recommendedIds)
                }
            }
        }
        field.warning?.let { warning ->
            CerealText(
                warning.text(field),
                modifier = Modifier.announceChanges(),
                style = MaterialTheme.typography.bodySmall,
                color = CerealTheme.colorScheme.warning,
            )
        }
    }
}

@Composable
private fun ModelFieldWarning.text(field: ModelFieldState): String =
    when (this) {
        ModelFieldWarning.NoProvider -> {
            stringResource(if (field.editing) Res.string.ai_model_no_provider_edit else Res.string.ai_model_no_provider_new)
        }

        ModelFieldWarning.NoRecommendation -> {
            stringResource(Res.string.ai_model_no_recommendation)
        }

        is ModelFieldWarning.NoneOffered -> {
            stringResource(Res.string.ai_model_none_offered, recommendedIds.joinToString(), providerName(field))
        }

        is ModelFieldWarning.NotOffered -> {
            stringResource(Res.string.ai_model_not_offered_by, id, providerName(field))
        }
    }

/** The provider as copy names it: a named preset's name, else the host (Local, Other). */
@Composable
private fun providerName(field: ModelFieldState): String =
    when (val preset = field.preset.value) {
        null, LlmPreset.LOCAL, LlmPreset.OTHER -> field.host.orEmpty()
        else -> stringResource(preset.label())
    }

/** Free text after a failed load: the reason, the script's recommendations when it has any, and Retry. */
@Composable
private fun FailedField(
    selection: StringTextFieldState,
    list: ModelListState.Failed,
    onRetry: () -> Unit,
    recommendedIds: List<String> = emptyList(),
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsTextInput(state = selection)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CerealText(
                list.message.text(),
                modifier = Modifier.weight(1f, fill = false).announceChanges(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            CerealText(
                stringResource(Res.string.ai_model_retry),
                modifier = Modifier.clickable(role = Role.Button, onClick = onRetry),
                color = CerealTheme.colorScheme.link,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (recommendedIds.isNotEmpty()) {
            CerealText(
                stringResource(Res.string.ai_model_recommends, recommendedIds.joinToString()),
                style = MaterialTheme.typography.bodySmall,
                color = CerealTheme.colorScheme.contentTertiary,
            )
        }
    }
}

@Composable
private fun ModelCombobox(
    models: List<LlmModelUiModel>,
    pulled: Boolean,
    selectedId: String,
    onPick: (String) -> Unit,
    recommendedIds: List<String> = emptyList(),
    allowCustom: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val close = {
        open = false
        query = ""
    }
    Box {
        ClosedField(selectedId, models, recommendedIds, notOfferedNote = allowCustom, onClick = { open = true })
        DropdownMenu(
            expanded = open,
            onDismissRequest = close,
            properties = PopupProperties(focusable = true),
            modifier = Modifier.width(460.dp),
        ) {
            Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp).testTag(AI_MODEL_SEARCH_TAG)) {
                CerealTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(Res.string.ai_model_search),
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = CerealTheme.colorScheme.contentTertiary) },
                )
            }
            val visible = models.filter { it.matches(query) }
            // The offered recommendations in manifest order, then the rest newest first.
            val recommended = recommendedIds.mapNotNull { id -> visible.firstOrNull { it.id == id } }
            val row = @Composable { model: LlmModelUiModel ->
                ModelRow(model, selected = model.id == selectedId, pulled = pulled, recommended = model.id in recommendedIds) {
                    onPick(model.id)
                    close()
                }
            }
            // ponytail: not lazy; DropdownMenu measures intrinsics, which lazy lists refuse. Fine for a few hundred models.
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).testTag(AI_MODEL_LIST_TAG)) {
                if (recommended.isNotEmpty()) {
                    GroupHeader(stringResource(Res.string.ai_model_group_recommended))
                    recommended.forEach { row(it) }
                    GroupHeader(stringResource(Res.string.ai_model_group_all))
                }
                visible.filterNot { it in recommended }.forEach { row(it) }
                // The list isn't everything a provider serves (hidden models, partial lists): the query can be used as an id.
                val custom = query.trim()
                if (allowCustom && custom.isNotEmpty() && models.none { it.id == custom }) {
                    CerealText(
                        stringResource(Res.string.ai_model_use_custom, custom),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onPick(custom)
                                    close()
                                }.testTag(AI_MODEL_USE_CUSTOM_TAG)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CerealTheme.colorScheme.link,
                    )
                }
            }
        }
    }
}

/**
 * The closed combobox: the selected model, "Pick a model" when none, or the id when the list lacks it, with a
 * note when [notOfferedNote] (else the host words that itself).
 */
@Composable
private fun ClosedField(
    selectedId: String,
    models: List<LlmModelUiModel>,
    recommendedIds: List<String>,
    notOfferedNote: Boolean,
    onClick: () -> Unit,
) {
    val selected = models.firstOrNull { it.id == selectedId }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(FieldShape)
                .background(CerealTheme.colorScheme.inputBackground)
                .border(1.dp, CerealTheme.colorScheme.border, FieldShape)
                .clickable(role = Role.DropdownList, onClick = onClick)
                .testTag(AI_MODEL_OPEN_TAG)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            when {
                selected != null -> {
                    ModelLabel(selected)
                }

                selectedId.isBlank() -> {
                    CerealText(stringResource(Res.string.ai_model_pick), style = MaterialTheme.typography.bodyMedium, color = CerealTheme.colorScheme.contentTertiary)
                }

                else -> {
                    CerealText(selectedId, style = MaterialTheme.typography.bodyMedium)
                    if (notOfferedNote) {
                        CerealText(stringResource(Res.string.ai_model_not_offered), style = MaterialTheme.typography.bodySmall, color = CerealTheme.colorScheme.warning)
                    }
                }
            }
        }
        if (selected != null && selected.id in recommendedIds) RecommendedBadge()
        if (selected?.free == true) FreeBadge()
        Icon(
            Icons.Default.ArrowDropDown,
            contentDescription = stringResource(Res.string.ai_model_open),
            modifier = Modifier.padding(start = 10.dp),
            tint = CerealTheme.colorScheme.contentTertiary,
        )
    }
}

@Composable
private fun ModelRow(
    model: LlmModelUiModel,
    selected: Boolean,
    pulled: Boolean,
    recommended: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = SELECTED_ROW_TINT) else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) { ModelLabel(model) }
        // Recommended first: it's about this script, Free about the provider.
        if (recommended) RecommendedBadge()
        if (model.free) FreeBadge()
        val date = model.date
        if (date != null) {
            // Local's date is when the model was pulled.
            CerealText(
                if (pulled) stringResource(Res.string.ai_model_pulled, date) else date,
                style = MaterialTheme.typography.bodySmall,
                color = CerealTheme.colorScheme.contentTertiary,
            )
        }
    }
}

/** What identifies a model in both the closed field and a row: the display name over the id, or just the id. */
@Composable
private fun ModelLabel(model: LlmModelUiModel) {
    CerealText(model.displayName ?: model.id, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
    if (model.displayName != null) {
        CerealText(model.id, style = MaterialTheme.typography.bodySmall, color = CerealTheme.colorScheme.contentTertiary)
    }
}

@Composable
private fun FreeBadge() = Badge(stringResource(Res.string.ai_model_free), CerealTheme.colorScheme.success)

@Composable
private fun RecommendedBadge() = Badge(stringResource(Res.string.ai_model_recommended), MaterialTheme.colorScheme.primary)

@Composable
private fun Badge(
    text: String,
    color: Color,
) {
    val shape = RoundedCornerShape(4.dp)
    CerealText(
        text,
        modifier =
            Modifier
                .padding(start = 10.dp)
                .clip(shape)
                .background(color.copy(alpha = BADGE_FILL))
                .border(1.dp, color.copy(alpha = BADGE_BORDER), shape)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        color = color,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
    )
}

@Composable
private fun GroupHeader(text: String) =
    CerealText(
        text,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = CerealTheme.colorScheme.contentTertiary,
    )

@Composable
private fun DisabledField(
    text: String,
    leading: (@Composable () -> Unit)? = null,
) = CerealTextField(
    value = "",
    onValueChange = {},
    placeholder = text,
    enabled = false,
    modifier = Modifier.fillMaxWidth(),
    leadingIcon = leading,
)

private fun LlmModelUiModel.matches(query: String) = id.contains(query, ignoreCase = true) || displayName?.contains(query, ignoreCase = true) == true

private const val SELECTED_ROW_TINT = 0.08f
private const val BADGE_FILL = 0.15f
private const val BADGE_BORDER = 0.4f
private val FieldShape = RoundedCornerShape(8.dp)
