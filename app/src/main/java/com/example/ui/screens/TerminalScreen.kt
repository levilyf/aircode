package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ProjectEntity
import com.example.ui.components.AirIconButton
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.workspace.TerminalState


private object TerminalTypography {
    val titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
}

@Composable
private fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    color: Color = Color.Unspecified,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(
            color = if (color == Color.Unspecified) style.color else color,
            fontFamily = fontFamily ?: style.fontFamily,
            fontSize = if (fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) style.fontSize else fontSize,
            lineHeight = if (lineHeight == androidx.compose.ui.unit.TextUnit.Unspecified) style.lineHeight else lineHeight
        ),
        maxLines = maxLines
    )
}

@Composable
private fun AirIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified
) {
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        modifier = modifier,
        colorFilter = if (tint == Color.Unspecified) null else ColorFilter.tint(tint)
    )
}

@Composable
private fun TerminalSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = Color.Transparent,
    border: BorderStroke? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
    ) {
        content()
    }
}

@Composable
private fun TerminalSpinner(modifier: Modifier = Modifier, color: Color) {
    val transition = rememberInfiniteTransition(label = "terminal-progress")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "terminal-progress-rotation"
    )
    androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = "Executing command" }) {
        drawArc(
            color = color,
            startAngle = rotation + 35f,
            sweepAngle = 285f,
            useCenter = false,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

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
    var history by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var follow by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    fun run(command: String) {
        history = ArrayList((history - command + command).takeLast(20))
        follow = true
        onExecuteCommand(command)
    }

    val termBg = LocalAirCodeColors.current.canvas
    val termSurface = LocalAirCodeColors.current.raisedSurface
    val termBorder = LocalAirCodeColors.current.hairlineBorder
    val termText = LocalAirCodeColors.current.textPrimary
    val termMuted = LocalAirCodeColors.current.textSecondary
    val termGreen = LocalAirCodeColors.current.statusSuccess
    val termRed = LocalAirCodeColors.current.statusDanger

    // Follow new output only while the reader is at the bottom.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) follow = !listState.canScrollForward
        }
    }
    LaunchedEffect(terminalState.lines.size) {
        val count = listState.layoutInfo.totalItemsCount
        if (follow && count > 0) listState.scrollToItem(count - 1, 100_000)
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
            AirIconButton(contentDescription = "Back", onClick = onBack, modifier = Modifier.testTag("terminal_back_button")) {
                AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = termText)
            }
            Column(modifier = Modifier.weight(1f)) {
                AirText(
                    text = "Terminal · ${project?.name ?: "Workspace"}",
                    style = TerminalTypography.titleMedium,
                    color = termText
                )
                AirText(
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
                AirIconButton(contentDescription = "Stop process", onClick = onStopProcess, modifier = Modifier.testTag("terminal_stop_button")) {
                    AirIcon(Icons.Rounded.Stop, contentDescription = "Stop process", tint = termRed)
                }
            }
            AirIconButton(contentDescription = "Clear terminal", onClick = onClear, modifier = Modifier.testTag("terminal_clear_button")) {
                AirIcon(Icons.Outlined.DeleteSweep, contentDescription = "Clear terminal", tint = termMuted)
            }
        }

        // Recent commands fill the input; presets run at once.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            history.asReversed().forEach { previous ->
                TerminalSurface(
                    onClick = { commandInput = previous },
                    shape = RoundedCornerShape(12.dp),
                    color = termSurface,
                    border = BorderStroke(0.75.dp, termGreen)
                ) {
                    AirText(
                        text = previous,
                        fontFamily = CodeFontFamily,
                        fontSize = 11.sp,
                        color = termText,
                        maxLines = 1,
                        modifier = Modifier.widthIn(max = 200.dp).heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            listOf("ls -la", "pwd", "find . -maxdepth 2", "uname -a").forEach { preset ->
                TerminalSurface(
                    onClick = { run(preset) },
                    shape = RoundedCornerShape(12.dp),
                    color = termSurface,
                    border = BorderStroke(0.75.dp, termBorder)
                ) {
                    AirText(
                        text = preset,
                        fontFamily = CodeFontFamily,
                        fontSize = 11.sp,
                        color = termMuted,
                        modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Output history, selectable for copying
        SelectionContainer(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (terminalState.lines.isEmpty()) {
                    item(key = "term_welcome") {
                        AirText(
                            text = "Android /system/bin/sh ready in ${project?.name ?: "workspace"}.\nRun commands below.",
                            fontFamily = CodeFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = termMuted
                        )
                    }
                }
                items(terminalState.lines, key = { it.id }) { line ->
                    AirText(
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
                            TerminalSpinner(Modifier.size(12.dp), termGreen)
                            Spacer(modifier = Modifier.width(8.dp))
                            AirText("Executing...", fontFamily = CodeFontFamily, fontSize = 11.sp, color = termMuted)
                        }
                    }
                }
            }
        }

        // Command input bar
        TerminalSurface(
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
                AirText("$", fontFamily = CodeFontFamily, fontSize = 14.sp, color = termGreen)
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (commandInput.isEmpty()) {
                        AirText(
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
                                run(commandInput)
                                commandInput = ""
                            }
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("terminal_command_input")
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                TerminalSurface(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            run(commandInput)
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
                        AirIcon(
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
