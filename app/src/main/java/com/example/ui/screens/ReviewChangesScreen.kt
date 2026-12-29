package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ProjectEntity
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.ui.components.AirButton
import com.example.ui.components.AirButtonStyle
import com.example.ui.components.AirIconButton
import com.example.ui.components.AirDivider
import com.example.workspace.DiffLineKind
import com.example.workspace.FileDiffSummary
import com.example.workspace.WorkspaceDiffReport


private object ReviewTypography {
    val titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun AirText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    color: Color = Color.Unspecified,
    fontFamily: FontFamily? = null,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(
            color = if (color == Color.Unspecified) style.color else color,
            fontFamily = fontFamily ?: style.fontFamily,
            fontSize = if (fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) style.fontSize else fontSize,
            lineHeight = if (lineHeight == androidx.compose.ui.unit.TextUnit.Unspecified) style.lineHeight else lineHeight,
            fontWeight = fontWeight ?: style.fontWeight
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
private fun DiffSurface(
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
fun ReviewChangesScreen(
    project: ProjectEntity?,
    taskId: String? = null,
    diffReport: WorkspaceDiffReport?,
    onRefresh: () -> Unit,
    onViewFile: (String) -> Unit,
    onCommit: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val files = diffReport?.files.orEmpty()
    var commitMessage by remember(project?.id) { mutableStateOf("") }
    val canCommit = project != null && files.isNotEmpty() && commitMessage.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirIconButton(contentDescription = "Back", onClick = onBack, modifier = Modifier.testTag("review_back_button")) {
                DiffSurface(
                    shape = CircleShape,
                    color = ext.subtleSurface,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AirIcon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = ext.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            AirText(
                text = "Review Changes",
                style = ReviewTypography.titleLarge,
                color = ext.textPrimary,
                modifier = Modifier.weight(1f)
            )
            AirIconButton(contentDescription = "Refresh diffs", onClick = onRefresh, modifier = Modifier.testTag("review_refresh_button")) {
                AirIcon(Icons.Outlined.Refresh, contentDescription = "Refresh diffs", tint = ext.textPrimary)
            }
        }

        if (files.isNotEmpty()) {
            DiffSurface(
                color = ext.subtleSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                AirText(
                    text = "Read-only preview. Changes are compared with Git HEAD and may include edits made before this task.",
                    style = ReviewTypography.bodySmall,
                    color = ext.textSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item(key = "diff_summary_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AirText(
                        text = if (files.size == 1) "1 file changed" else "${files.size} files changed",
                        style = ReviewTypography.titleMedium,
                        color = ext.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (diffReport != null && files.isNotEmpty()) {
                        AirText(
                            text = "+${diffReport.totalAdditions}",
                            fontFamily = CodeFontFamily,
                            style = ReviewTypography.labelMedium,
                            color = ext.diffAddedText,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        AirText(
                            text = "-${diffReport.totalDeletions}",
                            fontFamily = CodeFontFamily,
                            style = ReviewTypography.labelMedium,
                            color = ext.diffDeletedText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                AirDivider()
            }

            if (diffReport?.branch == "error" || diffReport?.branch == "no-git" || files.isEmpty()) {
                item(key = "diff_empty") {
                    val failed = diffReport?.branch == "error"
                    val noGit = diffReport?.branch == "no-git"
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 64.dp, end = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AirIcon(
                            imageVector = if (failed || noGit) Icons.Outlined.Description else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = if (failed) ext.statusDanger else ext.statusSuccess,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        AirText(
                            text = when {
                                failed -> "Couldn't load changes"
                                noGit -> "Git is not initialized"
                                else -> "Working tree clean"
                            },
                            style = ReviewTypography.titleLarge,
                            color = ext.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AirText(
                            text = when {
                                failed -> diffReport?.errorMessage ?: "An unexpected error occurred while reading this workspace."
                                noGit -> "Initialize Git in this project to inspect its changes."
                                else -> "No uncommitted edits in ${project?.name ?: "this workspace"}."
                            },
                            style = ReviewTypography.bodyMedium,
                            color = ext.textSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        AirButton("Back to workspace", onClick = onBack, style = AirButtonStyle.QUIET)
                    }
                }
            } else {
                itemsIndexed(files, key = { _, fileDiff -> fileDiff.relativePath }) { index, fileDiff ->
                    ExpandableFileDiffCard(
                        diff = fileDiff,
                        initiallyExpanded = index == 0,
                        onViewFile = { onViewFile(fileDiff.absolutePath) }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1200.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiffSurface(
                color = ext.raisedSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.75.dp, ext.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                BasicTextField(
                    value = commitMessage,
                    onValueChange = { commitMessage = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                    textStyle = ReviewTypography.bodyMedium.copy(color = ext.textPrimary),
                    singleLine = true,
                    decorationBox = { innerTextField ->
                        Box {
                            if (commitMessage.isEmpty()) {
                                AirText(
                                    text = "Commit message",
                                    style = ReviewTypography.bodyMedium,
                                    color = ext.textSecondary
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }
            DiffSurface(
                color = if (canCommit) ext.accentBlue else ext.subtleSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (canCommit) Modifier.clickable(role = Role.Button) {
                        onCommit(commitMessage.trim())
                        commitMessage = ""
                    } else Modifier)
                    .testTag("review_commit_button")
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AirText(
                        text = "Commit",
                        style = ReviewTypography.titleMedium,
                        color = if (canCommit) Color.White else ext.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandableFileDiffCard(
    diff: FileDiffSummary,
    initiallyExpanded: Boolean,
    onViewFile: () -> Unit
) {
    val ext = LocalAirCodeColors.current
    var expanded by remember(diff.relativePath) { mutableStateOf(initiallyExpanded) }
    val fileName = diff.relativePath.substringAfterLast('/')
    var limit by remember(diff.relativePath) { mutableStateOf(250) }

    DiffSurface(
        shape = RoundedCornerShape(16.dp),
        color = ext.raisedSurface,
        border = BorderStroke(0.75.dp, ext.hairlineBorder),
        modifier = Modifier.fillMaxWidth().testTag("diff_file_${diff.relativePath}")
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AirText(
                            text = fileName,
                            style = ReviewTypography.titleMedium,
                            color = ext.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        DiffSurface(shape = RoundedCornerShape(6.dp), color = ext.subtleSurface) {
                            AirText(
                                text = when (diff.changeType.uppercase()) {
                                    "ADDED" -> "Added"
                                    "MODIFIED" -> "Edited"
                                    else -> diff.changeType.replaceFirstChar { it.uppercase() }
                                },
                                style = ReviewTypography.labelSmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    AirText(
                        text = diff.relativePath,
                        style = ReviewTypography.bodySmall,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                AirText(
                    text = "+${diff.additions}",
                    fontFamily = CodeFontFamily,
                    style = ReviewTypography.labelMedium,
                    color = ext.diffAddedText,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                AirText(
                    text = "-${diff.deletions}",
                    fontFamily = CodeFontFamily,
                    style = ReviewTypography.labelMedium,
                    color = ext.diffDeletedText,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                AirIcon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Toggle diff",
                    tint = ext.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    AirDivider()
                    Column(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(vertical = 6.dp)
                    ) {
                        diff.lines.take(limit).forEach { line ->
                            val rowBg = when (line.kind) {
                                DiffLineKind.ADDED -> ext.diffAddedBg
                                DiffLineKind.DELETED -> ext.diffDeletedBg
                                DiffLineKind.HUNK_HEADER -> ext.subtleSurface
                                DiffLineKind.CONTEXT -> Color.Transparent
                            }
                            val prefix = when (line.kind) {
                                DiffLineKind.ADDED -> "+"
                                DiffLineKind.DELETED -> "-"
                                DiffLineKind.HUNK_HEADER -> ""
                                DiffLineKind.CONTEXT -> " "
                            }
                            val lineTextColor = when (line.kind) {
                                DiffLineKind.ADDED -> ext.diffAddedText
                                DiffLineKind.DELETED -> ext.diffDeletedText
                                DiffLineKind.HUNK_HEADER -> ext.textSecondary
                                DiffLineKind.CONTEXT -> ext.textPrimary
                            }
                            val lineNumStr = (line.newLineNumber ?: line.oldLineNumber)?.toString() ?: ""

                            Row(
                                modifier = Modifier.fillMaxWidth().background(rowBg)
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (line.kind != DiffLineKind.HUNK_HEADER) {
                                    AirText(
                                        text = lineNumStr.padStart(4),
                                        fontFamily = CodeFontFamily,
                                        fontSize = 11.sp,
                                        color = ext.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.width(34.dp)
                                    )
                                    AirText(
                                        text = prefix,
                                        fontFamily = CodeFontFamily,
                                        fontSize = 12.sp,
                                        color = lineTextColor,
                                        modifier = Modifier.width(14.dp)
                                    )
                                }
                                AirText(
                                    text = line.text,
                                    fontFamily = CodeFontFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = lineTextColor
                                )
                            }
                        }
                    }

                    if (diff.lines.size > limit) {
                        AirText(
                            text = "Show more (${diff.lines.size - limit} lines left)",
                            color = ext.accentBlue,
                            modifier = Modifier.fillMaxWidth().clickable { limit += 250 }.padding(16.dp)
                        )
                    }

                    if (diff.changeType != "DELETED") {
                        AirDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onViewFile)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("view_file_${diff.relativePath}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AirIcon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            AirText(
                                text = "View File",
                                style = ReviewTypography.titleMedium,
                                color = ext.accentBlue,
                                modifier = Modifier.weight(1f)
                            )
                            AirIcon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = ext.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
