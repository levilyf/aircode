package com.example.marketplace

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ephemeral RFC 8252 loopback HTTP callback server (`http://127.0.0.1:<port>/callback`)
 * matching Pi's (`@earendil-works/pi-mcp`) browser OAuth redirect listener.
 */
class McpOAuthLoopbackServer private constructor(
    private val serverSocket: ServerSocket,
    private val onCallback: (String) -> Unit
) : Closeable {

    val port: Int = serverSocket.localPort
    val callbackUrl: String = "http://127.0.0.1:$port$CALLBACK_PATH"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)
    private val delivered = AtomicBoolean(false)

    init {
        scope.launch {
            acceptLoop()
        }
    }

    private fun acceptLoop() {
        while (!closed.get() && !serverSocket.isClosed) {
            val socket = try {
                serverSocket.accept()
            } catch (_: SocketException) {
                break
            } catch (_: Throwable) {
                if (closed.get()) break else continue
            }

            try {
                socket.soTimeout = 5_000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val requestLine = reader.readLine().orEmpty()
                // Drain HTTP headers before answering.
                while (true) {
                    val headerLine = reader.readLine() ?: break
                    if (headerLine.isEmpty()) break
                }

                val parts = requestLine.split(' ')
                val rawTarget = parts.getOrNull(1).orEmpty()
                val pathOnly = rawTarget.substringBefore('?')

                if (pathOnly == "/favicon.ico") {
                    writeResponse(socket, 404, "Not Found", "<!doctype html><html><body>Not found</body></html>")
                    socket.close()
                    continue
                }

                if (pathOnly != CALLBACK_PATH) {
                    writeResponse(socket, 404, "Not Found", renderErrorHtml("Unexpected OAuth callback path."))
                    socket.close()
                    continue
                }

                val fullCallbackUrl = "http://127.0.0.1:$port$rawTarget"
                val hasError = rawTarget.contains("error=", ignoreCase = true)
                val html = if (hasError) {
                    renderErrorHtml("OAuth sign-in was declined. You may return to Air Code.")
                } else {
                    renderSuccessHtml("Signed in to the MCP server. You may return to Air Code.")
                }
                writeResponse(socket, 200, "OK", html)
                socket.close()

                if (delivered.compareAndSet(false, true)) {
                    close()
                    onCallback(fullCallbackUrl)
                    break
                }
            } catch (_: Throwable) {
                runCatching { socket.close() }
            }
        }
    }

    private fun writeResponse(socket: java.net.Socket, statusCode: Int, statusText: String, htmlBody: String) {
        val bodyBytes = htmlBody.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)

        val out = socket.getOutputStream()
        out.write(header)
        out.write(bodyBytes)
        out.flush()
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { serverSocket.close() }
            scope.cancel()
        }
    }

    companion object {
        const val CALLBACK_PATH = "/callback"

        fun start(port: Int = 0, onCallback: (String) -> Unit): McpOAuthLoopbackServer {
            val serverSocket = ServerSocket(port, 8, InetAddress.getByName("127.0.0.1"))
            return McpOAuthLoopbackServer(serverSocket, onCallback)
        }

        private fun escapeHtml(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

        private fun renderSuccessHtml(message: String): String = """
            <!doctype html>
            <html lang="en">
            <head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Air Code OAuth</title>
            <style>body{font-family:system-ui,-apple-system,sans-serif;background:#111317;color:#f3f4f6;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:24px;}
            .card{max-width:420px;background:#1b1f26;border:1px solid #2b323d;border-radius:16px;padding:24px;text-align:center;}
            h1{font-size:18px;margin:0 0 8px;color:#60a5fa;}p{font-size:14px;line-height:1.5;margin:0;color:#cbd5e1;}</style></head>
            <body><div class="card"><h1>Authorization complete</h1><p>${escapeHtml(message)}</p></div></body></html>
        """.trimIndent()

        private fun renderErrorHtml(message: String): String = """
            <!doctype html>
            <html lang="en">
            <head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Air Code OAuth</title>
            <style>body{font-family:system-ui,-apple-system,sans-serif;background:#111317;color:#f3f4f6;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:24px;}
            .card{max-width:420px;background:#1b1f26;border:1px solid #2b323d;border-radius:16px;padding:24px;text-align:center;}
            h1{font-size:18px;margin:0 0 8px;color:#f87171;}p{font-size:14px;line-height:1.5;margin:0;color:#cbd5e1;}</style></head>
            <body><div class="card"><h1>Authorization incomplete</h1><p>${escapeHtml(message)}</p></div></body></html>
        """.trimIndent()
    }
}
