// One-time patch: tell the chat when the agent process dies.
const fs = require('fs');
const file = 'app/src/main/java/com/example/runtime/EmbeddedAgentRuntime.kt';
const find = `                    val failure = IOException(disconnectReason)
                    pendingResponses.values.forEach { it.completeExceptionally(failure) }
                    pendingResponses.clear()
`;
const add = `                    _pendingApproval.value = null
                    // Blank task id: applies only to a run that is still active.
                    _events.tryEmit(
                        AgentStreamEvent.RuntimeError(
                            "",
                            "The agent stopped unexpectedly. Send your message again.",
                            buildJsonObject {}
                        )
                    )
`;
const parts = fs.readFileSync(file, 'utf8').split(find);
if (parts.length !== 2) throw new Error('expected 1 match, got ' + (parts.length - 1));
fs.writeFileSync(file, parts.join(find + add));
