import test from "node:test";
import assert from "node:assert/strict";
import { assertImageInputSupported } from "../image-input-validation.mjs";

test("image input is accepted only when the active model declares image support", () => {
  assert.doesNotThrow(() => assertImageInputSupported(
    { id: "vision-model", name: "Vision Model", input: ["text", "image"] },
    [{ type: "image", data: "base64", mimeType: "image/png" }]
  ));
  assert.doesNotThrow(() => assertImageInputSupported(
    { id: "text-model", input: ["text"] },
    []
  ));
  assert.throws(
    () => assertImageInputSupported(
      { id: "text-model", name: "Text Model", input: ["text"] },
      [{ type: "image", data: "base64", mimeType: "image/png" }]
    ),
    /Text Model does not support image input/
  );
  assert.throws(
    () => assertImageInputSupported(
      { id: "unknown-model" },
      [{ type: "image", data: "base64", mimeType: "image/png" }]
    ),
    /does not support image input/
  );
  for (const kind of ["audio", "video", "pdf", "document"]) {
    assert.throws(
      () => assertImageInputSupported(
        { id: "vision-model", name: "Vision Model", input: ["text", "image"] },
        [],
        [{ type: kind, mimeType: "application/octet-stream" }]
      ),
      new RegExp(`Vision Model does not support ${kind} attachments`)
    );
  }
});
