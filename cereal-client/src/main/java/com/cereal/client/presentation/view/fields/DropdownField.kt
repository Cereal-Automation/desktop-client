package com.cereal.client.presentation.view.fields

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.view.CerealIconButton
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.CerealTextField
import com.cereal.client.presentation.view.fields.state.DropDownFieldState
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.clear
import org.jetbrains.compose.resources.stringResource

@Composable
fun <T : Any> DropdownTextField(
    title: String,
    state: DropDownFieldState<T>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    // See [TextField]: false keeps [title] as the accessible name only.
    labelVisible: Boolean = true,
) {
    val isOpen = remember { mutableStateOf(false) }
    val openCloseOfDropDownList: (Boolean) -> Unit = {
        isOpen.value = it
    }
    val userSelectedString: (T) -> Unit = {
        state.onValueChange(it)
    }
    FormField(state.error, modifier = modifier) {
        Box {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel(title, visible = labelVisible)
                CerealTextField(
                    value = state.selectedValue?.toString().orEmpty(),
                    onValueChange = {},
                    // The dropdown selection sets the value; typing must not. (Not readOnly: that would drop the
                    // field's text-input semantics, which is how tests and accessibility find it.)
                    inputTransformation = InputTransformation { revertAllChanges() },
                    enabled = enabled,
                    trailingIcon =
                        if (state.showClearButton()) {
                            {
                                CerealIconButton(onClick = { state.onClear() }, modifier = Modifier.size(28.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = stringResource(Res.string.clear),
                                    )
                                }
                            }
                        } else {
                            {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = CerealTheme.colorScheme.contentTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    modifier = Modifier.fillMaxWidth().semantics { if (!labelVisible) contentDescription = title },
                    isError = state.showErrors(),
                )
                DropdownList(
                    requestToOpen = isOpen.value,
                    list = state.values.value,
                    modifier =
                        Modifier.onFocusChanged { focusState ->
                            state.onFocusChange(focusState.isFocused)
                        },
                    openCloseOfDropDownList,
                    userSelectedString,
                )
            }
            if (enabled) {
                // Transparent overlay to intercept clicks and open the dropdown. The overlay
                // stops before the trailing icon area (40 dp) so the clear button remains
                // clickable on top of the Box z-order.
                Spacer(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .background(Color.Transparent)
                            .padding(end = if (state.showClearButton()) 40.dp else 0.dp)
                            .clickable(
                                role = Role.DropdownList,
                                onClick = { isOpen.value = true },
                            ),
                )
            }
        }
    }
}

@Composable
fun <T> DropdownList(
    requestToOpen: Boolean = false,
    list: List<T>,
    modifier: Modifier = Modifier,
    request: (Boolean) -> Unit,
    selectedString: (T) -> Unit,
) {
    DropdownMenu(
        modifier = modifier,
        expanded = requestToOpen,
        onDismissRequest = { request(false) },
    ) {
        list.forEach {
            DropdownMenuItem(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    request(false)
                    selectedString(it)
                },
                text = {
                    CerealText(it.toString(), modifier = Modifier.wrapContentWidth())
                },
            )
        }
    }
}
