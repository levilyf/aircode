// One-time patch: never send credentials to another origin on redirect.
const fs = require('fs');
const edits = [
  ['app/src/main/java/com/example/marketplace/McpProtocolClient.kt',
`                if (resolved.host != currentReq.url.host || resolved.port != currentReq.url.port) {
                    // Strip sensitive auth headers across origin redirects.
                    nextBuilder.removeHeader("Authorization")
                    nextBuilder.removeHeader("x-api-key")
                }
`,
`                if (resolved.scheme != currentReq.url.scheme || resolved.host != currentReq.url.host || resolved.port != currentReq.url.port) {
                    // Another origin gets only the basic headers, never credentials.
                    currentReq.headers.names()
                        .filterNot { it.equals("Accept", true) || it.equals("Content-Type", true) }
                        .forEach { nextBuilder.removeHeader(it) }
                }
`],
  ['runtime-src/aircode-mcp-extension.mjs',
`        validateMcpRemoteUrl(nextUrl);
        currentUrl = nextUrl;
        continue;
`,
`        validateMcpRemoteUrl(nextUrl);
        if (new URL(nextUrl).origin !== new URL(currentUrl).origin) {
          const basic = Object.entries(init.headers || {}).filter(([k]) => /^(accept|content-type)$/i.test(k));
          init = { ...init, headers: Object.fromEntries(basic) };
        }
        currentUrl = nextUrl;
        continue;
`],
  ['app/src/main/assets/aircode-runtime.version', '0.73.1-4', '0.73.1-5'],
];
const out = edits.map(([file, find, put]) => {
  const parts = fs.readFileSync(file, 'utf8').split(find);
  if (parts.length !== 2) throw new Error(file + ': expected 1 match, got ' + (parts.length - 1));
  return [file, parts.join(put)];
});
// Write only after every edit matched
for (const [file, text] of out) fs.writeFileSync(file, text);
