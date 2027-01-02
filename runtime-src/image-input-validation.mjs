/**
 * Validate multimodal input against the active Pi model's declared capabilities.
 * Unknown capability metadata is treated as text-only rather than guessing.
 */
export function assertImageInputSupported(model, images, attachments = []) {
  const supportedInputs = Array.isArray(model?.input) ? model.input : ["text"];
  if (Array.isArray(attachments) && attachments.length > 0) {
    for (const attachment of attachments) {
      const kind = String(attachment?.type || "").trim().toLowerCase();
      if (kind && kind !== "text" && kind !== "image" && !supportedInputs.includes(kind)) {
        const modelName = model?.name || model?.id || "The selected model";
        throw new Error(
          `${modelName} does not support ${kind} attachments (supported inputs: ${supportedInputs.join(", ") || "text"}).`
        );
      }
    }
  }
  if (!Array.isArray(images) || images.length === 0) return;
  if (!supportedInputs.includes("image")) {
    const modelName = model?.name || model?.id || "The selected model";
    throw new Error(`${modelName} does not support image input. Select a model with image support.`);
  }
}
