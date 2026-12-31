package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.assertCountEquals
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.security.ComposerMode
import com.example.data.security.ThemeMode
import com.example.ui.components.AirComposer
import com.example.ui.components.AirSlimComposer
import com.example.ui.theme.AirCodeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AirSlimComposerFocusTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun tappingComposerKeepsFieldFocusedAndAcceptsTyping() {
        composeRule.setContent {
            var value by remember { mutableStateOf("") }
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirSlimComposer(
                    value = value,
                    onValueChange = { value = it },
                    onSend = {},
                    onStop = {},
                    projectLabel = "No project",
                    modelLabel = "No model",
                    onProjectClick = {},
                    onModelClick = {},
                    modeLabel = "Ask",
                    onModeClick = {},
                    onAddClick = {}
                )
            }
        }

        val field = composeRule.onNodeWithTag("air_slim_composer_field")
        field.performClick()
        composeRule.waitForIdle()
        field.assertIsFocused()
        field.performTextInput("what can you do?")
        composeRule.waitForIdle()
        field.assertIsFocused()
        field.assertTextEquals("what can you do?")
    }
    @Test
    fun compactComposerKeepsSameFieldFocusedWhenExpandedAndAcceptsTyping() {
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
        field.performTextInput("what can you do?")
        composeRule.waitForIdle()
        field.assertIsFocused()
        field.assertTextEquals("what can you do?")
    }

    @Test
    fun emptyComposerStartsCollapsedAndDoesNotAutoFocus() {
        composeRule.setContent {
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirSlimComposer(
                    value = "",
                    onValueChange = {},
                    onSend = {},
                    onStop = {},
                    projectLabel = "No project",
                    modelLabel = "No model",
                    onProjectClick = {},
                    onModelClick = {},
                    modeLabel = "Ask",
                    onModeClick = {},
                    onAddClick = {}
                )
            }
        }

        composeRule.onAllNodesWithTag("air_slim_composer_field").assertCountEquals(1)
        composeRule.onNodeWithTag("air_slim_composer_field").assertIsNotFocused()
        composeRule.onNodeWithTag("air_slim_expanded_controls").assertDoesNotExist()
    }

    @Test
    fun draftStartsExpandedButDoesNotAutoFocus() {
        composeRule.setContent {
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirSlimComposer(
                    value = "unfinished draft",
                    onValueChange = {},
                    onSend = {},
                    onStop = {},
                    projectLabel = "No project",
                    modelLabel = "No model",
                    onProjectClick = {},
                    onModelClick = {},
                    modeLabel = "Ask",
                    onModeClick = {},
                    onAddClick = {}
                )
            }
        }

        composeRule.onAllNodesWithTag("air_slim_composer_field").assertCountEquals(1)
        composeRule.onNodeWithTag("air_slim_composer_field").assertIsNotFocused()
        composeRule.onNodeWithTag("air_slim_expanded_controls").assertExists()
    }

    @Test
    fun emptyComposerCollapsesAfterFocusLeaves() {
        var clearFocusAction: (() -> Unit)? = null
        composeRule.setContent {
            val focusManager = LocalFocusManager.current
            SideEffect { clearFocusAction = { focusManager.clearFocus() } }
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirSlimComposer(
                    value = "",
                    onValueChange = {},
                    onSend = {},
                    onStop = {},
                    projectLabel = "No project",
                    modelLabel = "No model",
                    onProjectClick = {},
                    onModelClick = {},
                    modeLabel = "Ask",
                    onModeClick = {},
                    onAddClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("air_slim_composer_field").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_slim_expanded_controls").assertExists()
        composeRule.runOnIdle { clearFocusAction?.invoke() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_slim_expanded_controls").assertDoesNotExist()
    }

    @Test
    fun composerDoesNotCollapseWhileMenuIsOpen() {
        var setMenuOpen: ((Boolean) -> Unit)? = null
        var clearFocusAction: (() -> Unit)? = null
        composeRule.setContent {
            val focusManager = LocalFocusManager.current
            var menuOpen by remember { mutableStateOf(false) }
            SideEffect {
                setMenuOpen = { menuOpen = it }
                clearFocusAction = { focusManager.clearFocus() }
            }
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirSlimComposer(
                    value = "",
                    onValueChange = {},
                    onSend = {},
                    onStop = {},
                    projectLabel = "No project",
                    modelLabel = "No model",
                    onProjectClick = {},
                    onModelClick = {},
                    modeLabel = "Ask",
                    onModeClick = {},
                    onAddClick = {},
                    menusOpen = menuOpen
                )
            }
        }

        composeRule.onNodeWithTag("air_slim_composer_field").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { setMenuOpen?.invoke(true) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { clearFocusAction?.invoke() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_slim_expanded_controls").assertExists()
        composeRule.runOnIdle { setMenuOpen?.invoke(false) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_slim_expanded_controls").assertDoesNotExist()
    }

}
