/**
 * Air Code Official Pi MCP & Split-Half OAuth Bridge
 *
 * Delegates all MCP protocol, transport, tool adaptation, and OAuth logic to upstream
 * `@earendil-works/pi-mcp` and `@earendil-works/pi-coding-agent` 1.12.0 while preserving
 * Air Code's Android-specific security invariants:
 * - No plaintext secrets or refresh tokens in disk files (`mcp-auth.json`, `mcp-servers.json`).
 * - In-memory `McpOAuthCredentialStore` synchronized bi-directionally with Android Keystore.
 * - Direct tool exposure (`exposure: "direct"`) so enabled MCP tools work immediately.
 * - SSRF validation, HTTPS-to-HTTP redirect downgrade blocking, and secret redaction.
 * - Split-half OAuth (`startMcpSignIn` / `completeMcpSignIn`) via `aircode://oauth/callback`.
 */
import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import path from "node:path";
import {
  McpAuthRequiredError,
  McpHttpError,
  StdioTransport,
  StreamableHttpTransport,
  createMcpToolName,
  isMcpInputSchemaDeclarable,
  mcpNamespace,
  mcpServerSummary,
} from "@earendil-works/pi-mcp";
import {
  McpOAuthAuthorizationRequiredError,
  McpSignInCancelledError,
  completeMcpSignIn,
  createMcpAuthProvider,
  discoverOAuthServerInfo,
  startMcpSignIn,
} from "@earendil-works/pi-mcp/oauth";
import {
  LIST_MCP_RESOURCES_TOOL,
  LIST_MCP_RESOURCE_TEMPLATES_TOOL,
  McpOAuthCredentialStore,
  McpServerConnection,
  READ_MCP_RESOURCE_TOOL,
  createMcpResourceToolDefinitions,
  createMcpToolDefinition,
  createMcpToolRenderers,
} from "./pi-internal-adapter.mjs";
import {
  createClientMetadataDocuments,
  findOfficialProviderByUrl,
  normalizeCimdBaseUrl,
  selectOAuthStrategy,
  validateTokenBrokerUrl,
  wrapFetchForOfficialProvider,
} from "./oauth-provider-registry.mjs";

export const AIRCODE_OAUTH_REDIRECT_URI = "aircode://oauth/callback";
const KEYSTORE_HEADER_MARKER = "__aircode_keystore_injected__";
const MAX_REDIRECTS = 3;
const DEFAULT_HTTP_TIMEOUT_MS = 25_000;
const DEFAULT_STARTUP_WAIT_MS = 10_000;

const RESOURCE_TOOL_NAMES = new Set([
  LIST_MCP_RESOURCES_TOOL,
  LIST_MCP_RESOURCE_TEMPLATES_TOOL,
  READ_MCP_RESOURCE_TOOL,
]);

export function sanitizeMcpIdentifier(raw) {
  return (
    String(raw || "tool")
      .toLowerCase()
      .replace(/[^a-z0-9_-]+/g, "_")
      .replace(/^_+|_+$/g, "")
      .slice(0, 64) || "mcp_tool"
  );
}

function isLoopbackHost(hostname) {
  const normalized = String(hostname || "").trim().toLowerCase().replace(/^\[|\]$/g, "");
  return normalized === "localhost" || normalized === "127.0.0.1" || normalized === "::1";
}

function isBlockedMetadataHost(hostname) {
  const host = String(hostname || "").trim().toLowerCase().replace(/^\[|\]$/g, "");
  if (!host) return true;
  if (
    host === "metadata.google.internal" ||
    host === "metadata" ||
    host.endsWith(".internal")
  ) {
    return true;
  }
  if (host === "0.0.0.0" || host.startsWith("169.254.")) {
    return true;
  }
  if (
    host === "::" ||
    host.startsWith("fe80:") ||
    host.startsWith("fe9") ||
    host.startsWith("fea") ||
    host.startsWith("feb")
  ) {
    return true;
  }
  return false;
}

export function validateMcpRemoteUrl(rawUrl, options = {}) {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed) {
    throw new Error("MCP server URL is required.");
  }
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new Error("Invalid MCP server URL.");
  }
  if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
    throw new Error(`Unsupported URL scheme "${parsed.protocol}". Only https:// and http:// are allowed.`);
  }
  if (parsed.username || parsed.password) {
    throw new Error("Credentials must not be embedded in the MCP server URL.");
  }
  if (isBlockedMetadataHost(parsed.hostname)) {
    throw new Error(`Blocked restricted host "${parsed.hostname}".`);
  }
  if (options.requireHttps && parsed.protocol !== "https:") {
    if (!options.allowLoopbackHttp || !isLoopbackHost(parsed.hostname)) {
      throw new Error("Remote MCP endpoint must use https://.");
    }
  }
  return parsed.toString();
}

export function redactSecrets(text, secretBundle) {
  let out = String(text ?? "");
  if (!out || !secretBundle) return out;
  const secrets = [];
  const pushSecret = (val) => {
    if (typeof val === "string" && val.trim().length >= 4) {
      secrets.push(val.trim());
    }
  };
  for (const val of Object.values(secretBundle.headers || {})) {
    pushSecret(val);
    if (typeof val === "string" && val.toLowerCase().startsWith("bearer ")) {
      pushSecret(val.slice(7));
    }
  }
  for (const val of Object.values(secretBundle.env || {})) {
    pushSecret(val);
  }
  pushSecret(secretBundle.clientSecret);
  pushSecret(secretBundle.accessToken);
  pushSecret(secretBundle.refreshToken);
  for (const secret of secrets) {
    out = out.split(secret).join("[REDACTED]");
  }
  return out;
}

export function assertNoPlainHttpCredentials(url, headers) {
  const target = new URL(url);
  if (target.protocol !== "http:" || isLoopbackHost(target.hostname)) return;
  const plain = /^(accept|accept-encoding|content-type|content-length|mcp-session-id|mcp-protocol-version|mcp-method|mcp-name|last-event-id|user-agent)$/i;
  let sendsCredentials = false;
  if (headers instanceof Headers) {
    headers.forEach((value, name) => {
      if (!plain.test(name) && value && value !== KEYSTORE_HEADER_MARKER) {
        sendsCredentials = true;
      }
    });
  } else if (headers && typeof headers === "object") {
    for (const [name, value] of Object.entries(headers)) {
      if (!plain.test(name) && value && value !== KEYSTORE_HEADER_MARKER) {
        sendsCredentials = true;
        break;
      }
    }
  }
  if (sendsCredentials) {
    throw new Error("Use https:// for a server that requires credentials.");
  }
}

export function createGuardedFetch({
  baseFetch = globalThis.fetch,
  getExtraHeaders,
  getSecretBundle,
  timeoutMs = DEFAULT_HTTP_TIMEOUT_MS,
} = {}) {
  return async function guardedFetch(input, init = {}) {
    const rawUrl = typeof input === "string" || input instanceof URL ? String(input) : input?.url;
    let currentUrl = validateMcpRemoteUrl(rawUrl);
    const callerSignal = init?.signal ?? (input instanceof Request ? input.signal : undefined);
    if (callerSignal?.aborted) {
      throw new Error("MCP request was cancelled.");
    }

    const baseHeaders = new Headers(
      init?.headers ?? (input instanceof Request ? input.headers : undefined)
    );
    // Replace Keystore placeholders injected so Pi doesn't confuse static header auth with OAuth
    const extraHeaders = typeof getExtraHeaders === "function" ? getExtraHeaders() : {};
    for (const [name, value] of Object.entries(extraHeaders || {})) {
      if (!name || typeof value !== "string") continue;
      const existing = baseHeaders.get(name);
      if (!existing || existing === KEYSTORE_HEADER_MARKER) {
        baseHeaders.set(name, value);
      }
    }
    for (const [name, value] of [...baseHeaders.entries()]) {
      if (value === KEYSTORE_HEADER_MARKER) {
        baseHeaders.delete(name);
      }
    }

    let activeHeaders = baseHeaders;
    let method = init?.method ?? (input instanceof Request ? input.method : "GET");
    let body = init?.body;

    for (let hop = 0; hop <= MAX_REDIRECTS; hop++) {
      const controller = new AbortController();
      const abortFromCaller = () => controller.abort(callerSignal?.reason);
      callerSignal?.addEventListener("abort", abortFromCaller, { once: true });
      if (callerSignal?.aborted) abortFromCaller();
      const timer = setTimeout(() => controller.abort(), timeoutMs);
      try {
        assertNoPlainHttpCredentials(currentUrl, activeHeaders);
        const response = await baseFetch(currentUrl, {
          ...init,
          method,
          headers: activeHeaders,
          body,
          redirect: "manual",
          signal: controller.signal,
        });
        if (response.status >= 300 && response.status < 400) {
          const location = response.headers.get("location");
          await response.body?.cancel().catch(() => {});
          if (!location) {
            throw new Error(`HTTP ${response.status} redirect missing Location header.`);
          }
          const nextUrl = new URL(location, currentUrl).toString();
          const prevProto = new URL(currentUrl).protocol;
          const nextProto = new URL(nextUrl).protocol;
          if (prevProto === "https:" && nextProto !== "https:") {
            throw new Error("Blocked insecure HTTPS-to-HTTP redirect.");
          }
          validateMcpRemoteUrl(nextUrl);
          if (new URL(nextUrl).origin !== new URL(currentUrl).origin) {
            const stripped = new Headers();
            const accept = activeHeaders.get("accept");
            const contentType = activeHeaders.get("content-type");
            if (accept) stripped.set("accept", accept);
            if (contentType) stripped.set("content-type", contentType);
            activeHeaders = stripped;
          }
          if (response.status === 303 && method !== "GET" && method !== "HEAD") {
            method = "GET";
            body = undefined;
          }
          currentUrl = nextUrl;
          continue;
        }
        return response;
      } catch (err) {
        if (callerSignal?.aborted) throw err;
        const secretBundle = typeof getSecretBundle === "function" ? getSecretBundle() : undefined;
        const message = redactSecrets(err?.message || String(err), secretBundle);
        const wrapped = new Error(message);
        wrapped.name = err?.name || "Error";
        throw wrapped;
      } finally {
        clearTimeout(timer);
        callerSignal?.removeEventListener("abort", abortFromCaller);
      }
    }
    throw new Error("Too many HTTP redirects while contacting MCP server.");
  };
}

export function classifyLegacySseError(server, error) {
  const message = error instanceof Error ? error.message : String(error ?? "");
  const isSseEntry = Boolean(server?.upgradedFromSse) || String(server?.transport || "").toUpperCase() === "SSE";
  const urlLooksSse = /\/sse(\b|\/|\?|#)/i.test(String(server?.url || ""));
  const httpStatus = error instanceof McpHttpError ? error.status : undefined;
  const legacyHintStatus = httpStatus === 404 || httpStatus === 405 || httpStatus === 415 || httpStatus === 501;
  const legacyHintText =
    /unsupported mcp (response|get response) content type/i.test(message) ||
    /mcp http request failed with status (404|405|415|501)/i.test(message);

  if ((isSseEntry || urlLooksSse) && (legacyHintStatus || legacyHintText)) {
    return (
      "This server did not accept Streamable HTTP requests and may only support the legacy HTTP+SSE transport. " +
      "Official Pi 1.12.0 supports Streamable HTTP and stdio transports; legacy GET-SSE-only servers are unsupported."
    );
  }
  return undefined;
}

export function validateMcpConfigPayload(rawText) {
  const diagnostics = [];
  let parsed;
  try {
    parsed = JSON.parse(rawText);
  } catch (err) {
    return {
      servers: [],
      diagnostics: [{ type: "error", message: `Invalid mcp-servers.json: ${err?.message || String(err)}` }],
    };
  }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
    return {
      servers: [],
      diagnostics: [{ type: "error", message: "Invalid mcp-servers.json: root must be a JSON object." }],
    };
  }
  if (parsed.servers !== undefined && !Array.isArray(parsed.servers)) {
    diagnostics.push({ type: "error", message: "Invalid mcp-servers.json: 'servers' must be an array." });
    return { servers: [], diagnostics };
  }
  const validServers = [];
  const usedSlugs = new Set();

  for (const [idx, rawServer] of (parsed.servers || []).entries()) {
    if (!rawServer || typeof rawServer !== "object") {
      diagnostics.push({ type: "warning", message: `Skipping malformed MCP server entry at index ${idx}.` });
      continue;
    }
    const id = String(rawServer.id || "").trim();
    const displayName = String(rawServer.name || id || `server-${idx}`).trim();
    if (!id) {
      diagnostics.push({ type: "warning", message: `MCP server '${displayName}' is missing 'id'.` });
      continue;
    }
    const rawTransport = String(rawServer.transport || "STREAMABLE_HTTP").trim().toUpperCase();
    const upgradedFromSse = rawTransport === "SSE";
    const effectiveTransport = rawTransport === "STDIO" ? "STDIO" : "STREAMABLE_HTTP";

    if (effectiveTransport === "STDIO") {
      if (!String(rawServer.command || "").trim()) {
        diagnostics.push({ type: "error", serverId: id, message: `Stdio MCP server '${displayName}' is missing 'command'.` });
        continue;
      }
    } else {
      if (!String(rawServer.url || "").trim()) {
        diagnostics.push({ type: "error", serverId: id, message: `Remote MCP server '${displayName}' is missing 'url'.` });
        continue;
      }
      try {
        validateMcpRemoteUrl(rawServer.url);
      } catch (urlErr) {
        diagnostics.push({ type: "error", serverId: id, message: `Remote MCP server '${displayName}': ${urlErr.message}` });
        continue;
      }
    }

    let baseSlug = sanitizeMcpIdentifier(rawServer.slug || rawServer.name || rawServer.id);
    if (usedSlugs.has(baseSlug)) {
      let suffix = 2;
      while (usedSlugs.has(`${baseSlug}_${suffix}`.slice(0, 64))) {
        suffix++;
      }
      baseSlug = `${baseSlug}_${suffix}`.slice(0, 64);
    }
    usedSlugs.add(baseSlug);

    validServers.push({
      ...rawServer,
      id,
      name: displayName,
      slug: baseSlug,
      enabled: rawServer.enabled !== false,
      rawTransport,
      transport: effectiveTransport,
      upgradedFromSse,
    });
  }

  return { servers: validServers, diagnostics };
}

function canonicalServerName(serverOrSlug) {
  if (typeof serverOrSlug === "string") {
    return sanitizeMcpIdentifier(serverOrSlug);
  }
  return sanitizeMcpIdentifier(serverOrSlug?.slug || serverOrSlug?.name || serverOrSlug?.id || "mcp");
}

function buildEntryConfig(server, secrets = {}) {
  const secretHeaders = secrets?.headers || {};
  const secretEnv = secrets?.env || {};
  const headerKeys = Object.keys(secretHeaders).filter((k) => typeof k === "string" && k.trim());
  const placeholderHeaders = headerKeys.length > 0
    ? Object.fromEntries(headerKeys.map((k) => [k, KEYSTORE_HEADER_MARKER]))
    : undefined;

  if (server.transport === "STDIO") {
    return {
      command: String(server.command || "").trim(),
      args: Array.isArray(server.args) ? server.args.map(String) : [],
      ...(server.cwd ? { cwd: String(server.cwd) } : {}),
      ...(Object.keys(secretEnv).length > 0 ? { env: { ...secretEnv } } : {}),
      enabled: server.enabled !== false,
      exposure: "direct",
      ...(Number.isFinite(Number(server.timeoutSeconds)) && Number(server.timeoutSeconds) > 0
        ? { timeout: Number(server.timeoutSeconds) }
        : {}),
    };
  }

  const oauth = server.oauth && typeof server.oauth === "object"
    ? {
        ...(server.oauth.clientId ? { clientId: String(server.oauth.clientId).trim() } : {}),
        ...(secrets?.oauthClientSecret ? { clientSecret: String(secrets.oauthClientSecret) } : {}),
        ...(server.oauth.scope ? { scope: String(server.oauth.scope).trim() } : {}),
        ...(server.oauth.authServerMetadataUrl
          ? { authServerMetadataUrl: String(server.oauth.authServerMetadataUrl).trim() }
          : {}),
        callbackUrl: AIRCODE_OAUTH_REDIRECT_URI,
        // Never set clientName inside oauth settings: Pi 1.12.0 disables CIMD when settings.clientName is set.
        ...(!server.oauth.clientId
          ? { clientRegistration: server.oauth.clientRegistration || "auto" }
          : {}),
      }
    : {
        callbackUrl: AIRCODE_OAUTH_REDIRECT_URI,
        clientRegistration: "auto",
      };

  return {
    url: String(new URL(String(server.url).trim())),
    ...(placeholderHeaders ? { headers: placeholderHeaders } : {}),
    ...(server.description ? { description: String(server.description) } : {}),
    oauth,
    enabled: server.enabled !== false,
    exposure: "direct",
    ...(Number.isFinite(Number(server.timeoutSeconds)) && Number(server.timeoutSeconds) > 0
      ? { timeout: Number(server.timeoutSeconds) }
      : {}),
  };
}

function buildOAuthSettings({
  clientId,
  clientSecret,
  scope,
  authServerMetadataUrl,
  clientRegistration,
} = {}) {
  const normalizedClientId = typeof clientId === "string" && clientId.trim() ? clientId.trim() : undefined;
  const regMode = normalizedClientId
    ? undefined
    : (clientRegistration === "cimd" || clientRegistration === "dcr" || clientRegistration === "auto"
      ? clientRegistration
      : "auto");
  return {
    ...(normalizedClientId ? { clientId: normalizedClientId } : {}),
    ...(clientSecret ? { clientSecret: String(clientSecret) } : {}),
    ...(scope ? { scope: String(scope).trim() } : {}),
    ...(authServerMetadataUrl ? { authServerMetadataUrl: String(authServerMetadataUrl).trim() } : {}),
    callbackUrl: AIRCODE_OAUTH_REDIRECT_URI,
    // Omit clientName inside settings so Pi 1.12.0 can select CIMD automatically when available.
    ...(regMode ? { clientRegistration: regMode } : {}),
  };
}

export function createInMemoryOAuthBackend(onChange) {
  let stateMap = {};
  let suppressNotifications = false;

  const parse = (raw) => {
    if (!raw?.trim()) return {};
    const parsed = JSON.parse(raw);
    return typeof parsed === "object" && parsed !== null && !Array.isArray(parsed) ? parsed : {};
  };

  return {
    withLock(fn) {
      const serialized = Object.keys(stateMap).length > 0 ? JSON.stringify(stateMap) : undefined;
      const { result, next } = fn(serialized);
      if (next !== undefined) {
        stateMap = parse(next);
        if (!suppressNotifications) {
          onChange?.(structuredClone(stateMap));
        }
      }
      return result;
    },
    async withLockAsync(fn) {
      return this.withLock(fn);
    },
    replaceAllSilently(nextMap) {
      suppressNotifications = true;
      try {
        stateMap = nextMap && typeof nextMap === "object" && !Array.isArray(nextMap)
          ? structuredClone(nextMap)
          : {};
      } finally {
        suppressNotifications = false;
      }
    },
    snapshot() {
      return structuredClone(stateMap);
    },
  };
}

export function parseOAuthCallbackUrl(rawUrl) {
  let parsed;
  try {
    parsed = new URL(String(rawUrl || "").trim());
  } catch {
    throw new Error("Invalid OAuth callback URL.");
  }
  const matchesCallback =
    parsed.protocol === "aircode:" &&
    parsed.hostname === "oauth" &&
    (parsed.pathname === "/callback" ||
      parsed.pathname === "/callback/" ||
      /^\/callback\/[A-Za-z0-9_-]{6,32}$/.test(parsed.pathname));
  if (!matchesCallback) {
    throw new Error(`Unexpected OAuth callback URI: ${parsed.origin || parsed.protocol}//${parsed.hostname}${parsed.pathname}`);
  }
  const oauthError = parsed.searchParams.get("error");
  if (oauthError) {
    const desc = parsed.searchParams.get("error_description");
    throw new Error(desc ? `${oauthError}: ${desc}` : oauthError);
  }
  const code = parsed.searchParams.get("code")?.trim();
  const state = parsed.searchParams.get("state")?.trim();
  const iss = parsed.searchParams.get("iss")?.trim() || undefined;
  if (!code || !state) {
    throw new Error("OAuth callback URL is missing authorization code or state.");
  }
  return { code, state, ...(iss ? { iss } : {}) };
}

export function createMcpBridge({
  agentDir,
  getSecrets,
  getDefaultCwd,
  onNotify,
  onDiagnostics,
  onOAuthStatesChanged,
  onServerStatusChanged,
  fetchImpl = globalThis.fetch,
  cimdBaseUrl,
  tokenBrokerUrl,
}) {
  const configPath = path.join(agentDir, "mcp-servers.json");
  const backend = createInMemoryOAuthBackend((states) => {
    onOAuthStatesChanged?.(states);
  });
  const credentialStore = new McpOAuthCredentialStore(backend, undefined);
  let defaultCimdBaseUrl = normalizeCimdBaseUrl(cimdBaseUrl);
  let defaultTokenBrokerUrl = validateTokenBrokerUrl(tokenBrokerUrl);

  const resolveCimdDocuments = (overrideBaseUrl) => {
    const base = overrideBaseUrl !== undefined
      ? normalizeCimdBaseUrl(overrideBaseUrl)
      : defaultCimdBaseUrl;
    return createClientMetadataDocuments(base, [AIRCODE_OAUTH_REDIRECT_URI]);
  };

  const resolveTokenBrokerUrl = (overrideBrokerUrl) =>
    overrideBrokerUrl !== undefined
      ? validateTokenBrokerUrl(overrideBrokerUrl)
      : defaultTokenBrokerUrl;

  const configureOAuthRuntime = ({ cimdBaseUrl: nextCimd, tokenBrokerUrl: nextBroker } = {}) => {
    if (nextCimd !== undefined) {
      defaultCimdBaseUrl = normalizeCimdBaseUrl(nextCimd);
    }
    if (nextBroker !== undefined) {
      defaultTokenBrokerUrl = validateTokenBrokerUrl(nextBroker);
    }
    return {
      cimdBaseUrl: defaultCimdBaseUrl,
      tokenBrokerUrlConfigured: Boolean(defaultTokenBrokerUrl),
    };
  };

  let currentPi = null;
  let sessionCwd = typeof getDefaultCwd === "function" ? getDefaultCwd() : process.cwd();
  let sessionAbort = new AbortController();
  sessionAbort.abort();
  let waitedForStartup = false;
  let configDiagnostics = [];

  /** Active managed records for the current session: [{ server, entry, connection, ready, legacySseWarning }] */
  let managedServers = [];
  const toolOwners = new Map();
  const serverTools = new Map();
  const definitions = new Map();
  let resourceToolsExposure;

  const isEnabled = (record) => record.server.enabled !== false;

  const getServerSecrets = (serverId, inlineSecrets) => {
    if (inlineSecrets && typeof inlineSecrets === "object") return inlineSecrets;
    return (typeof getSecrets === "function" ? getSecrets(serverId) : undefined) || {};
  };

  const makeGuardedFetchForServer = (server, inlineSecrets) =>
    createGuardedFetch({
      baseFetch: fetchImpl,
      getExtraHeaders: () => getServerSecrets(server.id, inlineSecrets)?.headers || {},
      getSecretBundle: () => {
        const s = getServerSecrets(server.id, inlineSecrets);
        const tokens = server.url ? credentialStore.tokens(canonicalServerName(server), server.url) : undefined;
        return {
          ...s,
          accessToken: tokens?.access_token,
          refreshToken: tokens?.refresh_token,
        };
      },
    });

  const createTransportForEntry = (server, entry, cwd, authProvider, inlineSecrets) => {
    if ("url" in entry.config) {
      const guardedFetch = makeGuardedFetchForServer(server, inlineSecrets);
      return new StreamableHttpTransport({
        url: entry.config.url,
        headers: entry.config.headers,
        authProvider,
        fetch: guardedFetch,
      });
    }
    const secrets = getServerSecrets(server.id, inlineSecrets);
    const baseEnv = {
      PATH: process.env.PATH || "/system/bin:/system/xbin:/vendor/bin",
      HOME: process.env.HOME || agentDir,
      TMPDIR: process.env.TMPDIR || path.join(agentDir, "tmp"),
    };
    return new StdioTransport({
      command: entry.config.command,
      args: entry.config.args || [],
      cwd: entry.config.cwd ? path.resolve(cwd, entry.config.cwd) : cwd,
      env: { ...baseEnv, ...(secrets.env || {}) },
      stderr: "pipe",
    });
  };

  const hashSecrets = (secrets = {}) => {
    const normalized = {
      headers: Object.entries(secrets.headers || {}).sort(([a], [b]) => a.localeCompare(b)),
      env: Object.entries(secrets.env || {}).sort(([a], [b]) => a.localeCompare(b)),
      oauthClientSecret: typeof secrets.oauthClientSecret === "string" ? secrets.oauthClientSecret : "",
    };
    return createHash("sha256").update(JSON.stringify(normalized)).digest("hex");
  };

  const createPatchedConnection = (server, entry, cwd, { onTools, onChange, inlineSecrets } = {}) => {
    const guardedFetch = makeGuardedFetchForServer(server, inlineSecrets);
    const resolveOAuthSettings = () => {
      const s = getServerSecrets(server.id, inlineSecrets);
      return buildOAuthSettings({
        clientId: server.oauth?.clientId,
        clientSecret: s?.oauthClientSecret,
        scope: server.oauth?.scope,
        authServerMetadataUrl: server.oauth?.authServerMetadataUrl,
        clientRegistration: server.oauth?.clientRegistration,
      });
    };
    const officialProvider = server.url ? findOfficialProviderByUrl(server.url) : null;
    const providerAwareFetch = wrapFetchForOfficialProvider(guardedFetch, {
      provider: officialProvider,
      tokenBrokerUrl: resolveTokenBrokerUrl(),
    });
    const connection = new McpServerConnection({
      entry,
      cwd,
      createTransport: (targetEntry, targetCwd, authProvider) =>
        createTransportForEntry(server, targetEntry, targetCwd, authProvider, inlineSecrets),
      credentials: credentialStore,
      onTools,
      onChange,
    });
    // Override oauthSettings so literal Keystore clientSecret is never passed through resolveConfigValueOrThrow
    connection.oauthSettings = resolveOAuthSettings;
    if (connection.oauthUrl) {
      const storeKeyName = canonicalServerName(server);
      connection.authProvider = createMcpAuthProvider({
        serverUrl: connection.oauthUrl,
        store: credentialStore.forServer(storeKeyName, connection.oauthUrl),
        settings: resolveOAuthSettings,
        redirectUrl: AIRCODE_OAUTH_REDIRECT_URI,
        clientName: "Air Code",
        clientMetadataDocuments: resolveCimdDocuments(),
        fetch: providerAwareFetch,
        onChallenge: (challenge) => {
          connection.challenge = challenge;
        },
      });
    }
    return connection;
  };

  const serializeServerStatus = (record) => {
    const { server, connection } = record;
    const slug = canonicalServerName(server);
    const storedTokens = server.url ? credentialStore.tokens(slug, server.url) : undefined;
    const storedState = server.url ? credentialStore.forServer(slug, server.url).load() : undefined;
    const secrets = getServerSecrets(server.id);
    const legacyWarning =
      record.legacySseWarning ||
      (connection?.state === "failed" && connection.error
        ? classifyLegacySseError(server, connection.error)
        : undefined);

    const tools = (connection?.tools || []).map((t) => ({
      name: t.name,
      description: t.description || "",
      inputSchema: t.inputSchema && typeof t.inputSchema === "object" ? t.inputSchema : { type: "object", properties: {} },
    }));

    return {
      id: server.id,
      name: server.name,
      slug,
      transport: server.rawTransport || server.transport,
      effectiveTransport: server.transport,
      upgradedFromSse: Boolean(server.upgradedFromSse),
      enabled: server.enabled !== false,
      state: server.enabled === false ? "disabled" : (connection?.state || "connecting"),
      error: connection?.error ? redactSecrets(connection.error, secrets) : null,
      legacySseWarning: legacyWarning || null,
      toolCount: tools.length,
      tools,
      hasResources: Boolean(connection?.hasResources),
      usesOAuth: Boolean(connection?.oauthUrl),
      hasStoredTokens: Boolean(storedTokens?.access_token),
      hasRefreshToken: Boolean(storedTokens?.refresh_token),
      tokenExpiresAt: storedState?.tokensExpireAt ?? null,
    };
  };

  const publishStatusAndDiagnostics = () => {
    const statuses = managedServers.map(serializeServerStatus);
    onDiagnostics?.({
      diagnostics: configDiagnostics,
      servers: statuses,
    });
    onServerStatusChanged?.(statuses);
    return statuses;
  };

  const serversWithResources = () =>
    managedServers.filter(
      (record) => record.connection?.hasResources && isEnabled(record)
    );

  const resourceServers = () =>
    serversWithResources().flatMap((record) => (record.connection ? [record.connection] : []));

  const syncResourceTools = () => {
    if (!currentPi) return;
    const next = resourceServers().length > 0 ? "direct" : "hidden";
    if (next === resourceToolsExposure || (resourceToolsExposure === undefined && next === "hidden")) {
      return;
    }
    const wasDirect = resourceToolsExposure === "direct";
    resourceToolsExposure = next;
    const resourceDefinitions = createMcpResourceToolDefinitions({
      exposure: next,
      servers: resourceServers,
    });
    for (const definition of resourceDefinitions) {
      currentPi.registerTool(definition);
    }
    if (wasDirect) {
      const names = new Set(resourceDefinitions.map((d) => d.name));
      currentPi.setActiveTools(currentPi.getActiveTools().filter((name) => !names.has(name)));
    }
  };

  const registerToolsForConnection = (connection) => {
    if (!currentPi) return;
    const serverName = connection.entry.name;
    const record = managedServers.find((item) => item.entry.name === serverName);
    const previous = serverTools.get(serverName) ?? new Set();
    const current = new Set();

    const plain = [...new Set(connection.tools.map((tool) => tool.name))].map((toolName) =>
      createMcpToolName(serverName, toolName)
    );
    const assignName = (toolName, owner) => {
      const name = createMcpToolName(serverName, toolName, (candidate) => {
        const existing = toolOwners.get(candidate);
        return (
          (existing !== undefined && existing !== owner) ||
          current.has(candidate) ||
          plain.indexOf(candidate) !== plain.lastIndexOf(candidate)
        );
      });
      toolOwners.set(name, owner);
      current.add(name);
      return name;
    };

    const namespace = {
      name: mcpNamespace(serverName),
      aliases: [serverName, ...(record?.server?.name ? [record.server.name] : [])],
      ...(mcpServerSummary(connection.entry.config.description, connection.instructions)
        ? { description: mcpServerSummary(connection.entry.config.description, connection.instructions) }
        : {}),
      ...(connection.instructions ? { instructions: connection.instructions } : {}),
    };

    for (const tool of connection.tools) {
      const declarable = isMcpInputSchemaDeclarable(tool.inputSchema);
      if (!declarable) {
        onNotify?.(
          `MCP tool "${serverName}/${tool.name}" has parameter names rejected by LLM schemas and was hidden.`,
          "warning"
        );
      }
      const definition = createMcpToolDefinition({
        server: serverName,
        tool,
        name: assignName(tool.name, `${serverName}\0${tool.name}`),
        exposure: declarable ? "direct" : "hidden",
        namespace,
        timeoutMs: connection.timeoutMs,
        getClient: async () => {
          const active = managedServers.find((item) => item.entry.name === serverName);
          if (!active || !isEnabled(active)) {
            throw new Error(`MCP server "${serverName}" is disabled.`);
          }
          if (!active.connection) {
            throw new Error(`MCP server "${serverName}" is still starting.`);
          }
          if (
            active.connection.state === "connected" &&
            !active.connection.tools.some((offered) => offered.name === tool.name)
          ) {
            throw new Error(`MCP tool "${serverName}/${tool.name}" is no longer available.`);
          }
          return active.connection;
        },
        readableResources: () => resourceServers().some((candidate) => candidate.name === serverName),
      });
      definitions.set(definition.name, definition);
      currentPi.registerTool(definition);
    }

    serverTools.set(serverName, current);
    for (const prevName of previous) {
      const def = definitions.get(prevName);
      if (!current.has(prevName) && def) {
        currentPi.registerTool({ ...def, exposure: "hidden" });
      }
    }
    syncResourceTools();
  };

  const hideToolsForServer = (serverName) => {
    if (!currentPi) return;
    for (const toolName of serverTools.get(serverName) ?? []) {
      const def = definitions.get(toolName);
      if (def) {
        currentPi.registerTool({ ...def, exposure: "hidden" });
      }
    }
    serverTools.set(serverName, new Set());
    syncResourceTools();
  };

  const startManagedConnection = (record) => {
    const signal = sessionAbort.signal;
    const attempt = Symbol();
    record.attempt = attempt;
    const isCurrent = () =>
      !signal.aborted &&
      record.attempt === attempt &&
      isEnabled(record) &&
      managedServers.includes(record);

    const connection = createPatchedConnection(record.server, record.entry, sessionCwd, {
      onTools: (conn) => {
        if (isCurrent()) registerToolsForConnection(conn);
      },
      onChange: (conn) => {
        if (!isCurrent()) return;
        if (conn.state === "failed" && conn.error) {
          record.legacySseWarning = classifyLegacySseError(record.server, conn.error);
        } else if (conn.state === "connected") {
          record.legacySseWarning = undefined;
        }
        publishStatusAndDiagnostics();
      },
    });
    record.connection = connection;

    record.ready = connection
      .getClient()
      .then(() => undefined)
      .catch((err) => {
        record.legacySseWarning = classifyLegacySseError(record.server, err);
        if (record.legacySseWarning && isCurrent()) {
          onNotify?.(`${record.server.name}: ${record.legacySseWarning}`, "warning");
        }
        return undefined;
      });
    return record.ready;
  };

  const readConfigRecords = () => {
    if (!existsSync(configPath)) {
      configDiagnostics = [];
      return [];
    }
    const { servers, diagnostics } = validateMcpConfigPayload(readFileSync(configPath, "utf8"));
    configDiagnostics = diagnostics;
    for (const d of diagnostics) {
      onNotify?.(d.message, d.type === "error" ? "error" : "warning");
    }
    return servers.map((server) => {
      const secrets = getServerSecrets(server.id);
      const entry = {
        name: canonicalServerName(server),
        config: buildEntryConfig(server, secrets),
        source: configPath,
        scope: "global",
      };
      return {
        server,
        entry,
        secretHash: hashSecrets(secrets),
        connection: undefined,
        ready: undefined,
      };
    });
  };

  const waitForStartupConnections = async () => {
    if (waitedForStartup) return;
    waitedForStartup = true;
    const readyPromises = managedServers
      .filter((r) => isEnabled(r) && r.ready)
      .map((r) => r.ready);
    if (readyPromises.length === 0) return;

    let timer;
    const completed = await Promise.race([
      Promise.all(readyPromises).then(() => true),
      new Promise((resolve) => {
        timer = setTimeout(() => resolve(false), DEFAULT_STARTUP_WAIT_MS);
      }),
    ]);
    clearTimeout(timer);
    if (!completed) {
      onNotify?.("MCP servers are still connecting; their tools become available once connected.", "info");
    }
  };

  const waitForServerReady = async (records, signal) => {
    for (;;) {
      const ready = records.flatMap((r) =>
        isEnabled(r) && managedServers.includes(r) && r.ready ? [{ record: r, ready: r.ready }] : []
      );
      if (ready.length === 0 || signal?.aborted) return;
      let onAbort;
      await Promise.race([
        Promise.all(ready.map((item) => item.ready)),
        new Promise((resolve) => {
          onAbort = () => resolve();
          signal?.addEventListener("abort", onAbort, { once: true });
        }),
      ]);
      if (onAbort) signal?.removeEventListener("abort", onAbort);
      if (
        signal?.aborted ||
        ready.every(
          (item) =>
            !isEnabled(item.record) ||
            !managedServers.includes(item.record) ||
            item.ready === item.record.ready
        )
      ) {
        return;
      }
    }
  };

  async function shutdownActiveConnections() {
    sessionAbort.abort();
    const closing = managedServers
      .map((r) => r.connection)
      .filter(Boolean);
    managedServers = [];
    toolOwners.clear();
    serverTools.clear();
    definitions.clear();
    resourceToolsExposure = undefined;
    await Promise.all(closing.map((c) => c.close().catch(() => undefined)));
    publishStatusAndDiagnostics();
  }

  function extensionFactory(pi) {
    currentPi = pi;

    pi.registerToolRenderer((toolName, next) => {
      const match = /^mcp__(.+?)__(.+)$/.exec(toolName);
      return next() ?? (match ? createMcpToolRenderers(`${match[1]}/${match[2]}`) : undefined);
    });

    pi.on("session_start", async (_event, ctx) => {
      currentPi = pi;
      sessionCwd = ctx?.cwd || sessionCwd;
      waitedForStartup = false;
      await shutdownActiveConnections();
      sessionAbort = new AbortController();

      managedServers = readConfigRecords();
      publishStatusAndDiagnostics();

      const enabled = managedServers.filter(isEnabled);
      for (const record of enabled) {
        void startManagedConnection(record);
      }
    });

    pi.on("before_agent_start", async () => {
      await waitForStartupConnections();
    });

    pi.on("tool_call", async (event, ctx) => {
      const tool = pi.getAllTools().find((candidate) => candidate.name === event.toolName);
      if (!tool) return;
      const readyServers = managedServers.filter((r) => isEnabled(r) && r.ready);
      if (readyServers.length === 0) return;

      let waiting = [];
      if (RESOURCE_TOOL_NAMES.has(event.toolName)) {
        waiting = readyServers;
      } else {
        const owner = toolOwners.get(event.toolName)?.split("\0", 1)[0];
        if (owner) {
          waiting = readyServers.filter((r) => r.entry.name === owner);
        }
      }
      if (waiting.length > 0) {
        await waitForServerReady(waiting, ctx.signal);
      }
    });

    pi.on("mcp_servers_change", async () => {
      // Handled by AirCode MCP bridge; suppresses upstream unhandled-server warnings.
    });

    pi.on("session_shutdown", async () => {
      await shutdownActiveConnections();
      currentPi = null;
    });
  }

  async function reloadFromConfig() {
    if (!currentPi || sessionAbort.signal.aborted) {
      return publishStatusAndDiagnostics();
    }
    const nextRecords = readConfigRecords();
    const nextById = new Map(nextRecords.map((r) => [r.server.id, r]));

    // Close removed, disabled, or transport/url/config/secret-changed connections
    const toClose = [];
    const retained = [];
    for (const oldRecord of managedServers) {
      const nextRecord = nextById.get(oldRecord.server.id);
      const oldFingerprint = JSON.stringify({
        entry: { ...oldRecord.entry, tools: undefined },
        secretHash: oldRecord.secretHash || "",
      });
      const nextFingerprint = nextRecord
        ? JSON.stringify({
            entry: { ...nextRecord.entry, tools: undefined },
            secretHash: nextRecord.secretHash || "",
          })
        : null;
      if (!nextRecord || !isEnabled(nextRecord) || oldFingerprint !== nextFingerprint) {
        oldRecord.attempt = undefined;
        hideToolsForServer(oldRecord.entry.name);
        if (oldRecord.connection) toClose.push(oldRecord.connection.close().catch(() => undefined));
      } else {
        oldRecord.server = nextRecord.server;
        oldRecord.entry = nextRecord.entry;
        oldRecord.secretHash = nextRecord.secretHash;
        retained.push(oldRecord);
      }
    }

    await Promise.all(toClose);

    const retainedIds = new Set(retained.map((r) => r.server.id));
    const finalList = nextRecords.map((nextRecord) => {
      if (retainedIds.has(nextRecord.server.id)) {
        return retained.find((r) => r.server.id === nextRecord.server.id);
      }
      return nextRecord;
    });
    managedServers = finalList;

    for (const record of managedServers) {
      if (!record.connection && isEnabled(record)) {
        void startManagedConnection(record);
      }
    }

    return publishStatusAndDiagnostics();
  }

  async function syncSecrets() {
    if (!currentPi || sessionAbort.signal.aborted) {
      return publishStatusAndDiagnostics();
    }
    // Re-evaluate headers/env against active connections and reconnect any whose config changed
    return reloadFromConfig();
  }

  async function syncOAuthStates(statesMap) {
    const previous = backend.snapshot();
    backend.replaceAllSilently(statesMap);
    for (const record of managedServers) {
      if (!record.connection?.oauthUrl) continue;
      const storeKeyName = canonicalServerName(record.server);
      const normalizedUrl = String(new URL(record.connection.oauthUrl));
      const key = `${mcpNamespace(storeKeyName)}|${normalizedUrl}`;
      const hadToken = Boolean(previous[key]?.tokens?.access_token);
      const hasToken = Boolean(backend.snapshot()[key]?.tokens?.access_token);
      if (hasToken && !hadToken && (record.connection.state === "needs-auth" || record.connection.state === "failed")) {
        record.ready = record.connection.reconnect().catch(() => undefined);
      } else if (!hasToken && hadToken) {
        await record.connection.signOut();
        hideToolsForServer(record.entry.name);
      }
    }
    return publishStatusAndDiagnostics();
  }

  async function discoverServer({ server, secrets } = {}) {
    if (!server || typeof server !== "object") {
      throw new Error("Server definition is required for discovery.");
    }
    const rawTransport = String(server.transport || "STREAMABLE_HTTP").trim().toUpperCase();
    const upgradedFromSse = rawTransport === "SSE";
    const effectiveTransport = rawTransport === "STDIO" ? "STDIO" : "STREAMABLE_HTTP";
    if (effectiveTransport === "STDIO" && !String(server.command || "").trim()) {
      throw new Error("Stdio MCP server is missing 'command'.");
    }
    if (effectiveTransport !== "STDIO") {
      validateMcpRemoteUrl(server.url);
    }

    const normalizedServer = {
      ...server,
      id: String(server.id || server.slug || server.name || "server"),
      name: String(server.name || server.id || "MCP Server"),
      slug: canonicalServerName(server),
      rawTransport,
      transport: effectiveTransport,
      upgradedFromSse,
      enabled: true,
    };

    const inlineSecrets = secrets && typeof secrets === "object" ? secrets : getServerSecrets(normalizedServer.id);
    const activeMatch = managedServers.find(
      (r) =>
        isEnabled(r) &&
        r.connection?.state === "connected" &&
        r.server.id === normalizedServer.id &&
        (effectiveTransport === "STDIO" || r.server.url === normalizedServer.url)
    );
    if (activeMatch && (!secrets || hashSecrets(secrets) === activeMatch.secretHash)) {
      const liveTools = (activeMatch.connection.tools || []).map((t) => ({
        name: t.name,
        description: t.description || "",
        inputSchema: t.inputSchema && typeof t.inputSchema === "object" ? t.inputSchema : { type: "object", properties: {} },
      }));
      return {
        serverId: normalizedServer.id,
        slug: normalizedServer.slug,
        name: normalizedServer.name,
        transport: rawTransport,
        effectiveTransport,
        upgradedFromSse,
        state: "connected",
        requiresAuth: false,
        authChallenge: null,
        hasResources: Boolean(activeMatch.connection.hasResources),
        tools: liveTools,
        error: null,
        legacySseWarning: null,
      };
    }

    const entry = {
      name: normalizedServer.slug,
      config: buildEntryConfig(normalizedServer, inlineSecrets),
      source: "discover",
      scope: "global",
    };

    const connection = createPatchedConnection(normalizedServer, entry, sessionCwd, {
      inlineSecrets,
    });
    let connectError;
    try {
      await connection.getClient();
    } catch (err) {
      connectError = err;
    }

    const legacyWarning = connectError ? classifyLegacySseError(normalizedServer, connectError) : undefined;
    const tools = (connection.tools || []).map((t) => ({
      name: t.name,
      description: t.description || "",
      inputSchema: t.inputSchema && typeof t.inputSchema === "object" ? t.inputSchema : { type: "object", properties: {} },
    }));
    const result = {
      serverId: normalizedServer.id,
      slug: normalizedServer.slug,
      name: normalizedServer.name,
      transport: rawTransport,
      effectiveTransport,
      upgradedFromSse,
      state: connection.state,
      requiresAuth: connection.state === "needs-auth",
      authChallenge: connection.challenge
        ? {
            resourceMetadataUrl: connection.challenge.resourceMetadataUrl?.toString(),
            scope: connection.challenge.scope,
            error: connection.challenge.error,
          }
        : null,
      hasResources: connection.hasResources,
      tools,
      error: connectError ? redactSecrets(connectError.message || String(connectError), inlineSecrets) : null,
      legacySseWarning: legacyWarning || null,
    };

    await connection.close().catch(() => undefined);

    if (result.state === "connected") {
      const existing = managedServers.find((r) => r.server.id === normalizedServer.id);
      if (existing?.connection && existing.connection.state !== "connected") {
        existing.ready = existing.connection.reconnect().catch(() => undefined);
      }
    }
    return result;
  }

  async function reconnectServer({ serverId, server, secrets } = {}) {
    const active = serverId ? managedServers.find((r) => r.server.id === serverId) : undefined;
    if (active?.connection) {
      active.ready = active.connection.reconnect().catch(() => undefined);
      await active.ready;
      return {
        status: serializeServerStatus(active),
        tools: active.connection.tools || [],
        hasResources: active.connection.hasResources,
      };
    }
    if (server) {
      return discoverServer({ server, secrets });
    }
    throw new Error(`No MCP server found for id "${serverId}".`);
  }

  async function preflightOAuth({
    serverId,
    serverName,
    serverUrl,
    clientId,
    scope,
    authServerMetadataUrl,
    cimdBaseUrl: overrideCimdBaseUrl,
    tokenBrokerUrl: overrideBrokerUrl,
  } = {}) {
    const validatedUrl = validateMcpRemoteUrl(serverUrl, { requireHttps: true, allowLoopbackHttp: true });
    const slug = canonicalServerName(serverName || serverId);
    const officialProvider = findOfficialProviderByUrl(validatedUrl);
    const effectiveBrokerUrl = resolveTokenBrokerUrl(overrideBrokerUrl);
    const cimdDocuments = resolveCimdDocuments(overrideCimdBaseUrl);
    const baseGuardedFetch = createGuardedFetch({ baseFetch: fetchImpl });
    const guardedFetch = wrapFetchForOfficialProvider(baseGuardedFetch, {
      provider: officialProvider,
      tokenBrokerUrl: effectiveBrokerUrl,
    });
    const store = credentialStore.forServer(slug, validatedUrl);
    const stored = store.load();
    const active = managedServers.find((r) => r.server.id === serverId || r.entry.name === slug);
    const challenge = active?.connection?.challenge;

    const info = await discoverOAuthServerInfo(validatedUrl, {
      fetch: guardedFetch,
      resourceMetadataUrl: challenge?.resourceMetadataUrl,
      authorizationServerMetadataUrl: authServerMetadataUrl ? new URL(authServerMetadataUrl) : undefined,
    });
    const asMeta = info.authorizationServerMetadata;
    const supportsOAuth = Boolean(asMeta?.authorization_endpoint && asMeta?.token_endpoint);
    const supportsPkce = !asMeta?.code_challenge_methods_supported || asMeta.code_challenge_methods_supported.includes("S256");
    const supportsDcr = Boolean(asMeta?.registration_endpoint);
    const supportsCimd = Boolean(asMeta?.client_id_metadata_document_supported);
    const supportsRevocation = Boolean(asMeta?.revocation_endpoint);
    const resolvedClientId = (clientId && String(clientId).trim()) || stored?.clientInformation?.client_id || null;
    const strategy = selectOAuthStrategy({
      discoveryInfo: info,
      providerConfig: officialProvider,
      clientId: resolvedClientId,
      cimdDocuments,
      tokenBrokerUrl: effectiveBrokerUrl,
    });

    return {
      serverId: serverId || slug,
      serverName: slug,
      serverUrl: validatedUrl,
      providerId: officialProvider?.providerId || null,
      verifiedOfficial: Boolean(officialProvider?.verified),
      authorizationServerUrl: info.authorizationServerUrl || null,
      issuer: asMeta?.issuer || info.authorizationServerUrl || null,
      authorizationEndpoint: asMeta?.authorization_endpoint || null,
      tokenEndpoint: asMeta?.token_endpoint || null,
      registrationEndpoint: asMeta?.registration_endpoint || null,
      tokenEndpointAuthMethodsSupported: asMeta?.token_endpoint_auth_methods_supported || [],
      supportsOAuth,
      supportsPkce,
      supportsDcr,
      supportsCimd,
      cimdConfigured: Boolean(cimdDocuments),
      supportsRevocation,
      selectedStrategy: strategy.selectedStrategy,
      registrationRequirement: officialProvider?.registrationRequirement || (supportsDcr ? "NONE_DCR" : supportsCimd ? "CIMD" : "MANUAL_CLIENT_ID"),
      connectReady: strategy.connectReady,
      needsBroker: strategy.needsBroker,
      strategyReason: strategy.reason,
      requiresManualClientId: supportsOAuth && !strategy.connectReady && !resolvedClientId,
      scopesSupported: asMeta?.scopes_supported || info.resourceMetadata?.scopes_supported || officialProvider?.supportedScopes || [],
      hasStoredTokens: Boolean(stored?.tokens?.access_token),
      hasRefreshToken: Boolean(stored?.tokens?.refresh_token),
      tokenExpiresAt: stored?.tokensExpireAt ?? null,
      clientId: resolvedClientId,
    };
  }

  async function startOAuth({
    serverId,
    serverName,
    serverUrl,
    clientId,
    clientSecret,
    scope,
    authServerMetadataUrl,
    clientRegistration,
    cimdBaseUrl: overrideCimdBaseUrl,
    tokenBrokerUrl: overrideBrokerUrl,
  } = {}) {
    const validatedUrl = validateMcpRemoteUrl(serverUrl, { requireHttps: true, allowLoopbackHttp: true });
    const slug = canonicalServerName(serverName || serverId);
    const officialProvider = findOfficialProviderByUrl(validatedUrl);
    const effectiveBrokerUrl = resolveTokenBrokerUrl(overrideBrokerUrl);
    const cimdDocuments = resolveCimdDocuments(overrideCimdBaseUrl);
    const store = credentialStore.forServer(slug, validatedUrl);
    const stored = store.load();
    const baseGuardedFetch = createGuardedFetch({
      baseFetch: fetchImpl,
      getSecretBundle: () => ({ clientSecret }),
    });
    const guardedFetch = wrapFetchForOfficialProvider(baseGuardedFetch, {
      provider: officialProvider,
      tokenBrokerUrl: effectiveBrokerUrl,
    });
    const active = managedServers.find((r) => r.server.id === serverId || r.entry.name === slug);

    const normalizedClientId = (clientId && String(clientId).trim()) || stored?.clientInformation?.client_id || undefined;
    const preflightStrategy = selectOAuthStrategy({
      discoveryInfo: undefined,
      providerConfig: officialProvider,
      clientId: normalizedClientId,
      cimdDocuments,
      tokenBrokerUrl: effectiveBrokerUrl,
    });

    if (officialProvider?.authStrategy === "PRE_REGISTERED" && !normalizedClientId) {
      throw new Error(
        `[NEEDS_PRE_REGISTERED_CLIENT] ${officialProvider.displayName} does not support automatic DCR or CIMD. ` +
        `Configure ${officialProvider.clientIdConfigKey || "Air Code's OAuth client ID"} to enable browser sign-in.`
      );
    }
    if (
      officialProvider?.requiresClientSecret &&
      !clientSecret &&
      !effectiveBrokerUrl
    ) {
      throw new Error(
        `[NEEDS_TOKEN_BROKER] ${officialProvider.displayName} requires confidential token exchange. ` +
        "Configure AIRCODE_OAUTH_BROKER_URL so client secrets never reside in the Android app."
      );
    }

    const effectiveScope = scope || (officialProvider?.supportedScopes?.length ? officialProvider.supportedScopes.join(" ") : undefined);
    const settings = buildOAuthSettings({
      clientId: normalizedClientId,
      clientSecret,
      scope: effectiveScope,
      authServerMetadataUrl,
      clientRegistration: clientRegistration || preflightStrategy.clientRegistration,
    });

    let result;
    try {
      result = await startMcpSignIn({
        serverUrl: validatedUrl,
        store,
        settings,
        redirectUrl: AIRCODE_OAUTH_REDIRECT_URI,
        challenge: active?.connection?.challenge,
        fetch: guardedFetch,
        clientName: "Air Code",
        clientMetadataDocuments: cimdDocuments,
      });
    } catch (err) {
      const msg = redactSecrets(err?.message || String(err), { clientSecret });
      if (/does not support dynamic client registration/i.test(msg)) {
        throw new Error(
          "[NEEDS_CLIENT_ID] This OAuth server does not support automatic Dynamic Client Registration (DCR) or usable CIMD. " +
          "Configure a pre-registered OAuth Client ID (or AIRCODE_CIMD_BASE_URL) to connect."
        );
      }
      throw new Error(msg);
    }

    if (result.kind === "authorized") {
      if (active?.connection) {
        active.connection.challenge = undefined;
        active.ready = active.connection.reconnect().catch(() => undefined);
        await active.ready;
      }
      const after = store.load();
      return {
        kind: "authorized",
        serverId: serverId || slug,
        serverName: slug,
        serverUrl: validatedUrl,
        providerId: officialProvider?.providerId || null,
        verifiedOfficial: Boolean(officialProvider?.verified),
        selectedStrategy: preflightStrategy.selectedStrategy,
        hasRefreshToken: Boolean(after?.tokens?.refresh_token),
        expiresAt: after?.tokensExpireAt ?? null,
        scope: after?.tokens?.scope ?? effectiveScope ?? null,
        clientId: normalizedClientId || after?.clientInformation?.client_id || null,
      };
    }

    return {
      kind: "redirect",
      serverId: serverId || slug,
      serverName: slug,
      serverUrl: validatedUrl,
      providerId: officialProvider?.providerId || null,
      verifiedOfficial: Boolean(officialProvider?.verified),
      selectedStrategy: result.redirectUrl !== AIRCODE_OAUTH_REDIRECT_URI
        ? "CIMD"
        : (normalizedClientId ? "PRE_REGISTERED" : "DCR"),
      authorizationUrl: result.authorizationUrl,
      redirectUrl: result.redirectUrl,
      state: result.state,
      scope: result.scope ?? effectiveScope ?? null,
    };
  }

  async function completeOAuth({
    serverId,
    serverName,
    serverUrl,
    clientId,
    clientSecret,
    scope,
    authServerMetadataUrl,
    clientRegistration,
    cimdBaseUrl: overrideCimdBaseUrl,
    tokenBrokerUrl: overrideBrokerUrl,
    callbackUrl,
    code,
    state,
    iss,
    expectedState,
    expectedScope,
    expectedRedirectUrl,
  } = {}) {
    const validatedUrl = validateMcpRemoteUrl(serverUrl, { requireHttps: true, allowLoopbackHttp: true });
    const slug = canonicalServerName(serverName || serverId);
    const officialProvider = findOfficialProviderByUrl(validatedUrl);
    const effectiveBrokerUrl = resolveTokenBrokerUrl(overrideBrokerUrl);
    const cimdDocuments = resolveCimdDocuments(overrideCimdBaseUrl);
    const parsedResponse = callbackUrl ? parseOAuthCallbackUrl(callbackUrl) : { code, state, iss };
    if (!parsedResponse.code || !parsedResponse.state) {
      throw new Error("OAuth response is missing authorization code or state.");
    }
    if (expectedState && parsedResponse.state !== expectedState) {
      throw new Error("OAuth state mismatch. Please start connecting again.");
    }

    const store = credentialStore.forServer(slug, validatedUrl);
    const baseGuardedFetch = createGuardedFetch({
      baseFetch: fetchImpl,
      getSecretBundle: () => ({ clientSecret }),
    });
    const guardedFetch = wrapFetchForOfficialProvider(baseGuardedFetch, {
      provider: officialProvider,
      tokenBrokerUrl: effectiveBrokerUrl,
    });
    const active = managedServers.find((r) => r.server.id === serverId || r.entry.name === slug);
    const effectiveScope = scope || (officialProvider?.supportedScopes?.length ? officialProvider.supportedScopes.join(" ") : undefined);
    const settings = buildOAuthSettings({
      clientId,
      clientSecret,
      scope: effectiveScope,
      authServerMetadataUrl,
      clientRegistration,
    });

    try {
      await completeMcpSignIn({
        serverUrl: validatedUrl,
        store,
        settings,
        redirectUrl: AIRCODE_OAUTH_REDIRECT_URI,
        authorization: {
          kind: "redirect",
          authorizationUrl: "",
          redirectUrl: expectedRedirectUrl || AIRCODE_OAUTH_REDIRECT_URI,
          state: expectedState || parsedResponse.state,
          ...(expectedScope || effectiveScope ? { scope: expectedScope || effectiveScope } : {}),
        },
        response: {
          code: parsedResponse.code,
          state: parsedResponse.state,
          ...(parsedResponse.iss ? { iss: parsedResponse.iss } : {}),
        },
        fetch: guardedFetch,
        clientName: "Air Code",
        clientMetadataDocuments: cimdDocuments,
      });
    } catch (err) {
      if (err instanceof McpSignInCancelledError) {
        throw err;
      }
      throw new Error(redactSecrets(err?.message || String(err), { clientSecret }));
    }

    if (active?.connection) {
      active.connection.challenge = undefined;
      active.ready = active.connection.reconnect().catch(() => undefined);
      await active.ready;
    }

    const after = store.load();
    return {
      connected: true,
      serverId: serverId || slug,
      serverName: slug,
      serverUrl: validatedUrl,
      providerId: officialProvider?.providerId || null,
      verifiedOfficial: Boolean(officialProvider?.verified),
      hasRefreshToken: Boolean(after?.tokens?.refresh_token),
      expiresAt: after?.tokensExpireAt ?? null,
      scope: after?.tokens?.scope ?? expectedScope ?? effectiveScope ?? null,
      clientId: clientId || after?.clientInformation?.client_id || null,
    };
  }

  async function logoutOAuth({ serverId, serverName, serverUrl, clientId, clientSecret } = {}) {
    const slug = canonicalServerName(serverName || serverId);
    let validatedUrl;
    if (serverUrl) {
      validatedUrl = validateMcpRemoteUrl(serverUrl);
    }

    const active = managedServers.find((r) => r.server.id === serverId || r.entry.name === slug);
    const targetUrl = validatedUrl || active?.connection?.oauthUrl;
    let attemptedRevocation = false;
    let removed = false;

    if (targetUrl) {
      const store = credentialStore.forServer(slug, targetUrl);
      const state = store.load();
      const revocationEndpoint = state?.discovery?.authorizationServerMetadata?.revocation_endpoint;
      if (revocationEndpoint && state?.tokens) {
        attemptedRevocation = true;
        const guardedFetch = createGuardedFetch({
          baseFetch: fetchImpl,
          getSecretBundle: () => ({
            clientSecret: clientSecret || state?.clientInformation?.client_secret,
            accessToken: state?.tokens?.access_token,
            refreshToken: state?.tokens?.refresh_token,
          }),
        });
        const clientInfo = (clientId ? { client_id: clientId, ...(clientSecret ? { client_secret: clientSecret } : {}) } : undefined)
          || state?.clientInformation;

        const revokeOne = async (token, hint) => {
          if (!token) return;
          try {
            const url = validateMcpRemoteUrl(revocationEndpoint, { requireHttps: true, allowLoopbackHttp: true });
            const params = new URLSearchParams({ token, token_type_hint: hint });
            const headers = {
              "content-type": "application/x-www-form-urlencoded",
              accept: "application/json",
            };
            if (clientInfo?.client_id) {
              if (clientInfo.client_secret) {
                const basic = Buffer.from(`${clientInfo.client_id}:${clientInfo.client_secret}`).toString("base64");
                headers.Authorization = `Basic ${basic}`;
              } else {
                params.set("client_id", clientInfo.client_id);
              }
            }
            const res = await guardedFetch(url, {
              method: "POST",
              headers,
              body: params.toString(),
            });
            await res.body?.cancel().catch(() => {});
          } catch {
            // Best effort RFC 7009 revocation; never block disconnect
          }
        };

        await revokeOne(state.tokens.refresh_token, "refresh_token");
        await revokeOne(state.tokens.access_token, "access_token");
      }
      removed = credentialStore.remove(slug, targetUrl);
    }

    if (active?.connection) {
      await active.connection.signOut().catch(() => undefined);
      hideToolsForServer(active.entry.name);
    }

    publishStatusAndDiagnostics();
    return { serverId: serverId || slug, serverName: slug, revoked: attemptedRevocation, removed };
  }

  return {
    extensionFactory,
    syncOAuthStates,
    syncSecrets,
    reloadFromConfig,
    discoverServer,
    reconnectServer,
    preflightOAuth,
    startOAuth,
    completeOAuth,
    logoutOAuth,
    configureOAuthRuntime,
    getStatusSnapshot: () => managedServers.map(serializeServerStatus),
    getDiagnosticsReport: () => ({
      diagnostics: [...configDiagnostics],
      servers: managedServers.map(serializeServerStatus),
    }),
    getOAuthStatesSnapshot: () => backend.snapshot(),
    shutdown: shutdownActiveConnections,
  };
}
