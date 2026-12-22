package com.cereal.client.presentation.view

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.cereal.client.presentation.theme.CerealTheme

@Composable
fun CerealSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier,
    containerColor: Color = CerealTheme.colorScheme.success,
    contentColor: Color = CerealTheme.colorScheme.onSuccess,
    actionColor: Color = contentColor,
) {
    Snackbar(
        snackbarData = snackbarData,
        modifier = modifier,
        containerColor = containerColor,
        contentColor = contentColor,
        actionColor = actionColor,
    )
}

@Composable
fun CerealSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    containerColor: Color = CerealTheme.colorScheme.success,
    contentColor: Color = CerealTheme.colorScheme.onSuccess,
    actionColor: Color = contentColor,
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    ) { data ->
        CerealSnackbar(
            snackbarData = data,
            containerColor = containerColor,
            contentColor = contentColor,
            actionColor = actionColor,
        )
    }
}
