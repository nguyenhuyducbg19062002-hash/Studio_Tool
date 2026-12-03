function redact(value) {
    if (typeof value === 'string') return value.replace(/((?:authorization|cookie|x-server-token|api[-_]?key|access_token|refresh_token)["']?\s*[=:]\s*["']?)([^"'\r\n,}]+)/gi, '$1[REDACTED]');
    if (Array.isArray(value)) return value.map(redact);
    if (value && typeof value === 'object') return Object.fromEntries(Object.entries(value).map(([key, item]) => [key, /authorization|cookie|token|api[-_]?key/i.test(key) ? '[REDACTED]' : redact(item)]));
    return value;
}
function details(error) {
    return redact(error?.googleResponse || (error?.response ? { status: error.response.status, statusText: error.response.statusText, data: error.response.data } : undefined));
}
module.exports = { redact, details };
