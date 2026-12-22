package com.cereal.client.presentation.tasks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import testutil.runScreenTest
import testutil.setScreenContent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TextInputContentTest {
    @Test
    fun enterSubmitsTheTypedText() =
        runScreenTest {
            val submitted = mutableListOf<String>()
            setScreenContent { TextInputContent(description = "Enter the code", onSubmit = { submitted += it }) }

            onNode(hasSetTextAction()).assertIsFocused()
            onNode(hasSetTextAction()).performTextInput("123456")
            onNode(hasSetTextAction()).performImeAction()

            assertEquals(listOf("123456"), submitted)
        }

    @Test
    fun aLongDescriptionKeepsTheFieldAndButtonReachable() =
        runScreenTest {
            val submitted = mutableListOf<String>()
            setScreenContent {
                Box(Modifier.size(400.dp, 220.dp)) {
                    TextInputContent(description = "Solve this puzzle. ".repeat(200), onSubmit = { submitted += it })
                }
            }

            onNode(hasSetTextAction()).assertIsDisplayed()
            onNodeWithText("Submit").assertIsDisplayed().performClick()

            assertEquals(listOf(""), submitted)
        }
}
