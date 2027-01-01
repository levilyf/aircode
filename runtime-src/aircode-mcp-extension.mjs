/**
 * Air Code MCP Runtime Extension & Protocol Client
 * Loads non-secret server manifests from `<agentDir>/mcp-servers.json`, merges
 * credentials exclusively from in-memory IPC secret storage (`getSecrets`),
 * validates remote endpoints and redirects, and registers `mcp_*` tools on Pi.
 */
import { spawn } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import path from "node:path";

const MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
const MAX_REDIRECTS = 3;
const DEFAULT_RPC_TIMEOUT_MS = 25_000;

export function sanitizeMcpIdentifier(raw) {
  return (
    String(raw || "tool")
      .toLowerCase()
      .replace(/[^a-z0-9_-]+/g, "_")
      .replace(/^_+|_+$/g, "")
      .slice(0, 64) || "mcp_tool"
  );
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
  // Block IPv4 link-local cloud metadata range 169.254.0.0/16 and 0.0.0.0
  if (host === "0.0.0.0" || host.startsWith("169.254.")) {
    return true;
  }
  // Block IPv6 link-local fe80::/10 and unspecified ::
  if (host === "::" || host.startsWith("fe80:") || host.startsWith("fe9") || host.startsWith("fea") || host.startsWith("feb")) {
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
    throw new Error("Remote MCP endpoint must use https://.");
  }
  return parsed.toString();
}

export function redactSecrets(text, secretBundle) {
  let out = String(text ?? "");
  if (!out || !secretBundle) return out;
  const secrets = [];
  for (const val of Object.values(secretBundle.headers || {})) {
    if (typeof val === "string" && val.trim().length >= 4) {
      secrets.push(val.trim());
      if (val.toLowerCase().startsWith("bearer ") && val.slice(7).trim().length >= 4) {
        secrets.push(val.slice(7).trim());
      }
    }
  }
  for (const val of Object.values(secretBundle.env || {})) {
    if (typeof val === "string" && val.trim().length >= 4) {
      secrets.push(val.trim());
    }
  }
  for (const secret of secrets) {
    out = out.split(secret).join("[REDACTED]");
  }
  return out;
}

export function parseSseJsonRpc(body, targetId = null) {
  const messages = [];
  let buf = [];
  const flush = () => {
    if (buf.length === 0) return;
    const raw = buf.join("\n").trim();
    buf = [];
    if (!raw || raw === "[DONE]") return;
    try {
      messages.push(JSON.parse(raw));
    } catch {
      // ignore non-JSON SSE events (pings, comments)
    }
  };
  for (const line of String(body || "").split(/\r?\n/)) {
    if (!line.trim()) flush();
    else if (line.startsWith("data:")) buf.push(line.slice(5).trimStart());
  }
  flush();
  if (targetId !== null && targetId !== undefined) {
    const exact = messages.find((m) => m && m.id === targetId && ("result" in m || "error" in m));
    if (exact) return exact;
  }
  return messages.find((m) => m && ("result" in m || "error" in m)) || messages[messages.length - 1] || null;
}

async function readLimitedText(response, maxBytes = MAX_RESPONSE_BYTES) {
  if (!response.body || typeof response.body.getReader !== "function") {
    const text = await response.text();
    if (Buffer.byteLength(text, "utf8") > maxBytes) {
      throw new Error("MCP response exceeded maximum allowed size.");
    }
    return text;
  }
  const reader = response.body.getReader();
  const chunks = [];
  let total = 0;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    if (value) {
      total += value.byteLength;
      if (total > maxBytes) {
        try {
          await reader.cancel();
        } catch {}
        throw new Error("MCP response exceeded maximum allowed size.");
      }
      chunks.push(Buffer.from(value));
    }
  }
  return Buffer.concat(chunks).toString("utf8");
}

function assertNoPlainHttpCredentials(url, headers) {
  const target = new URL(url);
  const isLocal = ["localhost", "127.0.0.1", "[::1]"].includes(target.hostname);
  const plain = /^(accept|content-type|mcp-session-id|mcp-protocol-version|user-agent)$/i;
  const sendsCredentials = Object.keys(headers || {}).some((name) => !plain.test(name));
  if (sendsCredentials && target.protocol === "http:" && !isLocal) {
    throw new Error("Use https:// for a server that needs a key.");
  }
}

async function safeFetch(url, init, secretBundle) {
  let currentUrl = validateMcpRemoteUrl(url);
  const callerSignal = init.signal;
  if (callerSignal?.aborted) throw new Error("MCP request was cancelled.");
  for (let hop = 0; hop <= MAX_REDIRECTS; hop++) {
    const controller = new AbortController();
    const abortFromCaller = () => controller.abort(callerSignal?.reason);
    callerSignal?.addEventListener("abort", abortFromCaller, { once: true });
    if (callerSignal?.aborted) abortFromCaller();
    const timer = setTimeout(() => controller.abort(), init.timeoutMs || DEFAULT_RPC_TIMEOUT_MS);
    try {
      assertNoPlainHttpCredentials(currentUrl, init.headers);
      const response = await fetch(currentUrl, {
        ...init,
        redirect: "manual",
        signal: controller.signal,
      });
      if (response.status >= 300 && response.status < 400) {
        const location = response.headers.get("location");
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
          const basic = Object.entries(init.headers || {}).filter(([k]) => /^(accept|content-type)$/i.test(k));
          init = { ...init, headers: Object.fromEntries(basic) };
        }
        currentUrl = nextUrl;
        continue;
      }
      return response;
    } catch (err) {
      if (callerSignal?.aborted) throw new Error("MCP request was cancelled.");
      throw new Error(redactSecrets(err?.message || String(err), secretBundle));
    } finally {
      clearTimeout(timer);
      callerSignal?.removeEventListener("abort", abortFromCaller);
    }
  }
  throw new Error("Too many HTTP redirects while contacting MCP server.");
}

function classifyHttpError(status, snippet, secretBundle) {
  const safeSnippet = redactSecrets(snippet, secretBundle).slice(0, 200);
  if (status === 401 || status === 403) {
    return new Error(`Authentication failed (HTTP ${status}). Check credentials for this MCP server.`);
  }
  if (status === 404 || status === 405 || status === 415) {
    return new Error(`Unsupported or unreachable MCP transport endpoint (HTTP ${status}).`);
  }
  return new Error(`MCP HTTP ${status}${safeSnippet ? ": " + safeSnippet : ""}`);
}

async function rpcStreamableHttp(endpoint, headers, sessionId, payload, secretBundle, signal) {
  const reqHeaders = {
    "Content-Type": "application/json",
    "Accept": "application/json, text/event-stream",
    ...(headers || {}),
  };
  if (sessionId) reqHeaders["Mcp-Session-Id"] = sessionId;
  const res = await safeFetch(
    endpoint,
    {
      method: "POST",
      headers: reqHeaders,
      body: JSON.stringify(payload),
      signal,
    },
    secretBundle
  );
  const nextSession = res.headers.get("Mcp-Session-Id") || res.headers.get("mcp-session-id") || sessionId;
  const text = await readLimitedText(res);
  if (!res.ok) {
    throw classifyHttpError(res.status, text, secretBundle);
  }
  const ct = (res.headers.get("content-type") || "").toLowerCase();
  let data;
  if (ct.includes("text/event-stream") || text.trimStart().startsWith("data:") || text.trimStart().startsWith("event:")) {
    data = parseSseJsonRpc(text, payload.id);
    if (!data) {
      throw new Error("Invalid or empty SSE JSON-RPC response from MCP server.");
    }
  } else {
    try {
      data = JSON.parse(text);
    } catch {
      throw new Error("Invalid JSON-RPC response from MCP server.");
    }
  }
  return { data, sessionId: nextSession };
}

async function openLegacySseSession(endpoint, headers, secretBundle, timeoutMs = 15_000, signal) {
  const safeEndpoint = validateMcpRemoteUrl(endpoint);
  assertNoPlainHttpCredentials(safeEndpoint, headers);
  if (signal?.aborted) throw new Error("MCP request was cancelled.");
  const controller = new AbortController();
  const abortFromCaller = () => controller.abort(signal?.reason);
  signal?.addEventListener("abort", abortFromCaller, { once: true });
  if (signal?.aborted) abortFromCaller();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  const reqHeaders = {
    "Accept": "text/event-stream",
    ...(headers || {}),
  };
  const response = await fetch(safeEndpoint, {
    method: "GET",
    headers: reqHeaders,
    redirect: "manual",
    signal: controller.signal,
  });
  if (response.status >= 300 && response.status < 400) {
    clearTimeout(timer);
    controller.abort();
    throw new Error("Unexpected redirect on SSE MCP endpoint.");
  }
  if (!response.ok) {
    const errText = await readLimitedText(response, 16_384).catch(() => "");
    clearTimeout(timer);
    throw classifyHttpError(response.status, errText, secretBundle);
  }
  if (!response.body || typeof response.body.getReader !== "function") {
    clearTimeout(timer);
    throw new Error("MCP server did not open an SSE stream.");
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let currentEvent = "message";
  let dataLines = [];
  let messageEndpoint = null;
  const pendingWaiters = new Map();
  let endpointResolve;
  let endpointReject;
  const endpointPromise = new Promise((res, rej) => {
    endpointResolve = res;
    endpointReject = rej;
  });

  const dispatchEvent = () => {
    if (dataLines.length === 0) {
      currentEvent = "message";
      return;
    }
    const payload = dataLines.join("\n").trim();
    const evtName = currentEvent;
    dataLines = [];
    currentEvent = "message";
    if (!payload) return;
    if (evtName === "endpoint" && !messageEndpoint) {
      try {
        const resolved = validateMcpRemoteUrl(new URL(payload, safeEndpoint).toString());
        const baseOrigin = new URL(safeEndpoint).origin;
        if (new URL(resolved).origin !== baseOrigin) {
          endpointReject(new Error("SSE endpoint origin mismatch blocked for security."));
          return;
        }
        messageEndpoint = resolved;
        endpointResolve(resolved);
      } catch (err) {
        endpointReject(err);
      }
      return;
    }
    try {
      const msg = JSON.parse(payload);
      if (msg && msg.id !== undefined && pendingWaiters.has(msg.id)) {
        const waiter = pendingWaiters.get(msg.id);
        pendingWaiters.delete(msg.id);
        waiter.resolve(msg);
      }
    } catch {
      // ignore non-JSON SSE frames
    }
  };

  const pump = (async () => {
    try {
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
        let idx;
        while ((idx = buffer.indexOf("\n")) >= 0) {
          const rawLine = buffer.slice(0, idx).replace(/\r$/, "");
          buffer = buffer.slice(idx + 1);
          if (!rawLine.trim()) {
            dispatchEvent();
          } else if (rawLine.startsWith("event:")) {
            currentEvent = rawLine.slice(6).trim();
          } else if (rawLine.startsWith("data:")) {
            dataLines.push(rawLine.slice(5).trimStart());
          }
        }
      }
    } catch (err) {
      if (!messageEndpoint) endpointReject(err);
      for (const waiter of pendingWaiters.values()) {
        waiter.reject(err);
      }
      pendingWaiters.clear();
    }
  })();

  let endpointTimeout;
  let abortWaiter;
  let postUrl;
  try {
    postUrl = await Promise.race([
      endpointPromise,
      new Promise((_, rej) => {
        endpointTimeout = setTimeout(() => rej(new Error("Timed out waiting for SSE endpoint event.")), 8000);
      }),
      ...(signal ? [new Promise((_, rej) => {
        abortWaiter = () => rej(new Error("MCP request was cancelled."));
        signal.addEventListener("abort", abortWaiter, { once: true });
      })] : []),
    ]);
  } catch (error) {
    clearTimeout(timer);
    clearTimeout(endpointTimeout);
    if (abortWaiter) signal?.removeEventListener("abort", abortWaiter);
    signal?.removeEventListener("abort", abortFromCaller);
    controller.abort();
    await reader.cancel().catch(() => {});
    await pump.catch(() => {});
    throw error;
  }
  clearTimeout(endpointTimeout);
  if (abortWaiter) signal?.removeEventListener("abort", abortWaiter);

  return {
    postUrl,
    async request(payload, requestSignal = signal) {
      if (requestSignal?.aborted) throw new Error("MCP request was cancelled.");
      const responsePromise = new Promise((resolve, reject) => {
        pendingWaiters.set(payload.id, { resolve, reject });
      });
      const res = await safeFetch(
        postUrl,
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "Accept": "application/json, text/event-stream",
            ...(headers || {}),
          },
          body: JSON.stringify(payload),
          signal: requestSignal,
        },
        secretBundle
      );
      if (!res.ok) {
        pendingWaiters.delete(payload.id);
        const errText = await readLimitedText(res, 16_384).catch(() => "");
        throw classifyHttpError(res.status, errText, secretBundle);
      }
      const text = await readLimitedText(res).catch(() => "");
      if (text.trim().startsWith("{")) {
        try {
          const direct = JSON.parse(text);
          if (direct && ("result" in direct || "error" in direct)) {
            pendingWaiters.delete(payload.id);
            return direct;
          }
        } catch {}
      }
      let responseTimeout;
      let abortWaiter;
      try {
        return await Promise.race([
          responsePromise,
          new Promise((_, rej) => {
            responseTimeout = setTimeout(() => {
              pendingWaiters.delete(payload.id);
              rej(new Error("Timed out waiting for SSE JSON-RPC response."));
            }, 12_000);
          }),
          ...(requestSignal ? [new Promise((_, rej) => {
            abortWaiter = () => {
              pendingWaiters.delete(payload.id);
              rej(new Error("MCP request was cancelled."));
            };
            requestSignal.addEventListener("abort", abortWaiter, { once: true });
          })] : []),
        ]);
      } finally {
        clearTimeout(responseTimeout);
        pendingWaiters.delete(payload.id);
        if (abortWaiter) requestSignal?.removeEventListener("abort", abortWaiter);
      }
    },
    async notify(payload, requestSignal = signal) {
      await safeFetch(
        postUrl,
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            ...(headers || {}),
          },
          body: JSON.stringify(payload),
          signal: requestSignal,
        },
        secretBundle
      ).catch(() => {});
    },
    async close() {
      clearTimeout(timer);
      signal?.removeEventListener("abort", abortFromCaller);
      controller.abort();
      try {
        await reader.cancel();
      } catch {}
      await pump.catch(() => {});
    },
  };
}

export async function discoverRemoteMcpTools(server, secretBundle = {}) {
  const headers = secretBundle?.headers || {};
  const initPayload = {
    jsonrpc: "2.0",
    id: 1,
    method: "initialize",
    params: {
      protocolVersion: "2024-11-05",
      capabilities: {},
      clientInfo: { name: "Air Code", version: "1.0" },
    },
  };

  if (server.transport === "SSE") {
    const sse = await openLegacySseSession(server.url, headers, secretBundle);
    try {
      const init = await sse.request(initPayload);
      if (init?.error) throw new Error(redactSecrets(init.error.message || "MCP initialize failed", secretBundle));
      await sse.notify({ jsonrpc: "2.0", method: "notifications/initialized" });
      const list = await sse.request({ jsonrpc: "2.0", id: 2, method: "tools/list" });
      if (list?.error) throw new Error(redactSecrets(list.error.message || "MCP tools/list failed", secretBundle));
      return Array.isArray(list?.result?.tools) ? list.result.tools : [];
    } finally {
      await sse.close();
    }
  }

  let sessionId = null;
  const init = await rpcStreamableHttp(server.url, headers, sessionId, initPayload, secretBundle);
  sessionId = init.sessionId;
  if (init.data?.error) throw new Error(redactSecrets(init.data.error.message || "MCP initialize error", secretBundle));
  await safeFetch(
    server.url,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "Accept": "application/json, text/event-stream",
        ...headers,
        ...(sessionId ? { "Mcp-Session-Id": sessionId } : {}),
      },
      body: JSON.stringify({ jsonrpc: "2.0", method: "notifications/initialized" }),
    },
    secretBundle
  ).catch(() => {});

  const tools = [];
  let cursor = null;
  for (let page = 0; page < 5; page++) {
    const listRes = await rpcStreamableHttp(
      server.url,
      headers,
      sessionId,
      {
        jsonrpc: "2.0",
        id: 2 + page,
        method: "tools/list",
        ...(cursor ? { params: { cursor } } : {}),
      },
      secretBundle
    );
    if (listRes.data?.error) {
      throw new Error(redactSecrets(listRes.data.error.message || "MCP tools/list error", secretBundle));
    }
    const batch = Array.isArray(listRes.data?.result?.tools) ? listRes.data.result.tools : [];
    tools.push(...batch);
    cursor = typeof listRes.data?.result?.nextCursor === "string" && listRes.data.result.nextCursor
      ? listRes.data.result.nextCursor
      : null;
    if (!cursor) break;
  }
  return tools;
}

export async function callRemoteMcpTool(server, secretBundle, toolName, args, signal) {
  const headers = secretBundle?.headers || {};
  const initPayload = {
    jsonrpc: "2.0",
    id: 1,
    method: "initialize",
    params: {
      protocolVersion: "2024-11-05",
      capabilities: {},
      clientInfo: { name: "Air Code", version: "1.0" },
    },
  };
  const callPayload = {
    jsonrpc: "2.0",
    id: 2,
    method: "tools/call",
    params: { name: toolName, arguments: args || {} },
  };

  if (server.transport === "SSE") {
    const sse = await openLegacySseSession(server.url, headers, secretBundle, 15_000, signal);
    try {
      const init = await sse.request(initPayload, signal);
      if (init?.error) throw new Error(redactSecrets(init.error.message || "MCP initialize error", secretBundle));
      await sse.notify({ jsonrpc: "2.0", method: "notifications/initialized" }, signal);
      const callRes = await sse.request(callPayload, signal);
      if (callRes?.error) throw new Error(redactSecrets(callRes.error.message || "MCP tool call error", secretBundle));
      return callRes?.result || {};
    } finally {
      await sse.close();
    }
  }

  let sessionId = null;
  const init = await rpcStreamableHttp(server.url, headers, sessionId, initPayload, secretBundle, signal);
  sessionId = init.sessionId;
  if (init.data?.error) throw new Error(redactSecrets(init.data.error.message || "MCP initialize error", secretBundle));

  await safeFetch(
    server.url,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "Accept": "application/json, text/event-stream",
        ...headers,
        ...(sessionId ? { "Mcp-Session-Id": sessionId } : {}),
      },
      body: JSON.stringify({ jsonrpc: "2.0", method: "notifications/initialized" }),
      signal,
    },
    secretBundle
  ).catch((error) => {
    if (signal?.aborted) throw error;
  });

  const callRes = await rpcStreamableHttp(server.url, headers, sessionId, callPayload, secretBundle, signal);
  if (callRes.data?.error) {
    throw new Error(redactSecrets(callRes.data.error.message || "MCP tool call error", secretBundle));
  }
  return callRes.data?.result || {};
}

export async function callStdioMcp(server, secretBundle, method, params, cwd, signal) {
  const command = String(server.command || "").trim();
  if (!command) throw new Error("Stdio MCP command is required.");
  if (signal?.aborted) throw new Error("MCP request was cancelled.");
  const extraEnv = secretBundle?.env || {};

  return new Promise((resolve, reject) => {
    const child = spawn(command, Array.isArray(server.args) ? server.args : [], {
      cwd,
      env: { ...process.env, ...extraEnv },
      stdio: ["pipe", "pipe", "pipe"],
    });
    let stdout = "";
    let stderr = "";
    let settled = false;
    let timer;
    const finish = (callback, value) => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      signal?.removeEventListener("abort", onAbort);
      callback(value);
    };
    const onAbort = () => {
      child.kill();
      finish(reject, new Error("MCP request was cancelled."));
    };
    timer = setTimeout(() => {
      if (!settled) {
        child.kill();
        finish(reject, new Error("Stdio MCP server timed out"));
      }
    }, 20_000);
    signal?.addEventListener("abort", onAbort, { once: true });
    if (signal?.aborted) onAbort();

    let initialized = false;
    const sendToolRequest = () => {
      child.stdin.write(JSON.stringify({ jsonrpc: "2.0", method: "notifications/initialized" }) + "\n");
      child.stdin.write(JSON.stringify({ jsonrpc: "2.0", id: 2, method, params }) + "\n");
    };

    child.stdout.on("data", (chunk) => {
      stdout += chunk.toString("utf8");
      if (Buffer.byteLength(stdout, "utf8") > MAX_RESPONSE_BYTES) {
        child.kill();
        finish(reject, new Error("Stdio MCP output exceeded size limit."));
        return;
      }
      const lines = stdout.split(/\r?\n/);
      stdout = lines.pop() ?? "";
      for (const line of lines) {
        const trimmed = line.trim();
        if (!trimmed) continue;
        try {
          const msg = JSON.parse(trimmed);
          if (msg.id === 1) {
            if (msg.error) {
              child.kill();
              finish(reject, new Error(redactSecrets(msg.error.message || "Stdio MCP initialization failed", secretBundle)));
              return;
            }
            if (!initialized) {
              initialized = true;
              sendToolRequest();
            }
          } else if (msg.id === 2) {
            child.kill();
            if (msg.error) finish(reject, new Error(redactSecrets(msg.error.message || "Stdio MCP error", secretBundle)));
            else finish(resolve, msg.result || {});
            return;
          }
        } catch {
          // ignore non-JSON log lines
        }
      }
    });

    child.stderr.on("data", (chunk) => {
      if (stderr.length < 4096) stderr += chunk.toString("utf8");
    });
    child.on("error", (err) => {
      if (!settled) {
        finish(reject, new Error(redactSecrets(err?.message || String(err), secretBundle)));
      }
    });
    child.on("close", (code) => {
      if (!settled) {
        const msg = stderr.trim() || `Stdio MCP exited with code ${code}`;
        finish(reject, new Error(redactSecrets(msg, secretBundle)));
      }
    });

    child.stdin.write(
      JSON.stringify({
        jsonrpc: "2.0",
        id: 1,
        method: "initialize",
        params: {
          protocolVersion: "2024-11-05",
          capabilities: {},
          clientInfo: { name: "Air Code", version: "1.0" },
        },
      }) + "\n"
    );
  });
}

function formatToolResult(serverName, toolName, result, secretBundle) {
  const contentBlocks = Array.isArray(result?.content) ? result.content : [];
  const text =
    contentBlocks
      .map((b) => {
        if (b && typeof b.text === "string") return b.text;
        return JSON.stringify(b);
      })
      .filter(Boolean)
      .join("\n\n") || JSON.stringify(result, null, 2);
  return {
    content: [{ type: "text", text: redactSecrets(text, secretBundle) }],
    details: { mcpServer: serverName, mcpTool: toolName, isError: Boolean(result?.isError) },
  };
}

export function createMcpExtension({ agentDir, getSecrets, onNotify }) {
  const configPath = path.join(agentDir, "mcp-servers.json");

  return async function airCodeMcpExtension(pi) {
    if (!existsSync(configPath)) return;
    let parsed;
    try {
      parsed = JSON.parse(readFileSync(configPath, "utf8"));
    } catch {
      return;
    }

    const servers = Array.isArray(parsed?.servers) ? parsed.servers : [];
    const usedToolNames = new Set();
    const reserveName = (preferred) => {
      let candidate = sanitizeMcpIdentifier(preferred);
      if (!usedToolNames.has(candidate)) {
        usedToolNames.add(candidate);
        return candidate;
      }
      let idx = 2;
      while (usedToolNames.has(`${candidate}_${idx}`.slice(0, 64))) {
        idx++;
      }
      const unique = `${candidate}_${idx}`.slice(0, 64);
      usedToolNames.add(unique);
      return unique;
    };

    for (const server of servers) {
      const serverSecrets = () => (typeof getSecrets === "function" ? getSecrets(server.id) : undefined) || {};
      let tools = Array.isArray(server.tools) ? server.tools : [];

      if (server.transport === "STDIO" && tools.length === 0) {
        const invokeName = reserveName(`mcp_${server.slug}_invoke`);
        pi.registerTool({
          name: invokeName,
          label: `${server.name} (Stdio MCP)`,
          description: `[MCP · ${server.name}] List tools (omit toolName) or call a tool on local stdio server ${server.command}`,
          parameters: {
            type: "object",
            properties: {
              toolName: { type: "string", description: "Optional MCP tool name to call; omit to list available tools." },
              arguments: { type: "object", description: "Tool arguments object" },
            },
          },
          async execute(_toolCallId, params, signal, _onUpdate, ctx) {
            const secrets = serverSecrets();
            try {
              const hasTool = params && typeof params.toolName === "string" && params.toolName.trim().length > 0;
              const result = hasTool
                ? await callStdioMcp(server, secrets, "tools/call", { name: params.toolName.trim(), arguments: params.arguments || {} }, ctx?.cwd, signal)
                : await callStdioMcp(server, secrets, "tools/list", {}, ctx?.cwd, signal);
              return { content: [{ type: "text", text: redactSecrets(JSON.stringify(result, null, 2), secrets) }], details: { mcpServer: server.name } };
            } catch (err) {
              if (signal?.aborted) throw err;
              return { content: [{ type: "text", text: "Stdio MCP error: " + redactSecrets(err?.message || String(err), secrets) }], details: { error: true } };
            }
          },
        });
        continue;
      }

      if (server.transport !== "STDIO" && tools.length === 0 && server.url) {
        try {
          tools = await discoverRemoteMcpTools(server, serverSecrets());
        } catch (err) {
          onNotify?.(`MCP discovery failed for ${server.name}: ${redactSecrets(err?.message || String(err), serverSecrets())}`, "warning");
        }
      }

      for (const tool of tools) {
        if (!tool || !tool.name) continue;
        const registeredName = reserveName(`mcp_${server.slug}_${tool.name}`);
        const schema = tool.inputSchema && typeof tool.inputSchema === "object"
          ? tool.inputSchema
          : { type: "object", properties: {} };
        pi.registerTool({
          name: registeredName,
          label: `${server.name}: ${tool.name}`,
          description: `[MCP · ${server.name}] ${tool.description || tool.name}`,
          parameters: schema,
          async execute(_toolCallId, params, signal, _onUpdate, ctx) {
            const secrets = serverSecrets();
            try {
              const result = server.transport === "STDIO"
                ? await callStdioMcp(server, secrets, "tools/call", { name: tool.name, arguments: params || {} }, ctx?.cwd, signal)
                : await callRemoteMcpTool(server, secrets, tool.name, params || {}, signal);
              return formatToolResult(server.name, tool.name, result, secrets);
            } catch (err) {
              if (signal?.aborted) throw err;
              return {
                content: [{ type: "text", text: `MCP error (${server.name}/${tool.name}): ${redactSecrets(err?.message || String(err), secrets)}` }],
                details: { error: true },
              };
            }
          },
        });
      }
    }
  };
}
