'use strict';
// "Kịch bản hàng loạt": one project folder = scene list + reference images + videos.
// Uses studio.js helpers ($, h, api, busy, toast, report, addLog, state, submitTask,
// runAccounts, setPaused, waitWhilePaused, persist, renderTasks).
(function () {
    const P = {
        root: localStorage.getItem('project.root') || '', manifest: null, scenes: null, refs: null,
        tab: ['refs', 'analysis'].includes(localStorage.getItem('project.tab')) ? localStorage.getItem('project.tab') : 'clips', book: null, bookSig: '', bookOpen: new Map(), returnTo: null,
        analyses: [], probes: {}, claude: null, ovSig: '', ovCollapsed: localStorage.getItem('project.ovCollapsed') === '1', ovMissingOnly: localStorage.getItem('project.ovMissingOnly') === '1', selected: new Set(), pendSel: new Set(), refSel: new Set(), outfitWait: new Map(), version: 0, sceneSig: '', refSig: '', loading: false, editing: null, flagging: null, uploading: null
    };
    const STATUS = { done: 'Xong', ready: 'Sẵn sàng', missing: 'Thiếu ảnh', error: 'Lỗi', running: 'Đang chạy', queued: 'Chờ lượt', review: 'Chờ duyệt ảnh' };
    const REF_STATUS = { ready: 'Đã có', pending: 'Chờ duyệt', missing: 'Chưa có ảnh', flagged: 'Nghi lỗi' };
    const FLAG_ICON = { celebrity: '🔴', input: '🟠', other: '🟡' };
    const SOURCE = { auto: 'tự tìm', manual: 'chọn tay', missing: 'thiếu', 'manual-missing': 'đã chọn nhưng không còn', invalid: 'sai loại file' };
    const fileUrl = (file, mtime) => `/api/project/file?root=${encodeURIComponent(P.root)}&file=${encodeURIComponent(file)}${mtime ? `&v=${Math.round(mtime)}` : ''}`;
    // Small JPEG for the grid / chips (the viewer keeps fileUrl = the original).
    const thumbUrl = (file, mtime) => `${fileUrl(file, mtime)}&thumb=1`;
    const kind = id => /^CHAR-/.test(id) ? 'Nhân vật' : /^LOC-/.test(id) ? 'Bối cảnh' : /^PROP-/.test(id) ? 'Đạo cụ' : 'Tham chiếu';

    // ---------- open / scan ----------
    async function open(path, viaDialog) {
        const r = viaDialog ? await api('/api/project/choose', {}) : await api('/api/project/open', { path });
        if (r.canceled) return;
        resetFilters();
        setManifest(r);
        if (r.created?.length) toast(`Đã tạo thư mục còn thiếu: ${r.created.join(', ')}`);
        await loadRecent();
        await refresh(true);
    }
    // A filter remembered from another project (e.g. "Nghi lỗi") would make the lists look empty.
    // "Lưu video vào": Videos / phim / … (folders found in the project, or the one picked by hand).
    function renderVideoDir() {
        const item = P.manifest?.items?.videosDir, wrap = $('clip-video-dir-wrap');
        const options = item ? [...(item.candidates || [])] : [];
        if (item?.path && item.found && !options.some(c => c.path === item.path)) options.unshift({ path: item.path, relative: item.relative });
        wrap.hidden = !options.length;
        $('clip-video-dir').innerHTML = options.map(c => `<option value="${h(c.path)}" ${c.path === item.path ? 'selected' : ''}>${h(c.relative)}</option>`).join('');
    }
    function resetFilters() {
        $('clip-filter').value = 'all'; $('clip-search').value = '';
        $('ref-filter').value = 'all'; $('ref-search').value = '';
        P.selected.clear(); P.pendSel.clear(); P.refSel.clear(); P.sceneSig = ''; P.refSig = ''; P.ovSig = '';
    }
    function setManifest(m) {
        P.manifest = m; P.root = m.root;
        loadWait();
        renderVideoDir();
        try { localStorage.setItem('project.root', m.root); } catch (_) {}
        const s = m.settings || {};
        if (s.videoModel) $('project-video-model').value = s.videoModel;
        if (s.aspectRatio) $('project-aspect').value = s.aspectRatio;
        if (s.imageModel) $('project-image-model').value = s.imageModel;
        renderManifest();
    }
    async function loadRecent() {
        const r = await api('/api/project/recent');
        $('project-recent').innerHTML = '<option value="">Dự án gần đây…</option>' + r.projects.map(p => `<option value="${h(p.path)}" ${p.exists ? '' : 'disabled'}>${h(p.name)}${p.exists ? '' : ' (không còn)'} · ${h(p.path)}</option>`).join('');
    }
    // ---------- remove projects from the app (files on disk are kept) ----------
    const samePath = (a, b) => String(a || '').replace(/[\\/]+$/, '').toLowerCase() === String(b || '').replace(/[\\/]+$/, '').toLowerCase();
    async function openManage() {
        const r = await api('/api/project/recent');
        P.recent = r.projects;
        renderManage();
        if (!$('project-manage-dialog').open) $('project-manage-dialog').showModal();
    }
    function renderManage() {
        const list = P.recent || [];
        $('project-manage-missing').hidden = !list.some(p => !p.exists);
        $('project-manage-list').innerHTML = list.length ? list.map(p => {
            const current = samePath(p.path, P.root);
            return `<div class="project-manage-row${current ? ' current' : ''}${p.exists ? '' : ' gone'}"><div><b>${h(p.name)}</b>${current ? ' <span class="badge">đang mở</span>' : ''}${p.exists ? '' : ' <span class="badge failed">không còn thư mục</span>'}<div class="path">${h(p.path)}</div></div><button type="button" class="danger" data-project-remove="${h(p.path)}">🗑 Xóa</button></div>`;
        }).join('') : '<p class="hint">Chưa có dự án nào trong app.</p>';
    }
    function closeProject() {
        P.root = ''; P.manifest = null; P.refs = null; P.scenes = null; P.book = null; P.analyses = []; P.probes = {};
        try { localStorage.removeItem('project.root'); } catch (_) {}
        resetFilters();
        $('project-refs').innerHTML = ''; $('project-analysis').innerHTML = ''; $('project-unmatched').innerHTML = '';
        renderManifest(); render(true);
    }
    async function removeProjects(paths) {
        const closing = paths.some(p => samePath(p, P.root));
        if (closing && sceneTasks().some(active)) throw new Error('Dự án đang mở còn cảnh đang chạy. Hãy chờ xong hoặc bấm Dừng rồi mới xóa.');
        let projects = P.recent || [];
        for (const path of paths) projects = (await api('/api/project/recent/remove', { path })).projects;
        P.recent = projects;
        if (closing) closeProject();
        renderManage();
        await loadRecent();
        toast(paths.length > 1 ? `Đã xóa ${paths.length} dự án khỏi app.` : 'Đã xóa dự án khỏi app (file trên máy vẫn giữ).');
    }
    function renderManifest() {
        const m = P.manifest;
        $('project-name').textContent = m ? m.name : 'Chưa mở dự án';
        $('project-path').textContent = m ? m.root : '';
        for (const id of ['project-rescan', 'project-open-folder']) $(id).disabled = !m;
        $('project-paths-toggle').hidden = !m; $('project-controls').hidden = !m; $('project-tabs').hidden = !m; $('project-accounts').hidden = !m;
        if (!m) { $('project-paths').hidden = true; return; }
        const items = Object.values(m.items);
        const missing = items.filter(i => i.required && !i.found).length, ambiguous = items.filter(i => i.ambiguous).length;
        $('project-paths-toggle').textContent = missing ? `⚠ Đường dẫn · thiếu ${missing}` : ambiguous ? `⚠ Đường dẫn · ${ambiguous} mục cần chọn` : `Đường dẫn · ${items.filter(i => i.found).length}/${items.length}`;
        $('project-paths-toggle').classList.toggle('danger', !!(missing || ambiguous));
        if (missing || ambiguous) $('project-paths').hidden = false;
        $('project-items').innerHTML = items.map(i => {
            const state = !i.found ? (i.required ? 'missing' : 'absent') : i.ambiguous ? 'ambiguous' : 'ok';
            const info = i.info?.count ? ` · ${i.info.count} dòng` : '';
            const candidates = i.ambiguous ? `<select data-project-candidate="${h(i.key)}">${i.candidates.map(c => `<option value="${h(c.path)}" ${c.path === i.path ? 'selected' : ''}>${h(c.relative)}</option>`).join('')}</select>` : '';
            return `<div class="project-item ${state}"><div><b>${h(i.label)}</b>${i.required ? ' <span class="req">bắt buộc</span>' : ''}<div class="path">${i.path ? h(i.relative) + h(info) : '<span class="danger-text">Không tìm thấy</span>'}${i.error ? ` · <span class="danger-text">${h(i.error)}</span>` : ''}</div></div><span class="source ${h(i.source)}">${h(i.ambiguous ? 'nhiều file, hãy chọn' : SOURCE[i.source] || i.source)}</span>${candidates}<div class="actions"><button data-project-choose="${h(i.key)}">Chọn…</button>${i.source.startsWith('manual') ? `<button data-project-auto="${h(i.key)}" title="Bỏ đường dẫn chọn tay, quay về tự tìm">Tự tìm</button>` : ''}</div></div>`;
        }).join('');
        $('project-run').disabled = !m.ready;
        $('project-run').title = m.ready ? '' : `Thiếu: ${m.missingRequired.map(i => i.label).join(', ')}`;
    }

    // ---------- data ----------
    async function refresh(force) {
        if (!P.root || P.loading) return;
        P.loading = true;
        try {
            const m = await api('/api/project/scan', { path: P.root });
            P.manifest = m; renderManifest();
            const model = $('project-video-model').value;
            const [refs, scenes] = await Promise.all([
                api('/api/project/references', { root: P.root }),
                m.items.videoPrompts.found ? api('/api/project/scenes', { root: P.root, model }).catch(e => ({ error: e.message })) : Promise.resolve(null)
            ]);
            P.refs = refs; P.scenes = scenes && !scenes.error ? scenes : null;
            if (P.scenes?.now) P.clockOffset = Date.now() - P.scenes.now;
            const [analyses, probes] = await Promise.all([api('/api/project/analysis-book', { root: P.root }).catch(() => ({ analyses: [], open: 0 })), api('/api/project/probes', { root: P.root }).catch(() => ({ probes: {} }))]);
            P.book = analyses; P.analyses = analyses.analyses || []; P.probes = probes.probes || {};
            if (scenes?.error) addLog('error', `[DỰ ÁN] ${scenes.error}`);
            render(force);
            runOutfitWait();
            const v = await api('/api/project/watch', { root: P.root }).catch(() => null);
            if (v) P.version = v.version;
        } catch (e) {
            if (force) report(e);
            if (e.status === 400 && /Không mở được/.test(e.message)) { P.manifest = null; renderManifest(); }
        } finally { P.loading = false; }
    }
    function render(force) {
        $('project-empty').hidden = !!P.manifest;
        renderCounts(); renderOverview(force); renderTab(); renderClips(force); renderRefs(force); renderBook(force); updateProgress();
    }
    // ---------- reference overview: every Reference ID at a glance ----------
    const GROUPS = [['CHAR', 'Nhân vật'], ['LOC', 'Bối cảnh'], ['PROP', 'Đạo cụ'], ['', 'Khác']];
    const OV_RANK = { missing: 0, flagged: 1, pending: 2, ready: 3 };
    const OV_ICON = { missing: '⚠', flagged: '⚑', pending: '⏳', ready: '✓' };
    const OV_LABEL = { missing: 'thiếu ảnh', flagged: 'nghi lỗi', pending: 'chờ duyệt', ready: 'đã có' };
    function groupOf(id) { const g = GROUPS.find(([prefix]) => prefix && id.startsWith(prefix + '-')); return g ? g[0] : ''; }
    function renderOverview(force) {
        const box = $('ref-overview');
        if (!P.manifest || !P.refs) { box.hidden = true; return; }
        box.hidden = false;
        const refs = P.refs.references, c = P.refs.counts;
        const have = refs.filter(r => r.active && !r.replacing).length;
        const sig = JSON.stringify([P.ovCollapsed, P.ovShowComplete, P.ovMissingOnly, refs.map(r => [r.id, r.status, r.uses])]);
        if (!force && sig === P.ovSig) return;
        P.ovSig = sig;
        const complete = !c.missing && !c.pending && !c.flagged && refs.length > 0;
        // A complete project shows one green line unless the list is opened on purpose.
        const collapsed = complete ? !P.ovShowComplete : P.ovCollapsed;
        const parts = [`<b>${have}/${c.total}</b> đã có`, c.missing ? `<span class="ov-missing">${c.missing} thiếu</span>` : '', c.pending ? `${c.pending} chờ duyệt` : '', c.flagged ? `<span class="ov-flagged">${c.flagged} nghi lỗi</span>` : ''].filter(Boolean).join(' · ');
        const percent = c.total ? Math.round(have * 100 / c.total) : 0;
        const head = `<div class="ov-head"><span class="ov-title">${complete ? '✓ Đủ' : 'Ảnh tham chiếu:'}</span> <span class="ov-summary">${complete ? `<b>${c.total}/${c.total}</b> ảnh tham chiếu` : parts}</span><div class="ov-bar" title="${percent}%"><i style="width:${percent}%"></i></div>${refs.length && !complete ? `<label class="check ov-only"><input type="checkbox" id="ov-missing-only" ${P.ovMissingOnly ? 'checked' : ''}>Chỉ hiện ảnh thiếu</label>` : ''}<button type="button" id="ov-toggle">${collapsed ? (complete ? '▾ Xem danh sách' : '▾ Mở rộng') : '▴ Thu gọn'}</button></div>`;
        box.classList.toggle('complete', complete);
        if (!refs.length) { box.innerHTML = `${head}<p class="hint">Dự án chưa có danh sách ảnh tham chiếu.</p>`; return; }
        if (collapsed) { box.innerHTML = head; return; }
        const rows = GROUPS.map(([prefix, label]) => {
            const items = refs.filter(r => groupOf(r.id) === prefix);
            if (!items.length) return '';
            const groupHave = items.filter(r => r.active && !r.replacing).length;
            const shown = items.filter(r => !P.ovMissingOnly || r.status !== 'ready')
                .map((r, i) => [r, i]).sort((a, b) => OV_RANK[a[0].status] - OV_RANK[b[0].status] || a[1] - b[1]).map(([r]) => r);
            const chips = shown.map(r => `<button type="button" class="ov-chip ${h(r.status)}" data-ov-id="${h(r.id)}" aria-label="${h(r.id)} ${OV_LABEL[r.status]}">${OV_ICON[r.status]} ${h(r.id.replace(prefix ? prefix + '-' : '', ''))}</button>`).join('');
            return `<div class="ov-row"><div class="ov-group ${groupHave === items.length ? 'full' : ''}">${label}<b>${groupHave}/${items.length}</b></div><div class="ov-chips">${chips || '<span class="hint">✓ đủ ảnh</span>'}</div></div>`;
        }).join('');
        box.innerHTML = `${head}<div class="ov-rows">${rows}</div>`;
    }
    function showRefCard(id) {
        P.tab = 'refs'; try { localStorage.setItem('project.tab', P.tab); } catch (_) {}
        $('ref-filter').value = 'all'; $('ref-search').value = '';
        renderTab(); renderRefs(true);
        const card = document.querySelector(`.ref-card[data-ref="${CSS.escape(id)}"]`);
        if (!card) return;
        card.scrollIntoView({ block: 'center', behavior: 'smooth' });
        card.classList.remove('pulse'); void card.offsetWidth; card.classList.add('pulse');
    }
    function showHover(chip) {
        const r = P.refs?.references.find(x => x.id === chip.dataset.ovId), box = $('ref-hover');
        if (!r) return;
        const shown = r.active || r.pending[0];
        box.innerHTML = `${shown ? `<img decoding="async" src="${thumbUrl(shown.path, shown.mtime)}" alt="">` : '<div class="ref-hover-empty">Chưa có ảnh</div>'}<div><b>${h(r.id)}</b>${r.name ? ` ${h(r.name)}` : ''} · ${OV_LABEL[r.status]}${r.flag ? ` (${h(r.flag.label)})` : ''}</div><div class="hint">${h(r.note || '')}</div><div class="hint">Dùng trong ${r.uses} cảnh · bấm để xem thẻ</div>`;
        const rect = chip.getBoundingClientRect();
        box.hidden = false;
        const left = Math.min(window.innerWidth - box.offsetWidth - 12, Math.max(12, rect.left));
        box.style.left = `${left}px`; box.style.top = `${rect.bottom + 6}px`;
    }
    function renderCounts() {
        const c = P.scenes?.counts, r = P.refs?.counts, wait = queued();
        const waitingReady = c ? [...wait.keys()].filter(k => P.scenes.scenes.find(s => s.key === k)?.status === 'ready').length : 0;
        const chip = (cls, label, value, filter) => `<button class="count-chip ${cls}" data-count-filter="${filter}"><b>${value}</b>${label}</button>`;
        const countsHtml = (c ? [chip('done', 'Xong', c.done, 'clips:done'), chip('ready', 'Sẵn sàng', c.ready, 'clips:ready'), chip('missing', 'Thiếu ảnh', c.missing, 'clips:missing'), ...(c.review ? [chip('review', 'Chờ duyệt ảnh', c.review, 'clips:review')] : []), chip('error', 'Lỗi', c.error, 'clips:error'), chip(`running${c.running ? ' live' : ''}`, 'Đang chạy', c.running, 'clips:running'), ...(wait.size ? [chip('queued', 'Chờ lượt', wait.size, 'clips:queued')] : [])].join('') : '<span class="hint">Chưa đọc được danh sách cảnh.</span>')
            + (r ? `<span class="divider"></span>${chip('ref-missing', 'Ảnh thiếu', r.missing, 'refs:missing')}${chip('ref-pending', 'Chờ duyệt', r.pending, 'refs:pending')}${chip('ref-flagged', 'Nghi lỗi', r.flagged, 'refs:flagged')}` : '');
        if ($('project-counts')._html !== countsHtml) { $('project-counts')._html = countsHtml; $('project-counts').innerHTML = countsHtml; }
        $('tab-clips-count').textContent = c ? c.total : 0;
        const open = P.book?.open || 0; $('tab-analysis-count').hidden = !P.book?.analyses?.length; $('tab-analysis-count').textContent = open ? `${open} việc` : '✓'; $('tab-analysis-count').classList.toggle('alert', !!open); $('tab-analysis-count').classList.toggle('ok', !open);
        const alert = r ? r.missing + r.flagged : 0;
        $('tab-refs-count').textContent = r ? `${P.refs.references.filter(x => x.active && !x.replacing).length}/${r.total}` : '0';
        $('tab-refs-count').hidden = !r; $('tab-refs-count').classList.toggle('alert', !!alert); $('tab-refs-count').classList.toggle('ok', !alert);
        $('ref-generate-missing').textContent = `✦ Tạo bằng AI các ảnh còn thiếu (${r ? r.missing : 0})`;
        $('ref-generate-missing').disabled = !r || !r.missing;
        $('project-run').textContent = P.sending ? `⏳ Đang gửi ${P.sending.sent}/${P.sending.total}…` : `▶ Chạy ${c ? c.ready - waitingReady : 0} cảnh`;
        $('project-rerun-errors').textContent = `↺ Làm lại lỗi (${c ? c.error : 0})`;
        $('project-rerun-errors').disabled = !c || !c.error;
        $('project-analyze-all').hidden = !c || !c.error;
        const nav = $('project-nav-count'); nav.hidden = !c; if (c) nav.textContent = `${c.done}/${c.total}`;
        const accounts = runAccounts();
        $('project-accounts').innerHTML = accounts.length ? `Tài khoản: <b>${h(accounts.join(', '))}</b> <span class="muted">(đổi ở góc trên hoặc “Chạy nhiều tài khoản” trong Sáng tạo)</span>${state.paused ? ' · <b class="danger-text">Đang tạm dừng</b>' : ''}` : '<span class="danger-text">Chưa chọn tài khoản Pro / Ultra ở góc trên.</span>';
    }
    function renderTab() {
        document.querySelectorAll('[data-ptab]').forEach(b => b.classList.toggle('active', b.dataset.ptab === P.tab));
        $('clip-toolbar').hidden = P.tab !== 'clips'; $('ref-toolbar').hidden = P.tab !== 'refs'; $('analysis-toolbar').hidden = P.tab !== 'analysis';
        $('project-clips').hidden = P.tab !== 'clips' || !P.manifest; $('project-refs').hidden = P.tab !== 'refs' || !P.manifest; $('project-analysis').hidden = P.tab !== 'analysis' || !P.manifest;
        $('project-unmatched').hidden = P.tab !== 'refs' || !P.refs?.unmatched?.length;
    }

    // ---------- clips ----------
    // ---------- live run progress ----------
    // Scenes sent from this screen wait in the backend queue ("Chờ lượt") until an account slot is
    // free; then the backend reports each real step (upload, submit, Google rendering, save).
    const STAGE = { start: 'Đang bắt đầu', upload: 'Đang tải ảnh tham chiếu lên Google', submit: 'Đang gửi yêu cầu tới Google', render: 'Google đang tạo video', retry: 'Google bận, đang thử lại', save: 'Đang lưu video vào thư mục Videos' };
    const clock = sec => { sec = Math.max(0, Math.round(sec)); return `${Math.floor(sec / 60)}:${String(sec % 60).padStart(2, '0')}`; };
    const serverNow = () => Date.now() - (P.clockOffset || 0);
    const sceneTasks = () => state.tasks.filter(t => t.project?.root === P.root && t.endpoint === '/generate-video' && t.project.key);
    // key -> { position, since } for scenes sent but not started yet.
    function queued() {
        const map = new Map(), runningKeys = new Set((P.scenes?.scenes || []).filter(s => s.status === 'running').map(s => s.key));
        for (const t of sceneTasks().filter(active).sort((a, b) => a.createdAt - b.createdAt)) {
            if (runningKeys.has(t.project.key) || map.has(t.project.key)) continue;
            map.set(t.project.key, { position: map.size + 1, since: t.createdAt, sending: t.status === 'submitting', started: t.status === 'running' });
        }
        return map;
    }
    const statusOf = (s, q) => s.status !== 'running' && q.has(s.key) ? 'queued' : s.status;
    function progressHtml(s, q) {
        if (s.status === 'running' && s.progress) {
            const p = s.progress, now = serverNow(), elapsed = (now - p.startedAt) / 1000, typical = P.scenes.typicalSeconds;
            const quiet = (now - p.beat) / 1000;
            const pct = p.stage === 'save' ? 98 : typical ? Math.min(95, elapsed / typical * 100) : null;
            const step = `${STAGE[p.stage] || p.stage}${p.stage === 'upload' && p.uploadTotal ? ` ${Math.min(p.uploaded + 1, p.uploadTotal)}/${p.uploadTotal}` : ''}${p.stage === 'render' && p.renderAt ? ` · ${clock((now - p.renderAt) / 1000)}` : ''}`;
            const eta = typical ? (elapsed < typical ? `còn khoảng ${clock(typical - elapsed)}` : `lâu hơn thường lệ (thường ~${clock(typical)})`) : 'chưa có số liệu để ước tính';
            const pulse = quiet > 90 ? `<span class="danger-text">⚠ ${clock(quiet)} chưa nhận phản hồi, có thể đang kẹt</span>` : `<span class="live-dot"></span>cập nhật ${Math.max(0, Math.round(quiet))}s trước`;
            return `<div class="run-prog"><div class="run-line"><span class="spinner"></span><b>${h(step)}</b><span class="run-time">${clock(elapsed)}</span></div><div class="run-bar ${pct === null ? 'indeterminate' : ''}"><i style="width:${pct === null ? 100 : pct.toFixed(1)}%"></i></div><div class="run-meta">${p.account ? `${h(p.account)} · ` : ''}${eta}${p.retries ? ` · đã thử lại ${p.retries} lần${p.lastError ? ` (${h(p.lastError)})` : ''}` : ''} · ${pulse}</div></div>`;
        }
        if (s.status === 'running') return '<div class="run-prog"><div class="run-line"><span class="spinner"></span><b>Đang chạy</b></div></div>';
        const w = q.get(s.key);
        if (!w) return '';
        const text = w.sending ? 'Đang gửi vào hàng chờ…' : w.started ? 'Đã tới lượt, đang bắt đầu…' : `Chờ lượt · thứ ${w.position} trong hàng`;
        return `<div class="run-prog queued"><div class="run-line">⏳ <b>${text}</b><span class="run-time">chờ ${clock((Date.now() - w.since) / 1000)}</span></div></div>`;
    }
    function renderRunbar(q) {
        const bar = $('project-runbar');
        if (!P.scenes || !P.run) { bar.hidden = true; return; }
        const run = P.run, tasks = sceneTasks().filter(t => t.createdAt >= run.startedAt);
        const ok = tasks.filter(t => t.status === 'succeeded').length, bad = tasks.filter(t => t.status === 'failed').length, stopped = tasks.filter(t => t.status === 'cancelled').length;
        const runningScenes = P.scenes.scenes.filter(s => s.status === 'running');
        const waiting = q.size, total = Math.max(run.total, tasks.length);
        const live = runningScenes.length || waiting || P.sending;
        const beat = runningScenes.map(s => s.progress?.beat || 0).reduce((a, b) => Math.max(a, b), 0);
        const quiet = beat ? (serverNow() - beat) / 1000 : null;
        const pct = total ? (ok + bad + stopped) / total * 100 : 0;
        let head;
        if (P.sending) head = `<span class="spinner"></span>Đang gửi cảnh vào hàng chờ <b>${P.sending.sent}/${P.sending.total}</b>…`;
        else if (state.paused && live) head = '⏸ <b>Đang tạm dừng</b>: không gửi thêm cảnh mới, cảnh đang chạy vẫn chạy nốt.';
        else if (live) head = `<span class="spinner"></span><b>Đang chạy ${runningScenes.length} cảnh</b>${waiting ? ` · ${waiting} chờ lượt` : ''}`;
        else head = '✓ <b>Lần chạy đã kết thúc</b>';
        const google = live && quiet !== null ? (quiet > 90 ? ` · <span class="danger-text">⚠ ${clock(quiet)} chưa nhận phản hồi từ Google</span>` : ` · <span class="live-dot"></span>Google phản hồi ${Math.round(Math.max(0, quiet))}s trước`) : '';
        bar.hidden = false;
        bar.className = `project-runbar ${live ? 'live' : 'ended'}`;
        const html = `<div class="runbar-line"><span class="runbar-head">${head}</span><span class="runbar-stats">Lần chạy này: <b class="ok-text">${ok} xong</b>${bad ? ` · <b class="danger-text">${bad} lỗi</b>` : ''}${stopped ? ` · ${stopped} đã dừng` : ''} / ${total} cảnh · bắt đầu ${new Date(run.startedAt).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' })}${google}</span>${live ? '' : '<button type="button" class="link" data-runbar-close>Ẩn</button>'}</div><div class="run-bar total"><i style="width:${pct.toFixed(1)}%"></i></div>`;
        if (bar._html !== html) { bar._html = html; bar.innerHTML = html; }
    }
    // Cheap in-place update every second: timers, steps and the run bar, without redrawing the list.
    function updateProgress() {
        if (state.view !== 'project' || !P.scenes) return;
        const q = queued(), byKey = new Map(P.scenes.scenes.map(s => [s.key, s]));
        for (const slot of document.querySelectorAll('[data-run-slot]')) {
            const s = byKey.get(slot.dataset.runSlot); if (!s) continue;
            const html = progressHtml(s, q);
            if (slot._html !== html) { slot._html = html; slot.innerHTML = html; }
        }
        renderRunbar(q);
    }
    function visibleScenes() {
        if (!P.scenes) return [];
        const filter = $('clip-filter').value, q = $('clip-search').value.trim().toLowerCase(), wait = queued();
        return P.scenes.scenes.filter(s => (filter === 'all' || statusOf(s, wait) === filter) && (!q || [s.key, s.segment, s.summary, s.refs.join(' '), s.lastAttempt?.publicCode, s.lastAttempt?.code, s.lastAttempt?.title, s.prompt].join(' ').toLowerCase().includes(q)));
    }
    function clipHtml(s, q = queued()) {
        const status = statusOf(s, q);
        const chips = s.images.map(i => `<span class="ref-chip ${i.path ? (i.replacing ? 'review' : i.flagged ? 'flagged' : '') : 'missing'}" title="${h(i.path ? (i.replacing ? 'Có ảnh mới chờ duyệt' : i.flagged ? 'Ảnh đang bị đánh dấu nghi lỗi' : i.path) : 'Chưa có ảnh')}">${i.path ? (i.replacing ? '⏳ ' : i.flagged ? '⚑ ' : '') : '⚠ '}${h(i.id)}</span>`).join('');
        const review = s.reviewRefs?.length && !s.videos.length ? `<div class="hint review-text">⏳ Chờ duyệt ảnh mới ${s.reviewRefs.map(id => `<button class="link" data-goto-ref="${h(id)}">${h(id)}</button>`).join(', ')}: Duyệt hoặc Bỏ ảnh đó rồi cảnh này mới chạy.</div>` : '';
        const last = s.lastAttempt;
        // The video was made but could not be saved: download the same one again (no credit).
        const lost = last?.code === 'SAVE_FAILED' && last.downloadUrls?.length && s.status !== 'running';
        const lostHtml = lost ? `<div class="clip-error">⚠ Lần chạy lúc ${h(new Date(last.at).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }))} đã tạo xong video nhưng app chưa lưu được về máy.<div class="hint">Bấm “⤓ Tải lại video” để tải đúng video đó về (không tạo mới, không tốn credit).</div></div>` : '';
        const error = s.status === 'error' && last && !lost ? `<div class="clip-error">${h(last.title || 'Lỗi')}${last.publicCode ? ` · <code>${h(last.publicCode)}</code>` : ''}${last.hint ? `<div class="hint">${h(last.hint)}</div>` : ''}</div>` : '';
        const fixed = s.fixedAfterError ? '<div class="hint ok-text">Đã sửa sau lần lỗi trước · sẵn sàng chạy lại</div>' : '';
        const many = s.tooManyImages ? `<div class="danger-text hint">Cần ${s.tooManyImages.count} ảnh, model đang chọn chỉ nhận ${s.tooManyImages.max}: đổi sang Omi 1.2.</div>` : '';
        const duration = s.duration ? `${s.duration}s` : '—';
        const verdict = analysisFor({ key: s.key });
        const analysis = verdict && last?.status === 'error' ? `<div class="clip-verdict">${verdictBadge(verdict)} ${h(verdict.result.summary.slice(0, 180))}${verdict.result.summary.length > 180 ? '…' : ''} <button class="link" data-analysis-open="${h(verdict.file)}">Xem phân tích</button>${verdict.result.cause === 'app' ? ` <button class="link" data-scene-report="${h(s.key)}">Xuất báo cáo lỗi</button>` : ''}</div>` : '';
        const analyzeButton = last?.status === 'error' && !s.videos.length ? `<button data-scene-analyze="${h(s.key)}" title="Claude tìm nguyên nhân lỗi">🔍 Phân tích</button>` : '';
        return `<div class="clip-row ${h(status)}" data-scene="${h(s.key)}"><label class="check"><input type="checkbox" data-scene-select="${h(s.key)}" ${P.selected.has(s.key) ? 'checked' : ''}></label><div class="clip-key">${h(s.key)}</div><div class="clip-main"><div class="clip-summary">${h(s.summary || s.prompt.slice(0, 160))}${s.promptEdited ? ' <span class="badge">prompt đã sửa</span>' : ''}</div><div class="ref-chips">${chips || '<span class="muted">Không dùng ảnh tham chiếu</span>'}</div>${lostHtml}${error}${review}${analysis}${fixed}${many}<div class="run-slot" data-run-slot="${h(s.key)}">${progressHtml(s, q)}</div></div><div class="clip-duration">${h(duration)}</div><div class="clip-status"><span class="status-pill ${h(status)}">${h(STATUS[status] || status)}</span>${s.videos.length > 1 ? `<small>${s.videos.length} bản</small>` : ''}</div><div class="clip-actions">${lost ? `<button class="primary" data-scene-redownload="${h(s.key)}">⤓ Tải lại video</button>` : ''}${analyzeButton}${s.videos.length ? `<button data-scene-video="${h(s.key)}">▶ Xem</button>` : ''}<button data-scene-prompt="${h(s.key)}">Prompt</button>${status !== 'running' && status !== 'queued' ? `<button data-scene-rerun="${h(s.key)}" ${s.missingRefs.length ? 'disabled title="Thiếu ảnh tham chiếu"' : s.reviewRefs?.length ? 'disabled title="Chờ duyệt ảnh mới"' : ''}>${s.status === 'ready' ? '▶ Chạy' : '↺ Làm lại'}</button>` : ''}</div></div>`;
    }
    function renderClips(force) {
        if (!P.scenes) { $('project-clips').innerHTML = P.manifest && !P.manifest.items.videoPrompts.found ? '<p class="danger-text">Chưa có danh sách cảnh: chọn file prompt video ở mục “Đường dẫn dự án”.</p>' : ''; return; }
        const list = visibleScenes(), q = queued();
        const sig = JSON.stringify([$('clip-filter').value, $('clip-search').value, [...P.selected], list.map(s => [s.key, statusOf(s, q), s.videos.length, s.promptEdited, s.images.map(i => i.path + i.flagged + i.replacing), s.lastAttempt?.at, s.lastAttempt?.code, s.tooManyImages]), P.analyses.map(a => a.file)]);
        if (!force && sig === P.sceneSig) return;
        P.sceneSig = sig;
        $('project-clips').innerHTML = list.length ? list.map(s => clipHtml(s, q)).join('') : emptyFilter('clip', `Không có cảnh ${($('clip-filter').value !== 'all' ? FILTER_NAMES[$('clip-filter').value] : '')}${$('clip-search').value ? ` khớp “${$('clip-search').value}”` : ''}.`);
        $('clip-select-all').checked = list.length > 0 && list.every(s => P.selected.has(s.key));
        $('clip-run-selected').disabled = !P.selected.size;
        $('clip-run-selected').textContent = `▶ Chạy cảnh đã chọn${P.selected.size ? ` (${P.selected.size})` : ''}`;
        $('clip-rerun-selected').disabled = !P.selected.size;
        $('clip-rerun-selected').textContent = `↺ Làm lại cảnh đã chọn${P.selected.size ? ` (${P.selected.size})` : ''}`;
    }

    const FILTER_NAMES = { 'live:making,queued': 'đang tạo / chờ lượt', 'live:waitBase': 'chờ ảnh chính', 'live:failed': 'tạo lỗi', all: 'Tất cả', ready: 'Sẵn sàng', missing: 'Thiếu ảnh', error: 'Lỗi', running: 'Đang chạy', done: 'Xong', pending: 'Chờ duyệt', flagged: 'Nghi lỗi' };
    function emptyFilter(kind, text) { return `<div class="empty-filter"><p>${h(text.replace(/\s+/g, ' '))}</p><button type="button" data-filter-reset="${kind}">${kind === 'ref' ? 'Xem tất cả ảnh' : 'Xem tất cả cảnh'}</button></div>`; }
    // ---------- reference cards ----------
    // ---------- what each reference image is doing right now ----------
    //   making   – the AI image is being generated now
    //   queued   – sent, waits for a free slot / account
    //   waitBase – an outfit waiting for its main image (ảnh chính): being made, waiting for Duyệt…
    //   review   – a new image waits for Duyệt
    //   failed   – the last AI generation failed (no newer try)
    // Running all: CHAR-X-1 is made → "chờ duyệt"; CHAR-X-2 shows "chờ ảnh chính CHAR-X-1" and
    // starts by itself right after CHAR-X-1 is approved.
    function refTask(id) {
        let last = null;
        for (const t of state.tasks) if (t.endpoint === '/generate-image-pro' && t.project?.root === P.root && t.project.key === id && (!last || t.createdAt > last.createdAt)) last = t;
        return last;
    }
    function refLive(r, byId) {
        const t = refTask(r.id);
        if (t && active(t)) return t.status === 'running' ? { state: 'making', text: `🎨 Đang tạo ảnh${t.account && t.account !== 'auto' ? ` · ${t.account}` : ''}…` } : { state: 'queued', text: '⏱ Đã gửi, chờ lượt tạo…' };
        if (P.outfitWait.has(r.id) && r.base) {
            const base = byId.get(r.base), bt = refTask(r.base);
            const why = bt && active(bt) ? `ảnh chính ${r.base} đang tạo` : base?.pending.length ? `bạn duyệt ảnh chính ${r.base}` : !base?.active ? `ảnh chính ${r.base} (chưa có ảnh)` : `ảnh chính ${r.base}`;
            return { state: 'waitBase', text: `⏳ Chờ ${why} · duyệt xong tự tạo` };
        }
        if (r.pending.length) {
            const waiting = r.variants.filter(v => P.outfitWait.has(v));
            return { state: 'review', text: `👀 Ảnh mới chờ bạn duyệt${waiting.length ? ` · ${waiting.length} trang phục chờ ảnh này (${waiting.join(', ')})` : ''}` };
        }
        if (t && t.status === 'failed') return { state: 'failed', text: `✖ Tạo ảnh lỗi: ${t.explanation?.title || String(t.error || '').slice(0, 120) || 'không rõ'}` };
        return null;
    }
    const LIVE_NAMES = { making: 'Đang tạo', queued: 'Chờ lượt', waitBase: 'Chờ ảnh chính', review: 'Chờ duyệt', failed: 'Tạo lỗi' };
    function liveMap() {
        const byId = new Map((P.refs?.references || []).map(r => [r.id, r])), map = new Map();
        for (const r of P.refs?.references || []) { const l = refLive(r, byId); if (l) map.set(r.id, l); }
        return map;
    }
    function renderRefLive(map) {
        const box = $('ref-live'); if (!box) return;
        const counts = {}; for (const l of map.values()) counts[l.state] = (counts[l.state] || 0) + 1;
        const filters = { making: 'live:making,queued', queued: 'live:making,queued', waitBase: 'live:waitBase', review: 'pending', failed: 'live:failed' };
        const parts = Object.keys(LIVE_NAMES).filter(k => counts[k]).map(k => `<button type="button" class="live-chip live-${k}" data-live-filter="${filters[k]}" title="Lọc các ảnh này"><b>${counts[k]}</b> ${LIVE_NAMES[k]}</button>`);
        box.hidden = !parts.length;
        const html = parts.join('');
        if (box.innerHTML !== html) box.innerHTML = html;
    }
    function visibleRefs() {
        if (!P.refs) return [];
        const filter = $('ref-filter').value, q = $('ref-search').value.trim().toLowerCase();
        const live = filter.startsWith('live:') ? liveMap() : null, want = live ? filter.slice(5).split(',') : null;
        return P.refs.references.filter(r => (filter === 'all' || (live ? want.includes(live.get(r.id)?.state) : r.status === filter)) && (!q || [r.id, r.name, r.note].join(' ').toLowerCase().includes(q)));
    }
    // Checkbox for "Duyệt đã chọn". One ID = one image, so ticking a copy unticks the other copies of that ID.
    const pendCheck = p => `<label class="check pend-check" title="Chọn để duyệt hàng loạt"><input type="checkbox" data-pend-select="${h(p.path)}" ${P.pendSel.has(p.path) ? 'checked' : ''}></label>`;
    const visiblePending = () => visibleRefs().flatMap(r => r.pending.map(p => ({ id: r.id, path: p.path })));
    function renderApproveTools() {
        if (!P.refs) return;
        const all = P.refs.references.filter(r => r.pending.length);
        // Drop ticks for images that were approved / dropped meanwhile.
        const live = new Set(all.flatMap(r => r.pending.map(p => p.path)));
        for (const f of [...P.pendSel]) if (!live.has(f)) P.pendSel.delete(f);
        $('ref-approve-tools').hidden = !all.length;
        const shown = visiblePending();
        // "Chọn hết" ticks the newest copy of each visible ID.
        const newest = visibleRefs().filter(r => r.pending.length).map(r => r.pending[0].path);
        $('ref-select-all').checked = newest.length > 0 && newest.every(f => P.pendSel.has(f));
        $('ref-select-all').disabled = !shown.length;
        $('ref-approve-selected').disabled = !P.pendSel.size;
        $('ref-approve-selected').textContent = `✓ Duyệt đã chọn${P.pendSel.size ? ` (${P.pendSel.size})` : ''}`;
        $('ref-approve-all').textContent = `✓ Duyệt tất cả (${all.length})`;
    }
    function renderGenerateSelected() {
        if (!P.refs) return;
        const known = new Set(P.refs.references.map(r => r.id));
        for (const id of [...P.refSel]) if (!known.has(id)) P.refSel.delete(id);
        $('ref-generate-selected').disabled = !P.refSel.size;
        $('ref-generate-selected').textContent = `✦ Tạo AI ảnh đã chọn${P.refSel.size ? ` (${P.refSel.size})` : ''}`;
    }
    // Ticking only updates the checkboxes (no grid redraw: images would flicker on long lists).
    function syncPendChecks() {
        for (const box of $('project-refs').querySelectorAll('[data-pend-select]')) box.checked = P.pendSel.has(box.dataset.pendSelect);
        renderApproveTools();
    }
    async function approveBulk(files) {
        const all = files === 'all';
        const count = all ? P.refs.references.filter(r => r.pending.length).length : files.length;
        if (!count) return;
        if (!confirm(`Duyệt ${count} ảnh${all ? ' (mỗi ID lấy bản mới nhất)' : ''}?
Ảnh đang dùng sẽ được thay: ảnh cũ cất vào _cu (hoặc _loi nếu nghi lỗi), các bản chờ còn lại của cùng ID vào _bo. Không xóa ảnh nào.`)) return;
        const r = await api('/api/project/references/approve-many', all ? { root: P.root, all: true } : { root: P.root, files });
        P.pendSel.clear();
        const replaced = r.approved.filter(a => a.movedOld).length;
        toast(`Đã duyệt ${r.approved.length} ảnh.${replaced ? ` ${replaced} ảnh cũ đã cất vào _cu/_loi.` : ''}${r.skipped.length ? ` Bỏ qua ${r.skipped.length} bản trùng ID.` : ''}${r.errors.length ? ` ${r.errors.length} ảnh lỗi, xem nhật ký.` : ''}`);
        for (const e of r.errors) addLog('error', `[DỰ ÁN] Không duyệt được ${e.file}: ${e.error}`);
        await refresh(true);
    }
    function refCard(r, live) {
        const shown = r.active || r.pending[0];
        const now = live?.get(r.id);
        const liveHtml = now ? `<div class="ref-live-line live-${h(now.state)}">${h(now.text)}${now.state === 'failed' && r.prompt ? ` <button class="link" data-ref-generate="${h(r.id)}">Tạo lại</button>` : ''}</div>` : '';
        const image = r.replacing ? `<div class="ref-replace"><div class="replace-head"><b>⏳ Ảnh mới chờ duyệt${r.pending.length > 1 ? ` (${r.pending.length} bản, chọn 1)` : ''}</b><span class="hint">Duyệt = thay ảnh đang dùng (ảnh cũ cất vào ${r.flag ? '_loi' : '_cu'}${r.pending.length > 1 ? ', bản còn lại vào _bo' : ''})</span></div><div class="replace-grid">${r.pending.map(p => `<div class="replace-item"><button class="ref-thumb" data-ref-view="${h(p.path)}" title="Xem ảnh lớn"><img loading="lazy" decoding="async" src="${thumbUrl(p.path, p.mtime)}" alt="${h(p.name)}"></button><div class="replace-actions">${pendCheck(p)}<small>${h(p.name)}</small><button class="primary" data-ref-approve="${h(p.path)}">Duyệt</button><button class="danger" data-ref-reject="${h(p.path)}">Bỏ</button></div></div>`).join('')}</div><div class="ref-current"><button class="mini-thumb" data-ref-view="${h(r.active.path)}"><img loading="lazy" decoding="async" src="${thumbUrl(r.active.path, r.active.mtime)}" alt=""></button><span class="hint">Đang dùng: ${h(r.active.name)}${r.flag ? ' · <b class="danger-text">nghi lỗi</b>' : ''}</span></div></div>` : shown ? `<button class="ref-thumb" data-ref-view="${h(shown.path)}" title="Xem ảnh lớn"><img loading="lazy" decoding="async" src="${thumbUrl(shown.path, shown.mtime)}" alt="${h(r.id)}"></button>` : '<div class="ref-thumb empty">🖼 Chưa có ảnh</div>';
        const flag = r.flag ? `<div class="ref-flag ${h(r.flag.type)}" title="${h(r.flag.note || '')}">${FLAG_ICON[r.flag.type] || '🟡'} Nghi ${h(r.flag.label.toLowerCase())}${r.flag.scenes.length ? ` · ${r.flag.scenes.length} cảnh lỗi: ${h(r.flag.scenes.slice(0, 6).join(', '))}${r.flag.scenes.length > 6 ? '…' : ''}` : ''}<div class="hint">Sửa prompt → Tạo lại AI → Duyệt ảnh mới: ảnh cũ mới chuyển vào _loi.</div></div>` : '';
        const pending = r.pending.length && !r.replacing ? `<div class="ref-pending"><div class="hint">Chờ duyệt (${r.pending.length})</div>${r.pending.map(p => `<div class="pending-item">${pendCheck(p)}<button class="mini-thumb" data-ref-view="${h(p.path)}"><img loading="lazy" decoding="async" src="${thumbUrl(p.path, p.mtime)}" alt=""></button><span>${h(p.name)}</span><button class="primary" data-ref-approve="${h(p.path)}">Duyệt</button><button data-ref-reject="${h(p.path)}" class="danger">Bỏ</button></div>`).join('')}</div>` : '';
        const versions = r.versions.length > 1 ? `<label class="hint versions">Có ${r.versions.length} phiên bản · dùng<select data-ref-pin="${h(r.id)}"><option value="">mới nhất</option>${r.versions.map(v => `<option value="${h(v.path)}" ${r.pinned && r.active?.path === v.path ? 'selected' : ''}>${h(v.name)}</option>`).join('')}</select></label>` : '';
        const hasImage = r.versions.length || r.pending.length;
        const isChar = /^CHAR-/.test(r.id);
        const faceBox = r.base ? `<div class="ref-face hint">👤 Mặt theo <button class="link" data-goto-ref="${h(r.base)}">${h(r.base)}</button></div>${P.outfitWait.has(r.id) ? `<div class="ref-face hint">Tự tạo khi ảnh chính ${h(r.base)} được duyệt · <button class="link" data-ref-unwait="${h(r.id)}">Bỏ chờ</button></div>` : ''}`
            : r.face ? `<div class="ref-face"><button class="mini-thumb" data-ref-view="${h(r.face.path)}" title="Ảnh mặt tham chiếu"><img loading="lazy" decoding="async" src="${thumbUrl(r.face.path, r.face.mtime)}" alt=""></button><span class="hint">🙂 Ảnh mặt tham chiếu${r.variants.length ? ` · ${r.variants.length} trang phục lấy mặt từ ảnh này` : ''}</span><button class="link" data-ref-face="${h(r.id)}">Đổi</button><button class="link" data-ref-face-clear="${h(r.id)}">Bỏ mặt</button></div>`
            : r.variants.length ? `<div class="ref-face hint">👤 Ảnh gốc của ${r.variants.length} trang phục: ${h(r.variants.join(', '))}</div>` : '';
        const verdict = r.flag ? analysisFor({ id: r.id }) : null;
        const probe = (P.probes[r.id] || []).slice(-1)[0];
        const probeText = probe ? `<div class="hint">🧪 Thử riêng ${h(probe.image)}: <b class="${probe.outcome === 'blocked' ? 'danger-text' : probe.outcome === 'passed' ? 'ok-text' : ''}">${{ blocked: 'Google chặn', passed: 'qua được', inconclusive: 'chưa rõ' }[probe.outcome] || h(probe.outcome)}</b></div>` : '';
        const analysis = verdict ? `<div class="ref-verdict">${verdictBadge(verdict)} ${h(verdict.result.summary.slice(0, 140))}${verdict.result.summary.length > 140 ? '…' : ''} <button class="link" data-analysis-open="${h(verdict.file)}">Xem</button></div>` : '';
        const flagTools = r.flag ? `<div class="ref-flag-tools"><button data-ref-analyze="${h(r.id)}">🔍 Phân tích bằng Claude</button>${r.active ? `<button data-ref-probe="${h(r.id)}" title="Chạy 1 video ngắn Omi 4s chỉ với ảnh này để xem Google có chặn không (tốn credit)">🧪 Thử riêng ảnh</button>` : ''}</div>` : '';
        return `<div class="ref-card ${h(r.status)}${r.replacing ? ' replacing' : ''}" data-ref="${h(r.id)}"><div class="ref-top"><label class="check ref-pick" title="Chọn để tạo AI (Tạo AI ảnh đã chọn)"><input type="checkbox" data-ref-select="${h(r.id)}" ${P.refSel.has(r.id) ? 'checked' : ''}></label><span class="ref-kind">${h(kind(r.id))} · ${r.uses} clip</span>${now && now.state !== 'review' ? `<span class="status-pill live-${h(now.state)}">${h(LIVE_NAMES[now.state])}</span>` : ''}<span class="status-pill ref-${h(r.status)}">${h(REF_STATUS[r.status])}</span></div>${image}${liveHtml}<div class="ref-body"><div class="ref-id">${h(r.id)}${r.name ? ` <span class="ref-name">· ${h(r.name)}</span>` : ''}</div><div class="ref-note">${h(r.note || '')}</div>${r.promptEdited ? '<span class="badge">prompt đã sửa</span>' : ''}${faceBox}${flag}${analysis}${probeText}${flagTools}${pending}${versions}</div><div class="ref-actions"><button data-ref-upload="${h(r.id)}">⤒ Tải lên</button><button data-ref-generate="${h(r.id)}" ${r.prompt ? '' : 'disabled title="Chưa có prompt tạo ảnh cho ID này"'}>${hasImage ? '✦ Tạo lại AI' : '✦ Tạo AI'}</button><button data-ref-prompt="${h(r.id)}">Prompt</button>${isChar && !r.base && !r.face ? '<button data-ref-face="' + h(r.id) + '" title="Chọn ảnh khuôn mặt bạn thích làm tham chiếu khi tạo nhân vật (chỉ ảnh chính)">🙂 Ảnh mặt</button>' : ''}${r.variants.length && r.active ? `<button data-ref-sync="${h(r.id)}" title="Tạo lại các trang phục theo mặt hiện tại của ảnh này">↻ Đồng bộ trang phục (${r.variants.length})</button>` : ''}${r.flag ? `<button data-ref-unflag="${h(r.id)}">Bỏ đánh dấu</button>` : r.active ? `<button data-ref-flag="${h(r.id)}" class="danger">Ảnh này lỗi</button>` : ''}</div></div>`;
    }
    function renderRefs(force) {
        if (!P.refs) return;
        const list = visibleRefs(), live = liveMap();
        renderRefLive(live);
        const sig = JSON.stringify([[...live].map(([id, l]) => id + l.state + l.text), $('ref-filter').value, $('ref-search').value, list.map(r => [r.id, r.status, r.replacing, r.active?.path, r.active?.mtime, r.pending.map(p => p.path), r.flag, r.promptEdited, r.versions.length, r.pinned, r.uses, r.face?.path, r.face?.mtime, r.base, r.variants, P.outfitWait.has(r.id)]), P.analyses.map(a => a.file), P.probes]);
        if (force || sig !== P.refSig) {
            P.refSig = sig;
            $('project-refs').innerHTML = list.length ? list.map(r => refCard(r, live)).join('') : emptyFilter('ref', `Không có ảnh ${($('ref-filter').value !== 'all' ? FILTER_NAMES[$('ref-filter').value] : '')}${$('ref-search').value ? ` khớp “${$('ref-search').value}”` : ''}.`);
        }
        renderApproveTools();
        renderGenerateSelected();
        const extra = P.refs.unmatched || [];
        $('project-unmatched').innerHTML = extra.length ? `Ảnh không khớp ID nào trong dự án (${extra.length}): ${extra.slice(0, 20).map(u => h(u.name)).join(', ')}${extra.length > 20 ? '…' : ''}` : '';
        if (P.refs.warnings?.length) for (const w of P.refs.warnings) addLog('warn', `[DỰ ÁN] ${w}`);
    }

    // ---------- runs ----------
    function checkAccounts(model) {
        const accounts = runAccounts();
        if (!accounts.length) throw new Error(Object.keys(state.accounts).length ? 'Chọn tài khoản Pro / Ultra ở góc trên trước khi chạy.' : 'Chưa có tài khoản nào. Vào “Profile & tài khoản” → “Thêm tài khoản”, đăng nhập rồi chạy lại.');
        checkLogin(accounts);
        if (model && model.includes('low_priority')) { const pro = accounts.filter(a => state.accounts[a].type !== 'ultra'); if (pro.length) throw new Error(`Veo 0 credit chỉ dùng tài khoản Ultra. Bỏ chọn: ${pro.join(', ')}`); }
        return accounts;
    }
    async function submitAll(items, accounts, endpoint) {
        state.stopping = false; await api('/api/reset-stop', {}); setPaused(false);
        const revision = state.revision, tasks = [];
        const video = endpoint === '/generate-video', base = Date.now();
        if (video) { P.run = { startedAt: base, total: items.length }; P.sending = { sent: 0, total: items.length }; toast(`Đang gửi ${items.length} cảnh vào hàng chờ…`); }
        let sent = 0;
        try {
            // Sent in parallel (submitMany); createdAt keeps the sheet order for the queue display.
            sent = await submitMany(items.length, i => {
                const item = items[i];
                const task = { id: crypto.randomUUID(), createdAt: base + i, account: accounts.length > 1 ? 'auto' : accounts[0], accounts, endpoint, data: item.data, status: 'submitting', media: [], project: { root: P.root, key: item.key } };
                tasks.push(task);
                if (video) { renderCounts(); renderClips(); updateProgress(); }
                return task;
            }, revision, count => { if (video) P.sending.sent = count; if (count % 25 === 0) refresh(); });
        } finally {
            if (video) { P.sending = null; if (P.run) P.run.total = sent || P.run.total; }
        }
        refresh();
        submitAll.lastTasks = tasks;
        return sent;
    }
    async function runScenes(mode, keys) {
        const model = $('project-video-model').value, accounts = checkAccounts(model);
        saveSettings();
        const plan = await api('/api/project/scenes/plan', { root: P.root, mode, keys, model });
        for (const s of plan.skipped) addLog('warn', `[DỰ ÁN] Cảnh ${s.key}: ${s.reason}`);
        const already = plan.skipped.filter(s => s.done).length;
        if (!plan.jobs.length && mode === 'chosen' && already === plan.skipped.length) throw new Error(`Các cảnh đã chọn đều đã có video (${already} cảnh), không tạo trùng. Muốn làm bản mới thì bấm “Làm lại cảnh đã chọn”.`);
        if (!plan.jobs.length) throw new Error(plan.skipped.length ? `Không có cảnh nào chạy được. ${plan.skipped.slice(0, 3).map(s => `Cảnh ${s.key}: ${s.reason}`).join(' · ')}` : mode === 'pending' ? 'Không còn cảnh nào sẵn sàng: các cảnh đã xong hoặc đang thiếu ảnh.' : 'Không có cảnh nào để làm lại.');
        if (plan.skipped.length) toast(`${plan.skipped.length} cảnh bị bỏ qua${already ? ` (${already} cảnh đã có video)` : ' (thiếu ảnh / quá số ảnh)'}. Xem Debug log.`);
        const relaxed = model.includes('low_priority');
        const items = plan.jobs.map(j => ({ key: j.key, data: { ...j.data, aspectRatio: $('project-aspect').value, resolution: '720p', count: 1, relaxed, saveMode: 'manual' } }));
        const sent = await submitAll(items, accounts, '/generate-video');
        addLog('info', `[DỰ ÁN] Đã gửi ${sent} cảnh (${mode === 'pending' || mode === 'chosen' ? 'chạy' : 'làm lại'}).`);
        toast(`Đã gửi ${sent} cảnh. Video lưu vào thư mục “${P.manifest?.items?.videosDir?.relative || 'Videos'}” của dự án.${already ? ` Bỏ qua ${already} cảnh đã có video.` : ''}`);
    }
    // Outfits (CHAR-X-2, -3…) are made from the APPROVED base image CHAR-X-1 so the face is the same.
    // An outfit whose base is not approved yet waits in P.outfitWait ("⏳ Chờ duyệt CHAR-X-1"): the
    // base is made first (added automatically when it has no image), and the moment it is approved
    // (Duyệt) the waiting outfits are sent on their own. The list survives an app restart.
    const hasImage = r => !!(r && (r.versions.length || r.pending.length));
    const baseApproved = r => !!(r && r.active && !r.pending.length);
    const WAIT_KEY = 'project.outfitWait';
    function loadWait() {
        let all = {}; try { all = JSON.parse(localStorage.getItem(WAIT_KEY)) || {}; } catch (_) {}
        P.outfitWait = new Map(all[P.root] || []);
    }
    function saveWait() {
        let all = {}; try { all = JSON.parse(localStorage.getItem(WAIT_KEY)) || {}; } catch (_) {}
        if (P.outfitWait.size) all[P.root] = [...P.outfitWait]; else delete all[P.root];
        try { localStorage.setItem(WAIT_KEY, JSON.stringify(all)); } catch (_) {}
    }
    function refItem(r, force) {
        const imageModel = $('project-image-model').value;
        return { key: r.id, data: { prompt: r.prompt, aspectRatio: $('project-aspect').value, count: 1, imageModel, ...(imageModel === 'banana-2.1' ? { thinkingLevel: 'medium' } : {}), saveMode: 'manual', segment: r.id, project: { root: P.root, kind: 'reference', id: r.id, force: !!force } } };
    }
    async function generateRefs(ids, force) {
        const accounts = checkAccounts();
        saveSettings();
        const byId = new Map(P.refs.references.map(r => [r.id, r]));
        const chosen = [...new Set(ids)].map(id => byId.get(id)).filter(r => r && r.prompt);
        if (!chosen.length) throw new Error('Không có ảnh nào có prompt để tạo.');
        const now = [], wait = [], added = [], round1 = new Set();
        for (const r of chosen) if (!r.base) { now.push(r); round1.add(r.id); }
        for (const r of chosen.filter(x => x.base)) {
            const base = byId.get(r.base);
            if (round1.has(r.base)) wait.push(r);                  // base is being made now
            else if (baseApproved(base)) now.push(r);              // base approved: no wait
            else if (hasImage(base)) wait.push(r);                 // base waits for Duyệt
            else if (base?.prompt) { now.push(base); round1.add(base.id); added.push(base.id); wait.push(r); }
            else addLog('warn', `[DỰ ÁN] ${r.id}: ${r.base} chưa có ảnh và chưa có prompt, không tạo được trang phục (cần ảnh gốc để giữ mặt).`);
        }
        if (added.length) addLog('info', `[DỰ ÁN] Tự tạo thêm ảnh gốc trước: ${added.join(', ')} (trang phục lấy mặt từ ảnh này).`);
        if (!now.length && !wait.length) throw new Error('Không có ảnh nào tạo được.');
        for (const r of wait) P.outfitWait.set(r.id, !!(force || hasImage(r)));
        if (wait.length) { saveWait(); addLog('info', `[DỰ ÁN] Trang phục chờ duyệt ảnh gốc rồi tự tạo: ${wait.map(r => `${r.id} (${r.base})`).join(', ')}`); }
        // A base added automatically has no image yet, so it never needs force.
        const sent = now.length ? await submitAll(now.map(r => refItem(r, force && !added.includes(r.id))), accounts, '/generate-image-pro') : 0;
        const bases = [...new Set(wait.map(r => r.base))];
        toast(`${sent ? `Đã gửi ${sent} ảnh. Ảnh mới vào “Ảnh chờ duyệt”, bấm Duyệt để dùng.` : ''}${wait.length ? ` ${wait.length} trang phục chờ bạn Duyệt ảnh gốc ${bases.join(', ')}: duyệt xong sẽ tự tạo ngay, cùng mặt.` : ''}`.trim());
        if (P.tab === 'refs') renderRefs(true);
    }
    // Called after every refresh: sends the waiting outfits whose base has just been approved.
    async function runOutfitWait() {
        if (!P.outfitWait?.size || !P.refs || P.outfitSending) return;
        const byId = new Map(P.refs.references.map(r => [r.id, r]));
        const running = new Set(state.tasks.filter(t => active(t) && t.project?.root === P.root).map(t => t.project.key));
        const ready = [];
        for (const [id, force] of [...P.outfitWait]) {
            const r = byId.get(id);
            if (!r?.base || !r.prompt) { P.outfitWait.delete(id); continue; }
            if (!running.has(r.base) && baseApproved(byId.get(r.base))) ready.push([r, force]);
        }
        if (!ready.length) { saveWait(); return; }
        const accounts = runAccounts();
        if (!accounts.length) { if (!P.outfitWarned) addLog('error', '[DỰ ÁN] Ảnh gốc đã duyệt nhưng chưa chọn tài khoản: chọn tài khoản để trang phục tự chạy.'); P.outfitWarned = true; return; }
        P.outfitWarned = false; P.outfitSending = true;
        try {
            for (const [r] of ready) P.outfitWait.delete(r.id);
            saveWait();
            const sent = await submitAll(ready.map(([r, force]) => refItem(r, force || hasImage(r))), accounts, '/generate-image-pro');
            addLog('info', `[DỰ ÁN] Ảnh gốc đã duyệt → tự tạo ${sent} trang phục: ${ready.map(([r]) => r.id).join(', ')}`);
            toast(`Ảnh gốc đã duyệt: đang tạo ${sent} trang phục cùng mặt (${ready.map(([r]) => r.id).join(', ')}).`);
        } catch (e) { report(e); } finally { P.outfitSending = false; }
    }
    function saveSettings() { if (P.root) api('/api/project/settings', { root: P.root, settings: { videoModel: $('project-video-model').value, aspectRatio: $('project-aspect').value, imageModel: $('project-image-model').value, accounts: runAccounts() } }).catch(() => {}); }

    // ---------- face picture (always stored on the base image of an outfit group) ----------
    function chooseFace(id) {
        let input = $('project-face-upload');
        if (!input) { input = Object.assign(document.createElement('input'), { type: 'file', accept: 'image/png,image/jpeg,image/webp', hidden: true, id: 'project-face-upload' }); document.body.append(input); }
        input.value = '';
        input.onchange = () => {
            const file = input.files[0]; if (!file) return;
            busy(null, async () => {
                if (file.size > 25 * 1024 * 1024) throw new Error('Ảnh tối đa 25 MB.');
                const r = await api('/api/project/references/face', { root: P.root, id, file: { name: file.name, base64: await fileBase64(file) } });
                await refresh(true);
                const ref = P.refs.references.find(x => x.id === r.id);
                toast(`Đã gắn ảnh mặt cho ${r.id}. Bấm “${hasImage(ref) ? 'Tạo lại AI' : 'Tạo AI'}” ở ${r.id} để tạo nhân vật theo mặt này${ref?.variants.length ? ', duyệt ảnh, rồi bấm “↻ Đồng bộ trang phục”' : ''}.`);
                if (P.editing?.kind === 'ref') renderPromptFace();
            });
        };
        input.click();
    }
    async function clearFace(id) {
        const r = await api('/api/project/references/face-clear', { root: P.root, id });
        toast(`Đã bỏ ảnh mặt của ${r.id}.`); await refresh(true);
        if (P.editing?.kind === 'ref') renderPromptFace();
    }
    async function syncOutfits(id) {
        const ref = P.refs.references.find(r => r.id === id);
        if (!ref?.variants.length) return;
        if (!confirm(`Tạo lại ${ref.variants.length} trang phục (${ref.variants.join(', ')}) theo mặt của ${id}?\nẢnh mới vào “Ảnh chờ duyệt”, ảnh đang dùng không bị xóa.`)) return;
        await generateRefs(ref.variants, true);
    }
    // Face row inside the prompt dialog of a CHAR- image: prompt + face picture together.
    function renderPromptFace() {
        let box = $('project-prompt-face');
        if (!box) { box = document.createElement('div'); box.id = 'project-prompt-face'; box.className = 'ref-face prompt-face'; $('project-prompt-text').closest('label').after(box); }
        const e = P.editing, ref = e?.kind === 'ref' ? P.refs.references.find(r => r.id === e.id) : null;
        box.hidden = !ref || !/^CHAR-/.test(ref.id);
        if (box.hidden) return;
        const owner = ref.base ? P.refs.references.find(r => r.id === ref.base) : ref;
        box.innerHTML = ref.base
            ? `<span class="hint">👤 ${h(ref.id)} là trang phục: mặt lấy từ ảnh chính <b>${h(ref.base)}</b>${owner?.face ? ' (đang dùng ảnh mặt tham chiếu)' : ''}. Muốn đổi mặt thì đổi ở ${h(ref.base)} rồi bấm “↻ Đồng bộ trang phục”.</span>`
            : `${ref.face ? `<img src="${thumbUrl(ref.face.path, ref.face.mtime)}" alt="" class="face-thumb">` : ''}<span class="hint">${ref.face ? '🙂 Ảnh mặt tham chiếu: tạo ảnh sẽ dùng khuôn mặt này + prompt ở trên.' : '🙂 Chưa có ảnh mặt: có thể chọn một khuôn mặt bạn thích làm tham chiếu.'}</span><button type="button" data-face-pick="${h(ref.id)}">${ref.face ? 'Đổi ảnh mặt…' : 'Chọn ảnh mặt…'}</button>${ref.face ? `<button type="button" data-face-clear="${h(ref.id)}">Bỏ mặt</button>` : ''}`;
        box.onclick = ev => { const b = ev.target.closest('button'); if (!b) return; if (b.dataset.facePick) chooseFace(b.dataset.facePick); else if (b.dataset.faceClear) busy(b, () => clearFace(b.dataset.faceClear)); };
    }

    // ---------- dialogs ----------
    function openPrompt(kind, id) {
        const item = kind === 'ref' ? P.refs.references.find(r => r.id === id) : P.scenes.scenes.find(s => s.key === id);
        if (!item) return;
        P.editing = { kind, id, original: kind === 'ref' ? item.sheetPrompt : item.sheetPrompt };
        $('project-prompt-title').textContent = kind === 'ref' ? `Prompt tạo ảnh ${id}` : `Prompt video cảnh ${id}`;
        $('project-prompt-info').textContent = kind === 'ref' ? `${item.note || ''}${item.flag ? ` · ${item.flag.label}: sửa prompt để tạo ảnh mới khác đi.` : ''}` : `${item.summary || ''} · ${item.refs.join(', ')}`;
        $('project-prompt-text').value = item.prompt;
        const history = kind === 'ref' ? item.promptHistory || [] : [];
        $('project-prompt-history-box').hidden = !history.length;
        $('project-prompt-history').innerHTML = history.slice().reverse().map(e => `<div><small>${h(new Date(e.at).toLocaleString('vi-VN'))}</small><pre>${h(e.prompt)}</pre></div>`).join('');
        $('project-prompt-save-run').textContent = kind === 'ref' ? 'Lưu & tạo lại AI' : 'Lưu & làm lại cảnh';
        renderPromptFace();
        $('project-prompt-dialog').showModal();
    }
    async function savePrompt(run) {
        const e = P.editing, prompt = $('project-prompt-text').value.trim();
        if (!e) return;
        if (!prompt) throw new Error('Prompt không được để trống.');
        await api(e.kind === 'ref' ? '/api/project/references/prompt' : '/api/project/scenes/prompt', e.kind === 'ref' ? { root: P.root, id: e.id, prompt } : { root: P.root, key: e.id, prompt });
        const back = P.returnTo; P.returnTo = null;
        $('project-prompt-dialog').close(); P.editing = null;
        await refresh(true);
        toast('Đã lưu prompt (file Excel gốc không bị sửa).');
        if (run) { if (e.kind === 'ref') await generateRefs([e.id], true); else await runScenes('selected', [e.id]); }
        if (back) { await refresh(true); openAnalysis(back); }
    }
    function openVideo(key) {
        const s = P.scenes.scenes.find(x => x.key === key);
        if (!s?.videos.length) return;
        $('project-video-title').textContent = `Cảnh ${s.key}${s.videos.length > 1 ? ` · ${s.videos.length} bản` : ''}`;
        $('project-video-caption').textContent = s.summary || '';
        $('project-video-stage').innerHTML = s.videos.map(v => `<figure><video controls preload="metadata" src="${fileUrl(v.path, v.mtime)}"></video><figcaption>${h(v.name)}</figcaption></figure>`).join('');
        $('project-video-dialog').showModal();
        $('project-video-stage').querySelector('video')?.play().catch(() => {});
    }
    function openImage(file) {
        $('project-video-title').textContent = file.split(/[\\/]/).pop();
        $('project-video-caption').textContent = file;
        $('project-video-stage').innerHTML = `<img class="project-big-image" src="${fileUrl(file, Date.now())}" alt="">`;
        $('project-video-dialog').showModal();
    }
    async function approve(file, confirmed) {
        // "Duyệt" replaces the image in use straight away (the old one is kept in _cu / _loi).
        const r = await fetch('/api/project/references/approve', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ root: P.root, file, confirm: confirmed !== false }) }).then(x => x.json());
        if (!r.success && r.needsConfirm) {
            if (confirm(`${r.id} đang có ảnh tốt (${r.current.name}).\nDùng ảnh mới? Ảnh cũ được cất vào thư mục _cu (không xóa).`)) return approve(file, true);
            return;
        }
        if (!r.success) throw new Error(r.error || 'Không duyệt được ảnh.');
        toast(`Đã duyệt ${r.id}.${r.movedOld ? (/_loi/.test(r.movedOld) ? ' Ảnh lỗi cũ đã chuyển vào _loi.' : ' Ảnh cũ đã cất vào _cu.') : ''}${r.dropped?.length ? ` ${r.dropped.length} bản còn lại cất vào _bo.` : ''}`);
        await refresh(true);
    }

    // ---------- Claude analysis (E3) ----------
    const CAUSE = { reference_image: 'Do ảnh tham chiếu', video_prompt: 'Do prompt video', combination: 'Do tổ hợp nhân vật / prompt', app: 'Lỗi app', unknown: 'Chưa rõ nguyên nhân' };
    const CONFIDENCE = { high: 'chắc chắn cao', medium: 'trung bình', low: 'thấp' };
    function verdictBadge(a) { return `<span class="verdict ${h(a.result.cause)}">🔍 ${h(CAUSE[a.result.cause] || a.result.cause)} · ${h(CONFIDENCE[a.result.confidence] || a.result.confidence)}</span>`; }
    // Latest analysis that covers a scene (key) or a reference image (id).
    function analysisFor({ key, id }) {
        return P.analyses.find(a => a.result && (key ? (a.target?.scenes || []).includes(key) || a.target?.key === key : a.target?.id === id || (a.result.suspects || []).some(x => x.id === id) || (a.result.fix?.referencePrompts || []).some(x => x.id === id)));
    }
    async function loadClaude() {
        try { P.claude = await api('/api/claude/status'); } catch (_) { P.claude = null; }
        const st = P.claude, b = $('claude-status');
        b.textContent = !st ? '⚙ Claude · ?' : st.active === 'cli' ? '⚙ Claude · trên máy ✓' : st.active === 'api' ? '⚙ Claude · API key ✓' : '⚙ Claude · chưa kết nối';
        $('nav-claude-state').textContent = !st ? '?' : st.active === 'cli' ? 'máy' : st.active === 'api' ? 'API' : '✕';
        $('nav-claude-state').classList.toggle('danger', !st?.active);
        b.classList.toggle('danger', !st?.active);
        return st;
    }
    function renderClaudeDialog() {
        const st = P.claude;
        $('claude-state').innerHTML = !st ? 'Không đọc được trạng thái.' : `Claude trên máy: ${st.cli.available ? `<b>có</b> (${h(st.cli.version)})` : '<b>không thấy</b> (cài Claude Code rồi chạy “claude” một lần để đăng nhập)'}<br>API key: ${st.api.available ? `<b>đã lưu</b> ${h(st.api.key)}` : 'chưa có'}<br>Đang dùng: <b>${st.active === 'cli' ? 'Claude trên máy' : st.active === 'api' ? 'API key' : 'chưa có cách nào'}</b>${st.model ? ` · model ${h(st.model)}` : ''}`;
        $('claude-mode').value = st?.mode || 'auto';
        $('claude-model').value = st && st.model && st.model !== st.defaultModel ? st.model : '';
        $('claude-key').value = '';
    }
    async function runAnalysis(target, button) {
        const st = P.claude || await loadClaude();
        if (!st?.active) { renderClaudeDialog(); $('claude-dialog').showModal(); throw new Error('Chưa kết nối Claude: cài Claude Code trên máy hoặc dán API key.'); }
        const job = await api('/api/project/analyze', { root: P.root, target });
        const label = target.type === 'scene' ? `cảnh ${target.key}` : target.type === 'reference' ? `ảnh ${target.id}` : 'các cảnh lỗi';
        toast(`Claude đang phân tích ${label}… (thường 20–90 giây)`);
        if (button) button.textContent = '⏳ Đang phân tích…';
        addLog('info', `[CLAUDE] Bắt đầu phân tích ${label} (${st.active === 'cli' ? 'Claude trên máy' : 'API key'}).`);
        for (;;) {
            await new Promise(r => setTimeout(r, 2000));
            const r = await api(`/api/project/analyze/${encodeURIComponent(job.jobId)}`);
            if (r.status === 'running') continue;
            if (r.status === 'failed') throw new Error(`Claude: ${r.error}`);
            addLog('success', `[CLAUDE] Xong ${label}: ${CAUSE[r.result.result.cause] || r.result.result.cause}.`);
            await refresh(true);
            openAnalysis(r.result);
            return;
        }
    }
    // ---------- analysis book: every saved analysis, each suggestion a to-do ----------
    const ITEM_STATE = { todo: ['Chưa làm', 'todo'], edited: ['Đã sửa prompt', 'edited'], review: ['Ảnh mới chờ duyệt', 'review'], running: ['Đang chạy lại', 'edited'], done: ['Xong', 'done'], skipped: ['Bỏ qua', 'skipped'], unknown: ['Không còn trong dự án', 'skipped'] };
    function analysisTitle(a) { return a.target?.type === 'scene' ? `Cảnh ${a.target.key}` : a.target?.type === 'reference' ? `Ảnh ${a.target.id}` : 'Các cảnh lỗi'; }
    function bookItem(a, it) {
        const [label, cls] = ITEM_STATE[it.state] || [it.state, ''];
        const finished = ['done', 'skipped', 'unknown'].includes(it.state);
        const title = it.kind === 'ref' ? `Ảnh ${h(it.id)}` : it.kind === 'scene' ? `Cảnh ${h(it.id)}` : 'Về phía app';
        const next = finished ? '' : it.kind === 'ref' ? { todo: 'Bấm “Dùng gợi ý” để sửa prompt ảnh.', edited: 'Đã sửa prompt: tạo lại ảnh rồi duyệt.', review: 'Ảnh mới đã có: vào thẻ ảnh để Duyệt.' }[it.state] : it.kind === 'scene' ? { todo: 'Bấm “Dùng gợi ý” để sửa prompt cảnh.', edited: 'Đã sửa prompt: chạy lại cảnh.', running: 'Cảnh đang chạy lại.' }[it.state] : 'Xuất báo cáo gửi để sửa code, xong thì bấm “Đã xong”.';
        const attrs = `data-book-file="${h(a.file)}" data-book-key="${h(it.key)}"`;
        const buttons = [
            !finished && it.kind !== 'app' && it.state !== 'unknown' ? `<button class="${it.state === 'todo' ? 'primary' : ''}" ${attrs} data-book-act="use">Dùng gợi ý</button>` : '',
            it.kind === 'ref' && it.state === 'edited' ? `<button class="primary" ${attrs} data-book-act="generate">✦ Tạo lại ảnh</button>` : '',
            it.kind === 'scene' && it.state === 'edited' ? `<button class="primary" ${attrs} data-book-act="rerun">↺ Chạy lại cảnh</button>` : '',
            it.kind === 'ref' && it.state !== 'unknown' ? `<button data-goto-ref="${h(it.id)}">${it.state === 'review' ? 'Duyệt ảnh mới →' : 'Xem thẻ ảnh'}</button>` : '',
            it.kind === 'scene' && it.state !== 'unknown' ? `<button data-goto-scene="${h(it.id)}">Xem cảnh</button>` : '',
            it.kind === 'app' ? `<button data-report-scenes="${h((a.target?.scenes || []).join(','))}">Xuất báo cáo lỗi</button>` : '',
            it.manual && it.manual !== 'todo' ? `<button ${attrs} data-book-act="todo">Mở lại</button>` : finished ? '' : `<button ${attrs} data-book-act="done">✓ Đã xong</button><button ${attrs} data-book-act="skipped">Bỏ qua</button>`
        ].join('');
        return `<div class="book-item ${cls}"><div class="book-item-head"><span class="book-state ${cls}">${h(label)}</span><b>${title}</b><span class="book-change">${h(it.change || '')}</span></div>${next ? `<div class="hint">${h(next)}</div>` : ''}${it.prompt ? `<details class="book-prompt"><summary>Prompt gợi ý</summary><pre>${h(it.prompt)}</pre></details>` : ''}<div class="book-actions">${buttons}</div></div>`;
    }
    function bookCard(a) {
        const r = a.result || {}, open = P.bookOpen.has(a.file) ? P.bookOpen.get(a.file) : a.left > 0;
        return `<details class="book-card ${a.left ? '' : 'complete'}" data-book="${h(a.file)}" ${open ? 'open' : ''}><summary>${verdictBadge(a)} <b>${h(analysisTitle(a))}</b> <span class="hint">${h(new Date(a.createdAt).toLocaleString('vi-VN'))}</span> ${a.left ? `<span class="book-left">${a.left} việc còn lại</span>` : a.items.length ? '<span class="ok-text">✓ đã xử lý hết</span>' : '<span class="hint">không có gợi ý sửa</span>'}</summary>
<p class="analysis-summary">${h(r.summary || '')}</p>
${(r.suspects || []).length ? `<div class="hint"><b>Nghi vấn:</b> ${r.suspects.map(x => `<b>${h(x.id)}</b>: ${h(x.reason)}`).join(' · ')}</div>` : ''}
<div class="book-items">${a.items.map(it => bookItem(a, it)).join('') || '<p class="hint">Claude không đưa gợi ý sửa prompt nào.</p>'}</div>
${(r.evidence || []).length ? `<details><summary>Bằng chứng (${r.evidence.length})</summary><ul>${r.evidence.map(x => `<li>${h(x)}</li>`).join('')}</ul></details>` : ''}
<div class="book-foot"><span class="hint">Cảnh đã xem: ${h((a.target?.scenes || []).join(', ') || '—')} · ${a.mode === 'cli' ? 'Claude trên máy' : 'API key'}${a.model ? ' · ' + h(a.model) : ''}</span><button data-book-file="${h(a.file)}" data-book-act="archive" title="Cất vào .vidora/analysis/_bo (không xoá)">Cất phân tích</button></div></details>`;
    }
    function renderBook(force) {
        if (!P.manifest) return;
        const list = P.analyses || [];
        const sig = JSON.stringify([list.map(a => [a.file, a.left, a.items.map(i => i.state + i.manual)]), [...P.bookOpen]]);
        if (!force && sig === P.bookSig) return;
        P.bookSig = sig;
        $('project-analysis').innerHTML = list.length ? list.map(bookCard).join('') : '<div class="empty-filter"><p>Chưa có lần phân tích nào. Khi có cảnh lỗi, bấm “🔍 Phân tích” ở cảnh hoặc “🔍 Phân tích lỗi” ở trên: kết quả được lưu ở đây để làm dần.</p></div>';
    }
    // Opens the analysis in the book tab (also right after Claude finishes).
    function openAnalysis(a) {
        const file = typeof a === 'string' ? a : a?.file;
        if (!file) return;
        P.tab = 'analysis'; try { localStorage.setItem('project.tab', P.tab); } catch (_) {}
        P.bookOpen.set(file, true);
        renderTab(); renderBook(true);
        const card = document.querySelector(`.book-card[data-book="${CSS.escape(file)}"]`);
        if (!card) return;
        card.scrollIntoView({ block: 'start', behavior: 'smooth' });
        card.classList.remove('pulse'); void card.offsetWidth; card.classList.add('pulse');
    }
    function showScene(key) {
        P.tab = 'clips'; try { localStorage.setItem('project.tab', P.tab); } catch (_) {}
        $('clip-filter').value = 'all'; $('clip-search').value = '';
        renderTab(); renderClips(true);
        const row = document.querySelector(`.clip-row[data-scene="${CSS.escape(key)}"]`);
        if (!row) return;
        row.scrollIntoView({ block: 'center', behavior: 'smooth' });
        row.classList.remove('pulse'); void row.offsetWidth; row.classList.add('pulse');
    }
    function bookAction(t) {
        const file = t.dataset.bookFile, key = t.dataset.bookKey, act = t.dataset.bookAct;
        const a = P.analyses.find(x => x.file === file), it = a?.items.find(i => i.key === key);
        if (act === 'archive') return busy(t, async () => { if (!confirm('Cất phân tích này khỏi danh sách? File vẫn giữ trong .vidora/analysis/_bo.')) return; await api('/api/project/analysis-book/archive', { root: P.root, file }); toast('Đã cất phân tích.'); await refresh(true); });
        if (!it) return;
        if (act === 'use') {
            P.returnTo = file;
            openPrompt(it.kind, it.id);
            $('project-prompt-text').value = it.prompt;
            $('project-prompt-info').textContent = `Gợi ý của Claude: ${it.change}`;
            return;
        }
        if (act === 'generate') return busy(t, () => generateRefs([it.id], true));
        if (act === 'rerun') return busy(t, () => runScenes('selected', [it.id]));
        return busy(t, async () => { await api('/api/project/analysis-book/mark', { root: P.root, file, key, state: act }); await refresh(true); });
    }
    async function exportReport(key) {
        const r = await api('/api/project/report', { root: P.root, key: key || undefined });
        download(`bao-cao-loi-${P.manifest?.name || 'du-an'}${key ? '-canh-' + key : ''}-${Date.now()}.json`, JSON.stringify(r.report, null, 2));
        toast('Đã xuất báo cáo lỗi (không chứa cookie / token).');
    }
    async function runProbe(id) {
        const accounts = checkAccounts('omi-1.2');
        if (!confirm(`Thử riêng ảnh ${id}: chạy 1 video Omi 1.2 dài 4 giây chỉ với ảnh này (tốn credit).\nKết quả không lưu vào Videos, chỉ dùng để biết Google có chặn ảnh này không.`)) return;
        const plan = await api('/api/project/probes/plan', { root: P.root, ids: [id] });
        if (!plan.jobs.length) throw new Error(plan.skipped[0]?.reason || 'Không thử được ảnh này.');
        const items = plan.jobs.map(j => ({ key: j.key, data: { ...j.data, aspectRatio: '16:9', resolution: '720p', count: 1, saveMode: 'manual' } }));
        await submitAll(items, accounts, '/generate-video');
        toast(`Đang thử riêng ảnh ${id}. Kết quả hiện trên thẻ ảnh.`);
    }

    // ---------- events ----------
    $('project-open').onclick = e => busy(e.currentTarget, () => open(null, true));
    $('project-path-form').onsubmit = e => { e.preventDefault(); const value = $('project-path-input').value.trim(); if (value) busy($('project-open'), () => open(value)); };
    $('project-empty-form').onsubmit = e => { e.preventDefault(); const value = $('project-empty-input').value.trim(); if (value) busy($('project-open'), () => open(value)); };
    $('project-paths-toggle').onclick = () => { $('project-paths').hidden = !$('project-paths').hidden; };
    $('project-recent').onchange = e => { const value = e.target.value; e.target.value = ''; if (value) busy(e.target, () => open(value)); };
    $('project-manage').onclick = e => busy(e.currentTarget, openManage);
    $('project-manage-list').onclick = e => {
        const t = e.target.closest('[data-project-remove]'); if (!t) return;
        const path = t.dataset.projectRemove, p = (P.recent || []).find(x => x.path === path);
        const msg = `Xóa dự án "${p?.name || path}" khỏi app?${samePath(path, P.root) ? '\nDự án này đang mở, app sẽ đóng nó lại.' : ''}\n\nThư mục và file trên máy vẫn giữ nguyên.`;
        if (confirm(msg)) busy(t, () => removeProjects([path]));
    };
    $('project-manage-missing').onclick = e => {
        const paths = (P.recent || []).filter(p => !p.exists).map(p => p.path);
        if (paths.length && confirm(`Xóa ${paths.length} dự án không còn thư mục khỏi app?`)) busy(e.currentTarget, () => removeProjects(paths));
    };
    $('project-rescan').onclick = e => busy(e.currentTarget, () => refresh(true));
    $('project-open-folder').onclick = () => api('/api/open-folder', { folder: P.root }).catch(report);
    $('ref-open-folder').onclick = () => P.refs?.referenceDir && api('/api/open-folder', { folder: P.refs.referenceDir }).catch(report);
    $('project-items').onclick = e => {
        const choose = e.target.closest('[data-project-choose]'), auto = e.target.closest('[data-project-auto]');
        if (choose) busy(choose, async () => { const r = await api('/api/project/choose-path', { root: P.root, key: choose.dataset.projectChoose }); if (!r.canceled) { setManifest(r); await refresh(true); } });
        if (auto) busy(auto, async () => { setManifest(await api('/api/project/set-path', { root: P.root, key: auto.dataset.projectAuto, path: null })); await refresh(true); });
    };
    $('project-items').onchange = e => {
        const select = e.target.closest('[data-project-candidate]');
        if (select) busy(select, async () => { setManifest(await api('/api/project/set-path', { root: P.root, key: select.dataset.projectCandidate, path: select.value })); await refresh(true); });
    };
    document.querySelectorAll('[data-ptab]').forEach(b => b.onclick = () => { P.tab = b.dataset.ptab; try { localStorage.setItem('project.tab', P.tab); } catch (_) {} renderTab(); $('project-scroll').scrollTop = 0; });
    $('project-counts').onclick = e => {
        const chip = e.target.closest('[data-count-filter]'); if (!chip) return;
        const [tab, filter] = chip.dataset.countFilter.split(':');
        P.tab = tab; if (tab === 'clips') $('clip-filter').value = filter; else $('ref-filter').value = filter;
        renderTab(); renderClips(true); renderRefs(true);
    };
    for (const id of ['clip-filter', 'clip-search']) $(id).oninput = () => renderClips(true);
    for (const id of ['ref-filter', 'ref-search']) $(id).oninput = () => renderRefs(true);
    $('ref-live').onclick = e => { const b = e.target.closest('[data-live-filter]'); if (!b) return; $('ref-filter').value = $('ref-filter').value === b.dataset.liveFilter ? 'all' : b.dataset.liveFilter; renderRefs(true); };
    $('project-video-model').onchange = () => { saveSettings(); refresh(true); };
    $('project-aspect').onchange = $('project-image-model').onchange = saveSettings;
    $('project-run').onclick = e => busy(e.currentTarget, () => runScenes('pending'));
    $('project-rerun-errors').onclick = e => busy(e.currentTarget, () => runScenes('errors'));
    $('clip-run-selected').onclick = e => busy(e.currentTarget, async () => { await runScenes('chosen', [...P.selected]); P.selected.clear(); renderClips(true); });
    $('clip-rerun-selected').onclick = e => busy(e.currentTarget, async () => { await runScenes('selected', [...P.selected]); P.selected.clear(); renderClips(true); });
    $('project-pause').onclick = () => $('pause-run').click();
    $('project-stop').onclick = () => { $('stop').click(); setTimeout(() => refresh(true), 800); };
    $('clip-write-back').onclick = e => busy(e.currentTarget, async () => {
        if (!confirm('Ghi các prompt video đã sửa vào file Excel của dự án?\nFile gốc được sao lưu vào .vidora/backup trước khi ghi.')) return;
        const r = await api('/api/project/scenes/write-back', { root: P.root });
        toast(r.written ? `Đã ghi ${r.written} prompt vào Excel. Bản sao lưu: ${r.backup}` : 'Chưa có prompt video nào được sửa.');
    });
    $('clip-video-dir').onchange = e => busy(e.currentTarget, async () => {
        const target = e.target.value;
        setManifest(await api('/api/project/set-path', { root: P.root, key: 'videosDir', path: target }));
        toast(`Video sẽ lưu vào thư mục “${target.split(/[\\/]/).pop()}”.`);
        await refresh(true);
    });
    $('ref-select-all').onchange = e => {
        for (const r of visibleRefs()) {
            for (const p of r.pending) P.pendSel.delete(p.path);
            if (e.target.checked && r.pending.length) P.pendSel.add(r.pending[0].path);
        }
        syncPendChecks();
    };
    $('ref-approve-selected').onclick = e => busy(e.currentTarget, () => approveBulk([...P.pendSel]));
    $('ref-approve-all').onclick = e => busy(e.currentTarget, () => approveBulk('all'));
    $('clip-select-all').onchange = e => { for (const s of visibleScenes()) e.target.checked ? P.selected.add(s.key) : P.selected.delete(s.key); renderClips(true); };
    $('project-clips').onclick = e => {
        const t = e.target.closest('button,input'); if (!t) return;
        if (t.dataset.gotoRef) showRefCard(t.dataset.gotoRef);
        else if (t.dataset.sceneSelect) { t.checked ? P.selected.add(t.dataset.sceneSelect) : P.selected.delete(t.dataset.sceneSelect); renderClips(true); }
        else if (t.dataset.sceneVideo) openVideo(t.dataset.sceneVideo);
        else if (t.dataset.sceneRedownload) busy(t, async () => { const r = await api('/api/project/scenes/redownload', { root: P.root, key: t.dataset.sceneRedownload }); toast(`Đã tải về ${r.files.join(', ')}.`); addLog('success', `[DỰ ÁN] Cảnh ${r.key}: đã tải lại ${r.files.join(', ')}`); await refresh(true); });
        else if (t.dataset.sceneAnalyze) busy(t, () => runAnalysis({ type: 'scene', key: t.dataset.sceneAnalyze }, t));
        else if (t.dataset.analysisOpen) openAnalysis(t.dataset.analysisOpen);
        else if (t.dataset.sceneReport) busy(t, () => exportReport(t.dataset.sceneReport));
        else if (t.dataset.scenePrompt) openPrompt('scene', t.dataset.scenePrompt);
        else if (t.dataset.sceneRerun) { const key = t.dataset.sceneRerun, scene = P.scenes.scenes.find(s => s.key === key); busy(t, () => runScenes(scene?.status === 'ready' ? 'chosen' : 'selected', [key]).then(() => {})); }
    };
    $('project-analysis').onclick = e => {
        const t = e.target.closest('button'); if (!t) return;
        if (t.dataset.bookAct) bookAction(t);
        else if (t.dataset.gotoRef) showRefCard(t.dataset.gotoRef);
        else if (t.dataset.gotoScene) showScene(t.dataset.gotoScene);
        else if (t.dataset.reportScenes !== undefined) busy(t, () => exportReport(t.dataset.reportScenes.split(',')[0] || null));
    };
    // Remember which analyses are open / closed across refreshes.
    $('project-analysis').addEventListener('toggle', e => { const card = e.target.closest?.('.book-card'); if (card && e.target === card) P.bookOpen.set(card.dataset.book, card.open); }, true);
    $('analysis-run-project').onclick = e => busy(e.currentTarget, () => runAnalysis({ type: 'project' }, e.currentTarget));
    // Leaving a prompt opened from an analysis without saving: back to that analysis.
    $('project-prompt-dialog').addEventListener('close', () => { if (P.returnTo) { const back = P.returnTo; P.returnTo = null; openAnalysis(back); } });
    $('project-refs').onclick = e => {
        const t = e.target.closest('button'); if (!t) return;
        if (t.dataset.refView) openImage(t.dataset.refView);
        else if (t.dataset.refAnalyze) busy(t, () => runAnalysis({ type: 'reference', id: t.dataset.refAnalyze }, t));
        else if (t.dataset.refProbe) busy(t, () => runProbe(t.dataset.refProbe));
        else if (t.dataset.analysisOpen) openAnalysis(t.dataset.analysisOpen);
        else if (t.dataset.refApprove) busy(t, () => approve(t.dataset.refApprove));
        else if (t.dataset.refReject) busy(t, async () => { await api('/api/project/references/reject', { root: P.root, file: t.dataset.refReject }); toast('Đã bỏ ảnh (cất vào _bo, không xóa).'); await refresh(true); });
        else if (t.dataset.refGenerate) { const ref = P.refs.references.find(r => r.id === t.dataset.refGenerate); const force = !!(ref.versions.length || ref.pending.length); busy(t, () => generateRefs([ref.id], force)); }
        else if (t.dataset.refPrompt) openPrompt('ref', t.dataset.refPrompt);
        else if (t.dataset.gotoRef) showRefCard(t.dataset.gotoRef);
        else if (t.dataset.refUnwait) { P.outfitWait.delete(t.dataset.refUnwait); saveWait(); renderRefs(true); toast(`Đã bỏ chờ ${t.dataset.refUnwait}.`); }
        else if (t.dataset.refFace) chooseFace(t.dataset.refFace);
        else if (t.dataset.refFaceClear) busy(t, () => clearFace(t.dataset.refFaceClear));
        else if (t.dataset.refSync) busy(t, () => syncOutfits(t.dataset.refSync));
        else if (t.dataset.refUpload) { P.uploading = t.dataset.refUpload; $('project-upload').value = ''; $('project-upload').click(); }
        else if (t.dataset.refFlag) { P.flagging = t.dataset.refFlag; $('project-flag-title').textContent = `Đánh dấu ảnh lỗi · ${P.flagging}`; $('project-flag-note').value = ''; $('project-flag-dialog').showModal(); }
        else if (t.dataset.refUnflag) busy(t, async () => { await api('/api/project/references/unflag', { root: P.root, id: t.dataset.refUnflag }); await refresh(true); });
    };
    $('project-refs').onchange = e => {
        const refPick = e.target.closest('[data-ref-select]');
        if (refPick) { refPick.checked ? P.refSel.add(refPick.dataset.refSelect) : P.refSel.delete(refPick.dataset.refSelect); renderGenerateSelected(); return; }
        const pick = e.target.closest('[data-pend-select]');
        if (pick) {
            const file = pick.dataset.pendSelect;
            if (pick.checked) {
                const ref = P.refs.references.find(r => r.pending.some(p => p.path === file));
                for (const p of ref?.pending || []) P.pendSel.delete(p.path);
                P.pendSel.add(file);
            } else P.pendSel.delete(file);
            syncPendChecks(); return;
        }
        const select = e.target.closest('[data-ref-pin]');
        if (select) busy(select, async () => { await api('/api/project/references/pin', { root: P.root, id: select.dataset.refPin, file: select.value || null }); await refresh(true); });
    };
    $('claude-status').onclick = e => busy(e.currentTarget, async () => { await loadClaude(); renderClaudeDialog(); $('claude-dialog').showModal(); });
    // Reachable from every screen (sidebar), not only from the project bar.
    $('nav-claude').onclick = e => busy(e.currentTarget, async () => { await loadClaude(); renderClaudeDialog(); $('claude-dialog').showModal(); });
    $('claude-recheck').onclick = e => busy(e.currentTarget, async () => { await loadClaude(); renderClaudeDialog(); });
    $('claude-remove-key').onclick = e => busy(e.currentTarget, async () => { if (!confirm('Xóa API key Claude đã lưu?')) return; await api('/api/claude/settings', { apiKey: '' }); await loadClaude(); renderClaudeDialog(); });
    $('claude-form').onsubmit = e => { e.preventDefault(); busy(e.submitter, async () => {
        const body = { mode: $('claude-mode').value, model: $('claude-model').value.trim() };
        if ($('claude-key').value.trim()) body.apiKey = $('claude-key').value.trim();
        await api('/api/claude/settings', body); await loadClaude(); renderClaudeDialog(); toast('Đã lưu cài đặt Claude.');
    }); };
    $('project-analyze-all').onclick = e => { const b = e.currentTarget; busy(b, () => runAnalysis({ type: 'project' }, b).finally(() => { b.textContent = '🔍 Phân tích lỗi'; })); };
    const box = () => $('ref-overview');
    $('ref-overview').onclick = e => {
        if (e.target.closest('#ov-toggle')) { if (box().classList.contains('complete')) { P.ovShowComplete = !P.ovShowComplete; renderOverview(true); return; } P.ovCollapsed = !P.ovCollapsed; try { localStorage.setItem('project.ovCollapsed', P.ovCollapsed ? '1' : '0'); } catch (_) {} renderOverview(true); return; }
        const chip = e.target.closest('[data-ov-id]');
        if (chip) { $('ref-hover').hidden = true; showRefCard(chip.dataset.ovId); }
    };
    $('ref-overview').onchange = e => { if (e.target.id === 'ov-missing-only') { P.ovMissingOnly = e.target.checked; try { localStorage.setItem('project.ovMissingOnly', P.ovMissingOnly ? '1' : '0'); } catch (_) {} renderOverview(true); } };
    $('ref-overview').addEventListener('mouseover', e => { const chip = e.target.closest('[data-ov-id]'); if (chip) showHover(chip); });
    $('ref-overview').addEventListener('mouseout', e => { if (e.target.closest('[data-ov-id]') && !e.relatedTarget?.closest?.('[data-ov-id]')) $('ref-hover').hidden = true; });
    $('project-scroll').addEventListener('click', e => {
        const reset = e.target.closest('[data-filter-reset]'); if (!reset) return;
        if (reset.dataset.filterReset === 'ref') { $('ref-filter').value = 'all'; $('ref-search').value = ''; renderRefs(true); }
        else { $('clip-filter').value = 'all'; $('clip-search').value = ''; renderClips(true); }
    });
    // "Tạo AI ảnh đã chọn": only IDs without any image (approved or waiting) are made, never twice.
    $('ref-generate-selected').onclick = e => busy(e.currentTarget, async () => {
        const chosen = P.refs.references.filter(r => P.refSel.has(r.id));
        const has = chosen.filter(r => r.versions.length || r.pending.length), noPrompt = chosen.filter(r => !r.prompt && !has.includes(r));
        const todo = chosen.filter(r => r.prompt && !has.includes(r));
        if (has.length) addLog('info', `[DỰ ÁN] Đã có ảnh, không tạo lại: ${has.map(r => r.id).join(', ')}`);
        if (noPrompt.length) addLog('warn', `[DỰ ÁN] Không có prompt tạo ảnh: ${noPrompt.map(r => r.id).join(', ')}`);
        if (!todo.length) throw new Error(has.length ? `Các ID đã chọn đều đã có ảnh (${has.length}), không tạo trùng. Muốn làm ảnh mới thì bấm “Tạo lại AI” trên thẻ.` : 'Các ID đã chọn chưa có prompt tạo ảnh.');
        if (!confirm(`Tạo ${todo.length} ảnh đã chọn bằng ${$('project-image-model').selectedOptions[0].textContent}?${has.length ? `
Bỏ qua ${has.length} ID đã có ảnh (không tạo trùng).` : ''}${noPrompt.length ? `
Bỏ qua ${noPrompt.length} ID chưa có prompt.` : ''}`)) return;
        await generateRefs(todo.map(r => r.id), false);
        P.refSel.clear(); renderRefs(true);
    });
    $('ref-generate-missing').onclick = e => busy(e.currentTarget, async () => {
        const missing = P.refs.references.filter(r => r.status === 'missing');
        const noPrompt = missing.filter(r => !r.prompt);
        if (noPrompt.length) addLog('warn', `[DỰ ÁN] Không có prompt tạo ảnh: ${noPrompt.map(r => r.id).join(', ')}`);
        if (!confirm(`Tạo ${missing.length - noPrompt.length} ảnh còn thiếu bằng ${$('project-image-model').selectedOptions[0].textContent}?\nChỉ tạo ID chưa có ảnh; ảnh đang có không bị ghi đè.`)) return;
        await generateRefs(missing.filter(r => r.prompt).map(r => r.id), false);
    });
    $('project-upload').onchange = e => {
        const file = e.target.files[0], id = P.uploading; if (!file || !id) return;
        busy(null, async () => {
            if (file.size > 25 * 1024 * 1024) throw new Error('Ảnh tối đa 25 MB.');
            const base64 = await fileBase64(file);
            let r = await fetch('/api/project/references/upload', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ root: P.root, id, file: { name: file.name, base64 } }) }).then(x => x.json());
            if (!r.success && r.needsConfirm) {
                if (!confirm(`${id} đang có ảnh tốt (${r.current.name}).\nDùng ảnh vừa tải lên? Ảnh cũ được cất vào _cu.`)) { toast('Ảnh tải lên đang nằm trong “Ảnh chờ duyệt”.'); await refresh(true); return; }
                r = await fetch('/api/project/references/approve', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ root: P.root, file: r.uploaded || '', confirm: true }) }).then(x => x.json());
            }
            if (!r.success) throw new Error(r.error || 'Không tải lên được.');
            toast(`Đã dùng ảnh tải lên cho ${id}.`); await refresh(true);
        });
    };
    $('project-flag-form').onsubmit = e => { e.preventDefault(); const id = P.flagging; $('project-flag-dialog').close(); busy(null, async () => { await api('/api/project/references/flag', { root: P.root, id, type: $('project-flag-type').value, note: $('project-flag-note').value }); toast(`Đã đánh dấu ${id}. Sửa prompt rồi tạo lại ảnh.`); await refresh(true); }); };
    $('project-prompt-form').onsubmit = e => { e.preventDefault(); busy($('project-prompt-save'), () => savePrompt(false)); };
    $('project-prompt-save-run').onclick = e => busy(e.currentTarget, () => savePrompt(true));
    $('project-prompt-reset').onclick = () => { if (P.editing) $('project-prompt-text').value = P.editing.original || ''; };
    $('project-video-dialog').addEventListener('close', () => { for (const v of $('project-video-stage').querySelectorAll('video')) { v.pause(); v.removeAttribute('src'); v.load(); } $('project-video-stage').replaceChildren(); });

    // Refresh while the screen is open: on folder changes (watch version) or while scenes run.
    async function tick() {
        if (state.view !== 'project' || !P.root || P.loading) return;
        const projectTasks = state.tasks.some(t => t.project?.root === P.root && active(t));
        const v = await api('/api/project/watch', { root: P.root }).catch(() => null);
        if (projectTasks || (v && v.version !== P.version)) await refresh();
    }
    setInterval(tick, 2500);
    setInterval(() => { updateProgress(); if (P.scenes && state.view === 'project' && sceneTasks().some(active)) { renderCounts(); renderClips(); } if (P.refs && state.view === 'project' && P.tab === 'refs') renderRefs(); }, 1000);
    $('project-runbar').addEventListener('click', e => { if (e.target.closest('[data-runbar-close]')) { P.run = null; $('project-runbar').hidden = true; } });

    window.projectView = {
        show() { renderManifest(); render(true); loadClaude(); if (P.root) refresh(!P.manifest); else loadRecent().catch(() => {}); },
        pauseChanged() { $('project-pause').textContent = state.paused ? '▶ Chạy tiếp' : '⏸ Tạm dừng'; $('project-pause').classList.toggle('primary', !!state.paused); },
        state: P, refresh
    };
    loadRecent().catch(() => {});
    loadClaude();
    if (P.root) api('/api/project/scan', { path: P.root }).then(m => { setManifest(m); if (state.view === 'project') refresh(true); }).catch(() => { P.root = ''; });
})();
