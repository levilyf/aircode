package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.AppSettings
import com.example.ui.EditorTab
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirDivider


private object CodeEditorTypography {
    val titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    color: Color = Color.Unspecified,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(
            color = if (color == Color.Unspecified) style.color else color,
            fontFamily = fontFamily ?: style.fontFamily,
            fontSize = if (fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) style.fontSize else fontSize
        ),
        maxLines = maxLines,
        overflow = overflow
    )
}

@Composable
private fun AirIcon(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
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
private fun EditorSurface(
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
fun CodeEditorScreen(
    tabs: List<EditorTab>,
    activeTabIndex: Int,
    settings: AppSettings,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onUpdateContent: (String) -> Unit,
    onSaveActiveTab: () -> Unit,
    onOpenExplorer: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenAgent: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val activeTab = tabs.getOrNull(activeTabIndex)
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var closingTab by remember { mutableStateOf<Int?>(null) }

    val codeBg = if (ext.isDark) Color(0xFF0A0C10) else Color(0xFFFAFAFC)
    val gutterBg = if (ext.isDark) Color(0xFF101319) else Color(0xFFF2F4F8)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(codeBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        closingTab?.let { index ->
            androidx.compose.ui.window.Dialog(onDismissRequest = { closingTab = null }) {
                Column(Modifier.background(ext.raisedSurface, RoundedCornerShape(24.dp)).padding(20.dp)) {
                    AirText("Discard unsaved changes?", style = CodeEditorTypography.titleMedium, color = ext.textPrimary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AirButton("Keep editing", onClick = { closingTab = null }, style = AirButtonStyle.QUIET)
                        AirButton("Discard", onClick = { onCloseTab(index); closingTab = null }, style = AirButtonStyle.DANGER)
                    }
                }
            }
        }

        // Top toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.CenterHorizontally)
                .background(ext.raisedSurface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIconButton(contentDescription = "Back", onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                AirIcon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ext.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                AirText(
                    text = activeTab?.name ?: "Code Editor",
                    style = CodeEditorTypography.titleMedium,
                    color = ext.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (activeTab != null) {
                    AirText(
                        text = activeTab.path,
                        style = CodeEditorTypography.labelSmall,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            AirIconButton(
                contentDescription = "Search in file",
                onClick = { showSearch = !showSearch },
                modifier = Modifier.testTag("editor_search_button")
            ) {
                AirIcon(
                    Icons.Outlined.Search,
                    contentDescription = "Search in file",
                    tint = if (showSearch) ext.accentBlue else ext.textPrimary
                )
            }
            AirIconButton(
                contentDescription = "Save file",
                onClick = onSaveActiveTab,
                enabled = activeTab?.isDirty == true,
                modifier = Modifier.testTag("editor_save_button")
            ) {
                AirIcon(
                    Icons.Outlined.Save,
                    contentDescription = "Save file",
                    tint = if (activeTab?.isDirty == true) ext.accentBlue else ext.textSecondary
                )
            }
            AirIconButton(contentDescription = "Open Terminal", onClick = onOpenTerminal, modifier = Modifier.testTag("editor_terminal_button")) {
                AirIcon(Icons.Outlined.Terminal, contentDescription = "Open Terminal", tint = ext.textPrimary)
            }
            AirIconButton(contentDescription = "Open Agent Workspace", onClick = onOpenAgent, modifier = Modifier.testTag("editor_agent_button")) {
                AirIcon(Icons.Outlined.AutoAwesome, contentDescription = "Open Agent Workspace", tint = ext.accentBlue)
            }
        }

        // Multiple file tabs strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1440.dp)
                .align(Alignment.CenterHorizontally)
                .background(ext.raisedSurface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { idx, tab ->
                val selected = idx == activeTabIndex
                EditorSurface(
                    onClick = { onSelectTab(idx) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) ext.accentBlueTint else ext.raisedSurface
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (tab.isDirty) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ext.statusWarning)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        AirText(
                            text = tab.name,
                            fontFamily = CodeFontFamily,
                            fontSize = 12.sp,
                            color = if (selected) ext.accentBlue else ext.textPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        AirIconButton(
                            contentDescription = "Close ${tab.name}",
                            onClick = { if (tab.isDirty) closingTab = idx else onCloseTab(idx) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            AirIcon(
                                Icons.Rounded.Close,
                                contentDescription = "Close ${tab.name}",
                                tint = ext.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
            AirIconButton(contentDescription = "Open another file", onClick = onOpenExplorer, modifier = Modifier.testTag("editor_add_tab_button")) {
                AirIcon(Icons.Rounded.Add, contentDescription = "Open another file", tint = ext.textPrimary)
            }
        }

        AnimatedVisibility(visible = showSearch && activeTab != null) {
            val matchCount = remember(activeTab?.content, searchQuery) {
                if (searchQuery.isBlank() || activeTab == null) 0
                else Regex(Regex.escape(searchQuery), RegexOption.IGNORE_CASE).findAll(activeTab.content).count()
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1440.dp)
                    .align(Alignment.CenterHorizontally)
                    .background(ext.raisedSurface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ext.insetSurface)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        AirText("Find in file...", color = ext.textSecondary)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = ext.textPrimary),
                        cursorBrush = SolidColor(ext.accentBlue),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                AirText(
                    text = "$matchCount matches",
                    style = CodeEditorTypography.labelMedium,
                    color = ext.textSecondary
                )
            }
        }

        AirDivider()

        if (activeTab == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AirIcon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = ext.textSecondary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AirText(
                        text = "No file open",
                        style = CodeEditorTypography.titleMedium,
                        color = ext.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    AirText("Choose a project file to view and edit its contents.", color = ext.textSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    AirButton("Browse Project Explorer", onClick = onOpenExplorer, style = AirButtonStyle.QUIET)
                }
            }
        } else {
            val verticalScroll = rememberScrollState()
            val horizontalScroll = rememberScrollState()
            val lines = remember(activeTab.content) { activeTab.content.split('\n') }
            val fontSize = settings.editorFontSizeSp.sp
            val lineHeight = (settings.editorFontSizeSp * 1.48f).sp
            val syntaxTransformation = remember(activeTab.name, searchQuery, ext.isDark) {
                CodeSyntaxTransformation(
                    fileName = activeTab.name,
                    searchQuery = searchQuery,
                    isDark = ext.isDark
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 1440.dp)
                    .align(Alignment.CenterHorizontally)
                    .verticalScroll(verticalScroll)
            ) {
                if (settings.editorLineNumbers && !settings.editorWordWrap) {
                    val lineNumberText = remember(lines) {
                        buildAnnotatedString {
                            lines.forEachIndexed { index, _ ->
                                append((index + 1).toString())
                                if (index != lines.lastIndex) append('\n')
                            }
                        }
                    }
                    BasicText(
                        text = lineNumberText,
                        style = TextStyle(
                            fontFamily = CodeFontFamily,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            color = ext.textSecondary.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .background(gutterBg)
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                    )
                }

                val editorModifier = if (settings.editorWordWrap) {
                    Modifier
                        .weight(1f)
                        .padding(12.dp)
                } else {
                    Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScroll)
                        .padding(12.dp)
                }

                BasicTextField(
                    value = activeTab.content,
                    onValueChange = onUpdateContent,
                    textStyle = TextStyle(
                        fontFamily = CodeFontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = ext.textPrimary
                    ),
                    cursorBrush = SolidColor(ext.accentBlue),
                    visualTransformation = syntaxTransformation,
                    modifier = editorModifier.testTag("code_editor_input")
                )
            }
        }
    }
}

private class CodeSyntaxTransformation(
    private val fileName: String,
    private val searchQuery: String,
    private val isDark: Boolean
) : VisualTransformation {
    private val keywordColor = if (isDark) Color(0xFFC792EA) else Color(0xFF7C3AED)
    private val stringColor = if (isDark) Color(0xFFA5E844) else Color(0xFF15803D)
    private val commentColor = if (isDark) Color(0xFF6B7280) else Color(0xFF9CA3AF)
    private val numberColor = if (isDark) Color(0xFFF78C6C) else Color(0xFFC2410C)
    private val typeColor = if (isDark) Color(0xFF82AAFF) else Color(0xFF1D4ED8)
    private val searchBg = if (isDark) Color(0xFF534317) else Color(0xFFFEF08A)

    private companion object {
        const val MAX_HIGHLIGHT_CHARS = 60_000
        val KEYWORDS = Regex(
            "\\b(fun|val|var|class|interface|object|enum|sealed|data|return|if|else|when|for|while|import|package|suspend|private|public|override|const|let|function|export|async|await|type|def|True|False|None|null|true|false)\\b"
        )
        val TYPES = Regex("\\b[A-Z][A-Za-z0-9_]*\\b")
        val NUMBERS = Regex("\\b\\d+(?:\\.\\d+)?\\b")
        val STRINGS = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'")
        val COMMENTS = Regex("//[^\\n]*|/\\*[\\s\\S]*?\\*/|#[^\\n]*")
    }

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val highlighted = buildAnnotatedString {
            append(raw)

            if (raw.length <= MAX_HIGHLIGHT_CHARS) {
            for (m in KEYWORDS.findAll(raw)) {
                addStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
            }

            for (m in TYPES.findAll(raw)) {
                addStyle(SpanStyle(color = typeColor), m.range.first, m.range.last + 1)
            }

            for (m in NUMBERS.findAll(raw)) {
                addStyle(SpanStyle(color = numberColor), m.range.first, m.range.last + 1)
            }

            for (m in STRINGS.findAll(raw)) {
                addStyle(SpanStyle(color = stringColor), m.range.first, m.range.last + 1)
            }

            for (m in COMMENTS.findAll(raw)) {
                addStyle(SpanStyle(color = commentColor), m.range.first, m.range.last + 1)
            }

            }
            if (searchQuery.isNotBlank()) {
                val qRegex = Regex(Regex.escape(searchQuery), RegexOption.IGNORE_CASE)
                for (m in qRegex.findAll(raw)) {
                    addStyle(SpanStyle(background = searchBg), m.range.first, m.range.last + 1)
                }
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
