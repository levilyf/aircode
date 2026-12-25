package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ProjectEntity
import com.example.ui.theme.CodeFontFamily
import com.example.workspace.TerminalState

@Composable
fun TerminalScreen(
    project: ProjectEntity?,
    terminalState: TerminalState,
    onExecuteCommand: (String) -> Unit,
    onStopProcess: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var commandInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val termBg = Color(0xFF0C0E12)
    val termSurface = Color(0xFF161920)
    val termBorder = Color(0xFF282D38)
    val termText = Color(0xFFE5E7EB)
    val termMuted = Color(0xFF9CA3AF)
    val termGreen = Color(0xFF4ADE80)
    val termRed = Color(0xFFF87171)

    LaunchedEffect(terminalState.lines.size) {
        if (terminalState.lines.isNotEmpty()) {
            listState.animateScrollToItem(terminalState.lines.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(termBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("terminal_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = termText)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Terminal · ${project?.name ?: "Workspace"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = termText
                )
                Text(
                    text = when {
                        terminalState.isRunning -> "Running /system/bin/sh..."
                        terminalState.lastExitCode != null -> "Exited with code ${terminalState.lastExitCode}"
                        else -> project?.rootPath ?: "Ready"
                    },
                    fontFamily = CodeFontFamily,
                    fontSize = 11.sp,
                    color = if (terminalState.isRunning) termGreen else termMuted,
                    maxLines = 1
                )
            }
            if (terminalState.isRunning) {
                IconButton(onClick = onStopProcess, modifier = Modifier.testTag("terminal_stop_button")) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop process", tint = termRed)
                }
            }
            IconButton(onClick = onClear, modifier = Modifier.testTag("terminal_clear_button")) {
                Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear terminal", tint = termMuted)
            }
        }

        // Quick command chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ls -la", "pwd", "find . -maxdepth 2", "uname -a").forEach { preset ->
                Surface(
                    onClick = { onExecuteCommand(preset) },
                    shape = RoundedCornerShape(12.dp),
                    color = termSurface,
                    border = BorderStroke(0.75.dp, termBorder)
                ) {
                    Text(
                        text = preset,
                        fontFamily = CodeFontFamily,
                        fontSize = 11.sp,
                        color = termMuted,
                        modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Output history
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (terminalState.lines.isEmpty()) {
                item(key = "term_welcome") {
                    Text(
                        text = "Android /system/bin/sh ready in ${project?.name ?: "workspace"}.\nRun commands below.",
                        fontFamily = CodeFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = termMuted
                    )
                }
            }
            items(terminalState.lines, key = { it.id }) { line ->
                Text(
                    text = line.text,
                    fontFamily = CodeFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = when {
                        line.isError -> termRed
                        line.isCommand -> termGreen
                        else -> termText
                    }
                )
            }
            if (terminalState.isRunning) {
                item(key = "term_running_spinner") {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = termGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Executing...", fontFamily = CodeFontFamily, fontSize = 11.sp, color = termMuted)
                    }
                }
            }
        }

        // Command input bar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = termSurface,
            border = BorderStroke(0.75.dp, termBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$", fontFamily = CodeFontFamily, fontSize = 14.sp, color = termGreen)
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (commandInput.isEmpty()) {
                        Text(
                            text = "Type a command...",
                            fontFamily = CodeFontFamily,
                            fontSize = 13.sp,
                            color = termMuted
                        )
                    }
                    BasicTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        textStyle = TextStyle(
                            fontFamily = CodeFontFamily,
                            fontSize = 13.sp,
                            color = termText
                        ),
                        cursorBrush = SolidColor(termGreen),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (commandInput.isNotBlank()) {
                                onExecuteCommand(commandInput)
                                commandInput = ""
                            }
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("terminal_command_input")
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            onExecuteCommand(commandInput)
                            commandInput = ""
                        }
                    },
                    shape = CircleShape,
                    color = if (commandInput.isNotBlank()) Color(0xFF5B9DFF) else Color(0xFF262B36),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("terminal_run_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Run command",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
