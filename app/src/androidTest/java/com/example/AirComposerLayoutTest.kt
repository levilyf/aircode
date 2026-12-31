package com.example

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.security.ComposerMode
import com.example.data.security.ThemeMode
import com.example.ui.components.AirComposer
import com.example.ui.theme.AirCodeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AirComposerLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun collapsedComposerShowsAddAndSendWithOneMessageField() {
        composeRule.setContent {
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirComposer(
                    value = "",
                    onValueChange = {},
                    modelLabel = "Test model",
                    mode = ComposerMode.ASK,
                    onModeChange = {},
                    onModelClick = {},
                    onAction = {},
                    onSend = {},
                    onStop = {}
                )
            }
        }

        composeRule.onAllNodesWithTag("air_composer_field").assertCountEquals(1)
        composeRule.onNodeWithContentDescription("Add").assertExists()
        composeRule.onNodeWithContentDescription("Send").assertExists()
        composeRule.onNodeWithTag("air_composer_expanded_controls").assertDoesNotExist()
    }

    @Test
    fun tappingCollapsedComposerKeepsOneFieldFocusedAndTypingWorks() {
        composeRule.setContent {
            var value by remember { mutableStateOf("") }
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirComposer(
                    value = value,
                    onValueChange = { value = it },
                    modelLabel = "Test model",
                    mode = ComposerMode.ASK,
                    onModeChange = {},
                    onModelClick = {},
                    onAction = {},
                    onSend = {},
                    onStop = {}
                )
            }
        }

        val field = composeRule.onNodeWithTag("air_composer_field")
        field.performClick()
        composeRule.waitForIdle()
        field.assertIsFocused()
        composeRule.onAllNodesWithTag("air_composer_field").assertCountEquals(1)
        field.performTextInput("what can you do?")
        composeRule.waitForIdle()
        field.assertIsFocused()
        field.assertTextEquals("what can you do?")
        composeRule.onAllNodesWithTag("air_composer_field").assertCountEquals(1)
    }

    @Test
    fun agentEntryAutoFocusesTheExistingComposerField() {
        composeRule.setContent {
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirComposer(
                    value = "",
                    onValueChange = {},
                    modelLabel = "Test model",
                    mode = ComposerMode.ASK,
                    onModeChange = {},
                    onModelClick = {},
                    onAction = {},
                    onSend = {},
                    onStop = {},
                    alwaysExpanded = true,
                    autoFocus = true
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_composer_field").assertIsFocused()
        composeRule.onAllNodesWithTag("air_composer_field").assertCountEquals(1)
    }

    @Test
    fun closingKeyboardCollapsesEmptyComposer() {
        var showKeyboard: (() -> Unit)? = null
        var hideKeyboard: (() -> Unit)? = null
        composeRule.setContent {
            val keyboard = LocalSoftwareKeyboardController.current
            SideEffect {
                showKeyboard = { keyboard?.show() }
                hideKeyboard = { keyboard?.hide() }
            }
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirComposer(
                    value = "",
                    onValueChange = {},
                    modelLabel = "Test model",
                    mode = ComposerMode.ASK,
                    onModeChange = {},
                    onModelClick = {},
                    onAction = {},
                    onSend = {},
                    onStop = {}
                )
            }
        }

        composeRule.onNodeWithTag("air_composer_field").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_composer_expanded_controls").assertExists()
        composeRule.runOnIdle { showKeyboard?.invoke() }
        composeRule.waitForIdle()
        composeRule.runOnIdle { hideKeyboard?.invoke() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_composer_expanded_controls").assertDoesNotExist()
        composeRule.onAllNodesWithTag("air_composer_field").assertCountEquals(1)
    }
}
