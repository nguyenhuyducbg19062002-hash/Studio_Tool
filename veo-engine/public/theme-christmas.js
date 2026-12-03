// Vidora Studio · Theme Giáng sinh
// Bật / tắt bằng nút 🎄 trên header; lựa chọn được nhớ trong trình duyệt.
// Chỉnh hiệu ứng tuyết ở SNOW bên dưới. Không ảnh hưởng logic của app.
(function () {
    'use strict';
    const SNOW = {
        enabled: true,     // false để tắt tuyết, vẫn giữ màu Noel
        flakes: 70,        // số bông tuyết
        minSize: 1,        // bán kính nhỏ nhất (px)
        maxSize: 3.2,      // bán kính lớn nhất (px)
        speed: 0.6,        // tốc độ rơi
        wind: 0.25,        // gió ngang
        color: '255, 255, 255'
    };
    // Cảnh nền giống ảnh mẫu: cây sương trắng ở hai góc dưới, cắm trên bờ tuyết.
    // Mỗi cây: vị trí (left / right, px), cao (height, px), seed đổi dáng cành.
    const SCENE = {
        enabled: true,
        trees: [
            { left: -18, height: 330, seed: 3 },
            { left: 92, height: 270, seed: 11 },
            { right: 40, height: 310, seed: 7 },
            { right: 150, height: 210, seed: 19 }
        ],
        treeColor: '#ffffff',
        snowColor: '#fffaf7',
        driftHeight: 110   // cao bờ tuyết ở đáy (px)
    };
    // Trang trí emoji. Đổi emoji, vị trí (left/right/bottom/top, px) hoặc cỡ chữ (size, px);
    // xóa một dòng để bỏ món đó. anim: sway (đung đưa), bob (nhún), twinkle (lấp lánh).
    // back: true = nằm ở lớp nền (sau các khung, trên bờ tuyết) nên không bao giờ che ô nhập liệu.
    const DECOR = {
        enabled: true,
        items: [
            { emoji: '⛄', right: 560, bottom: 34, size: 44, anim: 'bob', back: true },   // người tuyết + quà trên bờ tuyết
            { emoji: '🎁', right: 520, bottom: 30, size: 28, anim: 'bob', delay: .6, back: true },
            { emoji: '🎁', right: 490, bottom: 34, size: 22, anim: 'bob', delay: 1.1, back: true },
            { emoji: '🦌', right: 300, bottom: 30, size: 48, anim: 'bob', back: true },     // tuần lộc + xe trượt
            { emoji: '🛷', right: 356, bottom: 26, size: 34, anim: 'bob', delay: .4, back: true },
            { emoji: '⭐', right: 30, top: 8, size: 18, anim: 'twinkle' },
            { emoji: '✨', right: 70, top: 22, size: 13, anim: 'twinkle', delay: .8 },
            { emoji: '🔔', left: 196, top: 18, size: 18, anim: 'sway', delay: .3 }
        ],
        // Xe tuần lộc bay ngang trên cùng ('' để tắt). Hình được lật gương để bay sang phải,
        // nên chuỗi viết ngược: món đầu tiên sẽ ở đầu đoàn (bên phải).
        sleigh: '🦌🦌🦌🛷🎅',
        sleighEverySeconds: 45
    };
    const KEY = 'studio.theme';
    const root = document.documentElement;
    const read = () => { try { return localStorage.getItem(KEY); } catch (_) { return null; } };
    const write = value => { try { localStorage.setItem(KEY, value); } catch (_) {} };
    const reducedMotion = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;

    // Mặc định bật theme cho tới khi người dùng tắt.
    const isOn = () => read() !== 'default';
    if (isOn()) root.classList.add('theme-christmas');

    let canvas = null, frame = 0, flakes = [];
    // Tuyết chỉ là chấm tròn mờ: vẽ ở DPR tối đa 1 và ~30 khung/giây là đủ mượt, đỡ tải GPU (tránh nháy).
    const dprOf = () => Math.min(devicePixelRatio || 1, 1);
    const FRAME_MS = 1000 / 30;
    let lastFrame = 0;
    function resize() { if (canvas) { canvas.width = Math.round(innerWidth * dprOf()); canvas.height = Math.round(innerHeight * dprOf()); } }
    function makeFlake(randomY) {
        return {
            x: Math.random() * innerWidth,
            y: randomY ? Math.random() * innerHeight : -10,
            r: SNOW.minSize + Math.random() * (SNOW.maxSize - SNOW.minSize),
            vy: SNOW.speed * (0.5 + Math.random()),
            phase: Math.random() * Math.PI * 2,
            alpha: 0.35 + Math.random() * 0.55
        };
    }
    function draw(now = 0) {
        frame = requestAnimationFrame(draw);
        if (now - lastFrame < FRAME_MS) return;
        lastFrame = now;
        const ctx = canvas.getContext('2d'), dpr = dprOf();
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
        ctx.clearRect(0, 0, innerWidth, innerHeight);
        for (const f of flakes) {
            f.phase += 0.01;
            f.y += f.vy;
            f.x += SNOW.wind * f.vy + Math.sin(f.phase) * 0.3;
            if (f.y > innerHeight + 10 || f.x > innerWidth + 10 || f.x < -10) Object.assign(f, makeFlake(false));
            ctx.beginPath();
            ctx.arc(f.x, f.y, f.r, 0, Math.PI * 2);
            ctx.fillStyle = `rgba(${SNOW.color}, ${f.alpha})`;
            ctx.fill();
        }
    }
    function startSnow() {
        if (!SNOW.enabled || reducedMotion || canvas) return;
        canvas = document.createElement('canvas');
        canvas.id = 'xmas-snow';
        canvas.setAttribute('aria-hidden', 'true');
        document.body.append(canvas);
        flakes = Array.from({ length: SNOW.flakes }, () => makeFlake(true));
        resize();
        frame = requestAnimationFrame(draw);
    }
    function stopSnow() { cancelAnimationFrame(frame); frame = 0; canvas?.remove(); canvas = null; }

    // ---- Cảnh nền: cây sương trắng (SVG) + bờ tuyết ----
    const SVG = 'http://www.w3.org/2000/svg';
    function seeded(seed) { let s = seed * 9301 + 49297; return () => ((s = (s * 9301 + 49297) % 233280) / 233280); }
    // A frosted bare tree: trunk, branches angled upward on both sides, short twigs on each branch.
    function frostTree(height, seed) {
        const rand = seeded(seed), W = Math.round(height * 0.62), H = height, cx = W / 2, lines = [];
        const line = (x1, y1, x2, y2, w) => lines.push(`<path d="M${x1.toFixed(1)} ${y1.toFixed(1)}L${x2.toFixed(1)} ${y2.toFixed(1)}" stroke-width="${w}"/>`);
        line(cx, H, cx + (rand() - .5) * 4, H * 0.04, 3.2);
        const levels = 15;
        for (let i = 0; i < levels; i++) {
            const t = (i + 1) / (levels + 1), y = H * (0.08 + t * 0.84);
            for (const side of [-1, 1]) {
                if (rand() < 0.12) continue;
                const len = W * 0.46 * Math.pow(t, 0.85) * (0.75 + rand() * 0.35), angle = (48 + rand() * 18) * Math.PI / 180;
                const x2 = cx + side * Math.sin(angle) * len, y2 = y - Math.cos(angle) * len;
                line(cx, y, x2, y2, 1.9);
                const twigs = 2 + Math.floor(rand() * 3);
                for (let k = 1; k <= twigs; k++) {
                    const f = k / (twigs + 1), bx = cx + (x2 - cx) * f, by = y + (y2 - y) * f, tl = len * (0.22 + rand() * 0.18) * (1 - f * 0.5), ta = angle * 0.45;
                    line(bx, by, bx + side * Math.sin(ta) * tl, by - Math.cos(ta) * tl, 1.1);
                }
            }
        }
        const svg = document.createElementNS(SVG, 'svg');
        svg.setAttribute('class', 'tree'); svg.setAttribute('viewBox', `0 0 ${W} ${H}`); svg.setAttribute('width', W); svg.setAttribute('height', H);
        svg.innerHTML = `<g fill="none" stroke="${SCENE.treeColor}" stroke-linecap="round" opacity=".95">${lines.join('')}</g>`;
        return svg;
    }
    function snowDrift() {
        const svg = document.createElementNS(SVG, 'svg');
        svg.setAttribute('class', 'drift'); svg.setAttribute('viewBox', '0 0 1440 110'); svg.setAttribute('preserveAspectRatio', 'none');
        svg.style.height = `${SCENE.driftHeight}px`;
        svg.innerHTML = `<defs><linearGradient id="xmas-snow-fill" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${SCENE.snowColor}"/><stop offset="1" stop-color="#f1e4e2"/></linearGradient></defs>`
            + `<path fill="#ffffffa6" d="M0 52C110 34 210 30 330 46S560 78 700 60 960 24 1110 40 1340 66 1440 48V110H0Z"/>`
            + `<path fill="url(#xmas-snow-fill)" d="M0 70C140 46 250 52 380 66S620 96 790 76 1050 44 1210 60 1380 84 1440 70V110H0Z"/>`;
        return svg;
    }
    let scene = null;
    function startScene() {
        if (!SCENE.enabled || scene) return;
        scene = document.createElement('div');
        scene.id = 'xmas-scene'; scene.setAttribute('aria-hidden', 'true');
        for (const tree of SCENE.trees) {
            const svg = frostTree(tree.height, tree.seed);
            svg.style.bottom = `${Math.round(SCENE.driftHeight * 0.38)}px`;
            if (tree.left !== undefined) svg.style.left = `${tree.left}px`; else svg.style.right = `${tree.right}px`;
            scene.append(svg);
        }
        scene.append(snowDrift());
        document.body.prepend(scene);
    }
    function stopScene() { scene?.remove(); scene = null; }

    let decor = null, sleighTimer = 0;
    function startDecor() {
        if (!DECOR.enabled || decor) return;
        decor = document.createElement('div');
        decor.id = 'xmas-decor';
        decor.setAttribute('aria-hidden', 'true');
        for (const item of DECOR.items) {
            const el = document.createElement('span');
            el.className = `xmas-item${reducedMotion ? '' : ` xmas-${item.anim || 'bob'}`}`;
            el.textContent = item.emoji;
            el.style.fontSize = `${item.size || 24}px`;
            for (const side of ['left', 'right', 'top', 'bottom']) if (item[side] !== undefined) el.style[side] = `${item[side]}px`;
            if (item.delay) el.style.animationDelay = `${item.delay}s`;
            (item.back && scene ? scene : decor).append(el);
        }
        if (DECOR.sleigh && !reducedMotion) {
            const sleigh = document.createElement('span');
            sleigh.className = 'xmas-sleigh';
            sleigh.textContent = DECOR.sleigh;
            decor.append(sleigh);
            const fly = () => { sleigh.classList.remove('flying'); void sleigh.offsetWidth; sleigh.classList.add('flying'); };
            setTimeout(fly, 3000);
            sleighTimer = setInterval(() => { if (!document.hidden) fly(); }, DECOR.sleighEverySeconds * 1000);
        }
        document.body.append(decor);
    }
    function stopDecor() { clearInterval(sleighTimer); sleighTimer = 0; decor?.remove(); decor = null; scene?.querySelectorAll('.xmas-item').forEach(el => el.remove()); }
    addEventListener('resize', resize);
    // Dừng vẽ khi cửa sổ bị ẩn để không tốn CPU lúc đang chạy tác vụ.
    document.addEventListener('visibilitychange', () => {
        if (!canvas) return;
        if (document.hidden) { cancelAnimationFrame(frame); frame = 0; }
        else if (!frame) frame = requestAnimationFrame(draw);
    });

    function apply(on) {
        root.classList.toggle('theme-christmas', on);
        write(on ? 'christmas' : 'default');
        if (on) { startScene(); startSnow(); startDecor(); } else { stopScene(); stopSnow(); stopDecor(); }
        if (button) { button.textContent = on ? '🎄' : '☾'; button.title = on ? 'Tắt giao diện Giáng sinh' : 'Bật giao diện Giáng sinh'; button.setAttribute('aria-pressed', String(on)); }
    }
    let button = null;
    document.addEventListener('DOMContentLoaded', () => {
        button = document.createElement('button');
        button.type = 'button';
        button.className = 'xmas-toggle';
        button.onclick = () => apply(!root.classList.contains('theme-christmas'));
        document.querySelector('.header-account .actions')?.append(button);
        apply(isOn());
    });
})();
