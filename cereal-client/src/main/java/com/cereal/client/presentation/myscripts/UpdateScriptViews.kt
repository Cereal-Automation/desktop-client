package com.cereal.client.presentation.myscripts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.theme.CerealTypography
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.CerealTextButton
import com.cereal.client.presentation.view.CerealToggle
import com.cereal.client.presentation.view.WarningBox
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.cancel
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update_no_tasks
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update_notice_close
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update_restart
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update_restart_hint
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update_running
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update_title
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update_whats_new
import com.cereal_automation.cereal_client.generated.resources.my_scripts_updated
import com.cereal_automation.cereal_client.generated.resources.my_scripts_updated_attention
import com.cereal_automation.cereal_client.generated.resources.my_scripts_updated_restarted
import com.cereal_automation.cereal_client.generated.resources.my_scripts_updated_stopped
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Asks before an update stops the script's running tasks, and whether to start them again afterwards. */
@Composable
internal fun UpdateScriptDialog(
    request: UpdateRequest,
    onRestartTasksChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        modifier = Modifier.widthIn(min = 400.dp, max = 520.dp),
        title = { CerealText(stringResource(Res.string.my_scripts_update_title, request.scriptName, request.versionName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md)) {
                if (request.runningTaskCount > 0) {
                    WarningBox(
                        text =
                            pluralStringResource(
                                Res.plurals.my_scripts_update_running,
                                request.runningTaskCount,
                                request.runningTaskCount,
                            ),
                    )
                    RestartTasksRow(checked = request.restartTasks, onCheckedChange = onRestartTasksChange)
                } else {
                    CerealText(stringResource(Res.string.my_scripts_update_no_tasks))
                }
                request.releaseNotes
                    ?.takeIf { it.isNotBlank() }
                    ?.let { ReleaseNotes(it) }
            }
        },
        confirmButton = {
            CerealTextButton(onClick = onConfirm) { CerealText(stringResource(Res.string.my_scripts_update)) }
        },
        dismissButton = {
            CerealTextButton(onClick = onDismiss) { CerealText(stringResource(Res.string.cancel)) }
        },
        onDismissRequest = onDismiss,
    )
}

@Composable
private fun RestartTasksRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CerealText(
                text = stringResource(Res.string.my_scripts_update_restart),
                style = CerealTypography.rowTitle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            CerealText(
                text = stringResource(Res.string.my_scripts_update_restart_hint),
                style = MaterialTheme.typography.bodySmall,
                color = CerealTheme.colorScheme.contentSecondary,
            )
        }
        // The row is the toggleable, so the label is clickable too.
        CerealToggle(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ReleaseNotes(notes: String) {
    Column(verticalArrangement = Arrangement.spacedBy(CerealTheme.spacing.xs)) {
        CerealText(
            text = stringResource(Res.string.my_scripts_update_whats_new),
            style = CerealTypography.rowTitle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        CerealText(
            modifier = Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()),
            text = notes,
            style = MaterialTheme.typography.bodySmall,
            color = CerealTheme.colorScheme.contentSecondary,
        )
    }
}

/** What the last update did: which version is installed and what happened to the tasks it stopped. */
@Composable
internal fun UpdateNoticeStrip(
    notice: UpdateNotice,
    onClose: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CerealTheme.colorScheme.border),
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth().padding(
                    start = CerealTheme.spacing.lg,
                    top = CerealTheme.spacing.sm,
                    bottom = CerealTheme.spacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md),
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = CerealTheme.colorScheme.success,
                modifier = Modifier.size(18.dp),
            )
            CerealText(
                modifier = Modifier.weight(1f),
                text = notice.text(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(Res.string.my_scripts_update_notice_close),
                    tint = CerealTheme.colorScheme.contentSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun UpdateNotice.text(): String {
    val parts = mutableListOf(stringResource(Res.string.my_scripts_updated, scriptName, versionName))
    if (restartedTasks > 0 && restartWasOn) {
        parts += pluralStringResource(Res.plurals.my_scripts_updated_restarted, restartedTasks, restartedTasks)
    }
    if (tasksNeedingAttention > 0) {
        parts += pluralStringResource(Res.plurals.my_scripts_updated_attention, tasksNeedingAttention, tasksNeedingAttention)
    }
    if (!restartWasOn && stoppedTasks > 0) {
        parts += pluralStringResource(Res.plurals.my_scripts_updated_stopped, stoppedTasks, stoppedTasks)
    }
    return parts.joinToString(" ")
}
