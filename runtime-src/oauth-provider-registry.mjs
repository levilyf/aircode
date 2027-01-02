/**
 * Air Code Central Official MCP Provider Registry & OAuth Strategy Selector
 *
 * Keeps provider-specific metadata and cryptographic/allowlist verification strictly
 * separate from the universal Pi 1.12.0 MCP OAuth engine.
 */
import { existsSync, readFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const MODULE_DIR = path.dirname(fileURLToPath(import.meta.url));
const PROVIDERS_JSON_PATH = path.join(MODULE_DIR, "official-mcp-providers.json");

export const DEFAULT_OAUTH_REDIRECT_URI = "aircode://oauth/callback";

let cachedRegistry = null;

export function loadOfficialProviders({ reload = false } = {}) {
  if (cachedRegistry && !reload) {
    return cachedRegistry;
  }
  if (!existsSync(PROVIDERS_JSON_PATH)) {
    throw new Error(`Missing official MCP provider registry at ${PROVIDERS_JSON_PATH}`);
  }
  const parsed = JSON.parse(readFileSync(PROVIDERS_JSON_PATH, "utf8"));
  const providers = Array.isArray(parsed?.providers) ? parsed.providers : [];
  cachedRegistry = providers
    .filter((entry) => entry && typeof entry === "object" && entry.providerId && entry.officialEndpoint)
    .map((entry) => Object.freeze({ ...entry }));
  return cachedRegistry;
}

function normalizePathPrefix(pathname) {
  const clean = String(pathname || "/").trim();
  if (!clean || clean === "/") return "/";
  return clean.endsWith("/") ? clean.slice(0, -1) : clean;
}

/**
 * Verifies an endpoint URL against the strict official allowlist.
 * Never trusts display name, slug, icon, or HTTP endpoints.
 */
export function verifyOfficialEndpoint(rawUrl, providers = loadOfficialProviders()) {
  if (!rawUrl || typeof rawUrl !== "string") {
    return { verified: false, reason: "missing_url", provider: null };
  }
  let parsed;
  try {
    parsed = new URL(rawUrl.trim());
  } catch {
    return { verified: false, reason: "invalid_url", provider: null };
  }
  if (parsed.protocol !== "https:") {
    return { verified: false, reason: "insecure_scheme", provider: null };
  }
  if (parsed.username || parsed.password) {
    return { verified: false, reason: "embedded_credentials", provider: null };
  }
  const host = parsed.hostname.toLowerCase();
  const pathWithSlash = parsed.pathname.endsWith("/") ? parsed.pathname : `${parsed.pathname}/`;

  for (const provider of providers) {
    if (!provider.verified) continue;
    let official;
    try {
      official = new URL(provider.officialEndpoint);
    } catch {
      continue;
    }
    const expectedHost = (provider.verifiedDomain || official.hostname).toLowerCase();
    const expectedPrefix = normalizePathPrefix(provider.verifiedPathPrefix || official.pathname);
    const prefixWithSlash = expectedPrefix === "/" ? "/" : `${expectedPrefix}/`;

    if (host === expectedHost && (pathWithSlash === prefixWithSlash || pathWithSlash.startsWith(prefixWithSlash))) {
      return { verified: true, reason: "allowlist_match", provider };
    }
  }
  return { verified: false, reason: "unlisted_endpoint", provider: null };
}

export function findOfficialProviderByUrl(rawUrl, providers = loadOfficialProviders()) {
  return verifyOfficialEndpoint(rawUrl, providers).provider;
}

export function findOfficialProviderById(providerId, providers = loadOfficialProviders()) {
  const target = String(providerId || "").trim().toLowerCase();
  if (!target) return null;
  return providers.find((p) => String(p.providerId).toLowerCase() === target) || null;
}

/**
 * Validates and normalizes an HTTPS Client ID Metadata Documents base URL for Pi 1.12.0.
 * Pi requires an `https:` URL with a non-root path and no trailing slash, e.g.
 * `https://levilyf.github.io/aircode/oauth`.
 */
export function normalizeCimdBaseUrl(rawBaseUrl) {
  const trimmed = String(rawBaseUrl || "").trim();
  if (!trimmed) return null;
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }
  if (parsed.protocol !== "https:") return null;
  if (parsed.username || parsed.password || parsed.search || parsed.hash) return null;
  const cleanPath = parsed.pathname.replace(/\/+$/, "");
  if (!cleanPath || cleanPath === "/") return null;
  return `${parsed.origin}${cleanPath}`;
}

/**
 * Builds the `ClientMetadataDocuments` adapter expected by `@earendil-works/pi-mcp/oauth`.
 */
export function createClientMetadataDocuments(rawBaseUrl, allowedRedirectUris = [DEFAULT_OAUTH_REDIRECT_URI]) {
  const baseUrl = normalizeCimdBaseUrl(rawBaseUrl);
  if (!baseUrl) return undefined;
  const normalizedRedirects = new Set(
    allowedRedirectUris
      .filter((u) => typeof u === "string" && u.trim())
      .map((u) => u.trim())
  );
  return {
    baseUrl,
    listsRedirectUrl(redirectUrl) {
      return normalizedRedirects.has(String(redirectUrl || "").trim());
    },
  };
}

/**
 * Selects the appropriate OAuth strategy for a server from discovered AS metadata +
 * verified official provider config + available public client ID / CIMD document config.
 */
export function selectOAuthStrategy({
  discoveryInfo,
  providerConfig,
  clientId,
  cimdDocuments,
  tokenBrokerUrl,
} = {}) {
  const asMeta = discoveryInfo?.authorizationServerMetadata;
  const resolvedClientId = typeof clientId === "string" && clientId.trim() ? clientId.trim() : null;
  const supportsDcr = Boolean(asMeta?.registration_endpoint);
  const authMethods = Array.isArray(asMeta?.token_endpoint_auth_methods_supported)
    ? asMeta.token_endpoint_auth_methods_supported
    : [];
  const serverSupportsCimd = Boolean(asMeta?.client_id_metadata_document_supported);
  const canUseCimd = serverSupportsCimd &&
    authMethods.includes("none") &&
    Boolean(cimdDocuments?.listsRedirectUrl(DEFAULT_OAUTH_REDIRECT_URI));
  const requiresSecret = Boolean(providerConfig?.requiresClientSecret);
  const hasBroker = Boolean(validateTokenBrokerUrl(tokenBrokerUrl));

  // 1. Pre-registered client ID always wins when supplied (e.g. GitHub, Slack, Google Drive).
  if (resolvedClientId) {
    return {
      selectedStrategy: "PRE_REGISTERED",
      clientRegistration: undefined,
      connectReady: !requiresSecret || hasBroker,
      needsBroker: requiresSecret && !hasBroker,
      reason: requiresSecret && !hasBroker
        ? "A confidential OAuth token-exchange broker URL is required because client secrets are never embedded in the APK."
        : "Using pre-registered public OAuth client ID.",
    };
  }

  // 2. Provider explicitly requires a pre-registered app (never try unauthenticated DCR on GitHub/Slack/Google).
  if (providerConfig?.authStrategy === "PRE_REGISTERED") {
    return {
      selectedStrategy: "REGISTRATION_REQUIRED",
      clientRegistration: undefined,
      connectReady: false,
      needsBroker: requiresSecret && !hasBroker,
      reason: providerConfig.setupNotes ||
        `This provider requires Air Code's pre-registered OAuth client (${providerConfig.clientIdConfigKey || "client ID"}).`,
    };
  }

  // 3. Prefer CIMD when AS supports it for public clients AND Air Code's CIMD base URL is configured.
  if (canUseCimd) {
    return {
      selectedStrategy: "CIMD",
      clientRegistration: "cimd",
      connectReady: true,
      needsBroker: false,
      reason: "Authorization server supports Client ID Metadata Documents (CIMD) for public clients.",
    };
  }

  // 4. Automatic RFC 7591 Dynamic Client Registration (DCR).
  if (supportsDcr) {
    return {
      selectedStrategy: "DCR",
      clientRegistration: "auto",
      connectReady: true,
      needsBroker: false,
      reason: "Authorization server supports RFC 7591 Dynamic Client Registration (DCR).",
    };
  }

  // 5. Fallback: server supports OAuth endpoints but neither DCR nor usable CIMD is available.
  if (asMeta?.authorization_endpoint && asMeta?.token_endpoint) {
    return {
      selectedStrategy: "REGISTRATION_REQUIRED",
      clientRegistration: undefined,
      connectReady: false,
      needsBroker: false,
      reason: serverSupportsCimd
        ? "Authorization server supports CIMD, but AIRCODE_CIMD_BASE_URL is not configured."
        : "Authorization server does not support DCR or CIMD; a pre-registered OAuth Client ID is required.",
    };
  }

  return {
    selectedStrategy: "UNKNOWN",
    clientRegistration: "auto",
    connectReady: false,
    needsBroker: false,
    reason: "Could not discover OAuth authorization server metadata.",
  };
}

/**
 * Validates an optional confidential OAuth token-exchange broker URL (HTTPS only; loopback allowed for tests).
 */
export function validateTokenBrokerUrl(rawUrl) {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed) return null;
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }
  const host = parsed.hostname.toLowerCase().replace(/^\[|\]$/g, "");
  const isLoopback = host === "localhost" || host === "127.0.0.1" || host === "::1";
  if (parsed.protocol !== "https:" && !(parsed.protocol === "http:" && isLoopback)) {
    return null;
  }
  if (parsed.username || parsed.password) return null;
  return parsed.toString();
}

/**
 * Builds standard RFC 8414 Authorization Server Metadata JSON for verified official providers
 * whose authorization servers omit `/.well-known/oauth-authorization-server` (e.g. GitHub).
 * Returns null unless the provider has explicit verified endpoints.
 */
export function buildVerifiedStaticAsMetadata(provider) {
  if (!provider?.verified || !provider.issuer || !provider.authorizationEndpoint || !provider.tokenEndpoint) {
    return null;
  }
  return {
    issuer: provider.issuer,
    authorization_endpoint: provider.authorizationEndpoint,
    token_endpoint: provider.tokenEndpoint,
    ...(provider.revocationEndpoint ? { revocation_endpoint: provider.revocationEndpoint } : {}),
    response_types_supported: ["code"],
    grant_types_supported: ["authorization_code", "refresh_token"],
    ...(provider.supportsPkce ? { code_challenge_methods_supported: ["S256"] } : {}),
    token_endpoint_auth_methods_supported: provider.requiresClientSecret ? ["client_secret_post", "none"] : ["none"],
    ...(Array.isArray(provider.supportedScopes) && provider.supportedScopes.length > 0
      ? { scopes_supported: [...provider.supportedScopes] }
      : {}),
  };
}

/**
 * Checks whether a URL is an OAuth discovery URL for a verified provider's issuer.
 */
export function matchesVerifiedDiscoveryFallback(requestUrl, provider) {
  const metadata = buildVerifiedStaticAsMetadata(provider);
  if (!metadata) return null;
  let req;
  let issuer;
  try {
    req = new URL(String(requestUrl));
    issuer = new URL(provider.issuer);
  } catch {
    return null;
  }
  if (req.origin !== issuer.origin) return null;
  const isWellKnown =
    req.pathname.startsWith("/.well-known/oauth-authorization-server") ||
    req.pathname.startsWith("/.well-known/openid-configuration") ||
    req.pathname.endsWith("/.well-known/openid-configuration");
  return isWellKnown ? metadata : null;
}

/**
 * Wraps a fetch implementation so:
 * 1. If a verified official provider (e.g. GitHub) returns 404 for RFC 8414 discovery,
 *    the verified static metadata from `official-mcp-providers.json` is returned directly to Pi.
 * 2. If `tokenBrokerUrl` is explicitly configured and Pi posts an OAuth token request
 *    to that verified provider's exact `tokenEndpoint`, the request is relayed over HTTPS
 *    to the broker so no private `client_secret` ever resides inside the Android APK.
 */
export function wrapFetchForOfficialProvider(baseFetch, { provider, tokenBrokerUrl } = {}) {
  const validatedBroker = validateTokenBrokerUrl(tokenBrokerUrl);
  const expectedTokenEndpoint = provider?.tokenEndpoint ? String(new URL(provider.tokenEndpoint)) : null;

  return async function providerAwareFetch(input, init = {}) {
    const rawUrl = typeof input === "string" || input instanceof URL ? String(input) : input?.url;
    const method = String(init?.method ?? (input instanceof Request ? input.method : "GET")).toUpperCase();

    // Optional HTTPS token-exchange broker relay for confidential providers (no client_secret in APK)
    if (
      validatedBroker &&
      provider?.verified &&
      expectedTokenEndpoint &&
      method === "POST" &&
      rawUrl &&
      (() => {
        try {
          return String(new URL(rawUrl)) === expectedTokenEndpoint;
        } catch {
          return false;
        }
      })()
    ) {
      let bodyText = "";
      if (typeof init?.body === "string") {
        bodyText = init.body;
      } else if (init?.body instanceof URLSearchParams) {
        bodyText = init.body.toString();
      }
      return baseFetch(validatedBroker, {
        method: "POST",
        headers: {
          "content-type": "application/json",
          accept: "application/json",
        },
        body: JSON.stringify({
          providerId: provider.providerId,
          tokenEndpoint: expectedTokenEndpoint,
          formBody: bodyText,
        }),
        signal: init?.signal,
      });
    }

    const response = await baseFetch(input, init);
    if (response.status === 404 && provider?.verified && rawUrl) {
      const fallback = matchesVerifiedDiscoveryFallback(rawUrl, provider);
      if (fallback) {
        await response.body?.cancel().catch(() => {});
        return new Response(JSON.stringify(fallback), {
          status: 200,
          headers: { "content-type": "application/json" },
        });
      }
    }
    return response;
  };
}
