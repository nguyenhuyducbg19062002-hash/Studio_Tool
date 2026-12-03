// Interpret status codes separately from the Google response preview and its IDs.
function message(error) {
    return String(error?.message || error || '').split(/\|\s*Response:/i)[0].toUpperCase();
}
function status(error) {
    for (const candidate of [error?.response?.status, error?.status, error?.httpStatus, error?.code]) {
        const explicit = Number(candidate);
        if (explicit >= 400 && explicit <= 599) return explicit;
    }
    const text = `${error?.code || ''} ${message(error)}`.toUpperCase();
    if (/PUBLIC_ERROR_|FLOW_RPC_E_|RECAPTCHA_TOKEN_EMPTY|CAPTCHA_SESSION_CHANGED|CAPTCHA_TOKEN_STALE/.test(text)) return null;
    const match = text.match(/(?:^|[^\w])([45]\d{2})(?![\w])/);
    return match ? Number(match[1]) : null;
}
function kind(error) {
    const text = `${error?.code || ''} ${message(error)}`.toUpperCase();
    if (/STOPPED_BY_USER/.test(text)) return 'cancelled';
    if (/PUBLIC_ERROR_IP_INPUT_IMAGE|FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED/.test(text) || error?.googleResponse?.publicCode === 'PUBLIC_ERROR_IP_INPUT_IMAGE') return 'input-image-policy';
    if (/DAILY_QUOTA_REACHED/.test(text)) return 'daily-quota';
    if (/UNUSUAL_ACTIVITY|RESOURCE_EXHAUSTED|PROJECT_LIMIT|FLOW_BUSY|THROTTLED|TOO_MANY_REQUESTS/.test(text)) return 'busy';
    if (/FLOW_RPC_E_[45]\b/.test(text)) return 'rpc';
    if (status(error) === 401 || /UNAUTHORIZED|TOKEN HET HAN/.test(text)) return 'authentication';
    if (status(error) === 403) return 'forbidden';
    if (/CAPTCHA|RECAPTCHA/.test(text)) return 'captcha';
    if (status(error) === 429 || /\bQUOTA\b|RATE.?LIMIT/.test(text)) return 'quota';
    if (status(error) === 500 || /INTERNAL ERROR ENCOUNTERED|"STATUS"\s*:\s*"INTERNAL"/.test(text)) return 'internal';
    return 'other';
}
module.exports = { message, status, kind };
