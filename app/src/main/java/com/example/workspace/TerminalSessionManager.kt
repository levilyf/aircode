package com.example.workspace

import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class TerminalLine(
    val id: Long,
    val text: String,
    val isCommand: Boolean = false,
    val isError: Boolean = false
)

data class TerminalState(
    val workingDirectory: String = "",
    val isRunning: Boolean = false,
    val lines: List<TerminalLine> = emptyList(),
    val lastExitCode: Int? = null
)

/**
 * Executes real commands inside the selected project workspace using Android's
 * `/system/bin/sh` process with streaming output and live stop support.
 */
class TerminalSessionManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(TerminalState())
    val state: StateFlow<TerminalState> = _state.asStateFlow()

    private var activeProcess: Process? = null
    private var readerJob: Job? = null
    private var nextLineId = 1L

    fun setWorkingDirectory(path: String) {
        if (_state.value.workingDirectory != path) {
            _state.value = _state.value.copy(workingDirectory = path)
        }
    }

    fun executeCommand(command: String, workspacePath: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return

        stopProcess()
        val workDir = File(workspacePath).takeIf { it.exists() && it.isDirectory }
        appendLine("$ $trimmed", isCommand = true, isError = false)
        _state.value = _state.value.copy(
            workingDirectory = workspacePath,
            isRunning = true,
            lastExitCode = null
        )

        readerJob = scope.launch {
            try {
                val shellBin = if (File("/system/bin/sh").exists()) "/system/bin/sh" else "sh"
                val builder = ProcessBuilder(shellBin, "-c", trimmed)
                    .redirectErrorStream(true)
                if (workDir != null) {
                    builder.directory(workDir)
                }
                builder.environment()["HOME"] = workspacePath
                builder.environment()["PWD"] = workspacePath

                val process = builder.start()
                activeProcess = process

                process.inputStream.bufferedReader().use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        appendLine(line, isCommand = false, isError = false)
                        line = reader.readLine()
                    }
                }
                val code = process.waitFor()
                _state.value = _state.value.copy(
                    isRunning = false,
                    lastExitCode = code
                )
            } catch (t: Throwable) {
                appendLine("Error: ${t.message ?: "Process failed"}", isCommand = false, isError = true)
                _state.value = _state.value.copy(
                    isRunning = false,
                    lastExitCode = -1
                )
            } finally {
                activeProcess = null
            }
        }
    }

    fun stopProcess() {
        activeProcess?.let { proc ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    proc.destroyForcibly()
                } else {
                    proc.destroy()
                }
            }
            appendLine("[Process stopped]", isCommand = false, isError = true)
        }
        activeProcess = null
        readerJob?.cancel()
        readerJob = null
        _state.value = _state.value.copy(isRunning = false)
    }

    fun clear() {
        _state.value = _state.value.copy(lines = emptyList(), lastExitCode = null)
    }

    private fun appendLine(text: String, isCommand: Boolean, isError: Boolean) {
        val line = TerminalLine(id = nextLineId++, text = text, isCommand = isCommand, isError = isError)
        val current = _state.value.lines
        val updated = if (current.size >= 800) current.drop(current.size - 799) + line else current + line
        _state.value = _state.value.copy(lines = updated)
    }
}
