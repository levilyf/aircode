import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import {
  AIRCODE_OAUTH_REDIRECT_URI,
  createMcpBridge,
  parseOAuthCallbackUrl,
} from "../aircode-mcp-bridge.mjs";
import {
  buildVerifiedStaticAsMetadata,
  createClientMetadataDocuments,
  findOfficialProviderById,
  loadOfficialProviders,
  normalizeCimdBaseUrl,
  selectOAuthStrategy,
  validateTokenBrokerUrl,
  verifyOfficialEndpoint,
} from "../oauth-provider-registry.mjs";

function makeTempAgentDir() {
  return mkdtempSync(path.join(os.tmpdir(), "aircode-oauth-test-"));
}

function makeFakePi() {
  const registeredTools = new Map();
  let activeTools = [];
  const handlers = new Map();
  return {
    registeredTools,
    registerToolRenderer() {},
    registerTool(def) {
      registeredTools.set(def.name, def);
      if (def.exposure === "direct" && !activeTools.includes(def.name)) {
        activeTools.push(def.name);
      }
    },
    getAllTools() {
      return [...registeredTools.values()];
    },
    getActiveTools() {
      return [...activeTools];
    },
    setActiveTools(next) {
      activeTools = [...next];
    },
    on(event, fn) {
      handlers.set(event, fn);
    },
    async emit(event, payload, ctx) {
      const fn = handlers.get(event);
      if (fn) await fn(payload, ctx);
    },
  };
}

function jsonResponse(body, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", ...extraHeaders },
  });
}

function formObjectFromBody(body) {
  if (typeof body === "string") return Object.fromEntries(new URLSearchParams(body));
  if (body instanceof URLSearchParams) return Object.fromEntries(body);
  return {};
}

function verifyPkce(verifier, challenge) {
  const expected = createHash("sha256").update(verifier).digest("base64url");
  assert.equal(expected, challenge, "PKCE S256 code_verifier must match code_challenge");
}

test("official provider registry validates exact HTTPS endpoints and rejects spoofs", () => {
  const providers = loadOfficialProviders({ reload: true });
  assert.ok(providers.length >= 6);
  assert.equal(verifyOfficialEndpoint("https://api.githubcopilot.com/mcp/").provider?.providerId, "github");
  assert.equal(verifyOfficialEndpoint("https://mcp.notion.com/mcp").provider?.providerId, "notion");
  assert.equal(verifyOfficialEndpoint("https://mcp.linear.app/mcp").provider?.providerId, "linear");
  assert.equal(verifyOfficialEndpoint("https://mcp.sentry.dev/mcp").provider?.providerId, "sentry");
  assert.equal(verifyOfficialEndpoint("https://mcp.slack.com/mcp").provider?.providerId, "slack");
  assert.equal(verifyOfficialEndpoint("https://drivemcp.googleapis.com/mcp/v1").provider?.providerId, "google-drive");

  // Strict rejection checks
  assert.equal(verifyOfficialEndpoint("http://api.githubcopilot.com/mcp/").verified, false);
  assert.equal(verifyOfficialEndpoint("https://github.evil.example/mcp/").verified, false);
  assert.equal(verifyOfficialEndpoint("https://api.githubcopilot.com/other").verified, false);
  assert.equal(verifyOfficialEndpoint("https://user:pass@api.githubcopilot.com/mcp/").verified, false);
  assert.equal(verifyOfficialEndpoint("https://community.workers.dev/github/mcp").verified, false);
});

test("public CIMD document matches Air Code identity and redirect URI", () => {
  const docPath = path.resolve(process.cwd(), "public/oauth/client.json");
  const doc = JSON.parse(readFileSync(docPath, "utf8"));
  assert.equal(doc.client_id, "https://levilyf.github.io/aircode/oauth/client.json");
  assert.equal(doc.client_name, "Air Code");
  assert.equal(doc.application_type, "native");
  assert.equal(doc.token_endpoint_auth_method, "none");
  assert.deepEqual(doc.redirect_uris, [AIRCODE_OAUTH_REDIRECT_URI]);
  assert.ok(doc.grant_types.includes("authorization_code"));
  assert.ok(doc.grant_types.includes("refresh_token"));
});

test("strategy selector chooses PRE_REGISTERED, CIMD, DCR, or REGISTRATION_REQUIRED accurately", () => {
  const github = findOfficialProviderById("github");
  assert.equal(
    selectOAuthStrategy({ providerConfig: github }).selectedStrategy,
    "REGISTRATION_REQUIRED"
  );
  assert.equal(
    selectOAuthStrategy({ providerConfig: github, clientId: "gh_client_123" }).connectReady,
    false,
    "GitHub requires confidential token broker when client_secret is not in APK"
  );
  assert.equal(
    selectOAuthStrategy({
      providerConfig: github,
      clientId: "gh_client_123",
      tokenBrokerUrl: "https://broker.example.com/token",
    }).connectReady,
    true
  );

  const cimdDocs = createClientMetadataDocuments("https://levilyf.github.io/aircode/oauth");
  assert.equal(
    selectOAuthStrategy({
      discoveryInfo: {
        authorizationServerMetadata: {
          authorization_endpoint: "https://auth.example.com/authorize",
          token_endpoint: "https://auth.example.com/token",
          client_id_metadata_document_supported: true,
          token_endpoint_auth_methods_supported: ["none"],
        },
      },
      cimdDocuments: cimdDocs,
    }).selectedStrategy,
    "CIMD"
  );

  assert.equal(
    selectOAuthStrategy({
      discoveryInfo: {
        authorizationServerMetadata: {
          authorization_endpoint: "https://auth.example.com/authorize",
          token_endpoint: "https://auth.example.com/token",
          registration_endpoint: "https://auth.example.com/register",
        },
      },
    }).selectedStrategy,
    "DCR"
  );

  assert.equal(normalizeCimdBaseUrl("http://insecure.example.com/oauth"), null);
  assert.equal(normalizeCimdBaseUrl("https://only-origin.example.com/"), null);
  assert.equal(validateTokenBrokerUrl("http://insecure.example.com/token"), null);
});

test("parseOAuthCallbackUrl supports exact /callback and server-specific CIMD /callback/<id>", () => {
  const exact = parseOAuthCallbackUrl("aircode://oauth/callback?code=abc123&state=xyz789&iss=https%3A%2F%2Fauth.example.com");
  assert.equal(exact.code, "abc123");
  assert.equal(exact.state, "xyz789");
  assert.equal(exact.iss, "https://auth.example.com");

  const cimd = parseOAuthCallbackUrl("aircode://oauth/callback/AbC123_def45?code=c1&state=s1");
  assert.equal(cimd.code, "c1");
  assert.equal(cimd.state, "s1");

  assert.throws(() => parseOAuthCallbackUrl("aircode://oauth/callback-evil?code=c&state=s"), /Unexpected OAuth callback URI/);
  assert.throws(() => parseOAuthCallbackUrl("aircode://oauth/callback?error=access_denied&error_description=Cancelled"), /access_denied/);
});

test("DCR + PKCE S256 + state validation + token refresh + disconnect/reconnect flow through Pi 1.12.0", async () => {
  const agentDir = makeTempAgentDir();
  try {
    let issuedChallenge;
    let tokenCalls = 0;
    let revokeCalls = 0;

    const mockFetch = async (url, init = {}) => {
      const u = String(url);
      if (u === "https://mcp.notion.com/.well-known/oauth-protected-resource/mcp") {
        return jsonResponse({
          resource: "https://mcp.notion.com/mcp",
          authorization_servers: ["https://auth.notion.test"],
          scopes_supported: ["read"],
        });
      }
      if (u === "https://auth.notion.test/.well-known/oauth-authorization-server") {
        return jsonResponse({
          issuer: "https://auth.notion.test",
          authorization_endpoint: "https://auth.notion.test/authorize",
          token_endpoint: "https://auth.notion.test/token",
          registration_endpoint: "https://auth.notion.test/register",
          revocation_endpoint: "https://auth.notion.test/revoke",
          response_types_supported: ["code"],
          grant_types_supported: ["authorization_code", "refresh_token"],
          code_challenge_methods_supported: ["S256"],
          token_endpoint_auth_methods_supported: ["none"],
        });
      }
      if (u === "https://auth.notion.test/register") {
        const body = JSON.parse(String(init.body || "{}"));
        assert.equal(body.application_type, "native");
        assert.deepEqual(body.redirect_uris, [AIRCODE_OAUTH_REDIRECT_URI]);
        return jsonResponse({
          client_id: "dcr-notion-client",
          redirect_uris: [AIRCODE_OAUTH_REDIRECT_URI],
          token_endpoint_auth_method: "none",
        }, 201);
      }
      if (u === "https://auth.notion.test/token") {
        tokenCalls++;
        const form = formObjectFromBody(init.body);
        if (form.grant_type === "authorization_code") {
          verifyPkce(form.code_verifier, issuedChallenge);
          return jsonResponse({
            access_token: "notion-access-1",
            refresh_token: "notion-refresh-1",
            token_type: "Bearer",
            expires_in: 3600,
          });
        }
        if (form.grant_type === "refresh_token") {
          assert.equal(form.refresh_token, "notion-refresh-1");
          return jsonResponse({
            access_token: "notion-access-2",
            refresh_token: "notion-refresh-2",
            token_type: "Bearer",
            expires_in: 3600,
          });
        }
      }
      if (u === "https://auth.notion.test/revoke") {
        revokeCalls++;
        return new Response("", { status: 200 });
      }
      return new Response("Not Found", { status: 404 });
    };

    const bridge = createMcpBridge({ agentDir, fetchImpl: mockFetch });
    const preflight = await bridge.preflightOAuth({
      serverId: "notion",
      serverName: "Notion",
      serverUrl: "https://mcp.notion.com/mcp",
    });
    assert.equal(preflight.verifiedOfficial, true);
    assert.equal(preflight.selectedStrategy, "DCR");
    assert.equal(preflight.supportsPkce, true);

    const started = await bridge.startOAuth({
      serverId: "notion",
      serverName: "Notion",
      serverUrl: "https://mcp.notion.com/mcp",
    });
    assert.equal(started.kind, "redirect");
    assert.equal(started.selectedStrategy, "DCR");
    const authUrl = new URL(started.authorizationUrl);
    issuedChallenge = authUrl.searchParams.get("code_challenge");
    assert.equal(authUrl.searchParams.get("code_challenge_method"), "S256");

    // Wrong state must be rejected
    await assert.rejects(
      () => bridge.completeOAuth({
        serverId: "notion",
        serverName: "Notion",
        serverUrl: "https://mcp.notion.com/mcp",
        callbackUrl: `aircode://oauth/callback?code=ok&state=wrong-state`,
        expectedState: started.state,
        expectedRedirectUrl: started.redirectUrl,
      }),
      /state mismatch/i
    );

    const completed = await bridge.completeOAuth({
      serverId: "notion",
      serverName: "Notion",
      serverUrl: "https://mcp.notion.com/mcp",
      callbackUrl: `aircode://oauth/callback?code=ok&state=${encodeURIComponent(started.state)}`,
      expectedState: started.state,
      expectedScope: started.scope,
      expectedRedirectUrl: started.redirectUrl,
    });
    assert.equal(completed.connected, true);
    assert.equal(completed.hasRefreshToken, true);
    assert.equal(tokenCalls, 1);

    // Simulate expired access token and verify Pi refreshes it automatically via startOAuth
    const expiredStates = bridge.getOAuthStatesSnapshot();
    const storeKey = Object.keys(expiredStates)[0];
    expiredStates[storeKey].tokensExpireAt = Date.now() - 60_000;
    await bridge.syncOAuthStates(expiredStates);
    const refreshed = await bridge.startOAuth({
      serverId: "notion",
      serverName: "Notion",
      serverUrl: "https://mcp.notion.com/mcp",
    });
    assert.equal(refreshed.kind, "authorized");
    assert.equal(tokenCalls, 2);

    // Disconnect revokes tokens and clears state
    const logout = await bridge.logoutOAuth({
      serverId: "notion",
      serverName: "Notion",
      serverUrl: "https://mcp.notion.com/mcp",
    });
    assert.equal(logout.revoked, true);
    assert.equal(logout.removed, true);
    assert.ok(revokeCalls >= 1);
    assert.equal(Object.keys(bridge.getOAuthStatesSnapshot()).length, 0);
  } finally {
    rmSync(agentDir, { recursive: true, force: true });
  }
});

test("CIMD activates automatically through Pi 1.12.0 for both RFC 9207 and server-specific callback paths", async () => {
  const agentDir = makeTempAgentDir();
  try {
    for (const issSupported of [true, false]) {
      let seenClientId;
      let seenRedirect;
      const mockFetch = async (url, init = {}) => {
        const u = String(url);
        if (u.includes("/.well-known/oauth-protected-resource")) {
          return jsonResponse({
            resource: "https://cimd.example.test/mcp",
            authorization_servers: ["https://auth-cimd.example.test"],
          });
        }
        if (u === "https://auth-cimd.example.test/.well-known/oauth-authorization-server") {
          return jsonResponse({
            issuer: "https://auth-cimd.example.test",
            authorization_endpoint: "https://auth-cimd.example.test/authorize",
            token_endpoint: "https://auth-cimd.example.test/token",
            response_types_supported: ["code"],
            grant_types_supported: ["authorization_code", "refresh_token"],
            code_challenge_methods_supported: ["S256"],
            client_id_metadata_document_supported: true,
            authorization_response_iss_parameter_supported: issSupported,
            token_endpoint_auth_methods_supported: ["none"],
          });
        }
        if (u === "https://auth-cimd.example.test/token") {
          const form = formObjectFromBody(init.body);
          seenClientId = form.client_id;
          seenRedirect = form.redirect_uri;
          return jsonResponse({
            access_token: "cimd-access",
            token_type: "Bearer",
            expires_in: 3600,
          });
        }
        return new Response("Not Found", { status: 404 });
      };

      const bridge = createMcpBridge({
        agentDir,
        fetchImpl: mockFetch,
        cimdBaseUrl: "https://levilyf.github.io/aircode/oauth",
      });
      const started = await bridge.startOAuth({
        serverId: `cimd-${issSupported}`,
        serverName: `cimd_${issSupported}`,
        serverUrl: "https://cimd.example.test/mcp",
      });
      assert.equal(started.kind, "redirect");
      const authUrl = new URL(started.authorizationUrl);
      const clientId = authUrl.searchParams.get("client_id");
      if (issSupported) {
        assert.equal(clientId, "https://levilyf.github.io/aircode/oauth/client.json");
        assert.equal(started.redirectUrl, AIRCODE_OAUTH_REDIRECT_URI);
      } else {
        assert.match(clientId, /^https:\/\/levilyf\.github\.io\/aircode\/oauth\/[A-Za-z0-9_-]+\/client\.json$/);
        assert.match(started.redirectUrl, /^aircode:\/\/oauth\/callback\/[A-Za-z0-9_-]+$/);
      }
      const issQuery = issSupported ? `&iss=${encodeURIComponent("https://auth-cimd.example.test")}` : "";
      await bridge.completeOAuth({
        serverId: `cimd-${issSupported}`,
        serverName: `cimd_${issSupported}`,
        serverUrl: "https://cimd.example.test/mcp",
        callbackUrl: `${started.redirectUrl}?code=cimd-code&state=${encodeURIComponent(started.state)}${issQuery}`,
        expectedState: started.state,
        expectedRedirectUrl: started.redirectUrl,
      });
      assert.equal(seenClientId, clientId);
      assert.equal(seenRedirect, started.redirectUrl);
    }
  } finally {
    rmSync(agentDir, { recursive: true, force: true });
  }
});

test("GitHub pre-registered OAuth uses verified discovery fallback, token broker relay, and executes MCP tool through Pi", async () => {
  const agentDir = makeTempAgentDir();
  try {
    let brokerCalled = false;
    let toolCalledWith = null;
    let issuedChallenge = null;

    const mockFetch = async (url, init = {}) => {
      const u = String(url);
      // GitHub returns 404 on /.well-known/oauth-authorization-server (verified real behavior)
      if (u.includes("api.githubcopilot.com/.well-known/oauth-protected-resource")) {
        return jsonResponse({
          resource: "https://api.githubcopilot.com/mcp/",
          authorization_servers: ["https://github.com/login/oauth"],
        });
      }
      if (u.includes("github.com/.well-known/")) {
        return new Response("Not Found", { status: 404 });
      }
      // Confidential token broker relay (no client_secret inside APK)
      if (u === "https://broker.aircode.test/oauth/token") {
        brokerCalled = true;
        const payload = JSON.parse(String(init.body || "{}"));
        assert.equal(payload.providerId, "github");
        assert.equal(payload.tokenEndpoint, "https://github.com/login/oauth/access_token");
        const form = formObjectFromBody(payload.formBody);
        assert.equal(form.client_id, "gh-aircode-public-id");
        verifyPkce(form.code_verifier, issuedChallenge);
        return jsonResponse({
          access_token: "gho_mocked_access_token",
          refresh_token: "ghr_mocked_refresh_token",
          token_type: "Bearer",
          expires_in: 28800,
        });
      }
      // Mocked GitHub Streamable HTTP MCP server
      if (u === "https://api.githubcopilot.com/mcp/" && init.method === "POST") {
        const auth = new Headers(init.headers).get("authorization");
        if (auth !== "Bearer gho_mocked_access_token") {
          return new Response("Unauthorized", {
            status: 401,
            headers: { "www-authenticate": 'Bearer resource_metadata="https://api.githubcopilot.com/.well-known/oauth-protected-resource/mcp/"' },
          });
        }
        const rpc = JSON.parse(String(init.body || "{}"));
        if (rpc.method === "initialize") {
          return jsonResponse({
            jsonrpc: "2.0",
            id: rpc.id,
            result: {
              protocolVersion: "2025-03-26",
              capabilities: { tools: {} },
              serverInfo: { name: "github-mcp-mock", version: "1.0.0" },
            },
          });
        }
        if (rpc.method === "notifications/initialized") {
          return new Response(null, { status: 202 });
        }
        if (rpc.method === "tools/list") {
          return jsonResponse({
            jsonrpc: "2.0",
            id: rpc.id,
            result: {
              tools: [
                {
                  name: "get_repository",
                  description: "Get repository details",
                  inputSchema: { type: "object", properties: { owner: { type: "string" }, repo: { type: "string" } }, required: ["owner", "repo"] },
                },
              ],
            },
          });
        }
        if (rpc.method === "tools/call") {
          toolCalledWith = rpc.params;
          return jsonResponse({
            jsonrpc: "2.0",
            id: rpc.id,
            result: {
              content: [{ type: "text", text: "Repository levilyf/aircode (mocked)" }],
            },
          });
        }
      }
      return new Response("Not Found", { status: 404 });
    };

    const bridge = createMcpBridge({
      agentDir,
      fetchImpl: mockFetch,
      tokenBrokerUrl: "https://broker.aircode.test/oauth/token",
    });

    // Without client ID, GitHub clearly reports registration required
    await assert.rejects(
      () => bridge.startOAuth({
        serverId: "official:github",
        serverName: "GitHub",
        serverUrl: "https://api.githubcopilot.com/mcp/",
      }),
      /NEEDS_PRE_REGISTERED_CLIENT/
    );

    const preflight = await bridge.preflightOAuth({
      serverId: "official:github",
      serverName: "GitHub",
      serverUrl: "https://api.githubcopilot.com/mcp/",
      clientId: "gh-aircode-public-id",
    });
    assert.equal(preflight.verifiedOfficial, true);
    assert.equal(preflight.selectedStrategy, "PRE_REGISTERED");
    assert.equal(preflight.authorizationEndpoint, "https://github.com/login/oauth/authorize");
    assert.equal(preflight.connectReady, true);

    const started = await bridge.startOAuth({
      serverId: "official:github",
      serverName: "GitHub",
      serverUrl: "https://api.githubcopilot.com/mcp/",
      clientId: "gh-aircode-public-id",
    });
    assert.equal(started.kind, "redirect");
    assert.equal(started.selectedStrategy, "PRE_REGISTERED");
    const authUrl = new URL(started.authorizationUrl);
    issuedChallenge = authUrl.searchParams.get("code_challenge");

    await bridge.completeOAuth({
      serverId: "official:github",
      serverName: "GitHub",
      serverUrl: "https://api.githubcopilot.com/mcp/",
      clientId: "gh-aircode-public-id",
      callbackUrl: `aircode://oauth/callback?code=gh_code_1&state=${encodeURIComponent(started.state)}`,
      expectedState: started.state,
      expectedScope: started.scope,
      expectedRedirectUrl: started.redirectUrl,
    });
    assert.equal(brokerCalled, true);

    // Mount GitHub into Pi and verify tool discovery + direct execution
    writeFileSync(
      path.join(agentDir, "mcp-servers.json"),
      JSON.stringify({
        servers: [
          {
            id: "official:github",
            name: "GitHub",
            slug: "github",
            transport: "STREAMABLE_HTTP",
            url: "https://api.githubcopilot.com/mcp/",
            enabled: true,
            oauth: { clientId: "gh-aircode-public-id", scope: "repo read:org read:user" },
          },
        ],
      })
    );

    const fakePi = makeFakePi();
    bridge.extensionFactory(fakePi);
    await fakePi.emit("session_start", {}, { cwd: agentDir });
    await fakePi.emit("before_agent_start", {}, { cwd: agentDir });

    const ghTool = fakePi.getAllTools().find((t) => t.name.includes("get_repository"));
    assert.ok(ghTool, "Expected GitHub MCP tool to be directly registered in Pi");
    const output = await ghTool.execute("call-1", { owner: "levilyf", repo: "aircode" }, new AbortController().signal, () => {}, {});
    assert.equal(toolCalledWith?.name, "get_repository");
    assert.deepEqual(toolCalledWith?.arguments, { owner: "levilyf", repo: "aircode" });
    assert.match(JSON.stringify(output), /levilyf\/aircode/);

    // Sanity check buildVerifiedStaticAsMetadata helper
    assert.equal(buildVerifiedStaticAsMetadata(findOfficialProviderById("github")).issuer, "https://github.com/login/oauth");
    await bridge.shutdown();
  } finally {
    rmSync(agentDir, { recursive: true, force: true });
  }
});

test("multiple simultaneous OAuth sessions stay isolated and do not overwrite each other", async () => {
  const agentDir = makeTempAgentDir();
  try {
    const mockFetch = async (url, init = {}) => {
      const u = String(url);
      if (u.includes("notion.com/.well-known/oauth-protected-resource")) {
        return jsonResponse({ resource: "https://mcp.notion.com/mcp", authorization_servers: ["https://auth.notion.test"] });
      }
      if (u.includes("linear.app/.well-known/oauth-protected-resource")) {
        return jsonResponse({ resource: "https://mcp.linear.app/mcp", authorization_servers: ["https://auth.linear.test"] });
      }
      if (u === "https://auth.notion.test/.well-known/oauth-authorization-server") {
        return jsonResponse({
          issuer: "https://auth.notion.test",
          authorization_endpoint: "https://auth.notion.test/authorize",
          token_endpoint: "https://auth.notion.test/token",
          registration_endpoint: "https://auth.notion.test/register",
          response_types_supported: ["code"],
          code_challenge_methods_supported: ["S256"],
          token_endpoint_auth_methods_supported: ["none"],
        });
      }
      if (u === "https://auth.linear.test/.well-known/oauth-authorization-server") {
        return jsonResponse({
          issuer: "https://auth.linear.test",
          authorization_endpoint: "https://auth.linear.test/authorize",
          token_endpoint: "https://auth.linear.test/token",
          registration_endpoint: "https://auth.linear.test/register",
          response_types_supported: ["code"],
          code_challenge_methods_supported: ["S256"],
          token_endpoint_auth_methods_supported: ["none"],
        });
      }
      if (u.endsWith("/register")) {
        const isLinear = u.includes("linear");
        return jsonResponse({
          client_id: isLinear ? "linear-client" : "notion-client",
          redirect_uris: [AIRCODE_OAUTH_REDIRECT_URI],
          token_endpoint_auth_method: "none",
        }, 201);
      }
      if (u.endsWith("/token")) {
        const isLinear = u.includes("linear");
        return jsonResponse({
          access_token: isLinear ? "linear-tok" : "notion-tok",
          token_type: "Bearer",
          expires_in: 3600,
        });
      }
      return new Response("Not Found", { status: 404 });
    };

    const bridge = createMcpBridge({ agentDir, fetchImpl: mockFetch });
    const [notionStart, linearStart] = await Promise.all([
      bridge.startOAuth({ serverId: "notion", serverName: "Notion", serverUrl: "https://mcp.notion.com/mcp" }),
      bridge.startOAuth({ serverId: "linear", serverName: "Linear", serverUrl: "https://mcp.linear.app/mcp" }),
    ]);
    assert.notEqual(notionStart.state, linearStart.state);

    // Complete out-of-order: Linear first, Notion second
    await bridge.completeOAuth({
      serverId: "linear",
      serverName: "Linear",
      serverUrl: "https://mcp.linear.app/mcp",
      callbackUrl: `aircode://oauth/callback?code=lin1&state=${encodeURIComponent(linearStart.state)}`,
      expectedState: linearStart.state,
      expectedRedirectUrl: linearStart.redirectUrl,
    });
    await bridge.completeOAuth({
      serverId: "notion",
      serverName: "Notion",
      serverUrl: "https://mcp.notion.com/mcp",
      callbackUrl: `aircode://oauth/callback?code=not1&state=${encodeURIComponent(notionStart.state)}`,
      expectedState: notionStart.state,
      expectedRedirectUrl: notionStart.redirectUrl,
    });

    const snapshot = bridge.getOAuthStatesSnapshot();
    assert.equal(Object.keys(snapshot).length, 2);
    const tokens = Object.values(snapshot).map((entry) => entry.tokens?.access_token).sort();
    assert.deepEqual(tokens, ["linear-tok", "notion-tok"]);
  } finally {
    rmSync(agentDir, { recursive: true, force: true });
  }
});
