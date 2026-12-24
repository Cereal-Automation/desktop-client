package com.cereal.client.presentation.view.fields

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.announceChanges

@Composable
fun FormField(
    textError: String? = null,
    modifier: Modifier = Modifier,
    field: @Composable () -> Unit,
) {
    val errorColor = MaterialTheme.colorScheme.error
    val baseTextStyle = MaterialTheme.typography.bodySmall
    val errorTextStyle =
        remember(errorColor, baseTextStyle) {
            baseTextStyle.copy(color = errorColor)
        }

    Column(modifier = modifier) {
        field()
        textError?.let {
            Spacer(modifier = Modifier.height(4.dp))
            CerealText(
                text = textError,
                modifier = Modifier.fillMaxWidth().announceChanges(),
                style = errorTextStyle,
            )
        }
    }
}
