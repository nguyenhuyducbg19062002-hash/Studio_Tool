function readRpc(text, rpc) {
    let nullResult = false, envelopeCode;
    for (const line of String(text).split('\n')) {
        let chunks; try { chunks = JSON.parse(line.trim()); } catch (_) { continue; }
        if (!Array.isArray(chunks)) continue;
        for (const chunk of chunks) {
            if (!Array.isArray(chunk)) continue;
            if (chunk[0] === 'e') envelopeCode = chunk[1];
            if (chunk[0] !== 'wrb.fr' || chunk[1] !== rpc) continue;
            if (chunk[2] === null) { nullResult = true; continue; }
            let payload = chunk[2];
            if (typeof payload === 'string') { try { payload = JSON.parse(payload); } catch (_) {} }
            return { hasResult: true, payload, nullResult: false };
        }
    }
    return { hasResult: false, nullResult, envelopeCode };
}
module.exports = { readRpc };
