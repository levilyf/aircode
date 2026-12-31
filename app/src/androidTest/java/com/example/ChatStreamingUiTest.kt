package com.example

import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.security.ThemeMode
import com.example.ui.components.AirThinking
import com.example.ui.theme.AirCodeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatStreamingUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun waitingProgressIsOneStatusRowWithoutRotatingCopy() {
        // Freeze the test clock so the live spinner cannot keep the test idler busy.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            AirCodeTheme(themeMode = ThemeMode.DARK) {
                AirThinking(
                    status = "Thinking…",
                    startedAtMillis = System.currentTimeMillis(),
                    modifier = Modifier.testTag("chat_waiting_status")
                )
            }
        }

        composeRule.onNodeWithTag("chat_waiting_status").assertExists()
        composeRule.onNodeWithText("Thinking…").assertExists()
        composeRule.onNodeWithText("Drifting…").assertDoesNotExist()
        composeRule.onNodeWithText("Gathering…").assertDoesNotExist()
    }
}
