package com.cereal.client.presentation.tasks.script.overview.configuration

// PROTOTYPE (wayfinder: "What does the model field look like on the script configuration screen?"), throwaway.
// Three variants of the per-script model field, mounted in ScriptConfigurationView for EVERY script (pretend it
// declares `llm`). The black strip at the top of the form switches variant (A/B/C) and list state.
// Fake data: provider OpenRouter; the manifest recommends, in order, the ids in `recommended`. No saving.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.view.CerealCircularProgressIndicator
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.CerealTextField
import com.cereal.client.presentation.view.SectionLabel

private data class FakeModel(
    val id: String,
    val name: String?,
    val created: String,
    val free: Boolean,
)

// What OpenRouter returns, newest first.
private val offered =
    listOf(
        FakeModel("anthropic/claude-opus-5.5", "Claude Opus 5.5", "2026-10-14", false),
        FakeModel("google/gemini-3.5-flash:free", "Gemini 3.5 Flash (free)", "2026-10-02", true),
        FakeModel("openai/gpt-6-mini", null, "2026-09-21", false),
        FakeModel("meta-llama/llama-5-70b-instruct:free", "Llama 5 70B Instruct (free)", "2026-08-30", true),
        FakeModel("anthropic/claude-sonnet-5.5", "Claude Sonnet 5.5", "2026-08-11", false),
        FakeModel("mistralai/mistral-medium-4", "Mistral Medium 4", "2026-07-19", false),
        FakeModel("qwen/qwen-4-32b:free", "Qwen 4 32B (free)", "2026-06-03", true),
        FakeModel("deepseek/deepseek-v5", null, "2026-05-12", false),
        FakeModel("anthropic/claude-haiku-5.5", "Claude Haiku 5.5", "2026-02-09", false),
    )

// The manifest's ordered list, every provider's spelling (Anthropic's first, then OpenRouter's).
private val recommended = listOf("claude-haiku-5-5", "anthropic/claude-haiku-5.5", "openai/gpt-6-mini")

private enum class ListState(
    val label: String,
) {
    LOADING("Loading"),
    LOADED("Loaded"),
    NONE_OFFERED("None offered"),
    NO_RECOMMENDATION("No recommendation"),
    FAILED("Failed"),
}

internal enum class ModelFieldSlot { TOP, BOTTOM }

private object Proto {
    var variant by mutableStateOf('A')
    var state by mutableStateOf(ListState.LOADED)
    var picked by mutableStateOf<String?>(null) // null = what the screen would preselect
    var freeText by mutableStateOf(recommended.first())

    val recs: List<String> get() = if (state == ListState.NO_RECOMMENDATION) emptyList() else recommended

    // None offered: pretend OpenRouter dropped both recommended models.
    val models: List<FakeModel>
        get() = if (state == ListState.NONE_OFFERED) offered.filter { it.id !in recommended } else offered

    val offeredRecs: List<FakeModel> get() = recs.mapNotNull { id -> models.firstOrNull { it.id == id } }

    val selectedId: String get() = picked ?: offeredRecs.firstOrNull()?.id.orEmpty()

    fun reset(s: ListState) {
        state = s
        picked = null
    }
}

/** Mounted twice in ScriptConfigurationView: at the top of the form and above Notification overrides. */
@Composable
internal fun ScriptModelFieldPrototype(slot: ModelFieldSlot) {
    if (slot == ModelFieldSlot.TOP) PrototypeStrip()
    val mine = if (Proto.variant == 'B') ModelFieldSlot.BOTTOM else ModelFieldSlot.TOP
    if (slot != mine) return
    when (Proto.variant) {
        'A' -> VariantA()
        'B' -> VariantB()
        else -> VariantC()
    }
}

// ---- A: first field of the form. Combobox; the popup groups recommended models (manifest order) above all others. ----

@Composable
private fun VariantA() {
    ConfigField(
        title = "AI model",
        description = "Used for every AI step of this task. Your provider is set in Settings → AI.",
        isRequired = true,
    ) {
        Body(grouped = true)
    }
}

// ---- B: its own "AI" section at the end, like any config section. Badges only; the list keeps newest-first. ----

@Composable
private fun VariantB() {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionLabel(text = "AI", contentPadding = PaddingValues())
        HorizontalDivider(modifier = Modifier.weight(1f), color = CerealTheme.colorScheme.divider)
    }
    ConfigField(title = "Model", description = "OpenRouter, set up in Settings → AI.", isRequired = true) {
        Body(grouped = false)
    }
}

// ---- C: first field. Offered recommended models as option cards, plus "Other model…" for the full combobox. ----

@Composable
private fun VariantC() {
    ConfigField(
        title = "AI model",
        description = "Used for every AI step of this task. Your provider is set in Settings → AI.",
        isRequired = true,
    ) {
        val cards = Proto.offeredRecs
        if (Proto.state != ListState.LOADED || cards.isEmpty()) {
            Body(grouped = true)
            return@ConfigField
        }
        var other by remember { mutableStateOf(Proto.selectedId !in cards.map { it.id }) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier
                    .background(CerealTheme.colorScheme.inputBackground, RoundedCornerShape(8.dp))
                    .border(1.dp, CerealTheme.colorScheme.border, RoundedCornerShape(8.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                cards.forEach { m ->
                    Card(m.name ?: m.id, selected = !other && Proto.selectedId == m.id) {
                        other = false
                        Proto.picked = m.id
                    }
                }
                Card("Other model…", selected = other) { other = true }
            }
            if (other) Combobox(grouped = false)
        }
    }
}

@Composable
private fun Card(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(6.dp)
    CerealText(
        text,
        modifier =
            Modifier
                .clip(shape)
                .then(
                    if (selected) {
                        Modifier.background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, CerealTheme.colorScheme.borderDark, shape)
                    } else {
                        Modifier
                    },
                ).clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = if (selected) MaterialTheme.colorScheme.onSurface else CerealTheme.colorScheme.contentTertiary,
    )
}

// ---- Shared by all variants: list states and the empty explanation. ----

@Composable
private fun Body(grouped: Boolean) {
    when (Proto.state) {
        ListState.LOADING -> {
            CerealTextField(
                value = "",
                onValueChange = {},
                placeholder = "Loading models…",
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { CerealCircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp) },
            )
        }

        ListState.FAILED -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CerealTextField(value = Proto.freeText, onValueChange = { Proto.freeText = it }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CerealText(
                        "Couldn't load OpenRouter's models (503). Type the model id; this script recommends ${recommended.joinToString()}.",
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    CerealText(
                        "Retry",
                        modifier = Modifier.clickable { Proto.reset(ListState.LOADED) },
                        color = CerealTheme.colorScheme.link,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Combobox(grouped)
                EmptyReason()
            }
        }
    }
}

/** Why nothing is preselected; only while nothing is picked. */
@Composable
private fun EmptyReason() {
    if (Proto.selectedId.isNotEmpty()) return
    val text =
        if (Proto.recs.isEmpty()) {
            "This script doesn't recommend a model. Pick one to save."
        } else {
            "None of this script's recommended models (${Proto.recs.joinToString()}) are offered by OpenRouter. Pick another to save."
        }
    CerealText(text, style = MaterialTheme.typography.bodySmall, color = CerealTheme.colorScheme.warning)
}

@Composable
private fun Combobox(grouped: Boolean) {
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val selected = Proto.models.firstOrNull { it.id == Proto.selectedId }
    val shape = RoundedCornerShape(8.dp)
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(CerealTheme.colorScheme.inputBackground)
                .border(1.dp, CerealTheme.colorScheme.border, shape)
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (selected == null) {
                    CerealText("Pick a model", style = MaterialTheme.typography.bodyMedium, color = CerealTheme.colorScheme.contentTertiary)
                } else {
                    NameAndId(selected)
                }
            }
            if (selected != null) Badges(selected)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.padding(start = 10.dp), tint = CerealTheme.colorScheme.contentTertiary)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = {
                open = false
                query = ""
            },
            properties = PopupProperties(focusable = true),
            modifier = Modifier.width(460.dp),
        ) {
            Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                CerealTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search models",
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = CerealTheme.colorScheme.contentTertiary) },
                )
            }
            val visible = Proto.models.filter { query.isBlank() || it.id.contains(query, true) || it.name?.contains(query, true) == true }
            val pick = { m: FakeModel ->
                Proto.picked = m.id
                open = false
                query = ""
            }
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                if (grouped) {
                    val recs = Proto.offeredRecs.filter { it in visible }
                    if (recs.isNotEmpty()) {
                        GroupHeader("Recommended for this script")
                        recs.forEach { Row(it, pick) }
                        GroupHeader("All models")
                    }
                    visible.filter { it !in recs }.forEach { Row(it, pick) }
                } else {
                    visible.forEach { Row(it, pick) }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(text: String) =
    CerealText(
        text.uppercase(),
        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = CerealTheme.colorScheme.contentTertiary,
    )

@Composable
private fun Row(
    m: FakeModel,
    onPick: (FakeModel) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (m.id == Proto.selectedId) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
            .clickable { onPick(m) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { NameAndId(m) }
        Badges(m)
        CerealText(m.created, modifier = Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodySmall, color = CerealTheme.colorScheme.contentTertiary)
    }
}

@Composable
private fun NameAndId(m: FakeModel) {
    CerealText(m.name ?: m.id, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
    if (m.name != null) CerealText(m.id, style = MaterialTheme.typography.bodySmall, color = CerealTheme.colorScheme.contentTertiary)
}

/** Recommended sits before Free: it's about this script, Free about the provider. */
@Composable
private fun Badges(m: FakeModel) {
    if (m.id in Proto.recs) Badge("Recommended", MaterialTheme.colorScheme.primary)
    if (m.free) Badge("Free", CerealTheme.colorScheme.success)
}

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
                .padding(start = 8.dp)
                .clip(shape)
                .background(color.copy(alpha = 0.15f))
                .border(1.dp, color.copy(alpha = 0.4f), shape)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        color = color,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
    )
}

/** The prototype's switcher: obviously not part of the design. */
@Composable
private fun PrototypeStrip() {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black)
            .border(1.dp, Color(0xFFFF00AA), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val variants = listOf('A' to "Top, grouped list", 'B' to "AI section, badges only", 'C' to "Top, option cards")
        val i = variants.indexOfFirst { it.first == Proto.variant }
        StripButton("◀") {
            Proto.variant = variants[(i + variants.size - 1) % variants.size].first
            Proto.picked = null
        }
        CerealText("PROTOTYPE ${variants[i].first} (${variants[i].second})", color = Color(0xFFFF00AA), style = MaterialTheme.typography.labelMedium)
        StripButton("▶") {
            Proto.variant = variants[(i + 1) % variants.size].first
            Proto.picked = null
        }
        CerealText("|", color = Color.Gray)
        ListState.entries.forEach { s -> StripButton(s.label, active = s == Proto.state) { Proto.reset(s) } }
    }
}

@Composable
private fun StripButton(
    text: String,
    active: Boolean = false,
    onClick: () -> Unit,
) = CerealText(
    text,
    modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 2.dp),
    color = if (active) Color.White else Color.Gray,
    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Normal),
)
