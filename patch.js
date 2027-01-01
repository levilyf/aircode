// One-time patch: https for saved keys, new marketplace servers start off.
const fs = require('fs');
const kt = 'app/src/main/java/com/example/marketplace/';
const mcp = 'runtime-src/aircode-mcp-extension.mjs';
const edits = [
  [kt + 'McpProtocolClient.kt',
`            val resp = client.newCall(currentReq).execute()
`,
`            val plainHeaders = listOf("Accept", "Content-Type", "Mcp-Session-Id", "MCP-Protocol-Version", "User-Agent")
            val sendsCredentials = currentReq.headers.names().any { name -> plainHeaders.none { it.equals(name, true) } }
            val isLocal = currentReq.url.host in setOf("localhost", "127.0.0.1", "::1")
            if (sendsCredentials && currentReq.url.scheme == "http" && !isLocal) {
                throw SecurityException("Use https:// for a server that needs a key.")
            }
            val resp = client.newCall(currentReq).execute()
`],
  [kt + 'MarketplaceRepository.kt',
`            enabled = !listing.requiresAuth || headers.isNotEmpty(),
`,
`            enabled = false, // Off until the user switches it on
`],
  [mcp,
`async function safeFetch(url, init, secretBundle) {
`,
`function assertNoPlainHttpCredentials(url, headers) {
  const target = new URL(url);
  const isLocal = ["localhost", "127.0.0.1", "[::1]"].includes(target.hostname);
  const plain = /^(accept|content-type|mcp-session-id|mcp-protocol-version|user-agent)$/i;
  const sendsCredentials = Object.keys(headers || {}).some((name) => !plain.test(name));
  if (sendsCredentials && target.protocol === "http:" && !isLocal) {
    throw new Error("Use https:// for a server that needs a key.");
  }
}

async function safeFetch(url, init, secretBundle) {
`],
  [mcp,
`    try {
      const response = await fetch(currentUrl, {
`,
`    try {
      assertNoPlainHttpCredentials(currentUrl, init.headers);
      const response = await fetch(currentUrl, {
`],
  [mcp,
`  const safeEndpoint = validateMcpRemoteUrl(endpoint);
`,
`  const safeEndpoint = validateMcpRemoteUrl(endpoint);
  assertNoPlainHttpCredentials(safeEndpoint, headers);
`],
  ['app/src/main/assets/aircode-runtime.version', '0.73.1-5', '0.73.1-6'],
];
const files = {};
for (const [file, find, put] of edits) {
  const text = files[file] ?? fs.readFileSync(file, 'utf8');
  const parts = text.split(find);
  if (parts.length !== 2) throw new Error(file + ': expected 1 match, got ' + (parts.length - 1));
  files[file] = parts.join(put);
}
// Write only after every edit matched
for (const [file, text] of Object.entries(files)) fs.writeFileSync(file, text);
