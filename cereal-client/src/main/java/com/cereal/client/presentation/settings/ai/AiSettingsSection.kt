package com.cereal.client.presentation.settings.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.cereal_automation.cereal_client.generated.resources.ai_test_connection
import com.cereal_automation.cereal_client.generated.resources.save
import com.cereal_automation.cereal_client.generated.resources.settings_ai_remove_message
import com.cereal_automation.cereal_client.generated.resources.settings_ai_remove_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.core.parameter.parametersOf
import org.koin.java.KoinJavaComponent

/** Settings → AI: pick a preset, fill its fields, then Save (after a passing connection check) or Remove it. */
@Composable
fun AiSettingsSection(vm: AiSettingsViewModel = rememberAiSettingsViewModel()) {
    val preset = vm.form.preset.value
    var confirmingRemove by remember { mutableStateOf(false) }
    SettingsSectionCard(title = stringResource(Res.string.ai)) {
        LlmPresetForm(vm.form, onSelectPreset = vm::selectPreset, onSubmit = vm::save)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val status = vm.connectionStatus.value
            CerealText(
                text = status.text(),
                modifier = Modifier.weight(1f).announceChanges(),
                color = if (status is ConnectionStatus.Failed) MaterialTheme.colorScheme.error else CerealTheme.colorScheme.contentTertiary,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            )
            if (preset != null) {
                SettingsSmallButton(
                    text = stringResource(Res.string.ai_remove),
                    onClick = { confirmingRemove = true },
                    variant = SettingsButtonVariant.Ghost,
                )
                SettingsSmallButton(
                    text = stringResource(Res.string.ai_test_connection),
                    onClick = vm::testConnection,
                    enabled = status != ConnectionStatus.Testing,
                )
                SettingsSmallButton(
                    text = stringResource(Res.string.save),
                    onClick = vm::save,
                    variant = SettingsButtonVariant.Primary,
                    enabled = status != ConnectionStatus.Testing,
                )
            }
        }
    }
    if (confirmingRemove && preset != null) {
        ConfirmationDialog(
            title = stringResource(Res.string.settings_ai_remove_title),
            message = stringResource(Res.string.settings_ai_remove_message, stringResource(preset.label())),
            confirmButtonText = stringResource(Res.string.ai_remove),
            isDestructive = true,
            onConfirm = {
                confirmingRemove = false
                vm.remove()
            },
            onDismiss = { confirmingRemove = false },
        )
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
