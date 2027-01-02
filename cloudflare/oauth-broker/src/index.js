/**
 * AirCode OAuth token broker for Cloudflare Workers.
 *
 * The Android app sends Pi's token-endpoint form body to this worker.
 * Provider client secrets are added only on the server and never returned.
 */
const PROVIDERS = {
  github: {
    endpoint: "https://github.com/login/oauth/access_token",
    clientIdEnv: "GITHUB_CLIENT_ID",
    secretEnv: "GITHUB_CLIENT_SECRET",
  },
  slack: {
    endpoint: "https://slack.com/api/oauth.v2.access",
    clientIdEnv: "SLACK_CLIENT_ID",
    secretEnv: "SLACK_CLIENT_SECRET",
  },
};

const MAX_BODY_BYTES = 32 * 1024;
const ALLOWED_REDIRECTS = new Set(["aircode://oauth/callback"]);

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...extraHeaders },
  });
}

function constantTimeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") {
      return json({ service: "aircode-oauth-broker", ok: true });
    }
    if (request.method !== "POST" || (url.pathname !== "/" && url.pathname !== "/oauth/token")) {
      return json({ error: "not_found" }, 404);
    }
    const declaredLength = Number(request.headers.get("content-length") || 0);
    if (declaredLength > MAX_BODY_BYTES) return json({ error: "request_too_large" }, 413);

    let payload;
    try {
      payload = await request.json();
    } catch {
      return json({ error: "invalid_json" }, 400);
    }
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
      return json({ error: "invalid_request" }, 400);
    }

    const providerId = String(payload.providerId || "").toLowerCase();
    const provider = PROVIDERS[providerId];
    if (!provider) return json({ error: "unsupported_provider" }, 400);
    if (payload.tokenEndpoint !== provider.endpoint) return json({ error: "token_endpoint_mismatch" }, 400);
    if (typeof payload.formBody !== "string" || payload.formBody.length > MAX_BODY_BYTES) {
      return json({ error: "invalid_form_body" }, 400);
    }

    const clientId = env[provider.clientIdEnv];
    const clientSecret = env[provider.secretEnv];
    if (!clientId || !clientSecret) return json({ error: "provider_not_configured" }, 503);

    const form = new URLSearchParams(payload.formBody);
    if (!constantTimeEqual(form.get("client_id") || "", clientId)) {
      return json({ error: "client_id_mismatch" }, 401);
    }
    const grantType = form.get("grant_type");
    if (!["authorization_code", "refresh_token"].includes(grantType || "")) {
      return json({ error: "unsupported_grant_type" }, 400);
    }
    const redirectUri = form.get("redirect_uri");
    if (redirectUri && !ALLOWED_REDIRECTS.has(redirectUri)) {
      return json({ error: "redirect_uri_not_allowed" }, 400);
    }
    if (providerId === "github" && grantType === "authorization_code" && !form.get("code")) {
      return json({ error: "missing_authorization_code" }, 400);
    }
    if (grantType === "refresh_token" && !form.get("refresh_token")) {
      return json({ error: "missing_refresh_token" }, 400);
    }

    // Never accept a client-supplied secret; replace it with the server-side secret.
    form.delete("client_secret");
    form.set("client_id", clientId);
    form.set("client_secret", clientSecret);

    let upstream;
    try {
      upstream = await fetch(provider.endpoint, {
        method: "POST",
        headers: {
          "content-type": "application/x-www-form-urlencoded",
          "accept": "application/json",
        },
        body: form.toString(),
        redirect: "manual",
      });
    } catch {
      return json({ error: "provider_unreachable" }, 502);
    }
    if (upstream.status >= 300 && upstream.status < 400) {
      return json({ error: "unexpected_provider_redirect" }, 502);
    }

    const responseText = await upstream.text();
    return new Response(responseText, {
      status: upstream.status,
      headers: {
        "content-type": upstream.headers.get("content-type") || "application/json",
        "cache-control": "no-store",
      },
    });
  },
};
