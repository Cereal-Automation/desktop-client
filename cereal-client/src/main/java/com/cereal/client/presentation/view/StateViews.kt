package com.cereal.client.presentation.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.home_retry
import org.jetbrains.compose.resources.stringResource

/**
 * Fills a pane that has nothing to list. A first-use pane gets an [icon] and a [title] and says in [message] how to
 * fill it; a filter without matches needs only the message. [actions] offer the way out.
 */
@Composable
fun EmptyListView(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector? = null,
    actions: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxSize().padding(CerealTheme.spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(1.dp, CerealTheme.colorScheme.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CerealTheme.colorScheme.contentTertiary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        if (title != null) {
            CerealText(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        CerealText(
            text = message,
            modifier = Modifier.widthIn(max = 420.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = CerealTheme.colorScheme.contentSecondary,
            textAlign = TextAlign.Center,
        )
        actions()
    }
}

/** Fills a pane whose content failed to load, with a way to load it again. */
@Composable
fun LoadFailedPane(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) = EmptyListView(message = message, modifier = modifier) {
    CerealButton(onClick = onRetry, text = stringResource(Res.string.home_retry))
}

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CerealCircularProgressIndicator()
    }
}
