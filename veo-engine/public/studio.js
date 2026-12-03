'use strict';
const $ = id => document.getElementById(id);
const h = value => String(value ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
const labels = { submitting: 'Đang gửi', queued: 'Đang chờ', running: 'Đang xử lý', succeeded: 'Thành công', failed: 'Thất bại', cancelled: 'Đã dừng' };
const active = task => ['submitting', 'queued', 'running'].includes(task.status);
const time = value => new Date(value).toLocaleString('vi-VN');
function stored(key, fallback) { try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch (_) { return fallback; } }
const state = { mode: 'image', view: 'create', display: localStorage.getItem('studio.display') === 'speed' ? 'speed' : 'grid', saveMode: 'manual', viewer: null, selected: new Set(), imported: null, concurrency: null, generating: false, accounts: {}, account: new URLSearchParams(location.search).get('profile') || localStorage.getItem('studio.account') || '', tasks: stored('studio.tasks', []), runAccounts: stored('studio.runAccounts', []), pool: [], logs: [], cursor: 0, bootId: null, logPaused: false, paused: false, files: [], previews: [], stopping: false, pollBusy: false, revision: 0 };
let toastTimer;
function toast(message, error = false) { $('toast').textContent = message; $('toast').className = error ? 'error' : ''; $('toast').hidden = false; clearTimeout(toastTimer); toastTimer = setTimeout(() => $('toast').hidden = true, 6500); }
async function api(url, body, method) {
    const response = await fetch(url, { method: method || (body === undefined ? 'GET' : 'POST'), headers: body === undefined ? {} : { 'Content-Type': 'application/json' }, body: body === undefined ? undefined : JSON.stringify(body) });
    const data = await response.json();
    if (!response.ok || data.success === false) throw Object.assign(new Error(data.error || data.message || `HTTP ${response.status}`), { code: data.errorCode || data.code, detail: data, status: response.status });
    return data;
}
// persist() / renderTasks() / renderLogs() are called for every task change; with hundreds of
// tasks that rewrote localStorage and redrew the list hundreds of times per second. They now run
// at most every ~150 ms (persistNow / renderTasksNow / renderLogsNow do the real work).
// A single change (a click, a filter) still runs at once; only bursts are grouped.
function throttled(work, ms) {
    let timer = null, last = 0;
    const run = () => { timer = null; last = Date.now(); work(); };
    const call = () => { if (timer) return; const wait = last + ms - Date.now(); if (wait <= 0) run(); else timer = setTimeout(run, wait); };
    call.flush = () => { if (timer) { clearTimeout(timer); run(); } };
    return call;
}
const persistThrottled = throttled(() => persistNow(), 150);
function persist() { persistThrottled(); }
addEventListener('pagehide', () => persistThrottled.flush());
function persistNow() {
    // Store media IDs and prompts, never input base64, passwords, cookies or captcha tokens.
    const completed = state.tasks.filter(t => !active(t)).slice(-400), pending = state.tasks.filter(active);
    state.tasks = [...completed, ...pending].sort((a, b) => a.createdAt - b.createdAt);
    try { localStorage.setItem('studio.tasks', JSON.stringify(state.tasks)); } catch (_) { toast('Bộ nhớ lịch sử đầy. Hãy xuất lịch sử để lưu lại.', true); }
}
function addLog(level, text) { state.logs.push({ id: `ui-${crypto.randomUUID()}`, timestamp: new Date().toISOString(), level, text }); state.logs = state.logs.slice(-5000); renderLogsSoon(); }
function report(error) { toast(error.message, true); addLog('error', error.message); }
async function busy(button, action) { if (button?.disabled) return; if (button) button.disabled = true; try { return await action(); } catch (e) { report(e); } finally { if (button) button.disabled = false; } }
function switchView(view) {
    state.view = view;
    document.querySelectorAll('.view').forEach(el => el.classList.toggle('active', el.id === `view-${view}`));
    document.querySelectorAll('[data-view]').forEach(el => el.classList.toggle('active', el.dataset.view === view));
    $('page-title').textContent = { create: 'Sáng tạo', project: 'Kịch bản hàng loạt', profiles: 'Profile & tài khoản', proxy: 'Proxy & captcha', errors: 'Tác vụ lỗi', debug: 'Debug log' }[view];
    // The project screen keeps its header fixed and scrolls only its clip / image list.
    document.body.classList.toggle('project-mode', view === 'project');
    if (view === 'project' && window.projectView) window.projectView.show();
    if (view === 'proxy') busy($('refresh-proxy'), () => loadProxy(true));
    if (view === 'profiles') loadProfiles().catch(report);
    if (view === 'debug') renderLogs();
    renderTasks();
}
function chooseAccount(name) { state.account = name; localStorage.setItem('studio.account', name); renderAccounts(); renderProfiles(); renderRunAccounts(); updateOptions(); }
async function loadProfiles() {
    state.accounts = await api('/api/profiles');
    state.accounts = Object.fromEntries(Object.entries(state.accounts).filter(([, p]) => ['pro', 'ultra'].includes(p.type)));
    // No automatic fallback to a different account.
    if (!Object.hasOwn(state.accounts, state.account)) state.account = '';
    // Polled every 20s: only rebuild the header select / tabs / profile cards when
    // something actually changed, otherwise the whole UI blinks on every refresh.
    const signature = JSON.stringify([state.account, state.accounts]);
    if (signature === state.profilesSignature) return;
    state.profilesSignature = signature;
    renderAccounts(); renderProfiles(); renderRunAccounts(); updateOptions();
    // The chosen account(s) cannot log in (no cookie): say so now, not only when a run fails.
    for (const name of runAccounts()) { const why = accountProblem(name); if (why) notifyAccount(name, why); }
}
// Accounts used for a run: the ticked ones, or the header account when none is ticked.
function runAccounts() {
    const ticked = state.runAccounts.filter(name => Object.hasOwn(state.accounts, name));
    return ticked.length ? ticked : state.account && state.accounts[state.account] ? [state.account] : [];
}
// ---------- account not logged in / login broken: tell the user, never fail silently ----------
const LOGIN_HELP = 'Vào “Profile & tài khoản” → bấm “Đăng nhập Chrome” (hoặc “Sửa / Cookie” để dán cookie), rồi chạy lại.';
// Why an account cannot run right now: no cookie at all, or Google said the login is broken.
function accountProblem(name) {
    const p = state.accounts[name];
    if (!p) return 'không còn trong danh sách tài khoản';
    if (!String(p.cookie || '').trim()) return 'chưa đăng nhập (chưa có cookie)';
    const benched = state.pool.find(b => b.account === name && b.reason === 'authentication');
    if (benched) return 'cookie hết hạn / đăng nhập lỗi';
    return null;
}
// Before a run: stop when no chosen account can log in, warn when only some can.
function checkLogin(accounts) {
    if (!Object.keys(state.accounts).length) throw new Error('Chưa có tài khoản nào. Vào “Profile & tài khoản” → “Thêm tài khoản”, đăng nhập rồi chạy lại.');
    const bad = accounts.map(name => [name, accountProblem(name)]).filter(([, why]) => why);
    if (!bad.length) return accounts;
    const text = bad.map(([name, why]) => `${name}: ${why}`).join(' · ');
    if (bad.length === accounts.length) throw new Error(`Không chạy được: ${text}. ${LOGIN_HELP}`);
    addLog('warn', `[TÀI KHOẢN] ${text}. Các tài khoản còn lại vẫn chạy.`);
    toast(`⚠ ${text}. Các tài khoản còn lại vẫn chạy. ${LOGIN_HELP}`, true);
    return accounts;
}
// During a run: one notice per account and problem (repeated at most every 2 minutes).
const accountNoticeAt = new Map();
function notifyAccount(name, label) {
    if (!name || name === 'auto') return;
    const key = `${name}|${label}`, now = Date.now();
    if (now - (accountNoticeAt.get(key) || 0) < 120000) return;
    accountNoticeAt.set(key, now);
    const login = /đăng nhập|cookie|401|hết hạn/i.test(label);
    addLog('error', `[TÀI KHOẢN][${name}] ${label}`);
    toast(`⚠ Tài khoản ${name}: ${label}. ${login ? LOGIN_HELP : 'Kiểm tra tài khoản ở “Profile & tài khoản”.'}`, true);
}
const looksLikeLogin = text => /\b401\b|UNAUTHENTICATED|chưa đăng nhập|Cookie hết hạn|accounts\.google\.com|Hãy đăng nhập/i.test(String(text || ''));
function saveRunAccounts(names) { state.runAccounts = names; try { localStorage.setItem('studio.runAccounts', JSON.stringify(names)); } catch (_) {} renderRunAccounts(); updateOptions(); }
function renderRunAccounts() {
    const ticked = new Set(state.runAccounts), benched = new Map(state.pool.map(b => [b.account, b]));
    $('run-accounts').innerHTML = Object.entries(state.accounts).map(([name, p]) => `<label class="check"><input type="checkbox" data-run-account="${h(name)}" ${ticked.has(name) ? 'checked' : ''}>${h(name)} <span class="muted">${h(p.type.toUpperCase())} · ${h(p.credits ?? '--')} cr${benched.has(name) ? ' · bị loại: ' + h(benched.get(name).label) : ''}</span></label>`).join('') || '<p class="hint">Chưa có tài khoản.</p>';
    const list = runAccounts();
    $('run-accounts-summary').textContent = list.length > 1 ? `· ${list.length} tài khoản` : list.length ? `· chỉ ${list[0]}` : '';
    $('account-pool').innerHTML = state.pool.map(b => `<div>⛔ ${h(b.account)}: ${h(b.label)} · tự dùng lại sau ${Math.max(1, Math.round((b.until - Date.now()) / 60000))} phút<button type="button" data-release-account="${h(b.account)}">Dùng lại ngay</button></div>`).join('');
}
async function loadPool() {
    try {
        const r = await api('/api/studio/account-pool');
        const changed = JSON.stringify(r.benched.map(b => b.account)) !== JSON.stringify(state.pool.map(b => b.account));
        const before = new Set(state.pool.map(b => b.account + '|' + b.reason));
        state.pool = r.benched; if (changed) renderRunAccounts();
        for (const b of r.benched) if (!before.has(b.account + '|' + b.reason)) notifyAccount(b.account, `${b.label} · tạm ngừng dùng tài khoản này`);
    } catch (_) {}
}
function renderAccounts() {
    const entries = Object.entries(state.accounts);
    $('active-account').innerHTML = '<option value="">Chọn tài khoản để sử dụng</option>' + entries.map(([name, p]) => `<option value="${h(name)}">${h(name)} · ${h(p.type.toUpperCase())} · ${h(p.credits ?? '--')} cr</option>`).join('');
    $('active-account').value = state.account;
    $('profile-count').textContent = entries.length;
    $('profile-tabs').innerHTML = entries.map(([name, p]) => `<button data-account="${h(name)}" class="${name === state.account ? 'active' : ''}">${h(name)} <span class="muted">${h(p.type.toUpperCase())}</span></button>`).join('');
}
function updateOptions(modeChanged = false) {
    const image = state.mode === 'image', textVideo = state.mode === 'text-video', p = state.accounts[state.account];
    document.querySelectorAll('[data-mode]').forEach(el => el.classList.toggle('active', el.dataset.mode === state.mode));
    const referenceMode = state.mode === 'video' && !!currentReferences();
    $('image-options').hidden = !image; $('video-options').hidden = image; $('upload-section').hidden = textVideo;
    $('ref-folder-section').hidden = state.mode !== 'video'; $('upload-area').hidden = referenceMode;
    $('thinking-label').hidden = $('image-model').value !== 'banana-2.1';
    $('import-hint').textContent = `Lấy cột “Prompt” hoặc “Nội dung prompt của segment” (cũng nhận “Prompt tạo reference”); ${image ? 'tên file ảnh theo cột “Reference ID” (CHAR-LEO-1.jpg…)' : 'tên file theo cột “STT segment”'}. Mỗi ô là một prompt, giữ nguyên xuống dòng. Link cần cho phép xem bằng link.`;
    $('input-hint').textContent = image ? 'Tùy chọn cho Banana' : referenceMode ? `Lấy theo Reference IDs của từng segment · tối đa ${window.videoDurations.maxImages($('video-model').value)} ảnh · ảnh chọn tay không gửi` : `Ảnh thành phần · tối đa ${window.videoDurations.maxImages($('video-model').value)} ảnh`;
    $('generate').textContent = image ? '✦ Tạo ảnh' : textVideo ? '✎ Tạo video từ prompt' : '▹ Tạo video từ ảnh';
    const zero = $('video-model').querySelector('[value="veo_3_1_t2v_lite_low_priority"]');
    zero.disabled = p?.type !== 'ultra';
    if (!image && zero.disabled && $('video-model').value === zero.value) $('video-model').value = 'veo_3_lite';
    $('native-quality').textContent = image ? 'Ảnh gốc Banana · không upscale' : 'Video 720p gốc · không upscale';
    const square = $('aspect').querySelector('[value="1:1"]'); square.disabled = !image;
    if (!image && $('aspect').value === '1:1') $('aspect').value = '16:9';
    if (!image) $('duration-hint').textContent = durationHint(textVideo ? 'text-video' : 'video');
    const run = runAccounts();
    $('account-note').textContent = run.length > 1 ? `Chạy ${run.length} tài khoản cùng lúc: ${run.join(', ')} · tài khoản rảnh nhận cảnh kế tiếp` : p ? `Sử dụng ${state.account} · ${p.type.toUpperCase()} · ${p.credits ?? '--'} credit${p.creditLocked ? ' · Đã khóa chi tiêu credit' : ''}` : 'Chọn tài khoản Pro / Ultra ở góc trên trước khi tạo.';
}
function renderProfiles() {
    const tier = $('tier-filter').value, query = $('profile-search').value.trim().toLowerCase();
    const entries = Object.entries(state.accounts).filter(([n, p]) => (tier === 'all' || p.type === tier) && `${n} ${p.email || ''}`.toLowerCase().includes(query));
    $('profiles').innerHTML = entries.length ? entries.map(([name, p]) => `<article class="panel profile-card ${state.account === name ? 'selected' : ''}"><div class="profile-top"><h3>${h(name)}</h3><span class="badge">${h(p.type.toUpperCase())}</span></div><p>${h(p.email || 'Chưa có email')}</p><div class="credit">${h(p.credits ?? '--')} <span>credit</span></div><p>Trạng thái: ${h(p.status || 'Chưa đồng bộ')}<br>Cookie: ${p.cookie ? 'Đã có' : 'Chưa có'} · Project: ${h(p.projectId || 'Chưa tạo')}</p><div class="actions wrap"><button class="primary" data-profile-action="use" data-name="${h(name)}">Sử dụng</button><button data-profile-action="edit" data-name="${h(name)}">Sửa / Cookie</button><button data-profile-action="login" data-name="${h(name)}">Đăng nhập Chrome</button><button data-profile-action="sync" data-name="${h(name)}">Đồng bộ cookie</button><button data-profile-action="credit" data-name="${h(name)}">Check credit</button><button data-profile-action="fix" data-name="${h(name)}">Sửa phiên</button><button data-profile-action="project" data-name="${h(name)}">Project mới</button><button class="danger" data-profile-action="delete" data-name="${h(name)}">Xóa</button></div>${p.type === 'ultra' ? `<label class="check"><input type="checkbox" data-lock="${h(name)}" ${p.creditLocked ? 'checked' : ''}>Khóa credit · chỉ Banana / Veo 0 credit</label>` : ''}</article>`).join('') : '<div class="empty"><strong>Chưa có tài khoản phù hợp</strong>Bấm “Thêm tài khoản” để thêm Pro hoặc Ultra.</div>';
}
function openProfile(name = '') {
    const p = state.accounts[name] || {}; $('profile-form').reset();
    $('profile-original').value = name; $('profile-name').value = name.replace(/^(pro|ultra)_/, ''); $('profile-tier').value = p.type || 'pro';
    $('profile-name').disabled = !!name; $('profile-tier').disabled = !!name;
    $('profile-email').value = p.email || ''; $('profile-proxy').value = p.proxy || ''; $('profile-cookie').value = '';
    $('profile-feedback').textContent = ''; $('profile-dialog-title').textContent = name ? `Sửa ${name}` : 'Thêm tài khoản'; $('profile-dialog').showModal();
}
async function saveProfile(event) {
    event.preventDefault(); const button = event.submitter;
    await busy(button, async () => {
        const original = $('profile-original').value, tier = $('profile-tier').value;
        const name = original || `${tier}_${$('profile-name').value.trim().replace(/^(normal|pro|ultra)_/i, '').trim()}`;
        if (!original && Object.hasOwn(state.accounts, name)) throw new Error('Tên profile này đã tồn tại. Hãy chọn tên khác hoặc sửa tài khoản hiện có.');
        const result = await api('/api/profiles/save', { name, type: tier, email: $('profile-email').value.trim(), password: $('profile-password').value, twoFactorSecret: $('profile-2fa').value.trim(), proxy: $('profile-proxy').value.trim() });
        const cookie = $('profile-cookie').value.trim();
        if (cookie) await api(`/api/accounts/${encodeURIComponent(result.profile.name)}/cookie`, { cookie });
        $('profile-dialog').close(); $('profile-form').reset(); await loadProfiles(); chooseAccount(result.profile.name); toast(`Đã lưu ${result.profile.name}`);
    });
}
async function profileAction(action, name) {
    if (action === 'use') { chooseAccount(name); switchView('create'); return; }
    if (action === 'edit') return openProfile(name);
    if (action === 'delete') {
        if (state.tasks.some(t => t.account === name && active(t))) throw new Error('Hãy chờ hoặc dừng tác vụ của tài khoản trước khi xóa.');
        if (!confirm(`Xóa profile ${name} và dữ liệu trình duyệt của profile này?`)) return;
        await api(`/api/profiles/${encodeURIComponent(name)}`, undefined, 'DELETE');
    } else if (action === 'credit') { const r = await api(`/api/check-credits?acc=${encodeURIComponent(name)}&force=1`, {}); toast(`${name}: ${r.credits} credit`); }
    else if (action === 'project') await api('/api/profiles/new-project', { name });
    else if (action === 'login') await api('/api/profiles/login', { name, type: state.accounts[name].type });
    else await api(action === 'fix' ? '/api/profiles/sync-fix' : '/api/profiles/sync', { name });
    await loadProfiles(); addLog('success', `[PROFILE][${name}] ${action} thành công`);
}
function renderUploadImages() {
    $('image-preview').innerHTML = state.files.map((file, index) => `<figure class="upload-tile"><img src="${state.previews[index]}" alt="${h(file.name)}"><button type="button" class="remove-upload" data-remove-image="${index}" aria-label="Xóa ảnh ${h(file.name)}" title="Xóa ảnh">×</button><figcaption title="${h(file.name)}">${index + 1}. ${h(file.name)}</figcaption></figure>`).join('') + '<button type="button" class="upload-add" data-add-images aria-label="Thêm ảnh" title="Chọn thêm nhiều ảnh"><span>+</span><small>Thêm ảnh</small></button>';
    $('clear-images').hidden = !state.files.length;
    $('upload-summary').textContent = state.files.length ? `${state.files.length} ảnh đã chọn · Bấm + để thêm, × để xóa từng ảnh.` : 'Bấm + hoặc kéo thả để thêm nhiều ảnh.';
    updateOptions();
}
function clearImages() {
    state.previews.forEach(URL.revokeObjectURL); state.previews = []; state.files = []; $('images').value = ''; renderUploadImages();
}
function addImageFiles(files) {
    if (!files.length) return;
    if (files.some(file => !/^image\/(png|jpeg|webp)$/.test(file.type) || file.size > 25 * 1024 * 1024)) throw new Error('Chọn ảnh PNG / JPG / WebP, tối đa 25 MB mỗi ảnh.');
    state.files.push(...files); state.previews.push(...files.map(file => URL.createObjectURL(file))); renderUploadImages();
}
function previewImages() {
    try { addImageFiles([...$('images').files]); } catch (error) { report(error); } finally { $('images').value = ''; }
}
function fileBase64(file) { return new Promise((resolve, reject) => { const r = new FileReader(); r.onload = () => resolve(r.result); r.onerror = () => reject(new Error(`Không đọc được ${file.name}`)); r.readAsDataURL(file); }); }
// Pause holds new scenes on this side and queued jobs on the backend; running jobs finish.
function setPaused(paused) {
    state.paused = !!paused;
    $('pause-run').textContent = state.paused ? '▶ Chạy tiếp' : '⏸ Tạm dừng';
    $('pause-run').classList.toggle('primary', state.paused); $('pause-status').hidden = !state.paused;
    if (window.projectView) window.projectView.pauseChanged();
}
async function waitWhilePaused(revision) { while (state.paused && revision === state.revision && !state.stopping) await new Promise(resolve => setTimeout(resolve, 400)); }
async function togglePause() {
    const paused = !state.paused; await api(paused ? '/api/pause' : '/api/resume', {}); setPaused(paused);
    addLog(paused ? 'warn' : 'info', paused ? 'Đã tạm dừng: cảnh đang chạy vẫn chạy xong, cảnh còn lại chờ.' : 'Chạy tiếp các cảnh còn lại.');
    toast(paused ? 'Đã tạm dừng. Bấm “▶ Chạy tiếp” để tiếp tục.' : 'Đã chạy tiếp.');
}
async function submitTask(task) {
    const revision = state.revision; task.status = 'submitting'; task.error = ''; persist(); renderTasksSoon();
    try {
        let response;
        while (!response) {
            await waitWhilePaused(revision);
            if (revision !== state.revision || state.stopping) { task.status = 'cancelled'; task.error = 'STOPPED_BY_USER'; persist(); renderTasksSoon(); return; }
            try { response = await api('/api/generation-jobs', task.accounts?.length > 1 ? { endpoint: task.endpoint, data: task.data, accounts: task.accounts } : { endpoint: task.endpoint, data: task.data, acc: task.accounts?.[0] || task.account }); }
            catch (error) {
                if (error.status !== 429) throw error;
                task.status = 'queued'; persist(); renderTasksSoon();
                await new Promise(resolve => setTimeout(resolve, 250 + Math.random() * 250));
            }
        }
        task.jobId = response.jobId;
        if (revision !== state.revision || state.stopping) { task.status = 'cancelled'; task.error = 'STOPPED_BY_USER'; }
        else { task.status = response.status || 'queued'; addLog('info', `[${task.account}][${task.jobId}] Đã gửi: ${task.data.prompt}`); }
    } catch (e) { task.status = 'failed'; task.error = e.message; task.rawError = e.detail?.rawError; task.errorCode = e.code; task.detail = e.detail; addLog('error', `[${task.account}] ${e.code || ''} ${e.message} ${task.rawError || ''}`); if (looksLikeLogin(e.message)) notifyAccount(task.account, 'Cookie hết hạn / chưa đăng nhập'); }
    persist(); renderTasksSoon();
}
// Sends many tasks at once (was one after another, each waiting for the previous answer).
// make(i) builds task i or returns null to stop; returns how many were sent.
const SUBMIT_PARALLEL = 16;
async function submitMany(count, make, revision = state.revision, onSent = () => {}) {
    let next = 0, sent = 0;
    const worker = async () => {
        for (;;) {
            await waitWhilePaused(revision);
            if (revision !== state.revision || state.stopping || next >= count) return;
            const task = make(next++);
            if (!task) return;
            state.tasks.push(task); persist(); renderTasksSoon();
            await submitTask(task); sent++; onSent(sent, task);
        }
    };
    await Promise.all(Array.from({ length: Math.min(SUBMIT_PARALLEL, count) }, worker));
    return sent;
}
async function generate(event) {
    event.preventDefault(); await busy($('generate'), async () => {
        state.generating = true;
        try {
        const accounts = runAccounts(), mode = state.mode, revision = state.revision;
        if (!accounts.length) throw new Error(Object.keys(state.accounts).length ? 'Chọn tài khoản Pro / Ultra trước khi tạo.' : 'Chưa có tài khoản nào. Vào “Profile & tài khoản” → “Thêm tài khoản”, đăng nhập rồi chạy lại.');
        checkLogin(accounts);
        if (mode !== 'image' && $('video-model').value.includes('low_priority')) { const pro = accounts.filter(a => state.accounts[a].type !== 'ultra'); if (pro.length) throw new Error(`Veo 0 credit chỉ dùng tài khoản Ultra. Bỏ chọn: ${pro.join(', ')}`); }
        await saveConcurrency();
        const references = mode === 'video' ? currentReferences() : null;
        if (references) return await generateFromReferences(accounts, revision, references);
        const prompts = currentPrompts(), files = mode === 'text-video' ? [] : [...state.files];
        if (!prompts.length) throw new Error('Chưa nhập prompt.');
        if (mode === 'video' && !files.length) throw new Error('Image-to-video cần ít nhất một ảnh.');
        if (files.some(f => !/^image\/(png|jpeg|webp)$/.test(f.type) || f.size > 25 * 1024 * 1024)) throw new Error('Chọn ảnh PNG / JPG / WebP, tối đa 25 MB mỗi ảnh.');
        const maxImages = window.videoDurations.maxImages($('video-model').value);
        if (mode === 'video' && files.length > maxImages) throw new Error(`Image-to-video ${$('video-model').selectedOptions[0].textContent} dùng tối đa ${maxImages} ảnh thành phần.`);
        const data = generationData(mode);
        state.stopping = false; await api('/api/reset-stop', {}); setPaused(false);
        // Flow media IDs belong to one account: upload the chosen images once per account of the run.
        if (files.length) {
            const encoded = await Promise.all(files.map(fileBase64)), byAccount = {};
            for (const account of accounts) {
                byAccount[account] = [];
                for (const image of encoded) {
                    if (revision !== state.revision || state.stopping) throw new Error('STOPPED_BY_USER');
                    byAccount[account].push((await api(`/api/upload-image-pro?acc=${encodeURIComponent(account)}`, { image })).imageId);
                }
            }
            data.imagesByAccount = byAccount;
        }
        const segments = currentSegments(), durations = currentDurations();
        const base = Date.now();
        await submitMany(prompts.length, i => {
            const prompt = prompts[i];
            const video = mode === 'image' ? {} : { videoDuration: sceneSeconds(data.videoModel, mode, durations?.[i]).seconds, ...(durations?.[i] ? { scriptDuration: durations[i] } : {}) };
            // createdAt keeps the prompt order even though tasks are sent in parallel.
            return { id: crypto.randomUUID(), createdAt: base + i, account: accounts.length > 1 ? 'auto' : accounts[0], accounts, endpoint: mode === 'image' ? '/generate-image-pro' : '/generate-video', data: { ...data, ...video, prompt, ...(segments?.[i] ? { segment: segments[i] } : {}) }, status: 'submitting', media: [] };
        }, revision);
        } finally { state.generating = false; }
    });
}
// Scene length comes from the script's "Thời lượng (giây)" column, rounded up to the model's native lengths.
function sceneSeconds(model, mode, value) { return window.videoDurations.fit(model, value, { textVideo: mode === 'text-video', relaxed: model.includes('low_priority') }); }
function currentDurations() { return state.imported?.durations && $('prompts').value === state.imported.text ? state.imported.durations : null; }
function durationHint(mode) {
    const model = $('video-model').value, list = window.videoDurations.allowed(model, { textVideo: mode === 'text-video', relaxed: model.includes('low_priority') });
    const head = `Thời lượng model: ${list.join(' / ')}s`, durations = currentDurations();
    if (!durations) return `${head}. Không có cột “Thời lượng (giây)” → mỗi cảnh ${sceneSeconds(model, mode, null).seconds}s.`;
    const counts = {}, changes = {}; let capped = 0, missing = 0;
    for (const value of durations) {
        const fit = sceneSeconds(model, mode, value); counts[fit.seconds] = (counts[fit.seconds] || 0) + 1;
        if (fit.requested === null) missing++; else if (fit.capped) capped++; else if (fit.requested !== fit.seconds) changes[`${fit.requested}s→${fit.seconds}s`] = 1;
    }
    const parts = [`${head}. Theo kịch bản, làm tròn lên: ${Object.entries(counts).map(([s, n]) => `${n} cảnh ${s}s`).join(', ')}`];
    if (Object.keys(changes).length) parts.push(Object.keys(changes).join(', '));
    if (capped) parts.push(`${capped} cảnh dài hơn ${list.at(-1)}s → ${list.at(-1)}s`);
    if (missing) parts.push(`${missing} cảnh trống thời lượng → ${sceneSeconds(model, mode, null).seconds}s`);
    return parts.join(' · ') + '.';
}
function generationData(mode) {
    const data = { aspectRatio: $('aspect').value, count: Number($('count').value), saveMode: state.saveMode };
    if (mode === 'image') { data.imageModel = $('image-model').value; if (data.imageModel === 'banana-2.1') data.thinkingLevel = $('thinking').value; }
    else { data.resolution = '720p'; data.videoModel = $('video-model').value; data.mode = mode === 'text-video' ? 'text-to-video' : 'image-to-video'; data.relaxed = data.videoModel.includes('low_priority'); }
    return data;
}
// Reference-folder mode: each imported segment carries its own Reference IDs.
function currentReferences() {
    return state.imported?.references && $('prompts').value === state.imported.text ? state.imported.references : null;
}
function referencePlan(scan, references, model, segments = currentSegments()) {
    const max = window.videoDurations.maxImages(model), name = window.videoDurations.isOmi(model) ? 'Omi' : 'Veo';
    const rows = references.map((ids, index) => {
        const missing = ids.filter(id => !scan.images[id]);
        const reason = !ids.length ? 'không có Reference IDs' : missing.length ? `thiếu ${missing.join(', ')}` : ids.length > max ? `cần ${ids.length} ảnh, ${name} tối đa ${max} ảnh` : '';
        return { index, ids, reason, segment: segments?.[index] || String(index + 1) };
    });
    return { rows, ready: rows.filter(r => !r.reason), skipped: rows.filter(r => r.reason) };
}
function setRefFolderStatus(text, error = false) { $('ref-folder-status').textContent = text; $('ref-folder-status').classList.toggle('error', error); }
async function scanRefFolder() {
    const folder = $('ref-folder-path').value.trim();
    if (!folder) throw new Error('Chọn hoặc dán đường dẫn thư mục ảnh tham chiếu.');
    const scan = await api('/api/studio/reference-folder/scan', { path: folder });
    state.refScan = scan; $('ref-folder-path').value = scan.path; try { localStorage.setItem('studio.refFolder', scan.path); } catch (_) {}
    return scan;
}
function describeRefCheck(scan, plan) {
    const unrecognized = scan.unrecognized || [];
    const extra = [scan.duplicates.length ? `Trùng ID (đã chọn 1 file): ${scan.duplicates.join(', ')}` : '', scan.tooLarge.length ? `Bỏ qua ảnh > 25 MB: ${scan.tooLarge.join(', ')}` : '', unrecognized.length ? `${unrecognized.length} file không có Reference ID ở đầu tên, không dùng: ${unrecognized.slice(0, 5).join(', ')}${unrecognized.length > 5 ? '…' : ''}` : ''].filter(Boolean).join('\n');
    if (!plan) return `${scan.path} · ${scan.count} ảnh.${extra ? ' ' + extra : ''} Nhập Excel có cột Reference IDs để kiểm tra từng segment.`;
    const missing = [...new Set(plan.skipped.flatMap(r => r.ids.filter(id => !scan.images[id])))];
    const lines = [`${scan.count} ảnh trong thư mục · ${plan.rows.length} segment · ${plan.ready.length} đủ ảnh · ${plan.skipped.length} chưa gửi được.`];
    if (missing.length) lines.push(`ID chưa có ảnh: ${missing.join(', ')}`);
    if (extra) lines.push(extra);
    return lines.join('\n');
}
async function checkRefFolder() {
    const scan = await scanRefFolder(), references = currentReferences();
    const plan = references ? referencePlan(scan, references, $('video-model').value) : null;
    setRefFolderStatus(describeRefCheck(scan, plan), !!plan?.skipped.length);
    for (const row of plan?.skipped || []) addLog('warn', `[REF] Segment ${row.segment}: ${row.reason}`);
    return plan;
}
async function generateFromReferences(accounts, revision, references) {
    const data = generationData('video'), prompts = state.imported.prompts, durations = currentDurations();
    // Re-scan right before submitting so files added or removed since the last check count.
    const scan = await scanRefFolder(), plan = referencePlan(scan, references, data.videoModel);
    setRefFolderStatus(describeRefCheck(scan, plan), !!plan.skipped.length);
    for (const row of plan.skipped) addLog('warn', `[REF] Segment ${row.segment}: ${row.reason}`);
    if (!plan.ready.length) throw new Error(`Không segment nào đủ ảnh tham chiếu. ${plan.skipped.slice(0, 3).map(r => `Segment ${r.segment}: ${r.reason}`).join(' · ')}`);
    if (plan.skipped.length && !confirm(`${plan.skipped.length}/${plan.rows.length} segment chưa đủ ảnh tham chiếu (xem Debug log).\nVẫn gửi ${plan.ready.length} segment đủ ảnh?`)) return;
    state.stopping = false; await api('/api/reset-stop', {}); setPaused(false);
    // The backend uploads each reference file for whichever account picks up the scene.
    for (const row of plan.ready) {
        await waitWhilePaused(revision);
        if (revision !== state.revision || state.stopping) break;
        const task = { id: crypto.randomUUID(), createdAt: Date.now(), account: accounts.length > 1 ? 'auto' : accounts[0], accounts, endpoint: '/generate-video', data: { ...data, videoDuration: sceneSeconds(data.videoModel, 'video', durations?.[row.index]).seconds, ...(durations?.[row.index] ? { scriptDuration: durations[row.index] } : {}), prompt: prompts[row.index], referencePaths: row.ids.map(id => scan.images[id].path), referenceIds: row.ids, segment: row.segment }, status: 'submitting', media: [] };
        state.tasks.push(task); await submitTask(task);
    }
}
async function loadConcurrency() {
    const result = await api('/api/studio/concurrency'); state.concurrency = { image: result.perAccount.image, video: result.perAccount.video };
    setPaused(result.paused); $('image-threads').value = state.concurrency.image; $('video-threads').value = state.concurrency.video;
    $('concurrency-status').textContent = `Mỗi tài khoản ${state.concurrency.image} luồng ảnh / ${state.concurrency.video} luồng video`;
}
async function saveConcurrency() {
    const values = { image: Number($('image-threads').value), video: Number($('video-threads').value) };
    if (!Number.isInteger(values.image) || values.image < 1 || values.image > 50 || !Number.isInteger(values.video) || values.video < 1 || values.video > 20) throw new Error('Số luồng: ảnh từ 1–50, video từ 1–20.');
    if (state.concurrency?.image === values.image && state.concurrency?.video === values.video) return;
    await api('/api/studio/concurrency', values); state.concurrency = values;
    $('concurrency-status').textContent = `Mỗi tài khoản ${values.image} luồng ảnh / ${values.video} luồng video`;
}
function currentSegments() { return state.imported?.segments && $('prompts').value === state.imported.text ? state.imported.segments : null; }
function currentPrompts() {
    if (state.imported && $('prompts').value === state.imported.text) return [...state.imported.prompts];
    return $('prompts').value.split(/\r?\n/).map(s => s.trim()).filter(Boolean);
}
function selectImportedSheet(result, index) {
    const sheet = result.sheets[index]; if (!sheet) return;
    const text = sheet.prompts.join('\n\n');
    state.imported = { result, prompts: sheet.prompts, text, references: sheet.references || null, segments: sheet.segments || null, durations: sheet.durations || null };
    $('prompts').value = text;
    $('prompt-rule').textContent = `${sheet.count} ô = ${sheet.count} tác vụ`;
    $('import-feedback').textContent = `${result.source} · ${sheet.name} · Cột ${sheet.columns.map(c => c.letter + ': ' + c.title).join(', ')} · Đã lấy ${sheet.count} prompt. Mỗi ô giữ nguyên nội dung.${sheet.segmentColumn ? ` File tải về đặt tên theo cột ${sheet.segmentColumn.letter}: ${sheet.segmentColumn.title} (${sheet.referenceIdColumn?.letter === sheet.segmentColumn.letter ? `${sheet.segments?.[0] || 'CHAR-…'}.jpg, ${sheet.segments?.[1] || '…'}.jpg…` : '001.mp4, 002.mp4…'}).` : ''}${sheet.durationColumn ? ` Thời lượng mỗi cảnh theo cột ${sheet.durationColumn.letter}: ${sheet.durationColumn.title}, làm tròn lên theo model.` : ''}${sheet.referenceColumn ? ` Ảnh tham chiếu theo cột ${sheet.referenceColumn.letter}: ${sheet.referenceColumn.title} (Image to Video).` : ''}`;
    setRefFolderStatus(''); updateOptions();
}
async function importPrompts(body) {
    // Image mode reads the reference sheet ("Prompt tạo reference"), video modes the scene sheet.
    const result = await api('/api/studio/import-prompts', { ...body, kind: state.mode === 'image' ? 'image' : 'video' });
    $('import-sheet').innerHTML = result.sheets.map((sheet, i) => `<option value="${i}">${h(sheet.name)} · ${sheet.count} prompt</option>`).join('');
    const selected = Math.max(0, result.sheets.findIndex(sheet => sheet.count > 0)); $('import-sheet').value = String(selected);
    $('import-sheet-label').hidden = result.sheets.length < 2;
    selectImportedSheet(result, selected); toast(`Đã nhập ${result.sheets[selected].count} prompt. Bấm Tạo khi sẵn sàng.`);
}
function selectableResults() { return state.tasks.filter(task => !active(task) && matches(task, $('task-filter').value, $('task-search').value)); }
function renderSelection() {
    const valid = new Set(state.tasks.filter(t => !active(t)).map(t => t.id));
    for (const id of state.selected) if (!valid.has(id)) state.selected.delete(id);
    const rows = selectableResults(), selected = rows.filter(t => state.selected.has(t.id)).length;
    $('selection-count').textContent = `${state.selected.size} đã chọn`;
    $('delete-selected').disabled = state.selected.size === 0;
    $('select-all-results').disabled = rows.length === 0;
    $('select-all-results').checked = rows.length > 0 && selected === rows.length;
    $('select-all-results').indeterminate = selected > 0 && selected < rows.length;
    $('delete-all').disabled = !state.tasks.some(t => !active(t));
}
function deleteResults(all = false) {
    const removed = state.tasks.filter(t => !active(t) && (all || state.selected.has(t.id)));
    const ids = new Set(removed.map(t => t.id));
    state.tasks = state.tasks.filter(t => !ids.has(t.id));
    for (const id of ids) state.selected.delete(id);
    persist(); renderTasks(); toast(`Đã xóa ${removed.length} kết quả khỏi danh sách. File đã lưu vẫn giữ.`);
}
// Image and video runs use different sheets: switching between them clears the inputs
// (prompt, Excel file, Sheets link, chosen images) so one mode never sends the other's data.
function clearInputs() {
    state.imported = null; clearImages();
    $('prompts').value = ''; $('prompt-file').value = ''; $('sheet-url').value = '';
    $('import-sheet').replaceChildren(); $('import-sheet-label').hidden = true; $('import-feedback').textContent = ''; setRefFolderStatus('');
    $('prompt-rule').textContent = 'Mỗi dòng là một tác vụ';
}
async function resetWorkspace() {
    state.stopping = true; state.revision++;
    await api('/api/stop', {}); setPaused(false);
    state.tasks = []; state.selected.clear(); state.imported = null;
    clearImages(); $('prompts').value = ''; $('prompt-file').value = ''; $('sheet-url').value = '';
    $('import-sheet').replaceChildren(); $('import-sheet-label').hidden = true; $('import-feedback').textContent = ''; setRefFolderStatus('');
    $('prompt-rule').textContent = 'Mỗi dòng là một tác vụ';
    $('task-filter').value = 'all'; $('task-search').value = ''; $('error-search').value = '';
    persist(); renderTasks(); toast('Đã làm mới, sẵn sàng cho đợt tạo tiếp theo.');
}
function matches(task, status, query) { return (status === 'all' || status === 'active' && active(task) || task.status === status) && `${task.account} ${task.data?.segment ? 'segment ' + task.data.segment : ''} ${task.data?.prompt} ${task.error || ''} ${task.rawError || ''} ${task.errorCode || ''} ${task.explanation?.publicCode || ''} ${task.explanation?.reason || ''} ${task.explanation?.title || ''}`.toLowerCase().includes(query.trim().toLowerCase()); }
function errorTasks() { return state.tasks.filter(t => ['failed', 'cancelled'].includes(t.status) && matches(t, $('error-filter').value, $('error-search').value)); }
function mediaUrl(media, account) { if (media.savedPath) return `/video-file?path=${encodeURIComponent(media.savedPath)}`; const url = media.url || media.downloadUrl; if (!url) return ''; if (url.startsWith('/video-file?')) return url; try { if (new URL(url).protocol !== 'https:') return ''; } catch (_) { return ''; } return `/video-proxy?url=${encodeURIComponent(url)}&a=${encodeURIComponent(account)}`; }
function taskHtml(task) {
    const model = (task.data?.imageModel || task.data?.videoModel || '') + (task.data?.segment ? ` · Segment ${task.data.segment}` : '');
    const speed = state.view === 'create' && state.display === 'speed';
    const image = task.endpoint === '/generate-image-pro';
    const media = (task.media || []).map((m, i) => {
        const attrs = `data-id="${h(task.id)}" data-index="${i}"`;
        const preview = speed ? `<span>${image ? 'Ảnh' : 'Video'} ${i + 1}</span>` : image
            ? `<img loading="lazy" decoding="async" src="${h(mediaUrl(m, task.account))}" alt="${h(task.data.prompt)}">`
            : `<span class="video-poster">▶<small>Video ${i + 1}</small></span>`;
        return `<div class="media-item"><button class="media-preview" data-task-action="preview" ${attrs} title="Bấm xem lớn ${image ? 'ảnh' : 'video'}">${preview}${speed ? ' ↗' : '<span class="preview-hint">↗ Xem lớn</span>'}</button><button class="save-button" data-task-action="save" ${attrs} title="${h(m.savedPath || m.saveError || 'Lưu vào thư mục đã chọn')}">${m.savedPath ? '✓ Đã lưu' : m.saveError ? '↻ Thử lưu lại' : '↓ Lưu file'}</button>${m.saveError ? `<div class="save-error" title="${h(m.saveError)}">Lỗi lưu: ${h(m.saveError)}</div>` : ''}</div>`;
    }).join('');
    const who = task.account === 'auto' ? `Tự chia · ${(task.accounts || []).length} TK` : task.account;
    const ex = task.explanation, hint = ex && ex.category !== 'cancelled' && ['failed', 'cancelled'].includes(task.status) ? `<div class="task-hint ${h(ex.category)}"><strong>${h({ content: 'Lỗi nội dung · sửa prompt / ảnh', account: 'Lỗi tài khoản', temporary: 'Lỗi tạm thời · thử lại', other: 'Lỗi' }[ex.category] || 'Lỗi')}: ${h(ex.title)}</strong>${h(ex.hint)}${ex.publicCode ? `<br>Mã Google: ${h(ex.publicCode)}${ex.reason ? ' · ' + h(ex.reason) : ''}` : ''}</div>` : '';
    const moved = (task.failovers || []).length ? `<div class="hint">Đã chuyển tài khoản: ${task.failovers.map(f => `${h(f.account)} (${h(f.label)})`).join(' → ')}</div>` : '';
    return `<article class="task-card" data-task-id="${h(task.id)}"><div class="task-head">${state.view === 'create' ? `<input type="checkbox" class="task-select" data-select-task="${h(task.id)}" aria-label="Chọn kết quả ${h(task.data?.prompt)}" ${state.selected.has(task.id) ? 'checked' : ''} ${active(task) ? 'disabled' : ''}>` : ''}<span class="badge ${h(task.status)}">${h(labels[task.status] || task.status)}</span><span class="task-account" title="${h((task.accounts || [task.account]).join(', '))}">${h(who)}</span><span class="task-model">${h(model)}</span><time>${h(time(task.createdAt))}</time></div><p class="task-prompt" title="${h(task.data?.prompt)}">${h(task.data?.prompt)}</p>${task.error ? `<div class="task-error" title="${h(task.error)}">${h(task.errorCode ? `[${task.errorCode}] ` : '')}${h(task.error)}${task.rawError && task.rawError !== task.error ? '<br>' + h(task.rawError) : ''}</div>` : ''}${hint}${moved}<div class="media-grid">${media}</div><div class="task-actions"><button data-task-action="detail" data-id="${h(task.id)}">Chi tiết</button>${['failed', 'cancelled'].includes(task.status) ? `<button data-task-action="edit" data-id="${h(task.id)}">✎ Sửa prompt & tạo lại</button><button data-task-action="retry" data-id="${h(task.id)}">Thử lại · ${h(who)}</button>` : ''}</div></article>`;
}
function setDisplay(mode) {
    state.display = mode === 'speed' ? 'speed' : 'grid';
    localStorage.setItem('studio.display', state.display);
    $('tasks').className = `task-list ${state.display === 'speed' ? 'result-speed' : 'result-grid'}`;
    document.querySelectorAll('[data-display]').forEach(button => { const selected = button.dataset.display === state.display; button.classList.toggle('active', selected); button.setAttribute('aria-pressed', String(selected)); });
    $('display-hint').textContent = state.display === 'speed' ? 'Siêu tốc · danh sách nhẹ, bấm Xem để mở ảnh / video.' : 'Lưới nhỏ gọn · bấm vào kết quả để xem lớn.';
    renderTasks();
}
// renderTasks() draws at once (clicks, filters); renderTasksSoon() groups the background bursts
// (sending, polling, saving) into one draw every ~120 ms.
let renderTasksThrottled;
function renderTasksSoon() { (renderTasksThrottled ||= throttled(() => renderTasksNow(), 120))(); }
function renderTasks() { renderTasksNow(); }
function renderTasksNow() {
    renderSelection();
    $('stat-total').textContent = state.tasks.length; $('stat-running').textContent = state.tasks.filter(active).length; $('stat-success').textContent = state.tasks.filter(t => t.status === 'succeeded').length; $('stat-failed').textContent = state.tasks.filter(t => t.status === 'failed').length; $('error-count').textContent = state.tasks.filter(t => t.status === 'failed').length;
    if (state.view === 'create') {
        const rows = state.tasks.filter(t => matches(t, $('task-filter').value, $('task-search').value)).reverse().slice(0, state.display === 'speed' ? 500 : 100);
        // Preserve video playback and loaded images when only counters or another task change.
        reconcileTasks($('tasks'), rows, 'Chưa có tác vụ', 'Chọn tài khoản, model và nhập prompt để bắt đầu.');
    }
    if (state.view === 'errors') reconcileTasks($('errors'), errorTasks().reverse().slice(0, 100), 'Không có tác vụ lỗi phù hợp', 'Lỗi và mã lỗi sẽ xuất hiện tại đây để tìm kiếm và thử lại.');
}
function reconcileTasks(container, rows, title, note) {
    if (!rows.length) { container.innerHTML = `<div class="empty"><strong>${title}</strong>${note}</div>`; return; }
    container.querySelector('.empty')?.remove(); const wanted = new Set(rows.map(t => t.id));
    const byId = new Map();
    [...container.children].forEach(el => { if (!wanted.has(el.dataset.taskId)) el.remove(); else byId.set(el.dataset.taskId, el); });
    rows.forEach((task, index) => {
        let element = byId.get(task.id); const signature = JSON.stringify([state.view === 'create' ? state.display : 'errors', state.selected.has(task.id), task.status, task.error, task.rawError, task.errorCode, task.media, task.account, task.explanation, task.failovers]);
        if (!element || element.dataset.signature !== signature) { const template = document.createElement('template'); template.innerHTML = taskHtml(task); const next = template.content.firstElementChild; next.dataset.signature = signature; if (element) element.replaceWith(next); element = next; }
        if (container.children[index] !== element) container.insertBefore(element, container.children[index] || null);
    });
}
async function retryTask(task, prompt) {
    if (active(task)) return;
    // Images given as media IDs only exist on the account that ran the task; file paths and
    // per-account uploads can run on any account of the original run.
    const portable = task.data?.referencePaths?.length || task.data?.imagesByAccount || !(task.data?.image || task.data?.referenceImageIds?.length);
    const wanted = portable ? (task.accounts?.length ? task.accounts : [task.account]) : [task.account];
    const accounts = wanted.filter(name => state.accounts[name] && (!task.data?.imagesByAccount || task.data.imagesByAccount[name]));
    if (!accounts.length) throw new Error(`Tài khoản ${wanted.join(', ')} không còn tồn tại. Hãy thêm lại trước khi thử lại.`);
    state.stopping = false; await api('/api/reset-stop', {}); setPaused(false);
    // Keep the failed attempt for diagnostics and create a new attempt.
    const data = structuredClone(task.data);
    if (typeof prompt === 'string') data.prompt = prompt;
    data.saveMode = state.saveMode;
    delete data.resolution;
    if (task.endpoint === '/generate-video') data.resolution = '720p';
    if (task.endpoint === '/generate-video') {
        const textVideo = data.mode === 'text-to-video';
        data.mode = textVideo ? 'text-to-video' : 'image-to-video';
        if (data.end_image) data.image_b64s = [...(data.image_b64s || []), data.end_image];
        if (data.end_image_path) data.image_paths = [...(data.image_paths || []), data.end_image_path];
        delete data.end_image; delete data.end_image_path; delete data.isStartEnd;
        if (data.videoModel !== 'omi-1.2' && !textVideo) data.videoDuration = 8;
    }
    const next = { id: crypto.randomUUID(), createdAt: Date.now(), account: accounts.length > 1 ? 'auto' : accounts[0], accounts, endpoint: task.endpoint, data, status: 'submitting', media: [], retryOf: task.id, ...(typeof prompt === 'string' && prompt !== task.data.prompt ? { editedFrom: task.id } : {}) };
    state.tasks.push(next); await submitTask(next);
}
let editing = null;
function openEdit(task) {
    editing = task;
    $('edit-title').textContent = `Sửa prompt & tạo lại${task.data?.segment ? ` · Segment ${task.data.segment}` : ''}`;
    $('edit-error').textContent = `${task.errorCode ? `[${task.errorCode}] ` : ''}${task.error || ''}`;
    $('edit-hint').textContent = task.explanation ? `${task.explanation.title}. ${task.explanation.hint}` : '';
    $('edit-prompt').value = task.data?.prompt || '';
    $('edit-dialog').showModal(); $('edit-prompt').focus();
}
// One row per failed / stopped scene so the script can be fixed scene by scene.
async function exportErrors() {
    const tasks = errorTasks();
    if (!tasks.length) throw new Error('Không có cảnh lỗi trong bộ lọc hiện tại.');
    const kinds = { content: 'Nội dung (sửa prompt / ảnh)', account: 'Tài khoản', temporary: 'Tạm thời (thử lại)', other: 'Khác', cancelled: 'Đã dừng' };
    const rows = [['Segment', 'Tài khoản', 'Trạng thái', 'Loại lỗi', 'Lỗi', 'Mã Google', 'Lý do Google', 'Gợi ý sửa', 'Reference IDs', 'Prompt']];
    for (const t of [...tasks].sort((a, b) => (Number(a.data?.segment) || 1e9) - (Number(b.data?.segment) || 1e9) || a.createdAt - b.createdAt)) {
        const ex = t.explanation || {};
        rows.push([t.data?.segment || '', t.account, labels[t.status] || t.status, kinds[ex.category] || '', `${t.errorCode ? `[${t.errorCode}] ` : ''}${t.error || ''}`, ex.publicCode || '', ex.reason || '', ex.hint || '', (t.data?.referenceIds || []).join('; '), t.data?.prompt || '']);
    }
    const r = await api('/api/studio/export-errors', { rows });
    const bytes = Uint8Array.from(atob(r.base64), c => c.charCodeAt(0));
    const url = URL.createObjectURL(new Blob([bytes], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })), a = document.createElement('a');
    a.href = url; a.download = `canh-loi-${new Date().toISOString().slice(0, 16).replace(/[:T]/g, '-')}.xlsx`; a.click(); setTimeout(() => URL.revokeObjectURL(url), 1000);
    toast(`Đã xuất ${rows.length - 1} cảnh lỗi.`);
}
async function taskAction(button) {
    const task = state.tasks.find(t => t.id === button.dataset.id); if (!task) return;
    if (button.dataset.taskAction === 'retry') return retryTask(task);
    if (button.dataset.taskAction === 'edit') return openEdit(task);
    if (button.dataset.taskAction === 'preview') return openMedia(task, Number(button.dataset.index));
    if (button.dataset.taskAction === 'save') { const saved = await saveMedia(task, Number(button.dataset.index)); toast(`Đã lưu: ${saved}`); return; }
    let diagnosis; if (task.jobId) { try { diagnosis = (await api(`/api/studio/jobs/${encodeURIComponent(task.jobId)}`)).job; } catch (e) { diagnosis = { message: e.message }; } }
    $('detail-content').textContent = JSON.stringify({ ...task, backend: diagnosis }, null, 2); $('detail-dialog').showModal();
}
const pendingSaves = new Map();
async function saveMedia(task, index) {
    const media = task.media?.[index];
    if (!media) throw new Error('Không có kết quả để lưu.');
    if (media.savedPath) return media.savedPath;
    const key = `${task.id}:${index}`;
    if (pendingSaves.has(key)) return pendingSaves.get(key);
    const saving = (async () => {
        try {
            const result = await api('/api/save-file', { url: media.downloadUrl || media.url, account: task.account, type: task.endpoint === '/generate-image-pro' ? 'image' : 'video', stt: `${task.id.slice(0, 8)}_${index + 1}`, segment: task.data?.segment, index, total: task.media.length });
            media.savedPath = result.path; delete media.saveError;
            addLog('success', `[SAVE][${task.account}] Đã lưu: ${result.path}`);
            return result.path;
        } catch (error) { media.saveError = error.message; throw error; }
        finally { persist(); renderTasksSoon(); if (state.viewer?.task.id === task.id && state.viewer.index === index) updateViewerSave(); }
    })();
    pendingSaves.set(key, saving);
    try { return await saving; } finally { pendingSaves.delete(key); }
}
function updateViewerSave() {
    if (!state.viewer) return;
    const media = state.viewer.task.media[state.viewer.index];
    $('media-save').textContent = media.savedPath ? '✓ Đã lưu file' : media.saveError ? '↻ Thử lưu lại' : '↓ Lưu file';
    $('media-save-status').textContent = media.savedPath ? `Đã lưu: ${media.savedPath}` : media.saveError ? `Lỗi lưu: ${media.saveError}` : 'Chưa lưu · bấm Lưu file để lưu vào thư mục đã chọn.';
}
function openMedia(task, index) {
    const media = task.media?.[index];
    if (!media) return;
    closeMedia();
    const image = task.endpoint === '/generate-image-pro';
    const viewer = state.viewer = { task, index, image, zoom: 1 };
    $('media-title').textContent = `${image ? 'Ảnh' : 'Video'} ${index + 1} · ${task.account}`;
    $('media-caption').textContent = task.data.prompt;
    $('image-zoom').hidden = !image;
    const element = document.createElement(image ? 'img' : 'video');
    if (image) {
        const canvas = document.createElement('div'); canvas.className = 'viewer-canvas'; canvas.append(element); $('media-stage').append(canvas);
        element.alt = task.data.prompt; element.draggable = false;
        element.onload = () => { if (state.viewer === viewer) setZoom(1); };
    } else { element.controls = true; element.preload = 'metadata'; $('media-stage').append(element); }
    element.onerror = () => { if (state.viewer === viewer) $('media-save-status').textContent = 'Không tải được media. URL có thể đã hết hạn; xem Debug log hoặc lưu file để kiểm tra.'; };
    element.src = mediaUrl(media, task.account);
    $('media-dialog').showModal(); updateViewerSave();
    if (!image) element.play().catch(() => {});
}
function closeMedia() {
    const video = $('media-stage').querySelector('video');
    if (video) { video.pause(); video.removeAttribute('src'); video.load(); }
    $('media-stage').replaceChildren(); $('media-stage').classList.remove('zoomed'); state.viewer = null;
}
function setZoom(value) {
    const viewer = state.viewer, stage = $('media-stage'), img = stage.querySelector('img');
    if (!viewer?.image || !img?.naturalWidth) return;
    viewer.zoom = Math.max(.25, Math.min(8, value));
    const fit = Math.min(stage.clientWidth / img.naturalWidth, stage.clientHeight / img.naturalHeight, 1);
    const width = img.naturalWidth * fit * viewer.zoom, height = img.naturalHeight * fit * viewer.zoom;
    img.style.width = `${width}px`; img.style.height = `${height}px`;
    img.parentElement.style.width = `${Math.max(stage.clientWidth, width)}px`; img.parentElement.style.height = `${Math.max(stage.clientHeight, height)}px`;
    $('zoom-value').textContent = `${Math.round(viewer.zoom * 100)}%`; stage.classList.toggle('zoomed', viewer.zoom > 1);
    if (viewer.zoom === 1) { stage.scrollTop = 0; stage.scrollLeft = 0; }
}
function logLevel(event) { if (event.level === 'error' || event.level === 'warn') return event.level; return /thành công|hoàn thành|succeeded|\bsuccess\b|✅|🎉/iu.test(event.text) ? 'success' : event.level || 'info'; }
function filteredLogs() { return state.logs.filter(e => ($('log-filter').value === 'all' || logLevel(e) === $('log-filter').value) && e.text.toLowerCase().includes($('log-search').value.trim().toLowerCase())); }
let renderLogsThrottled;
function renderLogsSoon() { if (state.view === 'debug') (renderLogsThrottled ||= throttled(() => renderLogsNow(), 200))(); }
function renderLogs() { renderLogsNow(); }
function renderLogsNow() {
    if (state.view !== 'debug') return;
    const rows = filteredLogs(), container = $('logs'), atBottom = container.scrollHeight - container.scrollTop - container.clientHeight < 50;
    $('log-meta').textContent = `${rows.length} / ${state.logs.length} log · ${state.logPaused ? 'Đã tạm dừng' : 'Tự cập nhật mỗi 2 giây'} · Tối đa 5.000 log trong bộ nhớ`;
    container.innerHTML = rows.slice(-1000).map(e => `<div class="log-row ${h(logLevel(e))}"><time>${h(time(e.timestamp))}</time><span>${h(logLevel(e).toUpperCase())}</span><span>${h(e.text)}</span></div>`).join('') || '<div class="empty">Chưa có log phù hợp.</div>';
    if (atBottom) container.scrollTop = container.scrollHeight;
}
async function loadProxy(fill = false) {
    const r = await api('/api/proxies');
    if (fill) { $('proxy-text').value = r.raw || ''; $('auto-rotate').checked = r.status.autoRotateOnError !== false; $('proxy-requests').checked = !!r.status.useProxyForRequests; const b = await api('/api/captcha-browsers'); $('browser-count').value = b.count; }
    $('captcha-status').textContent = r.status.seleniumReady ? `Chrome captcha sẵn sàng · ${r.status.pool?.ready ?? 1} worker hoạt động` : `Chrome captcha: ${r.status.seleniumStatus || 'chưa khởi động'}${r.status.seleniumError ? ' · ' + r.status.seleniumError : ''}`;
    $('proxy-status').textContent = JSON.stringify({ status: r.status, logs: r.logs?.slice(-20) }, null, 2);
    // Worker assignment selects use the exact proxy indexes expected by the original API.
    if (!$('proxy-workers').contains(document.activeElement)) $('proxy-workers').innerHTML = (r.workers || []).map((w, i) => `<div class="worker"><span>Chrome ${Number(w.workerIndex ?? i) + 1}</span><select data-worker="${Number(w.workerIndex ?? i)}">${(r.proxies || []).map((p, index) => `<option value="${index}" ${Number(w.proxyIndex ?? w.assignedIndex) === index ? 'selected' : ''}>${index + 1}. ${h(p.chromeFlag || p.host || p.provider || 'Proxy')}</option>`).join('') || '<option value="0">Trực tiếp · không proxy</option>'}</select><small>${h(w.status || w.state || '')}</small></div>`).join('') || '<p class="hint">Chưa có worker. Mở Chrome captcha để bắt đầu.</p>';
}
async function poll() {
    if (state.pollBusy) return; state.pollBusy = true;
    try {
        await api('/api/health'); $('connection').textContent = '● Backend đang kết nối';
        const tasks = state.tasks.filter(t => t.jobId && active(t)); let changed = false;
        // One request for every running task (was one request per task, 6 at a time).
        const statuses = {};
        for (let i = 0; i < tasks.length; i += 2000) Object.assign(statuses, (await api('/api/generation-jobs/status', { ids: tasks.slice(i, i + 2000).map(t => t.jobId) })).jobs);
        for (const task of tasks) {
            try {
                const r = statuses[task.jobId];
                if (!r) continue;
                if (r.missing) throw Object.assign(new Error('JOB_NOT_FOUND'), { status: 404 });
                if (!active(task)) continue;
                if (r.account && task.account === 'auto') { task.account = r.account; changed = true; }
                if (r.status === 'done') {
                    const result = r.result || {}; if (result.account) task.account = result.account; task.failovers = result.failovers || []; task.explanation = result.explanation || null; for (const f of task.failovers) addLog('warn', `[ACCOUNT POOL]${task.data.segment ? '[Segment ' + task.data.segment + ']' : ''} ${f.account} bị loại (${f.label}) → chuyển cảnh sang tài khoản khác`); task.status = result.success === false ? /STOPPED_BY_USER/.test(result.error) ? 'cancelled' : 'failed' : 'succeeded'; task.error = result.error || ''; task.rawError = result.rawError; task.errorCode = result.errorCode || result.code; task.detail = result.googleResponse; task.finishedAt = Date.now(); task.media = result.media ? Array.isArray(result.media) ? result.media : [result.media] : [];
                    addLog(task.status === 'succeeded' ? 'success' : 'error', `[${task.account}][${task.jobId}] ${labels[task.status]} ${task.errorCode || ''} ${task.error || task.data.prompt} ${task.rawError || ''}`); for (const m of task.media) if (m.saveError) addLog('error', `[SAVE][${task.account}] ${m.saveError}`); changed = true;
                    for (const f of task.failovers) notifyAccount(f.account, f.label);
                    if (task.status === 'failed' && (task.explanation?.category === 'account' || looksLikeLogin(task.error))) notifyAccount(task.account, task.explanation?.category === 'account' ? task.explanation.title : 'Cookie hết hạn / chưa đăng nhập');
                } else if (task.status !== r.status) { task.status = r.status; changed = true; }
            } catch (e) { if (e.status === 404 && active(task)) { task.status = 'failed'; task.error = 'JOB_NOT_FOUND: Backend đã khởi động lại hoặc tác vụ đã hết hạn. Có thể thử lại từ lịch sử.'; task.errorCode = 'JOB_NOT_FOUND'; changed = true; } }
        }
        if (changed) { persist(); renderTasksSoon(); }
        if (!state.logPaused) {
            const r = await api(`/api/studio/events?since=${state.cursor}`);
            if (state.bootId && state.bootId !== r.bootId) { state.cursor = 0; state.bootId = r.bootId; addLog('warn', 'Backend vừa khởi động lại.'); }
            else { state.bootId = r.bootId; state.cursor = r.cursor; state.logs.push(...r.events); state.logs = state.logs.slice(-5000); renderLogsSoon(); }
        }
        await loadPool();
        if (state.view === 'proxy') await loadProxy(false);
    } catch (_) { $('connection').textContent = '● Chưa kết nối backend'; } finally { state.pollBusy = false; }
}
function download(name, text, type = 'application/json') { const url = URL.createObjectURL(new Blob([text], { type })), a = document.createElement('a'); a.href = url; a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(url), 1000); }
document.querySelectorAll('[data-view]').forEach(b => b.onclick = () => switchView(b.dataset.view));
document.querySelectorAll('[data-display]').forEach(b => b.onclick = () => setDisplay(b.dataset.display));
const modeGroup = mode => mode === 'image' ? 'image' : 'video';
document.querySelectorAll('[data-mode]').forEach(b => b.onclick = () => {
    if (modeGroup(state.mode) !== modeGroup(b.dataset.mode)) clearInputs();
    state.mode = b.dataset.mode; updateOptions(true);
});
document.querySelectorAll('[data-close]').forEach(b => b.onclick = () => $(b.dataset.close).close());
$('active-account').onchange = e => chooseAccount(e.target.value);
$('profile-tabs').onclick = e => { const b = e.target.closest('[data-account]'); if (b) chooseAccount(b.dataset.account); };
['image-model', 'video-model'].forEach(id => $(id).onchange = () => updateOptions());
$('images').onchange = previewImages; $('clear-images').onclick = clearImages;
$('image-preview').onclick = event => {
    if (event.target.closest('[data-add-images]')) { $('images').click(); return; }
    const remove = event.target.closest('[data-remove-image]');
    if (remove) { const index = Number(remove.dataset.removeImage); URL.revokeObjectURL(state.previews[index]); state.files.splice(index, 1); state.previews.splice(index, 1); renderUploadImages(); }
};
$('upload-area').ondragover = event => { event.preventDefault(); event.currentTarget.classList.add('dragging'); };
$('upload-area').ondragleave = event => { if (!event.currentTarget.contains(event.relatedTarget)) event.currentTarget.classList.remove('dragging'); };
$('upload-area').ondrop = event => { event.preventDefault(); event.currentTarget.classList.remove('dragging'); try { addImageFiles([...event.dataTransfer.files]); } catch (error) { report(error); } };
$('apply-concurrency').onclick = e => busy(e.currentTarget, saveConcurrency);
$('prompt-file').onchange = e => busy(e.target, async () => { const file = e.target.files[0]; if (!file) return; if (file.size > 12 * 1024 * 1024) throw new Error('File prompt tối đa 12 MB.'); await importPrompts({ file: { name: file.name, base64: await fileBase64(file) } }); });
$('import-sheet-link').onclick = e => busy(e.currentTarget, () => importPrompts({ url: $('sheet-url').value.trim() }));
$('import-sheet').onchange = e => { if (state.imported) selectImportedSheet(state.imported.result, Number(e.target.value)); };
$('prompts').oninput = () => { const hadReferences = !!state.imported?.references; state.imported = null; $('prompt-rule').textContent = 'Mỗi dòng là một tác vụ'; $('import-feedback').textContent = ''; $('import-sheet-label').hidden = true; if (hadReferences) setRefFolderStatus(''); updateOptions(); };
$('choose-ref-folder').onclick = e => busy(e.currentTarget, async () => { const r = await api('/api/studio/reference-folder/choose', { path: $('ref-folder-path').value.trim() }); if (r.canceled) return; $('ref-folder-path').value = r.path; await checkRefFolder(); });
$('check-ref-folder').onclick = e => busy(e.currentTarget, checkRefFolder);
$('run-accounts').onchange = e => { const name = e.target.dataset.runAccount; if (!name) return; const set = new Set(state.runAccounts.filter(n => Object.hasOwn(state.accounts, n))); if (e.target.checked) set.add(name); else set.delete(name); saveRunAccounts(Object.keys(state.accounts).filter(n => set.has(n))); };
$('run-accounts-all').onclick = () => saveRunAccounts(Object.keys(state.accounts));
$('run-accounts-none').onclick = () => saveRunAccounts([]);
$('account-pool').onclick = e => { const b = e.target.closest('[data-release-account]'); if (b) busy(b, async () => { const r = await api('/api/studio/account-pool/release', { account: b.dataset.releaseAccount }); state.pool = r.benched; renderRunAccounts(); }); };
$('export-errors').onclick = e => busy(e.currentTarget, exportErrors);
$('edit-form').onsubmit = e => { e.preventDefault(); const task = editing, prompt = $('edit-prompt').value.trim(); if (!task) return; if (!prompt) { toast('Prompt không được để trống.', true); return; } $('edit-dialog').close(); editing = null; busy($('edit-submit'), async () => { await retryTask(task, prompt); toast(`Đã gửi lại${task.data?.segment ? ' segment ' + task.data.segment : ''} với prompt mới.`); }); };
$('tasks').onchange = e => { const id = e.target.dataset.selectTask; if (id) { if (e.target.checked) state.selected.add(id); else state.selected.delete(id); renderTasks(); } };
$('select-all-results').onchange = e => { for (const t of selectableResults()) { if (e.target.checked) state.selected.add(t.id); else state.selected.delete(t.id); } renderTasks(); };
$('delete-selected').onclick = () => deleteResults(false);
$('delete-all').onclick = () => deleteResults(true);
$('reset-workspace').onclick = e => busy(e.currentTarget, resetWorkspace);
$('generation-form').onsubmit = generate; $('profile-form').onsubmit = saveProfile; $('add-profile').onclick = () => openProfile();
['tier-filter', 'profile-search'].forEach(id => $(id).addEventListener('input', renderProfiles));
['task-filter', 'task-search', 'error-filter', 'error-search'].forEach(id => $(id).addEventListener('input', renderTasks));
['log-filter', 'log-search'].forEach(id => $(id).addEventListener('input', renderLogs));
$('profiles').onclick = e => { const b = e.target.closest('[data-profile-action]'); if (b) busy(b, () => profileAction(b.dataset.profileAction, b.dataset.name)); };
$('profiles').onchange = e => { if (e.target.dataset.lock) busy(e.target, async () => { await api('/api/profiles/credit-lock', { account: e.target.dataset.lock, locked: e.target.checked }); await loadProfiles(); }); };
['tasks', 'errors'].forEach(id => $(id).onclick = e => { const b = e.target.closest('[data-task-action]'); if (b) busy(b, () => taskAction(b)); });
$('refresh-credits').onclick = e => busy(e.currentTarget, async () => { if (!state.account) throw new Error('Chọn tài khoản trước.'); await profileAction('credit', state.account); });
$('check-all').onclick = e => busy(e.currentTarget, async () => { const r = await api('/api/profiles/check-all-credits', { tier: $('tier-filter').value === 'all' ? undefined : $('tier-filter').value }); await loadProfiles(); toast(`Đã kiểm tra ${r.summary.total} tài khoản · ${r.summary.withCredit} có credit · ${r.summary.expired} hết phiên · ${r.summary.errors} lỗi`); for (const p of r.accounts) if (p.error) addLog('error', `[${p.name}] ${p.error}`); });
$('sync-all').onclick = e => busy(e.currentTarget, async () => { const names = Object.keys(state.accounts).filter(n => $('tier-filter').value === 'all' || state.accounts[n].type === $('tier-filter').value); let success = 0; for (const name of names) { try { await profileAction('sync', name); success++; } catch (error) { addLog('error', `[${name}] Đồng bộ cookie: ${error.message}`); } } toast(`Đồng bộ: ${success}/${names.length} thành công. Xem Debug log để tra cứu lỗi.`, success !== names.length); });
$('retry-all').onclick = e => busy(e.currentTarget, async () => { const tasks = [...errorTasks()]; for (const t of tasks) { try { await retryTask(t); } catch (error) { report(error); } } });
$('pause-run').onclick = e => busy(e.currentTarget, togglePause);
$('stop').onclick = e => busy(e.currentTarget, async () => { state.stopping = true; state.revision++; await api('/api/stop', {}); setPaused(false); state.tasks.filter(active).forEach(t => { t.status = 'cancelled'; t.error = 'STOPPED_BY_USER'; }); persist(); renderTasks(); addLog('warn', 'Đã dừng toàn bộ tác vụ.'); toast('Đã dừng tác vụ.'); });
$('choose-output').onclick = e => busy(e.currentTarget, async () => { const r = await api('/api/choose-folder', {}); if (r.path) $('output-path').textContent = r.path; });
$('save-mode').onchange = e => busy(e.target, async () => { const previous = state.saveMode; try { await api('/api/save-settings', { download_mode: e.target.value }); state.saveMode = e.target.value; } catch (error) { e.target.value = previous; throw error; } });
$('media-dialog').addEventListener('close', () => { if (document.fullscreenElement === $('media-dialog')) document.exitFullscreen().catch(() => {}); closeMedia(); });
let mediaPointerStartedOutside = false;
function outsideMedia(event) { const r = $('media-dialog').getBoundingClientRect(); return event.clientX < r.left || event.clientX > r.right || event.clientY < r.top || event.clientY > r.bottom; }
$('media-dialog').addEventListener('pointerdown', event => { mediaPointerStartedOutside = event.target === $('media-dialog') && outsideMedia(event); });
$('media-dialog').addEventListener('click', event => { if (mediaPointerStartedOutside && event.target === $('media-dialog') && outsideMedia(event)) $('media-dialog').close(); mediaPointerStartedOutside = false; });
$('zoom-in').onclick = () => setZoom((state.viewer?.zoom || 1) * 1.25);
$('zoom-out').onclick = () => setZoom((state.viewer?.zoom || 1) / 1.25);
$('zoom-fit').onclick = () => setZoom(1);
$('media-stage').addEventListener('wheel', event => { if (state.viewer?.image) { event.preventDefault(); setZoom(state.viewer.zoom * (event.deltaY < 0 ? 1.15 : 1 / 1.15)); } }, { passive: false });
let viewerDrag;
$('media-stage').onpointerdown = event => { if (state.viewer?.image && state.viewer.zoom > 1 && event.button === 0) { viewerDrag = { x: event.clientX, y: event.clientY, left: event.currentTarget.scrollLeft, top: event.currentTarget.scrollTop }; event.currentTarget.setPointerCapture(event.pointerId); event.preventDefault(); } };
$('media-stage').onpointermove = event => { if (viewerDrag) { event.currentTarget.scrollLeft = viewerDrag.left - event.clientX + viewerDrag.x; event.currentTarget.scrollTop = viewerDrag.top - event.clientY + viewerDrag.y; } };
$('media-stage').onpointerup = $('media-stage').onpointercancel = () => { viewerDrag = null; };
new ResizeObserver(() => { if (state.viewer?.image) setZoom(state.viewer.zoom); }).observe($('media-stage'));
$('media-save').onclick = e => busy(e.currentTarget, async () => { if (state.viewer) { const path = await saveMedia(state.viewer.task, state.viewer.index); toast(`Đã lưu: ${path}`); } });
$('media-fullscreen').onclick = e => busy(e.currentTarget, async () => { if (document.fullscreenElement) await document.exitFullscreen(); else await $('media-dialog').requestFullscreen(); });
$('export-jobs').onclick = () => download(`banana-studio-history-${Date.now()}.json`, JSON.stringify(state.tasks, null, 2));
$('pause-log').onclick = () => { state.logPaused = !state.logPaused; $('pause-log').textContent = state.logPaused ? 'Tiếp tục cập nhật' : 'Tạm dừng cập nhật'; renderLogs(); };
$('export-log').onclick = () => download(`banana-studio-debug-${Date.now()}.txt`, filteredLogs().map(e => `${e.timestamp} [${logLevel(e)}] ${e.text}`).join('\n'), 'text/plain;charset=utf-8');
$('refresh-proxy').onclick = e => busy(e.currentTarget, () => loadProxy(true));
$('proxy-form').onsubmit = e => { e.preventDefault(); busy(e.submitter, async () => { const r = await api('/api/proxies', { text: $('proxy-text').value, autoRotateOnError: $('auto-rotate').checked, useProxyForRequests: $('proxy-requests').checked }); $('proxy-feedback').textContent = `Đã lưu ${r.count} proxy.`; await loadProxy(false); }); };
$('captcha-config').onsubmit = e => { e.preventDefault(); busy(e.submitter, async () => { await api('/api/captcha-browsers', { count: Number($('browser-count').value) }); toast('Đã lưu cấu hình Chrome captcha.'); await loadProxy(false); }); };
$('headless').onchange = e => busy(e.target, () => api('/api/save-settings', { chrome_headless: e.target.checked }));
$('proxy-workers').onchange = e => { if (e.target.dataset.worker !== undefined) busy(e.target, async () => { await api('/api/proxies/worker-set', { workerIndex: Number(e.target.dataset.worker), proxyIndex: Number(e.target.value) }); toast('Đã áp dụng proxy cho worker.'); }); };
for (const [id, url] of [['browser-start', '/api/browser/start'], ['browser-restart', '/api/browser/restart'], ['test-proxies', '/api/proxies/test-all'], ['rotate-proxy', '/api/proxies/rotate']]) $(id).onclick = e => busy(e.currentTarget, async () => { const r = await api(url, {}); $(id.startsWith('browser') ? 'captcha-feedback' : 'proxy-feedback').textContent = JSON.stringify(r, null, 2); await loadProxy(false); });
$('get-captcha').onclick = e => busy(e.currentTarget, async () => { $('captcha-token').value = ''; const r = await api(`/get-token?action=${encodeURIComponent($('captcha-action').value)}`); $('captcha-token').value = r.token || ''; $('captcha-feedback').textContent = r.token ? `Lấy captcha thành công lúc ${time(Date.now())}.` : 'Dịch vụ không trả token.'; });
async function init() {
    for (const t of state.tasks) if (active(t) && !t.jobId) { t.status = 'failed'; t.error = 'SUBMISSION_INTERRUPTED: Đóng ứng dụng trong lúc gửi. Kiểm tra Debug log trước khi thử lại.'; }
    try { $('ref-folder-path').value = localStorage.getItem('studio.refFolder') || ''; } catch (_) {}
    persist(); setDisplay(state.display); renderUploadImages();
    try { await loadConcurrency(); await loadProfiles(); const settings = await api('/api/get-settings'); $('headless').checked = !!settings.chrome_headless; state.saveMode = settings.download_mode === 'auto' ? 'auto' : 'manual'; $('save-mode').value = state.saveMode; if (settings.save_path) $('output-path').textContent = settings.save_path; } catch (e) { report(e); }
    await poll(); setInterval(poll, 1000); setInterval(() => loadProfiles().catch(() => {}), 20000);
}
init();
