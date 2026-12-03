// The desktop uses the same redacted diagnostics as the original admin console.
function install(app) {
    app.get('/api/studio/events', (req, res) => res.set('Cache-Control', 'no-store').json({ success: true, ...require('./adminDebug').read(Math.max(0, Number(req.query.since) || 0)) }));
    app.get('/api/studio/jobs', (req, res) => res.set('Cache-Control', 'no-store').json({ success: true, ...require('./jobDiagnostics').list({ status: String(req.query.status || 'all'), query: String(req.query.q || '').slice(0, 200), page: Math.max(1, Number.parseInt(req.query.page, 10) || 1) }) }));
    app.get('/api/studio/jobs/:id', (req, res) => {
        const job = require('./jobDiagnostics').get(req.params.id);
        if (!job) return res.status(404).json({ success: false, error: 'Không còn chi tiết tác vụ trong phiên chạy này.' });
        return res.set('Cache-Control', 'no-store').json({ success: true, job });
    });
    app.get('/api/studio/models', (req, res) => res.json({ success: true, images: Object.keys(require('./bananaModels').CANONICAL_MODELS), videos: require('./studioScope').VIDEO_MODELS }));
}
module.exports = { install };
