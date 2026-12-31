package com.example.ui.screens

/** Presentation-only helpers for chat streaming, kept free of Android APIs for unit tests. */
internal fun waitingStatusLabel(activitySummary: String): String {
    val summary = activitySummary.lowercase()
    return when {
        summary.contains("start") || summary.contains("resum") || summary.contains("boot") -> "Starting…"
        summary.contains("write") || summary.contains("edit") || summary.contains("patch") -> "Writing…"
        else -> "Thinking…"
    }
}

/**
 * Keep incomplete Markdown syntax in the incoming buffer. Completed prefixes are
 * append-only, so the streaming parser never needs to roll back visible text.
 */
internal fun safeStreamingMarkdownPrefix(source: String): String {
    if (source.isEmpty()) return source

    var fenced = false
    var fenceStart = -1
    var inlineCode = false
    var inlineStart = -1
    var index = 0
    while (index < source.length) {
        if (source.startsWith("```", index)) {
            if (fenced) {
                fenced = false
                fenceStart = -1
            } else {
                fenced = true
                fenceStart = index
                inlineCode = false
                inlineStart = -1
            }
            index += 3
        } else if (!fenced && source[index] == '`') {
            if (inlineCode) {
                inlineCode = false
                inlineStart = -1
            } else {
                inlineCode = true
                inlineStart = index
            }
            index++
        } else {
            index++
        }
    }

    var safeEnd = when {
        fenced -> fenceStart
        inlineCode -> inlineStart
        else -> source.length
    }.coerceAtLeast(0)

    val prefix = source.substring(0, safeEnd)
    val unmatchedBold = listOf("**", "__")
        .mapNotNull { delimiter -> findUnmatchedDelimiter(prefix, delimiter) }
        .minOrNull()
    if (unmatchedBold != null) safeEnd = minOf(safeEnd, unmatchedBold)

    val safePrefix = source.substring(0, safeEnd)
    val lastLineStart = safePrefix.lastIndexOf('\n') + 1
    val lastLine = safePrefix.substring(lastLineStart)
    if (Regex("""^\s*(?:[-*+]|\d+[.)])\s*$""").matches(lastLine)) {
        safeEnd = minOf(safeEnd, lastLineStart)
    }
    return source.substring(0, safeEnd)
}

private fun findUnmatchedDelimiter(source: String, delimiter: String): Int? {
    var openAt = -1
    var index = 0
    while (index <= source.length - delimiter.length) {
        if (source.startsWith(delimiter, index)) {
            openAt = if (openAt < 0) index else -1
            index += delimiter.length
        } else {
            index++
        }
    }
    return openAt.takeIf { it >= 0 }
}

internal fun streamingRevealStep(backlog: Int): Int =
    if (backlog <= 0) 0 else (backlog / 3).coerceIn(1, 96)

internal fun toolActionSummary(toolName: String, argsSummary: String?): String {
    val action = when (toolName.lowercase()) {
        "read" -> "Reading"
        "write" -> "Writing"
        "edit" -> "Editing"
        "bash" -> "Running"
        "find" -> "Finding"
        "grep" -> "Searching"
        "ls" -> "Listing"
        else -> "Using " + toolName.ifBlank { "tool" }.replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
    }
    val raw = argsSummary.orEmpty()
    val path = Regex("""["'](?:path|file_path|filePath|file|target)["']\s*:\s*["']([^"']+)["']""")
        .find(raw)?.groupValues?.getOrNull(1)
        ?: raw.takeIf { it.startsWith("/") || it.startsWith("./") }
    val fileName = path?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() }
    return if (fileName == null) action else "$action $fileName"
}

internal fun usedToolsLabel(count: Int): String =
    "Used $count ${if (count == 1) "tool" else "tools"}"
