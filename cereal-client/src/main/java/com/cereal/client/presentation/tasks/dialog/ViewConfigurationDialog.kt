@file:OptIn(ExperimentalTime::class)

package com.cereal.client.presentation.tasks.dialog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.script.configuration.ConfigItemType
import com.cereal.client.domain.model.script.configuration.ConfigValue
import com.cereal.client.domain.model.script.configuration.ConfigurationItem
import com.cereal.client.presentation.error.errorView
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.view.Body2Text
import com.cereal.client.presentation.view.CaptionText
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.Dialog
import com.cereal.client.presentation.view.SettingsItem
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.configuration_empty
import com.cereal_automation.cereal_client.generated.resources.configuration_for
import com.cereal_automation.cereal_client.generated.resources.created_on
import com.cereal_automation.cereal_client.generated.resources.version_code
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource
import org.koin.core.parameter.parametersOf
import org.koin.java.KoinJavaComponent
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.ExperimentalTime
import kotlin.time.toJavaInstant

@Composable
fun ViewConfigurationDialog(
    scriptPackageInstance: ScriptPackageInstance,
    coroutineScope: CoroutineScope = rememberCoroutineScope(),
    viewModel: ViewConfigurationViewModel =
        remember {
            KoinJavaComponent.get(
                ViewConfigurationViewModel::class.java,
                parameters = { parametersOf(coroutineScope, scriptPackageInstance) },
            )
        },
    onDismissRequest: (() -> Unit),
) {
    Dialog(
        title = stringResource(Res.string.configuration_for, scriptPackageInstance.entryName),
        modifier =
            Modifier
                .width(1200.dp)
                .height(650.dp)
                .padding(0.dp),
        onDismissRequest = onDismissRequest,
    ) {
        Box(modifier = Modifier.padding(16.dp)) {
            val scrollState = rememberScrollState()
            // The bottom padding lets the last value scroll clear of the caption drawn over it.
            Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(bottom = 32.dp)) {
                val items = viewModel.scriptConfigurationItems.value.filter { it.value != null }
                if (items.isEmpty() && scriptPackageInstance.notificationOverrides == null) {
                    CerealText(
                        text = stringResource(Res.string.configuration_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CerealTheme.colorScheme.contentSecondary,
                    )
                }
                items.forEach { configItem ->
                    Spacer(Modifier.height(16.dp))
                    SettingsItem(
                        title = configItem.definition.name,
                        description = configItem.definition.description,
                    ) {
                        Body2Text(configItem.displayValue())
                    }
                }

                scriptPackageInstance.notificationOverrides?.let { overrides ->
                    NotificationOverridesSummary(overrides)
                }
            }

            val createdOn =
                remember(scriptPackageInstance.createdAt) {
                    DateTimeFormatter
                        .ofLocalizedDateTime(FormatStyle.MEDIUM)
                        .withZone(ZoneId.systemDefault())
                        .format(scriptPackageInstance.createdAt.toJavaInstant())
                }
            CaptionText(
                "${stringResource(Res.string.created_on, createdOn)} · " +
                    "${stringResource(Res.string.version_code)}: ${scriptPackageInstance.definition.manifest.versionCode}",
                color = CerealTheme.colorScheme.contentTertiary,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
    }

    errorView(viewModel.errorAction)
}

/** One line per list row, each field shown under its declared name; any other value renders as-is. */
internal fun ConfigurationItem.displayValue(): String {
    val listValue = value as? ConfigValue.ListValue ?: return value?.raw.toString()
    val fields = (definition.type as? ConfigItemType.ListConfigItem)?.items.orEmpty().sortedBy { it.position }
    return listValue.raw.rows.joinToString("\n") { row ->
        fields
            .mapNotNull { field -> row.fields[field.key]?.let { "${field.name}: ${it.raw}" } }
            .joinToString(" · ")
    }
}
