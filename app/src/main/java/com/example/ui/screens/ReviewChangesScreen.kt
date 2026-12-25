package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ProjectEntity
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalAirCodeColors
import com.example.workspace.DiffLineKind
import com.example.workspace.FileDiffSummary
import com.example.workspace.WorkspaceDiffReport

@Composable
fun ReviewChangesScreen(
    project: ProjectEntity?,
    taskId: String? = null,
    diffReport: WorkspaceDiffReport?,
    onRefresh: () -> Unit,
    onViewFile: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAirCodeColors.current
    val files = diffReport?.files.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("review_back_button")) {
                Surface(
                    shape = CircleShape,
                    color = ext.subtleSurface,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = ext.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Review Changes",
                style = MaterialTheme.typography.titleLarge,
                color = ext.textPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRefresh, modifier = Modifier.testTag("review_refresh_button")) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh diffs", tint = ext.textPrimary)
            }
        }

        if (files.isNotEmpty()) {
            Surface(
                color = ext.subtleSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Read-only preview. Changes are compared with Git HEAD and may include edits made before this task.",
                    style = MaterialTheme.typography.bodySmall,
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
                    Text(
                        text = if (files.size == 1) "1 file changed" else "${files.size} files changed",
                        style = MaterialTheme.typography.titleMedium,
                        color = ext.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (diffReport != null && files.isNotEmpty()) {
                        Text(
                            text = "+${diffReport.totalAdditions}",
                            fontFamily = CodeFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.diffAddedText,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "-${diffReport.totalDeletions}",
                            fontFamily = CodeFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.diffDeletedText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
            }

            if (diffReport?.branch == "error" || diffReport?.branch == "no-git" || files.isEmpty()) {
                item(key = "diff_empty") {
                    val failed = diffReport?.branch == "error"
                    val noGit = diffReport?.branch == "no-git"
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 64.dp, end = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (failed || noGit) Icons.Outlined.Description else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = if (failed) MaterialTheme.colorScheme.error else ext.statusSuccess,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when {
                                failed -> "Couldn't load changes"
                                noGit -> "Git is not initialized"
                                else -> "Working tree clean"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = ext.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                failed -> diffReport?.errorMessage ?: "An unexpected error occurred while reading this workspace."
                                noGit -> "Initialize Git in this project to inspect its changes."
                                else -> "No uncommitted edits in ${project?.name ?: "this workspace"}."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary
                        )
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

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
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
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = ext.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(shape = RoundedCornerShape(6.dp), color = ext.subtleSurface) {
                            Text(
                                text = diff.changeType,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = diff.relativePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "+${diff.additions}",
                    fontFamily = CodeFontFamily,
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.diffAddedText,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "-${diff.deletions}",
                    fontFamily = CodeFontFamily,
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.diffDeletedText,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Toggle diff",
                    tint = ext.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
                    Column(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(vertical = 6.dp)
                    ) {
                        diff.lines.take(250).forEach { line ->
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
                                    Text(
                                        text = lineNumStr.padStart(4),
                                        fontFamily = CodeFontFamily,
                                        fontSize = 11.sp,
                                        color = ext.textSecondary.copy(alpha = 0.7f),
                                        modifier = Modifier.width(34.dp)
                                    )
                                    Text(
                                        text = prefix,
                                        fontFamily = CodeFontFamily,
                                        fontSize = 12.sp,
                                        color = lineTextColor,
                                        modifier = Modifier.width(14.dp)
                                    )
                                }
                                Text(
                                    text = line.text,
                                    fontFamily = CodeFontFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = lineTextColor
                                )
                            }
                        }
                    }

                    if (diff.changeType != "DELETED") {
                        HorizontalDivider(thickness = 0.6.dp, color = ext.hairlineBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onViewFile)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("view_file_${diff.relativePath}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "View File",
                                style = MaterialTheme.typography.titleMedium,
                                color = ext.accentBlue,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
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
