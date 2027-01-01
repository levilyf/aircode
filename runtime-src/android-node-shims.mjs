/**
 * Android compatibility shims for the embedded Node.js 24 runtime used by Air Code.
 * Keep only feature fallbacks that are still needed by the supported Android runtime.
 */
import * as nodeCrypto from "node:crypto";
import * as nodeBuffer from "node:buffer";

if (!globalThis.crypto) {
  globalThis.crypto = nodeCrypto.webcrypto;
}

if (typeof globalThis.File === "undefined") {
  if (nodeBuffer.File) {
    globalThis.File = nodeBuffer.File;
  } else if (typeof globalThis.Blob !== "undefined") {
    globalThis.File = class File extends globalThis.Blob {
      constructor(fileBits, fileName, options = {}) {
        super(fileBits, options);
        this.name = String(fileName);
        this.lastModified = options.lastModified ?? Date.now();
      }
    };
  }
}

if (typeof Promise.withResolvers !== "function") {
  Promise.withResolvers = function withResolvers() {
    let resolve, reject;
    const promise = new Promise((res, rej) => {
      resolve = res;
      reject = rej;
    });
    return { promise, resolve, reject };
  };
}

if (typeof AbortSignal !== "undefined" && typeof AbortSignal.any !== "function") {
  AbortSignal.any = function any(signals) {
    const controller = new AbortController();
    for (const signal of signals) {
      if (!signal) continue;
      if (signal.aborted) {
        controller.abort(signal.reason);
        return controller.signal;
      }
      signal.addEventListener("abort", () => controller.abort(signal.reason), { once: true });
    }
    return controller.signal;
  };
}

if (typeof Object.groupBy !== "function") {
  Object.groupBy = function groupBy(items, callbackFn) {
    const result = Object.create(null);
    let idx = 0;
    for (const item of items) {
      const key = callbackFn(item, idx++);
      if (!Object.prototype.hasOwnProperty.call(result, key)) {
        result[key] = [];
      }
      result[key].push(item);
    }
    return result;
  };
}

process.env.PI_OFFLINE = "1";
