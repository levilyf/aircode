/**
 * Adapter isolating unavoidable internal subpath imports from @earendil-works/pi-coding-agent 1.12.0.
 *
 * Pi 1.12.0's package.json `exports` only exposes "." and "./rpc-entry". Public symbols are imported
 * directly from "@earendil-works/pi-coding-agent", "@earendil-works/pi-mcp", and
 * "@earendil-works/pi-mcp/oauth". Only symbols that have no public export in 1.12.0 are re-exported here
 * so upstream layout changes require updating a single file.
 */
export { AuthStorage } from "./node_modules/@earendil-works/pi-coding-agent/dist/core/auth-storage.js";
export { InMemoryCodingAgentModelsStore } from "./node_modules/@earendil-works/pi-coding-agent/dist/core/models-store.js";
export { BUILTIN_SLASH_COMMANDS } from "./node_modules/@earendil-works/pi-coding-agent/dist/core/slash-commands.js";
export { theme as piDefaultTheme } from "./node_modules/@earendil-works/pi-coding-agent/dist/modes/interactive/theme/theme.js";
export { McpOAuthCredentialStore } from "./node_modules/@earendil-works/pi-coding-agent/dist/extensions/mcp/oauth.js";
export { McpServerConnection } from "./node_modules/@earendil-works/pi-coding-agent/dist/extensions/mcp/runtime.js";
export {
  createMcpToolDefinition,
  createMcpToolRenderers,
} from "./node_modules/@earendil-works/pi-coding-agent/dist/extensions/mcp/tools.js";
export {
  LIST_MCP_RESOURCES_TOOL,
  LIST_MCP_RESOURCE_TEMPLATES_TOOL,
  READ_MCP_RESOURCE_TOOL,
  createMcpResourceToolDefinitions,
} from "./node_modules/@earendil-works/pi-coding-agent/dist/extensions/mcp/resources.js";
