package com.cereal.client.presentation.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.view.CerealButton
import com.cereal.client.presentation.view.CerealButtonType
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.EmptyListView
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.home_retry
import com.cereal_automation.cereal_client.generated.resources.new_task_setup
import com.cereal_automation.cereal_client.generated.resources.tasks_empty_home_link
import com.cereal_automation.cereal_client.generated.resources.tasks_empty_message
import com.cereal_automation.cereal_client.generated.resources.tasks_empty_title
import com.cereal_automation.cereal_client.generated.resources.tasks_load_failed
import org.jetbrains.compose.resources.stringResource

@Composable
fun TasksEmptyState(
    onNewTaskSetup: () -> Unit,
    onNavigateToHome: () -> Unit,
) = EmptyListView(
    title = stringResource(Res.string.tasks_empty_title),
    message = stringResource(Res.string.tasks_empty_message),
    icon = Icons.Filled.Bolt,
) {
    CerealButton(
        onClick = onNewTaskSetup,
        text = stringResource(Res.string.new_task_setup),
        type = CerealButtonType.Primary,
    )
    CerealText(
        text = stringResource(Res.string.tasks_empty_home_link),
        style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline),
        color = CerealTheme.colorScheme.contentSecondary,
        modifier = Modifier.clickable(role = Role.Button, onClick = onNavigateToHome),
    )
}
