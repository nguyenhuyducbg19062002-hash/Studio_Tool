// Wire contract captured in network_tab_1221284875_1794280142019.json (2026-11-10).
const CANONICAL_MODELS = Object.freeze({
    'banana-2-lite': 'HARBOR_SEAL',
    'banana-pro': 'GEM_PIX_2',
    'banana-2.1': 'BELUGA'
});
const ALIASES = Object.freeze({
    'banana-lite': 'banana-2-lite', 'banana-2-pro': 'banana-pro',
    'banana-2': 'banana-2.1', 'nano-banana-2': 'banana-2.1', 'nano-banana-2.1': 'banana-2.1'
});
const MODELS = Object.freeze({ ...CANONICAL_MODELS,
    ...Object.fromEntries(Object.entries(ALIASES).map(([alias, name]) => [alias, CANONICAL_MODELS[name]])) });
const THINKING_LEVELS = Object.freeze({ low: 2, medium: 3, high: 4 });
function invalid(message, code) {
    return Object.assign(new Error(message), { code, permanent: true, httpStatus: 400 });
}
function resolveImageModel(value = 'banana-2.1') {
    const name = String(value || 'banana-2.1').trim();
    const alias = name.toLowerCase().replace(/_/g, '-');
    const canonical = Object.hasOwn(ALIASES, alias) ? ALIASES[alias] : alias;
    if (Object.hasOwn(CANONICAL_MODELS, canonical)) return { imageModel: canonical, imageModelKey: CANONICAL_MODELS[canonical] };
    const entry = Object.entries(CANONICAL_MODELS).find(([, key]) => key === name.toUpperCase());
    if (entry) return { imageModel: entry[0], imageModelKey: entry[1] };
    throw invalid('imageModel phải là banana-2-lite, banana-pro hoặc banana-2.1', 'INVALID_IMAGE_MODEL');
}
function resolveImageOptions(imageModel, thinkingLevel) {
    const model = resolveImageModel(imageModel);
    if (model.imageModelKey !== 'BELUGA') {
        if (thinkingLevel !== undefined) throw invalid('thinkingLevel chỉ dành cho Banana 2.1', 'INVALID_THINKING_LEVEL');
        return model;
    }
    const level = thinkingLevel === undefined ? 'medium' : String(thinkingLevel).trim().toLowerCase();
    if (!Object.hasOwn(THINKING_LEVELS, level)) throw invalid('thinkingLevel phải là low, medium hoặc high', 'INVALID_THINKING_LEVEL');
    return { ...model, thinkingLevel: level };
}
function buildImageRequest({ prompt, aspectRatio, projectId, captchaToken, seed, requestId, workflowId, batchId, referenceImageIds = [], imageModel, thinkingLevel }) {
    const model = resolveImageOptions(imageModel, thinkingLevel);
    const context = [null, 22, null, null, null, projectId, null, null, null, null, [captchaToken, 1]];
    const item = [null, null, referenceImageIds.length ? referenceImageIds.map(id => [id, null, null, null, 1]) : null,
        seed, aspectRatio, model.imageModelKey, null, context, [[[prompt]]], null, null, null, requestId, workflowId];
    if (model.thinkingLevel) item[14] = THINKING_LEVELS[model.thinkingLevel];
    return [null, [item], 1, context, [batchId]];
}
module.exports = { MODELS, CANONICAL_MODELS, THINKING_LEVELS, resolveImageModel, resolveImageOptions, buildImageRequest };
