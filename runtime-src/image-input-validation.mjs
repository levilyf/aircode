/**
 * Validate multimodal input against the active Pi model's declared capabilities.
 * Unknown capability metadata is treated as text-only rather than guessing.
 */
export function assertImageInputSupported(model, images) {
  if (!Array.isArray(images) || images.length === 0) return;
  const supportedInputs = Array.isArray(model?.input) ? model.input : [];
  if (!supportedInputs.includes("image")) {
    const modelName = model?.name || model?.id || "The selected model";
    throw new Error(`${modelName} does not support image input. Select a model with image support.`);
  }
}
