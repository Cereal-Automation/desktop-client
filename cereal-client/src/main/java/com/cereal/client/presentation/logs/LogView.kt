package com.cereal.client.presentation.logs

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cereal.client.domain.model.artifact.Artifact
import com.cereal.client.domain.model.logging.LoggingEvent
import com.cereal.client.domain.model.logging.LoggingPriority
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.theme.CerealTypography
import com.cereal.client.presentation.view.CerealIconButton
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.CerealToggle
import com.cereal.client.presentation.view.SectionLabel
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.artifacts
import com.cereal_automation.cereal_client.generated.resources.auto_scroll
import com.cereal_automation.cereal_client.generated.resources.clear
import com.cereal_automation.cereal_client.generated.resources.copy_all_logs
import com.cereal_automation.cereal_client.generated.resources.download_artifact
import com.cereal_automation.cereal_client.generated.resources.log
import com.cereal_automation.cereal_client.generated.resources.log_filter_all
import com.cereal_automation.cereal_client.generated.resources.log_filter_err
import com.cereal_automation.cereal_client.generated.resources.log_filter_info
import com.cereal_automation.cereal_client.generated.resources.log_filter_warn
import com.cereal_automation.cereal_client.generated.resources.no_log_lines_match_filter
import com.cereal_automation.cereal_client.generated.resources.no_output_yet
import com.cereal_automation.cereal_client.generated.resources.none_yet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.time.ExperimentalTime

internal const val CLEAR_BUTTON_TEST_TAG = "logOutputClearButton"

/** The log box lives in the inspector's scrolling column, so it needs a bounded height of its own. */
private val LogBoxMaxHeight = 320.dp

private const val DISABLED_ALPHA = 0.38f

private enum class LogFilter { ALL, INFO, WARN, ERR }

private fun LogFilter.labelRes() =
    when (this) {
        LogFilter.ALL -> Res.string.log_filter_all
        LogFilter.INFO -> Res.string.log_filter_info
        LogFilter.WARN -> Res.string.log_filter_warn
        LogFilter.ERR -> Res.string.log_filter_err
    }

internal data class KeyedLogEvent(
    val key: String,
    val event: LoggingEvent,
)

/**
 * Gives each event of this time-ordered log a unique key: its timestamp plus its position among events of that same
 * millisecond (identical lines can recur). Unlike an index, the key stays with its line when a full log drops its oldest.
 */
internal fun List<LoggingEvent>.withKeys(): List<KeyedLogEvent> {
    var previous = 0L
    var occurrence = 0
    return map { event ->
        val time = event.timestamp.time
        occurrence = if (time == previous) occurrence + 1 else 0
        previous = time
        KeyedLogEvent("$time-$occurrence", event)
    }
}

/** A task's log: "LOG" with clear and copy, the ALL/INFO/WARN/ERR filter and auto-scroll, then the lines. */
@Composable
fun TaskLogSection(
    events: List<LoggingEvent>,
    onClear: () -> Unit,
) {
    var autoScrollEnabled by rememberSaveable { mutableStateOf(true) }
    var filter by rememberSaveable { mutableStateOf(LogFilter.ALL) }

    val filteredEvents =
        remember(events, filter) {
            val keyed = events.withKeys()
            when (filter) {
                LogFilter.ALL -> keyed
                LogFilter.INFO -> keyed.filter { it.event.priority == LoggingPriority.INFO }
                LogFilter.WARN -> keyed.filter { it.event.priority == LoggingPriority.WARNING }
                LogFilter.ERR -> keyed.filter { it.event.priority == LoggingPriority.ERROR }
            }
        }

    val listState = rememberLazyListState()
    // Follows the last line, not just the size: a full log drops its oldest line for each new one, so its size stays put.
    LaunchedEffect(filteredEvents.lastOrNull()?.key, filteredEvents.size, autoScrollEnabled) {
        if (autoScrollEnabled && filteredEvents.isNotEmpty()) {
            listState.animateScrollToItem(filteredEvents.lastIndex)
        }
    }

    var copied by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val onCopyAll = {
        val text = filteredEvents.joinToString("\n") { formatLogLine(it.event) }
        // Throws while another application holds the clipboard (Windows); then the check mark doesn't show.
        val copySucceeded = runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }.isSuccess
        if (copySucceeded) {
            coroutineScope.launch {
                copied = true
                delay(COPIED_FEEDBACK_MS)
                copied = false
            }
        }
        Unit
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(text = stringResource(Res.string.log).uppercase(), contentPadding = PaddingValues())
            Spacer(Modifier.weight(1f))
            val clearEnabled = events.isNotEmpty()
            CerealIconButton(onClick = onClear, enabled = clearEnabled, modifier = Modifier.size(32.dp).testTag(CLEAR_BUTTON_TEST_TAG)) {
                Icon(
                    imageVector = Icons.Filled.CleaningServices,
                    contentDescription = stringResource(Res.string.clear),
                    modifier = Modifier.size(14.dp),
                    tint = CerealTheme.colorScheme.contentTertiary.copy(alpha = if (clearEnabled) 1f else DISABLED_ALPHA),
                )
            }
            val copyEnabled = filteredEvents.isNotEmpty()
            CerealIconButton(onClick = onCopyAll, enabled = copyEnabled, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                    contentDescription = stringResource(Res.string.copy_all_logs),
                    modifier = Modifier.size(14.dp),
                    tint =
                        when {
                            copied -> Color.White
                            else -> CerealTheme.colorScheme.contentTertiary.copy(alpha = if (copyEnabled) 1f else DISABLED_ALPHA)
                        },
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterPills(filter = filter, onFilterChange = { filter = it })
            Spacer(Modifier.weight(1f))
            AutoScrollControl(enabled = autoScrollEnabled, onChange = { autoScrollEnabled = it })
        }

        val boxShape = RoundedCornerShape(8.dp)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(boxShape)
                    .background(CerealTheme.colorScheme.backgroundDark)
                    .border(1.dp, CerealTheme.colorScheme.border, boxShape),
        ) {
            if (filteredEvents.isEmpty()) {
                // "No output yet" only when the task has logged nothing; otherwise the level filter hides every line.
                val hint = if (events.isEmpty()) Res.string.no_output_yet else Res.string.no_log_lines_match_filter
                EmptyHint(stringResource(hint), Modifier.padding(horizontal = 12.dp, vertical = 14.dp))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().heightIn(max = LogBoxMaxHeight),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(filteredEvents, key = { it.key }) { (_, event) ->
                        LogLine(event.timestamp.time, event.priority, event.message)
                    }
                }
            }
        }
    }
}

/** A task's artifacts, each with a download button; "None yet" while there are none. */
@Composable
fun TaskArtifactsSection(
    artifacts: List<Artifact>,
    onDownloadArtifact: (Artifact) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(text = stringResource(Res.string.artifacts).uppercase(), contentPadding = PaddingValues())
        if (artifacts.isEmpty()) {
            EmptyHint(stringResource(Res.string.none_yet))
        }
        artifacts.forEach { artifact ->
            ArtifactRow(artifact = artifact, onDownload = { onDownloadArtifact(artifact) })
        }
    }
}

@Composable
private fun EmptyHint(
    text: String,
    modifier: Modifier = Modifier,
) {
    CerealText(
        text = text,
        modifier = modifier,
        color = CerealTheme.colorScheme.contentTertiary,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
    )
}

@Composable
private fun FilterPills(
    filter: LogFilter,
    onFilterChange: (LogFilter) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, CerealTheme.colorScheme.border, RoundedCornerShape(5.dp))
                .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LogFilter.entries.forEach { option ->
            FilterPill(
                label = stringResource(option.labelRes()),
                selected = filter == option,
                onClick = { onFilterChange(option) },
            )
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) CerealTheme.colorScheme.border else Color.Transparent)
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.RadioButton,
                    indication = ripple(color = MaterialTheme.colorScheme.primary),
                    interactionSource = interactionSource,
                ).padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        CerealText(
            text = label,
            color = if (selected) Color.White else CerealTheme.colorScheme.contentTertiary,
            style = CerealTypography.controlLabel.copy(fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun AutoScrollControl(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .toggleable(
                    value = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    // Ripple (not null) so keyboard focus is visible.
                    indication = ripple(),
                    role = Role.Switch,
                    onValueChange = onChange,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CerealText(
            text = stringResource(Res.string.auto_scroll),
            color = CerealTheme.colorScheme.contentTertiary,
            style = CerealTypography.controlLabel.copy(fontWeight = FontWeight.Normal),
        )
        CerealToggle(checked = enabled, onCheckedChange = null)
    }
}

@Composable
private fun LogLine(
    // Plain values, not the event: each new line reloads the log as new event objects, which would recompose every line.
    timestampMillis: Long,
    priority: LoggingPriority,
    message: String,
) {
    val timestamp = remember(timestampMillis) { TimeFormatter.format(Instant.ofEpochMilli(timestampMillis)) }
    val style = CerealTypography.logLine.copy(fontSize = 12.sp, lineHeight = 18.sp)

    SelectionContainer {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CerealText(text = timestamp, color = CerealTheme.colorScheme.contentTertiary, maxLines = 1, style = style)
            CerealText(text = glyphFor(priority), color = glyphColorFor(priority), style = style.copy(fontWeight = FontWeight.Bold))
            CerealText(
                text = message,
                color = CerealTheme.colorScheme.contentSecondary,
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                style = style,
            )
        }
    }
}

private fun formatLogLine(event: LoggingEvent): String {
    val timestamp = TimestampFormatter.format(event.timestamp.toInstant())
    return "$timestamp [${labelFor(event.priority)}] ${event.message}"
}

private fun labelFor(priority: LoggingPriority): String =
    when (priority) {
        LoggingPriority.ERROR -> "ERROR"
        LoggingPriority.WARNING -> "WARN"
        LoggingPriority.INFO -> "INFO"
        LoggingPriority.DEBUG -> "DEBUG"
    }

private fun glyphFor(priority: LoggingPriority): String =
    when (priority) {
        LoggingPriority.ERROR -> "✗"
        LoggingPriority.WARNING -> "!"
        LoggingPriority.INFO -> "›"
        LoggingPriority.DEBUG -> "·"
    }

@Composable
private fun glyphColorFor(priority: LoggingPriority): Color =
    when (priority) {
        LoggingPriority.ERROR -> MaterialTheme.colorScheme.error
        LoggingPriority.WARNING -> CerealTheme.colorScheme.warning
        LoggingPriority.INFO -> CerealTheme.colorScheme.info
        LoggingPriority.DEBUG -> CerealTheme.colorScheme.contentTertiary
    }

@OptIn(ExperimentalTime::class)
@Composable
private fun ArtifactRow(
    artifact: Artifact,
    onDownload: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .border(1.dp, CerealTheme.colorScheme.border, shape)
                .padding(start = 12.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            CerealText(
                text = artifact.name,
                color = CerealTheme.colorScheme.contentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = CerealTypography.logLine,
            )
            CerealText(
                text = "${formatBytes(artifact.sizeBytes)} · ${TimeFormatter.format(Date(artifact.createdAt.toEpochMilliseconds()).toInstant())}",
                color = CerealTheme.colorScheme.contentTertiary,
                maxLines = 1,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
        }
        CerealIconButton(onClick = onDownload, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = stringResource(Res.string.download_artifact),
                modifier = Modifier.size(16.dp),
                tint = CerealTheme.colorScheme.contentSecondary,
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < BYTES_PER_UNIT) return "$bytes B"
    val kb = bytes / BYTES_PER_UNIT.toDouble()
    if (kb < BYTES_PER_UNIT) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / BYTES_PER_UNIT
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}

private const val BYTES_PER_UNIT = 1024
private const val COPIED_FEEDBACK_MS = 1500L

// DateTimeFormatter is thread-safe, unlike SimpleDateFormat. Lines show the time; a copied log keeps the date.
private val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault()).withZone(ZoneId.systemDefault())
private val TimestampFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).withZone(ZoneId.systemDefault())
