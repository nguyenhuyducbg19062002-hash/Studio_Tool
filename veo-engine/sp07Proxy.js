const crypto = require('crypto');

function tokenInfo(value) {
    const token = String(value || '').trim().replace(/^sp07:/i, '');
    if (!/^sp07v[1357][a-z0-9]+$/i.test(token)) return null;
    return { provider: 'mkvn-sp07', token, sourceId: crypto.createHash('sha256').update(token).digest('hex').slice(0, 16) };
}

function providerError(response, source) {
    const data = response.data;
    const providerStatusCode = Number(data?.statusCode) || Number(response.status) || null;
    const raw = [data?.error, data?.message, data?.msg].find(v => typeof v === 'string' && v.trim()) || '';
    let message = raw.split(source.token).join('[SP07_TOKEN_REDACTED]');
    for (const key of ['proxy', 'proxy_socks', 'token']) {
        if (typeof data?.[key] === 'string' && data[key]) message = message.split(data[key]).join('[REDACTED]');
    }
    message = require('./adminDebug').redact(message).replace(/[\r\n\t]+/g, ' ').slice(0, 500);
    const retryHeader = response.headers?.['retry-after'];
    let retryAfterSeconds = /^\d+$/.test(String(retryHeader || '')) ? Number(retryHeader)
        : retryHeader ? Math.ceil((Date.parse(retryHeader) - Date.now()) / 1000) : 0;
    if (!Number.isFinite(retryAfterSeconds) || retryAfterSeconds < 0) retryAfterSeconds = 0;
    // SP07 returns its cooldown in error text, e.g. statusCode 405 and "còn 36 giây".
    // time_seconds_to_die is the proxy lifetime and must never be used as cooldown.
    if (!retryAfterSeconds && /chờ|đợi|thời gian.*còn|wait|retry|too many/i.test(raw)) {
        for (const match of raw.matchAll(/(\d+)\s*(giây|giay|seconds?|secs?|phút|phut|minutes?|mins?)\b/gi)) {
            retryAfterSeconds += Number(match[1]) * (/phút|phut|minute|min/i.test(match[2]) ? 60 : 1);
        }
    }
    const cooldown = retryAfterSeconds > 0;
    return Object.assign(new Error(`SP07 (${providerStatusCode || 'unknown'}): ${message || 'Nhà cung cấp từ chối yêu cầu; chưa nhận được proxy mới'}`), {
        code: cooldown ? 'SP07_COOLDOWN' : 'SP07_PROVIDER_ERROR',
        httpStatus: cooldown ? 429 : 502, providerStatusCode,
        ...(cooldown ? { retryAfterSeconds, retryAt: Date.now() + retryAfterSeconds * 1000 } : {})
    });
}

// Provider calls are explicit current/manual-new operations, independent of Google refusals.
async function requestProxy(source, operation, http = require('axios')) {
    if (!['current', 'get_new'].includes(operation)) throw new Error('SP07 operation không hợp lệ');
    let response;
    try {
        response = await http.get('https://proxy.mkvn.net/sp07api/' + operation, {
            params: { token: source.token }, timeout: 20000, proxy: false, maxRedirects: 0,
            validateStatus: () => true
        });
    } catch (error) {
        // Axios errors contain the complete token-bearing request URL/config.
        if (error.response) response = error.response;
        else throw Object.assign(new Error(`SP07 không kết nối được (${['ETIMEDOUT', 'ECONNABORTED', 'ECONNRESET', 'ENOTFOUND', 'ECONNREFUSED', 'EAI_AGAIN'].includes(error.code) ? error.code : 'network'})`), { code: 'SP07_NETWORK_ERROR', httpStatus: 502 });
    }
    const data = response.data;
    if (response.status && (response.status < 200 || response.status >= 300) || data?.status !== 'SUCCESS' || Number(data.statusCode) !== 200) throw providerError(response, source);
    if (typeof data.proxy !== 'string' || !data.proxy.trim()) throw Object.assign(new Error('SP07 không trả proxy HTTP hợp lệ'), { code: 'SP07_INVALID_RESPONSE' });
    return { endpoint: data.proxy.trim(), ip: typeof data.ip_real === 'string' ? data.ip_real : null,
        country: String(data.country || ''), expiresAt: Date.now() + Math.max(0, Number(data.time_seconds_to_die) || 0) * 1000,
        fetchedAt: Date.now() };
}
module.exports = { tokenInfo, requestProxy };
