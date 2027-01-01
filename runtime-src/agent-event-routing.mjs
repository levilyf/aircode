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
