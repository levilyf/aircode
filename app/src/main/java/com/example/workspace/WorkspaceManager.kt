package com.example.workspace

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.ProjectEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import java.io.File
import java.util.UUID

enum class ProjectTemplate(val label: String, val description: String) {
    EMPTY("Empty Workspace", "Clean directory with README and Git repository"),
    KOTLIN_APP("Kotlin / Compose Starter", "Minimal Gradle Kotlin module ready for Android edits"),
    NODE_TS("TypeScript / Node Service", "Minimal TypeScript package with tests")
}

data class FileTreeNode(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val depth: Int,
    val gitBadge: String? = null
)

data class SearchMatch(
    val relativePath: String,
    val absolutePath: String,
    val lineNumber: Int,
    val previewLine: String
)

class WorkspaceManager(private val context: Context) {
    private val workspacesRoot = File(context.filesDir, "workspaces").apply { mkdirs() }

    suspend fun createProject(name: String, template: ProjectTemplate): Result<ProjectEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val id = UUID.randomUUID().toString()
                val safeSlug = name.trim().replace(Regex("[^a-zA-Z0-9._-]"), "-").ifBlank { "project" }
                val root = File(workspacesRoot, "${safeSlug}-${id.take(6)}").apply { mkdirs() }

                seedTemplate(root, name.trim(), template)
                initGitAndInitialCommit(root)

                ProjectEntity(
                    id = id,
                    name = name.trim(),
                    rootPath = root.absolutePath,
                    isGitRepo = true,
                    defaultBranch = "main"
                )
            }
        }


    suspend fun createTemporaryWorkspace(): Result<ProjectEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val id = UUID.randomUUID().toString()
            val root = File(workspacesRoot, "temporary-" + id.take(8)).apply { mkdirs() }
            initGitAndInitialCommit(root)
            ProjectEntity(id = id, name = "Temporary workspace", rootPath = root.absolutePath, isGitRepo = true, isTemporary = true)
        }
    }

    suspend fun cloneGitRepository(url: String, customName: String? = null): Result<ProjectEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = url.trim()
                require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                    "Repository URL must start with http:// or https://"
                }
                val repoName = customName?.takeIf { it.isNotBlank() }
                    ?: trimmed.substringAfterLast('/').removeSuffix(".git").ifBlank { "cloned-repo" }
                val safeRepoName = repoName.trim()
                    .replace(Regex("[^a-zA-Z0-9._-]"), "-")
                    .trim('.', '-')
                    .ifBlank { "cloned-repo" }
                val id = UUID.randomUUID().toString()
                val root = resolveWorkspaceChild("${safeRepoName}-${id.take(6)}").apply { mkdirs() }

                val git = Git.cloneRepository()
                    .setURI(trimmed)
                    .setDirectory(root)
                    .call()
                val branch = git.repository.branch ?: "main"
                git.close()

                ProjectEntity(
                    id = id,
                    name = repoName,
                    rootPath = root.absolutePath,
                    gitRemoteUrl = trimmed,
                    defaultBranch = branch,
                    isGitRepo = true
                )
            }
        }

    suspend fun importDocumentIntoWorkspace(project: ProjectEntity, uri: Uri): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}"
                val root = File(project.rootPath).canonicalFile
                val safeFileName = File(fileName).name
                require(safeFileName.isNotBlank() && safeFileName != "." && safeFileName != "..") {
                    "Invalid imported file name"
                }
                val dest = File(root, safeFileName).canonicalFile
                require(dest.parentFile == root) { "Imported file must stay inside the workspace" }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Unable to open selected file")
                dest
            }
        }

    suspend fun createFileOrFolder(parentDir: String, name: String, isDirectory: Boolean): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = name.trim()
                val segments = clean.split('/', '\\')
                require(clean.isNotBlank() && segments.none { it.isBlank() || it == "." || it == ".." }) {
                    "Invalid name"
                }
                val parent = File(parentDir).canonicalFile
                val target = File(parent, clean).canonicalFile
                require(isPathWithinDirectory(parent, target) && target != parent) {
                    "Entry must stay inside the workspace"
                }
                if (isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.createNewFile()
                }
                target
            }
        }

    suspend fun renameWorkspaceEntry(projectRoot: String, entryPath: String, newName: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = File(projectRoot).canonicalFile
                val requestedSource = File(entryPath).absoluteFile
                val source = requestedSource.canonicalFile
                require(requestedSource.path == source.path) { "Symbolic links are not supported for workspace changes" }
                val cleanName = newName.trim()
                require(cleanName.isNotBlank() && cleanName != "." && cleanName != ".." &&
                    !cleanName.contains('/') && !cleanName.contains('\\')) {
                    "Enter a valid file or folder name"
                }
                require(source != root && isPathWithinDirectory(root, source) && source.exists()) {
                    "Entry must be inside the project"
                }
                val parent = source.parentFile?.canonicalFile ?: error("Invalid entry location")
                require(isPathWithinDirectory(root, parent)) { "Entry must be inside the project" }
                val destination = File(parent, cleanName).canonicalFile
                require(isPathWithinDirectory(root, destination) && destination.parentFile == parent) {
                    "Renamed entry must stay inside the project"
                }
                require(destination == source || !destination.exists()) { "An entry with that name already exists" }
                if (destination != source) {
                    require(source.renameTo(destination)) { "Could not rename entry" }
                }
                destination
            }
        }

    suspend fun deleteWorkspaceEntry(projectRoot: String, entryPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = File(projectRoot).canonicalFile
                val requestedTarget = File(entryPath).absoluteFile
                val target = requestedTarget.canonicalFile
                require(requestedTarget.path == target.path) { "Symbolic links are not supported for workspace changes" }
                require(target != root && isPathWithinDirectory(root, target)) {
                    "Entry must be inside the project"
                }
                require(target.exists()) { "Entry no longer exists" }
                require(target.deleteRecursively()) { "Could not delete entry" }
            }
        }

    suspend fun listChildren(
        projectRoot: String,
        directoryPath: String,
        depth: Int,
        gitStatusMap: Map<String, String>
    ): List<FileTreeNode> = withContext(Dispatchers.IO) {
        val root = File(projectRoot).canonicalFile
        val dir = File(directoryPath).canonicalFile
        if (!isPathWithinDirectory(root, dir) || !dir.exists() || !dir.isDirectory) {
            return@withContext emptyList()
        }
        val children = dir.listFiles()
            ?.filter { it.name != ".git" && isPathWithinDirectory(root, it) }
            ?: return@withContext emptyList()
        children
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            .map { file ->
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                FileTreeNode(
                    name = file.name,
                    relativePath = rel,
                    absolutePath = file.absolutePath,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    depth = depth,
                    gitBadge = gitStatusMap[rel]
                )
            }
    }

    suspend fun listWorkspaceFilePaths(projectRoot: String): List<String> = withContext(Dispatchers.IO) {
        val root = File(projectRoot).canonicalFile
        if (!root.exists() || !root.isDirectory) return@withContext emptyList()
        val ignoredDirectories = setOf(
            ".git", "node_modules", "build", ".gradle", ".idea", ".vscode",
            "dist", "target", "out", ".next", ".expo", "vendor", "coverage"
        )
        root.walkTopDown()
            .onEnter { directory ->
                directory.name !in ignoredDirectories && isPathWithinDirectory(root, directory)
            }
            .filter { file ->
                file.isFile && isPathWithinDirectory(root, file) && file.canonicalFile == file.absoluteFile.canonicalFile
            }
            .take(5000)
            .map { it.relativeTo(root).path.replace(File.separatorChar, '/') }
            .toList()
            .sorted()
    }

    suspend fun searchWorkspaceFiles(projectRoot: String, query: String): List<SearchMatch> =
        withContext(Dispatchers.IO) {
            val q = query.trim()
            if (q.isEmpty()) return@withContext emptyList()
            val root = File(projectRoot).canonicalFile
            if (!root.exists()) return@withContext emptyList()

            val results = mutableListOf<SearchMatch>()
            val ignoredDirectories = setOf(
                ".git", "node_modules", "build", ".gradle", ".idea", ".vscode",
                "dist", "target", "out", ".next", ".expo", "vendor", "coverage"
            )
            for (file in root.walkTopDown()
                .onEnter { it.name !in ignoredDirectories && isPathWithinDirectory(root, it) }
                .filter { isPathWithinDirectory(root, it) && it.isFile && it.length() < 512 * 1024 }
            ) {
                if (results.size >= 150) break
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                if (rel.contains(q, ignoreCase = true)) {
                    results.add(SearchMatch(rel, file.absolutePath, 1, "Filename match"))
                }
                runCatching {
                    file.bufferedReader().useLines { lines ->
                        lines.takeWhile { results.size < 150 }.forEachIndexed { idx, line ->
                            if (line.contains(q, ignoreCase = true)) {
                                results.add(SearchMatch(rel, file.absolutePath, idx + 1, line.trim().take(180)))
                            }
                        }
                    }
                }
            }
            results
        }

    suspend fun readFile(path: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            require(file.exists() && file.isFile) { "File not found: $path" }
            file.readText(Charsets.UTF_8)
        }
    }

    suspend fun writeFile(path: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
        }
    }

    suspend fun deleteProjectDirectory(rootPath: String) = withContext(Dispatchers.IO) {
        val workspaceRoot = workspacesRoot.canonicalFile
        val target = File(rootPath).canonicalFile
        if (target != workspaceRoot && isPathWithinDirectory(workspaceRoot, target)) {
            target.deleteRecursively()
        }
    }

    private fun resolveWorkspaceChild(name: String): File {
        val root = workspacesRoot.canonicalFile
        val target = File(root, name).canonicalFile
        require(isPathWithinDirectory(root, target) && target != root) {
            "Workspace path must stay inside the workspaces directory"
        }
        return target
    }



    private fun seedTemplate(root: File, projectName: String, template: ProjectTemplate) {
        when (template) {
            ProjectTemplate.EMPTY -> {
                File(root, "README.md").writeText("# $projectName\n\nCreated in Air Code.\n")
                File(root, ".gitignore").writeText(".DS_Store\nbuild/\nnode_modules/\n")
            }
            ProjectTemplate.KOTLIN_APP -> {
                File(root, "README.md").writeText("# $projectName\n\nAndroid Kotlin starter workspace.\n")
                File(root, ".gitignore").writeText(".gradle/\nbuild/\n*.iml\n")
                val srcDir = File(root, "src/main/kotlin").apply { mkdirs() }
                File(srcDir, "Main.kt").writeText(
                    """
                    package app

                    fun greet(name: String): String = "Hello, ${'$'}name!"

                    fun main() {
                        println(greet("$projectName"))
                    }
                    """.trimIndent() + "\n"
                )
            }
            ProjectTemplate.NODE_TS -> {
                File(root, "README.md").writeText("# $projectName\n\nTypeScript workspace.\n")
                File(root, ".gitignore").writeText("node_modules/\ndist/\n")
                File(root, "package.json").writeText(
                    """
                    {
                      "name": "${projectName.lowercase().replace(' ', '-')}",
                      "version": "1.0.0",
                      "type": "module"
                    }
                    """.trimIndent() + "\n"
                )
                val src = File(root, "src").apply { mkdirs() }
                File(src, "index.ts").writeText(
                    """
                    export function run(input: string): string {
                      return `Processed: ${'$'}{input}`;
                    }
                    """.trimIndent() + "\n"
                )
            }
        }
    }

    private fun initGitAndInitialCommit(root: File) {
        runCatching {
            val git = Git.init().setDirectory(root).setInitialBranch("main").call()
            git.add().addFilepattern(".").call()
            git.commit()
                .setMessage("Initial commit")
                .setAuthor("Air Code", "aircode@local")
                .call()
            git.close()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}

internal fun isPathWithinDirectory(root: File, candidate: File): Boolean {
    val rootPath = root.canonicalFile.path
    val candidatePath = candidate.canonicalFile.path
    return candidatePath == rootPath || candidatePath.startsWith(rootPath + File.separator)
}
