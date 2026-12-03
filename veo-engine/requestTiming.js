// Stamp at HTTP entry, before authentication/body parsing. Never trust client timestamps.
function stampRequest(req, res, next) {
    if (req.receivedAtMs === undefined) req.receivedAtMs = Date.now();
    next();
}
module.exports = { stampRequest };
