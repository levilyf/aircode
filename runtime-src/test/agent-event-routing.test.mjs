import test from "node:test";
import assert from "node:assert/strict";
import { createSessionEventForwarder } from "../agent-event-routing.mjs";

test("session events retain the task id captured by their subscription", () => {
  const received = [];
  const emit = (event) => received.push(event);
  const oldSession = createSessionEventForwarder(emit, "task-old");
  const newSession = createSessionEventForwarder(emit, "task-new");

  // Simulate a late event from an unsubscribed session after a new session
  // has already started.
  newSession({ type: "agent_start" });
  oldSession({ type: "agent_end" });

  assert.deepEqual(received, [
    { type: "agent_start", taskId: "task-new" },
    { type: "agent_end", taskId: "task-old" },
  ]);
});

test("session task id overrides any stale task id carried by an event", () => {
  const received = [];
  createSessionEventForwarder((event) => received.push(event), "task-owner")({
    type: "message_end",
    taskId: "stale-task",
  });
  assert.equal(received[0].taskId, "task-owner");
});


test("pending extension dialogs are cancelled and removed on session teardown", async () => {
  const { cancelPendingDialogs } = await import("../agent-event-routing.mjs");
  const pending = new Map();
  const results = [];
  pending.set("confirm", (response) => results.push(["confirm", response]));
  pending.set("input", (response) => results.push(["input", response]));

  cancelPendingDialogs(pending);

  assert.deepEqual(results, [
    ["confirm", { cancelled: true }],
    ["input", { cancelled: true }],
  ]);
  assert.equal(pending.size, 0);
  cancelPendingDialogs(pending);
  assert.equal(pending.size, 0);
});
