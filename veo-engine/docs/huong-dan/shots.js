// Screenshots for the user guide. App data in a temp VIDORA_HOME (fake accounts, no real cookie),
// project = temp copy of IDEA 21 (real project is only read).
const fs = require('fs'), path = require('path'), os = require('os');
const [src, app, out] = process.argv.slice(2);
fs.mkdirSync(out, { recursive: true });
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'vidora-guide-'));
process.env.VIDORA_HOME = path.join(tmp, 'home');
const dir = path.join(tmp, 'KET QUA - IDEA 21'); fs.mkdirSync(dir);
for (const n of fs.readdirSync(src)) { if (n === 'Videos') { fs.mkdirSync(path.join(dir, n)); continue; } fs.cpSync(path.join(src, n), path.join(dir, n), { recursive: true }); }
const vids = fs.readdirSync(path.join(src, 'Videos')).filter(v => /^\d+\.mp4$/.test(v)).slice(0, 150);
for (const v of vids) fs.writeFileSync(path.join(dir, 'Videos', v), 'x');
// two pending copies for DANIEL so the "replacement" card shows; drop one reference so a scene is missing an image
{ const refDir = path.join(dir, 'Ảnh tham chiếu'), pend = path.join(dir, 'Ảnh chờ duyệt'); fs.mkdirSync(pend, { recursive: true });
  const t = Date.now() / 1000; for (const n of ['CHAR-DANIEL-1.jpg', 'CHAR-DANIEL-1_(1).jpg']) { fs.copyFileSync(path.join(refDir, 'CHAR-DANIEL-1.jpg'), path.join(pend, n)); fs.utimesSync(path.join(pend, n), t, t); }
  fs.rmSync(path.join(refDir, 'LOC-18.jpg'), { force: true }); }
process.chdir(app);
const { app: server } = require(path.join(app, 'server'));
const listener = server.listen(0, '127.0.0.1');
const wait = ms => new Promise(r => setTimeout(r, ms));
listener.once('listening', async () => {
  const { chromium } = require(path.join(app, 'node_modules', 'playwright-core'));
  const browser = await chromium.launch({ executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe', headless: true });
  const page = await browser.newPage({ viewport: { width: 1440, height: 960 }, deviceScaleFactor: 1.5 });
  page.on('pageerror', e => console.log('PAGEERR', e.message));
  const shot = async (name, el) => { const opts = { path: path.join(out, name + '.jpg'), type: 'jpeg', quality: 82 }; if (el) await (await page.$(el)).screenshot(opts); else await page.screenshot(opts); console.log('shot', name); };
  const step = async (name, fn) => { try { await fn(); } catch (e) { console.log('FAIL', name, e.message.split('\n')[0]); } };
  await page.goto(`http://127.0.0.1:${listener.address().port}`);
  await page.evaluate(() => { localStorage.clear(); localStorage.setItem('vidora-theme', 'default'); });
  await page.reload(); await wait(1500);

  await step('create', async () => { await shot('01-create'); });
  await page.addStyleTag({ content: '#xmas-scene,#xmas-decor,#toast{display:none!important}' });
  const clean = () => page.addStyleTag({ content: '#xmas-scene,#xmas-decor,#toast{display:none!important}' });
  await step('profiles-empty', async () => { await page.click('[data-view=profiles]'); await wait(600); await shot('02-profiles-empty'); });
  await step('profile-dialog', async () => {
    for (const [name, tier, email] of [['studio01', 'ultra', 'studio01@example.com'], ['studio02', 'pro', 'studio02@example.com']]) {
      await page.click('#add-profile'); await wait(300);
      await page.fill('#profile-name', name); await page.selectOption('#profile-tier', tier); await page.fill('#profile-email', email);
      if (name === 'studio01') await shot('03-profile-dialog', '#profile-dialog');
      await page.click('#profile-form button[type=submit]'); await wait(1200);
      await page.keyboard.press('Escape').catch(() => {});
    }
    await page.click('[data-view=profiles]'); await wait(800); await shot('04-profiles');
  });
  await step('proxy', async () => { await page.click('[data-view=proxy]'); await wait(800); await shot('05-proxy'); });
  await step('create2', async () => { await page.click('[data-view=create]'); await wait(800);
    await page.click('[data-mode=video]'); await wait(500);
    await page.fill('#prompts', 'A woman in a red coat walks through falling snow in a quiet street, cinematic, 16:9');
    await page.$eval('#run-accounts-box', el => { el.open = true; el.scrollIntoView({ block: 'center' }); }); await wait(600);
    await page.$$eval('#run-accounts input[type=checkbox]', els => els.forEach(e => { if (!e.checked) e.click(); })); await wait(400);
    await shot('06-create-accounts'); });
  await step('claude', async () => { await page.click('#nav-claude'); await wait(1500); await shot('07-claude', '#claude-dialog'); await page.keyboard.press('Escape'); });
  await page.route('**/api/project/scenes', async route => {
    const res = await route.fetch(); const body = await res.json();
    if (body.scenes) { const now = body.now || Date.now(); let n = 0;
      for (const sc of body.scenes) { if (sc.status === 'ready' && n < 3) { const st = [['render', 212, 14], ['upload', 25, 0], ['submit', 61, 0]][n];
        sc.status = 'running'; sc.progress = { startedAt: now - st[1] * 1000, beat: now - 4000, account: n % 2 ? 'pro_studio02' : 'ultra_studio01', stage: st[0], stageAt: now - 20000, uploaded: 3, uploadTotal: 7, renderAt: now - 150000, polls: st[2], retries: 0 }; n++; } }
      if (body.counts) { body.counts.running = (body.counts.running || 0) + n; body.counts.ready = Math.max(0, (body.counts.ready || 0) - n); }
      body.typicalSeconds = body.typicalSeconds || 300; }
    await route.fulfill({ response: res, json: body });
  });
  await step('project-empty', async () => { await page.click('[data-view=project]'); await wait(800); await shot('10-project-empty'); });
  await step('project-open', async () => {
    await page.fill('#project-empty-input', dir); await page.press('#project-empty-input', 'Enter');
    await page.waitForSelector('.clip-row', { timeout: 60000 }); await wait(1500);
    await shot('11-project-top');
    await page.click('#project-paths-toggle').catch(() => {}); await wait(600); await shot('12-project-paths'); await page.click('#project-paths-toggle').catch(() => {}); await wait(300);
  });
  await step('clips', async () => {
    await page.click('#ov-toggle').catch(() => {}); await wait(500);
    await shot('13-clips');
    await page.selectOption('#clip-filter', 'running').catch(() => {}); await wait(800); await shot('13b-clips-running');
    await page.selectOption('#clip-filter', 'error').catch(() => {}); await wait(800); await shot('13c-clips-error');
    await page.selectOption('#clip-filter', 'all'); await wait(500);
    await page.selectOption('#clip-filter', 'missing'); await wait(600); await shot('14-clips-missing');
    await page.selectOption('#clip-filter', 'review'); await wait(600); await shot('15-clips-review');
    await page.selectOption('#clip-filter', 'all'); await wait(600);
  });
  await step('prompt-dialog', async () => {
    const btn = await page.$('[data-scene-prompt="005"]');
    if (btn) { await btn.click(); await wait(800); await shot('16-prompt-dialog', '#project-prompt-dialog'); await page.keyboard.press('Escape'); await wait(300); } else console.log('no prompt button');
  });
  await step('refs', async () => {
    await page.click('[data-ptab=refs]'); await wait(1500); await page.selectOption('#ref-filter', 'ready'); await wait(1200); await shot('17-refs'); await page.selectOption('#ref-filter', 'all'); await wait(600);
    await page.selectOption('#ref-filter', 'missing'); await wait(800); await shot('18-refs-missing');
    await page.selectOption('#ref-filter', 'pending'); await wait(1200); await wait(800); await shot('19-refs-replacing');
    await page.selectOption('#ref-filter', 'all'); await wait(500);
  });
  await step('analysis', async () => { await page.click('[data-ptab=analysis]'); await wait(1200); await shot('20-analysis');
    await page.$eval('.book-item', el => el.scrollIntoView({ block: 'start' })).catch(e => console.log('noitem', e.message)); await wait(600); await shot('20b-analysis-items'); });
  await step('errors', async () => { await page.click('[data-view=errors]'); await wait(600); await shot('21-errors'); });
  await step('debug', async () => { await page.click('[data-view=debug]'); await wait(800); await shot('22-debug'); });
  await browser.close(); listener.closeAllConnections(); listener.close();
  try { require(path.join(app, 'projectScenes')).unwatchAll(); } catch (_) {}
  fs.rmSync(tmp, { recursive: true, force: true });
  process.exit(0);
});
