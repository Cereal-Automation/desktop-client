package com.cereal.client.presentation.settings.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.ConfirmationDialog
import com.cereal.client.presentation.view.SettingsButtonVariant
import com.cereal.client.presentation.view.SettingsSectionCard
import com.cereal.client.presentation.view.SettingsSmallButton
import com.cereal.client.presentation.view.announceChanges
import com.cereal.client.presentation.view.text
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.ai
import com.cereal_automation.cereal_client.generated.resources.ai_connection_connected
import com.cereal_automation.cereal_client.generated.resources.ai_connection_testing
import com.cereal_automation.cereal_client.generated.resources.ai_remove
import com.cereal_automation.cereal_client.generated.resources.ai_remove_confirmation_message
import com.cereal_automation.cereal_client.generated.resources.ai_remove_confirmation_title
import com.cereal_automation.cereal_client.generated.resources.ai_test_connection
import com.cereal_automation.cereal_client.generated.resources.save
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.core.parameter.parametersOf
import org.koin.java.KoinJavaComponent

/** Settings → AI: pick a preset, fill its fields, then Save (after a passing connection check) or Remove it. */
@Composable
fun AiSettingsSection(vm: AiSettingsViewModel = rememberAiSettingsViewModel()) {
    val hasPreset = vm.form.preset.value != null
    var confirmRemove by remember { mutableStateOf(false) }
    if (confirmRemove) {
        ConfirmationDialog(
            title = stringResource(Res.string.ai_remove_confirmation_title),
            message = stringResource(Res.string.ai_remove_confirmation_message),
            confirmButtonText = stringResource(Res.string.ai_remove),
            isDestructive = true,
            onConfirm = {
                confirmRemove = false
                vm.remove()
            },
            onDismiss = { confirmRemove = false },
        )
    }
    SettingsSectionCard(title = stringResource(Res.string.ai)) {
        HorizontalDivider(thickness = 1.dp, color = CerealTheme.colorScheme.divider)
        LlmPresetForm(vm.form, onSelectPreset = vm::selectPreset)
        val status = vm.connectionStatus.value
        if (hasPreset || status != ConnectionStatus.Idle) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CerealText(
                    text = status.text(),
                    modifier = Modifier.weight(1f).announceChanges(),
                    color = if (status is ConnectionStatus.Failed) MaterialTheme.colorScheme.error else CerealTheme.colorScheme.contentTertiary,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                )
                if (hasPreset) {
                    SettingsSmallButton(text = stringResource(Res.string.ai_remove), onClick = { confirmRemove = true }, variant = SettingsButtonVariant.Ghost)
                    SettingsSmallButton(
                        text = stringResource(Res.string.ai_test_connection),
                        onClick = vm::testConnection,
                        enabled = status != ConnectionStatus.Testing,
                    )
                    SettingsSmallButton(
                        text = stringResource(Res.string.save),
                        onClick = vm::save,
                        variant = SettingsButtonVariant.Primary,
                    )
                }
            }
        }
    }
}

@Composable
fun rememberAiSettingsViewModel(): AiSettingsViewModel {
    val coroutineScope = rememberCoroutineScope()
    return remember {
        KoinJavaComponent.get(AiSettingsViewModel::class.java, parameters = { parametersOf(coroutineScope) })
    }
}

@Composable
private fun ConnectionStatus.text(): String =
    when (this) {
        ConnectionStatus.Idle -> ""
        ConnectionStatus.Testing -> stringResource(Res.string.ai_connection_testing)
        is ConnectionStatus.Connected -> pluralStringResource(Res.plurals.ai_connection_connected, count, count)
        is ConnectionStatus.Failed -> message.text()
    }
