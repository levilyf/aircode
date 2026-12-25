package com.example.workspace

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.DiffEntry
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.diff.RawText
import org.eclipse.jgit.diff.RawTextComparator
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.treewalk.CanonicalTreeParser
import org.eclipse.jgit.treewalk.FileTreeIterator
import java.io.ByteArrayOutputStream
import java.io.File

enum class DiffLineKind {
    CONTEXT,
    ADDED,
    DELETED,
    HUNK_HEADER
}

data class DiffLine(
    val kind: DiffLineKind,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val text: String
)

data class FileDiffSummary(
    val relativePath: String,
    val absolutePath: String,
    val changeType: String, // "MODIFIED", "ADDED", "DELETED"
    val additions: Int,
    val deletions: Int,
    val lines: List<DiffLine>
)

data class WorkspaceDiffReport(
    val branch: String,
    val files: List<FileDiffSummary>,
    val statusMap: Map<String, String>,
    val errorMessage: String? = null
) {
    val totalAdditions: Int get() = files.sumOf { it.additions }
    val totalDeletions: Int get() = files.sumOf { it.deletions }
}

class GitDiffEngine {
    suspend fun inspectWorkspaceChanges(projectRoot: String): WorkspaceDiffReport =
        withContext(Dispatchers.IO) {
            val root = File(projectRoot)
            val gitDir = File(root, ".git")
            if (!gitDir.exists()) {
                return@withContext WorkspaceDiffReport(
                    branch = "no-git",
                    files = emptyList(),
                    statusMap = emptyMap()
                )
            }

            runCatching {
                Git.open(root).use { git ->
                    val repo = git.repository
                    val branch = repo.branch ?: "main"
                    val status = git.status().call()

                    val statusMap = mutableMapOf<String, String>()
                    status.modified.forEach { statusMap[it] = "M" }
                    status.changed.forEach { statusMap[it] = "M" }
                    status.added.forEach { statusMap[it] = "A" }
                    status.untracked.forEach { statusMap[it] = "U" }
                    status.removed.forEach { statusMap[it] = "D" }
                    status.missing.forEach { statusMap[it] = "D" }

                    val diffs = mutableListOf<FileDiffSummary>()

                    val headId: ObjectId? = repo.resolve("HEAD^{tree}")
                    if (headId != null) {
                        val reader = repo.newObjectReader()
                        val oldTree = CanonicalTreeParser().apply { reset(reader, headId) }
                        val newTree = FileTreeIterator(repo)

                        val out = ByteArrayOutputStream()
                        DiffFormatter(out).use { formatter ->
                            formatter.setRepository(repo)
                            formatter.setDiffComparator(RawTextComparator.DEFAULT)
                            formatter.isDetectRenames = true
                            val entries = formatter.scan(oldTree, newTree)
                            for (entry in entries) {
                                out.reset()
                                formatter.format(entry)
                                val patch = out.toString(Charsets.UTF_8.name())
                                val relPath = if (entry.changeType == DiffEntry.ChangeType.DELETE) {
                                    entry.oldPath
                                } else {
                                    entry.newPath
                                }
                                val changeLabel = when (entry.changeType) {
                                    DiffEntry.ChangeType.ADD -> "ADDED"
                                    DiffEntry.ChangeType.DELETE -> "DELETED"
                                    else -> "MODIFIED"
                                }
                                val parsedLines = parseUnifiedPatch(patch)
                                diffs.add(
                                    FileDiffSummary(
                                        relativePath = relPath,
                                        absolutePath = File(root, relPath).absolutePath,
                                        changeType = changeLabel,
                                        additions = parsedLines.count { it.kind == DiffLineKind.ADDED },
                                        deletions = parsedLines.count { it.kind == DiffLineKind.DELETED },
                                        lines = parsedLines
                                    )
                                )
                            }
                        }
                    }

                    // Include untracked files as full additions
                    for (untracked in status.untracked.sorted()) {
                        val file = File(root, untracked)
                        if (!file.isFile || file.length() > 256 * 1024) continue
                        val contentLines = runCatching { file.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
                        val diffLines = buildList {
                            add(DiffLine(DiffLineKind.HUNK_HEADER, null, null, "@@ -0,0 +1,${contentLines.size} @@ (new file)"))
                            contentLines.forEachIndexed { index, line ->
                                add(DiffLine(DiffLineKind.ADDED, null, index + 1, line))
                            }
                        }
                        diffs.add(
                            FileDiffSummary(
                                relativePath = untracked,
                                absolutePath = file.absolutePath,
                                changeType = "ADDED",
                                additions = contentLines.size,
                                deletions = 0,
                                lines = diffLines
                            )
                        )
                    }

                    WorkspaceDiffReport(
                        branch = branch,
                        files = diffs.sortedBy { it.relativePath },
                        statusMap = statusMap
                    )
                }
            }.getOrElse { error ->
                WorkspaceDiffReport(
                    branch = "error",
                    files = emptyList(),
                    statusMap = emptyMap(),
                    errorMessage = error.message ?: error::class.java.simpleName
                )
            }
        }

    suspend fun commitAll(projectRoot: String, message: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                Git.open(File(projectRoot)).use { git ->
                    git.add().addFilepattern(".").call()
                    git.add().setUpdate(true).addFilepattern(".").call()
                    git.commit()
                        .setMessage(message.ifBlank { "Update workspace via Air Code" })
                        .setAuthor("Air Code", "aircode@local")
                        .call()
                }
                Unit
            }
        }

    private fun parseUnifiedPatch(patch: String): List<DiffLine> {
        val result = mutableListOf<DiffLine>()
        var oldLine = 0
        var newLine = 0
        var inHunk = false

        val hunkRegex = Regex("""^@@ -(\d+)(?:,\d+)? \+(\d+)(?:,\d+)? @@.*""")
        for (rawLine in patch.lines()) {
            if (rawLine.startsWith("@@ ")) {
                inHunk = true
                val match = hunkRegex.matchEntire(rawLine)
                if (match != null) {
                    oldLine = match.groupValues[1].toIntOrNull() ?: 1
                    newLine = match.groupValues[2].toIntOrNull() ?: 1
                }
                result.add(DiffLine(DiffLineKind.HUNK_HEADER, null, null, rawLine))
                continue
            }
            if (!inHunk) continue
            when {
                rawLine.startsWith("+") -> {
                    result.add(DiffLine(DiffLineKind.ADDED, null, newLine, rawLine.drop(1)))
                    newLine++
                }
                rawLine.startsWith("-") -> {
                    result.add(DiffLine(DiffLineKind.DELETED, oldLine, null, rawLine.drop(1)))
                    oldLine++
                }
                rawLine.startsWith(" ") -> {
                    result.add(DiffLine(DiffLineKind.CONTEXT, oldLine, newLine, rawLine.drop(1)))
                    oldLine++
                    newLine++
                }
            }
        }
        return result
    }
}
