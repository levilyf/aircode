package com.example.marketplace

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class McpOAuthLoopbackAndConfigTest {

    @Test
    fun loopbackServerReceivesCallbackAndIgnoresFavicon() = runBlocking {
        val received = CompletableDeferred<String>()
        val loopback = McpOAuthLoopbackServer.start { url ->
            received.complete(url)
        }
        try {
            assertTrue(loopback.callbackUrl.startsWith("http://127.0.0.1:"))
            assertTrue(loopback.callbackUrl.endsWith("/callback"))

            val faviconConn = (URL("http://127.0.0.1:${loopback.port}/favicon.ico").openConnection() as HttpURLConnection)
            assertEquals(404, faviconConn.responseCode)
            faviconConn.disconnect()

            val cbConn = (URL("${loopback.callbackUrl}?code=xyz_123&state=st_abc").openConnection() as HttpURLConnection)
            assertEquals(200, cbConn.responseCode)
            val html = cbConn.inputStream.bufferedReader().readText()
            assertTrue(html.contains("Authorization complete"))
            cbConn.disconnect()

            val captured = withTimeout(3_000) { received.await() }
            assertTrue(captured.contains("code=xyz_123"))
            assertTrue(captured.contains("state=st_abc"))
            assertTrue(McpOAuthClient.isOAuthCallbackUri(captured))
        } finally {
            loopback.close()
        }
    }

    @Test
    fun parsesPiMcpJsonRemoteAndStdioEntries() {
        val githubJson = """
            {
              "mcpServers": {
                "github": {
                  "url": "https://api.githubcopilot.com/mcp/",
                  "headers": {
                    "Authorization": "Bearer ghp_example"
                  },
                  "oauth": {
                    "clientId": "custom_cid",
                    "scope": "repo read:user"
                  }
                }
              }
            }
        """.trimIndent()
        val parsedGithub = McpJsonConfigParser.parse(githubJson).getOrThrow()
        assertEquals("github", parsedGithub.name)
        assertEquals(McpTransport.STREAMABLE_HTTP, parsedGithub.transport)
        assertEquals("https://api.githubcopilot.com/mcp/", parsedGithub.url)
        assertEquals("Bearer ghp_example", parsedGithub.headers["Authorization"])
        assertEquals("custom_cid", parsedGithub.oauthClientId)
        assertEquals("repo read:user", parsedGithub.oauthScope)

        val stdioJson = """
            {
              "mcpServers": {
                "local-fs": {
                  "command": "npx",
                  "args": ["-y", "@modelcontextprotocol/server-filesystem", "/workspace"],
                  "env": {
                    "DEBUG": "1"
                  }
                }
              }
            }
        """.trimIndent()
        val parsedStdio = McpJsonConfigParser.parse(stdioJson).getOrThrow()
        assertEquals("local-fs", parsedStdio.name)
        assertEquals(McpTransport.STDIO, parsedStdio.transport)
        assertEquals("npx", parsedStdio.command)
        assertEquals(listOf("-y", "@modelcontextprotocol/server-filesystem", "/workspace"), parsedStdio.args)
        assertEquals("1", parsedStdio.env["DEBUG"])

        val invalid = McpJsonConfigParser.parse("{}")
        assertTrue(invalid.isFailure)
    }
}
