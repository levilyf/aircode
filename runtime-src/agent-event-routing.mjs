/**
 * Bind Pi session events to the task that opened that session.
 *
 * The task id is captured when the subscription is created. It must not be
 * read from mutable process-global state when an asynchronous event arrives:
 * an old session can emit a final event after a newer session has opened.
 */
export function createSessionEventForwarder(emit, taskId) {
  return (event) => emit({ ...event, taskId });
}


/**
 * Resolve outstanding extension dialogs as cancelled when their session/IPC
 * owner goes away. This prevents stale approvals from surviving a session
 * switch or leaving extension commands waiting for the dialog timeout.
 */
export function cancelPendingDialogs(pendingDialogs) {
  for (const resolve of pendingDialogs.values()) {
    try {
      resolve({ cancelled: true });
    } catch {
      // One broken resolver must not prevent the remaining dialogs closing.
    }
  }
  pendingDialogs.clear();
}
