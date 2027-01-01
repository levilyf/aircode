import test from "node:test";
import assert from "node:assert/strict";
import { createSessionTransitionQueue } from "../session-transition.mjs";

test("session transitions run in order and session commands wait for the active transition", async () => {
  const queue = createSessionTransitionQueue();
  const events = [];
  let releaseFirst;
  const firstGate = new Promise((resolve) => { releaseFirst = resolve; });

  const first = queue.run(async () => {
    events.push("open-old-start");
    await firstGate;
    events.push("open-old-end");
  });
  const second = queue.run(async () => {
    events.push("open-new");
  });
  const waitingCommand = queue.wait().then(() => {
    events.push("prompt");
  });

  await Promise.resolve();
  assert.deepEqual(events, ["open-old-start"]);
  releaseFirst();
  await Promise.all([first, second, waitingCommand]);
  assert.deepEqual(events, ["open-old-start", "open-old-end", "open-new", "prompt"]);
});

test("a failed session transition does not block later session transitions", async () => {
  const queue = createSessionTransitionQueue();
  const failure = queue.run(async () => {
    throw new Error("session open failed");
  });
  await assert.rejects(failure, /session open failed/);

  let opened = false;
  await queue.run(async () => {
    opened = true;
  });
  await queue.wait();
  assert.equal(opened, true);
});
