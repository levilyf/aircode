/**
 * Serialize session replacement operations and let session-bound IPC commands
 * wait until the active session is stable. A failed transition must not poison
 * the queue or prevent a later session from opening.
 */
export function createSessionTransitionQueue() {
  let tail = Promise.resolve();

  return {
    run(operation) {
      const result = tail.then(operation, operation);
      tail = result.then(() => undefined, () => undefined);
      return result;
    },
    wait() {
      return tail;
    },
  };
}
