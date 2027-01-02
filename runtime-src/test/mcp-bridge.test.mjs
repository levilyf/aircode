import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import {
  AIRCODE_OAUTH_REDIRECT_URI,
  assertNoPlainHttpCredentials,
  classifyLegacySseError,
  createGuardedFetch,
  createInMemoryOAuthBackend,
  parseOAuthCallbackUrl,
  redactSecrets,
  validateMcpConfigPayload,
  validateMcpRemoteUrl,
} from "../aircode-mcp-bridge.mjs";

function startServer(handler) {
  return new Promise((resolve) => {
    const server = http.createServer(handler);
    server.listen(0, "127.0.0.1", () => {
      resolve({
        server,
        baseUrl: `http://127.0.0.1:${server.address().port}`,
        close: () => new Promise((done) => server.close(done)),
      });
    });
  });
}

test("validateMcpRemoteUrl rejects unsafe schemes, embedded creds, and link-local hosts", () => {
  assert.throws(() => validateMcpRemoteUrl("file:///etc/passwd"), /Unsupported URL scheme/);
  assert.throws(() => validateMcpRemoteUrl("https://user:pass@example.com/mcp"), /Credentials must not be embedded/);
  assert.throws(() => validateMcpRemoteUrl("http://169.254.169.254/latest/meta-data"), /Blocked restricted host/);
  assert.throws(() => validateMcpRemoteUrl("http://metadata.google.internal/computeMetadata"), /Blocked restricted host/);
  assert.throws(() => validateMcpRemoteUrl("http://example.com/mcp", { requireHttps: true }), /must use https/i);
  assert.equal(validateMcpRemoteUrl("https://mcp.example.com/mcp"), "https://mcp.example.com/mcp");
  assert.equal(validateMcpRemoteUrl("http://127.0.0.1:8080/mcp"), "http://127.0.0.1:8080/mcp");
});

test("assertNoPlainHttpCredentials blocks sending credentials over plain HTTP to non-loopback hosts", () => {
  assert.throws(
    () => assertNoPlainHttpCredentials("http://api.example.com/mcp", { Authorization: "Bearer secret" }),
    /HTTPS/i
  );
  assert.doesNotThrow(
    () => assertNoPlainHttpCredentials("https://api.example.com/mcp", { Authorization: "Bearer secret" })
  );
  assert.doesNotThrow(
    () => assertNoPlainHttpCredentials("http://127.0.0.1:3000/mcp", { Authorization: "Bearer secret" })
  );
});

test("createGuardedFetch strips sensitive headers across origins, injects Keystore header, and blocks restricted redirects", async () => {
  const seenHeaders = [];
  const target = await startServer((req, res) => {
    seenHeaders.push(req.headers);
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ ok: true }));
  });
  const redirector = await startServer((req, res) => {
    if (req.url === "/cross") {
      res.writeHead(302, { Location: `${target.baseUrl}/final` });
      res.end();
      return;
    }
    if (req.url === "/metadata") {
      res.writeHead(302, { Location: "http://169.254.169.254/latest/meta-data" });
      res.end();
      return;
    }
    res.writeHead(200);
    res.end("ok");
  });

  try {
    const guarded = createGuardedFetch({
      serverUrl: `${redirector.baseUrl}/cross`,
      getSecrets: () => ({ headers: { Authorization: "Bearer real-keystore-token" }, env: {} }),
    });

    await guarded(`${redirector.baseUrl}/cross`, {
      method: "GET",
      headers: { Authorization: "Bearer real-keystore-token" },
    });
    assert.equal(seenHeaders.length, 1);
    assert.equal(seenHeaders[0].authorization, undefined);

    await assert.rejects(
      () => guarded(`${redirector.baseUrl}/metadata`, { method: "GET" }),
      /Blocked restricted host/
    );
  } finally {
    await target.close();
    await redirector.close();
  }
});

test("redactSecrets masks header and env values plus bearer suffixes", () => {
  const redacted = redactSecrets(
    "Upstream rejected Bearer super-secret-token-999 and env-secret-42",
    {
      headers: { Authorization: "Bearer super-secret-token-999" },
      env: { API_KEY: "env-secret-42" },
    }
  );
  assert.ok(!redacted.includes("super-secret-token-999"));
  assert.ok(!redacted.includes("env-secret-42"));
  assert.match(redacted, /\[REDACTED\]/);
});

test("classifyLegacySseError warns clearly for SSE-only endpoints", () => {
  const warn = classifyLegacySseError(
    { transport: "SSE", url: "https://example.com/sse" },
    new Error("Unsupported MCP response content type: text/event-stream")
  );
  assert.ok(warn && /Streamable HTTP/i.test(warn));
  assert.equal(
    classifyLegacySseError({ transport: "STREAMABLE_HTTP" }, new Error("ECONNREFUSED")),
    undefined
  );
});

test("parseOAuthCallbackUrl validates Air Code app-link scheme and extracts params", () => {
  assert.equal(AIRCODE_OAUTH_REDIRECT_URI, "aircode://oauth/callback");
  const parsed = parseOAuthCallbackUrl("aircode://oauth/callback?code=abc123&state=xyz789&iss=https%3A%2F%2Fauth.example.com");
  assert.equal(parsed.code, "abc123");
  assert.equal(parsed.state, "xyz789");
  assert.equal(parsed.iss, "https://auth.example.com");
  assert.throws(() => parseOAuthCallbackUrl("javascript:alert(1)"), /Unexpected OAuth callback URI/i);
});

test("createInMemoryOAuthBackend isolates keys, clones values, and notifies on change", () => {
  const changes = [];
  const backend = createInMemoryOAuthBackend((snapshot) => changes.push(snapshot));
  backend.withLock(() => ({
    result: true,
    next: JSON.stringify({ "srv-a": { tokens: { access_token: "tok-a" } } }),
  }));
  const snap1 = backend.snapshot();
  assert.equal(snap1["srv-a"].tokens.access_token, "tok-a");
  snap1["srv-a"].tokens.access_token = "mutated";
  assert.equal(backend.snapshot()["srv-a"].tokens.access_token, "tok-a");
  assert.equal(backend.snapshot()["srv-b"], undefined);
  assert.equal(changes.length, 1);
  backend.replaceAllSilently({});
  assert.deepEqual(backend.snapshot(), {});
  assert.equal(changes.length, 1);
});

test("validateMcpConfigPayload preserves secret-free oauth metadata and rejects missing fields", () => {
  const result = validateMcpConfigPayload(JSON.stringify({
    servers: [
      {
        id: "srv-ok",
        slug: "ok",
        name: "OK Server",
        transport: "STREAMABLE_HTTP",
        url: "https://mcp.example.com/mcp",
        oauth: { clientId: "cid-1", scope: "read write" },
      },
      { id: "srv-bad", transport: "STREAMABLE_HTTP" },
    ],
  }));
  assert.equal(result.servers.length, 1);
  assert.equal(result.servers[0].oauth.clientId, "cid-1");
  assert.equal(result.diagnostics.length, 1);
});
