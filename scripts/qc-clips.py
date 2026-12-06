# -*- coding: utf-8 -*-
"""
QC clip tự động sau render (không tốn API). Kế hoạch giảm lỗi 06/12/2026 — Đợt C.

Dùng:  python qc-clips.py "<thư mục giao>" [--clips 1-30] [--video-dir phim] [--model small]
  <thư mục giao> có FINAL_VIDEO_PROMPTS.txt và thư mục video (mặc định "phim", tên 001.mp4 …).
Ra:    <thư mục giao>/Tài liệu phụ/QC/QC-CLIP.md, QC-CLIP.csv, khung/<n>.jpg (12 khung mỗi clip để soát bằng mắt)

Mỗi lỗi có NGUỒN:
  PROMPT  prompt đã sai từ đầu (vd câu thoại không đủ giờ theo nhịp thật 2,5 từ/s)  → sửa ở Script-Studio-2
  RENDER  prompt đúng nhưng model làm sai (cụt, lặp, bịa thoại, viền đen, chèn cut) → render lại
  CHẠY    clip thiếu / hỏng file / sai thời lượng                                  → Studio Tool
Lỗi hình (sai mặt, sai người, nẹp sai tay…) soát bằng mắt trên ảnh khung; ghi vào cột 'mat' sau.
"""
import argparse, csv, difflib, json, os, re, subprocess, sys

sys.stdout.reconfigure(encoding='utf-8')

WPS, PAUSE, LEAD, SPILL_OK = 2.5, 0.25, 0.5, 1.0
HALLU = re.compile(r"thank you for watching|subscribe|thanks for watching", re.I)


def run(cmd):
    return subprocess.run(cmd, capture_output=True, text=True, encoding='utf-8', errors='replace')


def parse_prompts(path):
    txt = open(path, encoding='utf-8').read()
    parts = re.split(r'(?m)^(\d+)\. (?=GENERATION GOAL)', txt)
    out = {}
    for i in range(1, len(parts), 2):
        n, body = int(parts[i]), parts[i + 1]
        dur = re.search(r'Requested duration: (\d+(?:\.\d+)?) seconds', body)
        shots = [(float(a), float(b)) for a, b in re.findall(r'\[(\d+(?:\.\d+)?)-(\d+(?:\.\d+)?)s\]', body)]
        # thoại: "- Name, chỉ dẫn: "câu"" trong khối Dialogue (bản một dòng: tách theo mốc thời gian)
        blocks = re.split(r'\[(\d+(?:\.\d+)?)-(\d+(?:\.\d+)?)s\]', body)
        lines = []
        for k in range(1, len(blocks), 3):
            a, b, chunk = float(blocks[k]), float(blocks[k + 1]), blocks[k + 2]
            chunk = chunk.split('[final hold]')[0]
            if 'Dialogue:' not in chunk:
                continue
            d = chunk.split('Dialogue:', 1)[1]
            for m in re.finditer(r'-\s*([^,:"\n]{1,40}?)(?:,([^"\n]*?))?:\s*"([^"]+)"', d):
                lines.append({'who': m.group(1).strip(), 'dir': (m.group(2) or '').strip(), 'text': m.group(3).strip(), 'a': a, 'b': b})
        out[n] = {'duration': float(dur.group(1)) if dur else None, 'shots': shots, 'lines': lines,
                  'silent': 'No one speaks in this clip' in body or 'Nobody in the picture speaks' in body}
    return out


def words(s):
    return re.findall(r"[a-z0-9']+", s.lower().replace('’', "'"))


def need_seconds(text, direction):
    w = len(words(text))
    br = len(re.findall(r"\.{3}|…|—|–|--|[.?!;:](?=\s+\S)", text.strip()))
    t = w / WPS + br * PAUSE + LEAD
    if re.search(r'drawn|trail|pause|halting|hesitan|slow|catch|crack|break|chok|sob|whisper|measured|deliberate|linger', direction, re.I):
        t *= 1.1
    return t


def probe(path):
    r = run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', path])
    try:
        return float(r.stdout.strip())
    except ValueError:
        return None


def letterbox(path, dur):
    """Viền đen trên/dưới ở bất kỳ đoạn nào: cropdetect cho chiều cao nhỏ hơn khung rõ rệt."""
    r = run(['ffmpeg', '-hide_banner', '-i', path, '-vf', 'fps=4,cropdetect=24:2:0', '-f', 'null', '-'])
    hs = [int(h) for h in re.findall(r'crop=\d+:(\d+):', r.stderr)]
    r2 = run(['ffprobe', '-v', 'error', '-select_streams', 'v:0', '-show_entries', 'stream=height', '-of', 'csv=p=0', path])
    try:
        full = int(r2.stdout.strip())
    except ValueError:
        return []
    bad = [i / 4 for i, h in enumerate(hs) if h < full * 0.9]
    return bad


def cuts(path):
    r = run(['ffmpeg', '-hide_banner', '-i', path, '-vf', "select='gt(scene,0.38)',showinfo", '-f', 'null', '-'])
    return [round(float(t), 1) for t in re.findall(r'pts_time:(\d+(?:\.\d+)?)', r.stderr)]


def frames(path, dur, out):
    if os.path.exists(out):
        return
    n = 12
    fps = n / max(dur or 15, 1)
    run(['ffmpeg', '-y', '-loglevel', 'error', '-i', path, '-vf', f'fps={fps:.4f},scale=320:-1,tile=4x3', '-frames:v', '1', out])


_model = None


def transcribe(path, model_name):
    global _model
    if _model is None:
        from faster_whisper import WhisperModel
        _model = WhisperModel(model_name, device='cpu', compute_type='int8')
    import numpy as np  # audio qua ffmpeg (gói av trên máy lệch phiên bản với faster-whisper)
    raw = subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', path, '-f', 's16le', '-ac', '1', '-ar', '16000', '-'], capture_output=True).stdout
    audio = np.frombuffer(raw, np.int16).astype(np.float32) / 32768.0
    if not len(audio):
        return []
    segs, _ = _model.transcribe(audio, language='en', vad_filter=True, word_timestamps=True)
    ws = []
    for s in segs:
        if HALLU.search(s.text):
            continue
        for w in (s.words or []):
            ws.extend((x, w.start, w.end) for x in words(w.word))
    return ws


def check_dialogue(p, heard):
    issues = []
    exp = [w for l in p['lines'] for w in words(l['text'])]
    got = [w for w, _, _ in heard]
    if not exp:
        if len(got) >= 2:
            issues.append(('F', 'RENDER', f'clip không thoại nhưng nghe có lời: "{" ".join(got[:12])}"'))
        return issues
    sm = difflib.SequenceMatcher(a=exp, b=got, autojunk=False)
    matched = sum(b.size for b in sm.get_matching_blocks())
    cover = matched / len(exp)
    extra = len(got) - matched
    if cover < 0.7:
        issues.append(('F', 'RENDER', f'thiếu thoại: nghe khớp {cover:.0%} số chữ ({matched}/{len(exp)})'))
    if extra > max(4, 0.3 * len(exp)):
        issues.append(('F', 'RENDER', f'thừa {extra} chữ ngoài kịch bản (lặp hoặc bịa)'))
    # lặp: một cụm 3 chữ của kịch bản nghe thấy 2 lần
    for l in p['lines']:
        w = words(l['text'])
        for i in range(max(0, len(w) - 2)):
            tri = w[i:i + 3]
            cnt = sum(1 for j in range(len(got) - 2) if got[j:j + 3] == tri)
            if cnt >= 2 and cnt > sum(1 for j in range(len(exp) - 2) if exp[j:j + 3] == tri):
                issues.append(('F', 'RENDER', f'nói lặp: "{" ".join(tri)}" ×{cnt}'))
                break
        if len(w) <= 2 and w:
            cnt = sum(1 for j in range(len(got) - len(w) + 1) if got[j:j + len(w)] == w)
            if cnt >= 2 and len(exp) == len(w):
                issues.append(('F', 'RENDER', f'nói lặp: "{" ".join(w)}" ×{cnt}'))
    # cụt cuối: 2 chữ cuối của câu cuối không có trong 6 chữ cuối nghe được
    last = words(p['lines'][-1]['text'])[-2:]
    if last and not all(x in got[-6:] for x in last):
        l = p['lines'][-1]
        end = max(b for _, b in p['shots']) if p['shots'] else 0
        hold = max(0.0, (p['duration'] or end) - end)
        tail_end = l['b'] if l['b'] < end - 0.01 else end + hold
        src = 'PROMPT' if need_seconds(l['text'], l['dir']) > (tail_end - l['a']) + (0 if l['b'] >= end - 0.01 else SPILL_OK) else 'RENDER'
        issues.append(('F', src, f'câu cuối cụt/không nghe hết: "…{" ".join(words(l["text"])[-5:])}"' + (' (prompt không đủ giờ theo nhịp 2,5 từ/s)' if src == 'PROMPT' else '')))
    return issues


def prompt_fit(p):
    """Câu thoại không đủ giờ ngay trong prompt (giống SpeechFit): lỗi nguồn PROMPT dù video chưa render."""
    out = []
    end = max((b for _, b in p['shots']), default=0)
    hold = max(0.0, (p['duration'] or end) - end)
    for l in p['lines']:
        avail = l['b'] - l['a']
        at_end = l['b'] >= end - 0.01
        need = need_seconds(l['text'], l['dir'])
        if (at_end and need > avail + hold) or (not at_end and need > avail + SPILL_OK):
            out.append(('F', 'PROMPT', f'{l["who"]}: câu cần {need:.1f}s, shot có {avail:.1f}s' + (' (cuối clip → sẽ cụt)' if at_end else ' (tràn sang shot sau)')))
    return out


def parse_range(s, keys):
    if not s:
        return sorted(keys)
    sel = set()
    for part in s.split(','):
        if '-' in part:
            a, b = part.split('-')
            sel.update(range(int(a), int(b) + 1))
        else:
            sel.add(int(part))
    return sorted(k for k in keys if k in sel)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('folder')
    ap.add_argument('--clips', default='')
    ap.add_argument('--video-dir', default='phim')
    ap.add_argument('--model', default='small')
    a = ap.parse_args()
    prompts = parse_prompts(os.path.join(a.folder, 'FINAL_VIDEO_PROMPTS.txt'))
    vdir = os.path.join(a.folder, a.video_dir)
    qdir = os.path.join(a.folder, 'Tài liệu phụ', 'QC')
    os.makedirs(os.path.join(qdir, 'khung'), exist_ok=True)
    rows = []
    for n in parse_range(a.clips, prompts.keys()):
        p = prompts[n]
        f = os.path.join(vdir, f'{n:03d}.mp4')
        issues = list(prompt_fit(p))
        info = {'clip': f'{n:03d}', 'yeu_cau_s': p['duration'], 'shot': len(p['shots'])}
        if not os.path.exists(f):
            issues.append(('-', 'CHẠY', 'chưa có video'))
            rows.append((info, issues, ''))
            print(f'{n:03d} chưa có video', flush=True)
            continue
        dur = probe(f)
        info['thuc_s'] = dur
        if dur is None or (p['duration'] and abs(dur - p['duration']) > 1.2):
            issues.append(('I', 'CHẠY', f'thời lượng {dur}s khác yêu cầu {p["duration"]}s'))
        lb = letterbox(f, dur)
        if len(lb) >= 1:
            issues.append(('I', 'RENDER', f'viền đen letterbox ở {lb[0]:.1f}-{lb[-1]:.1f}s'))
        cs = cuts(f)
        expect = max(0, len(p['shots']) - 1)
        hold_from = max((b for _, b in p['shots']), default=0)
        late = [t for t in cs if t > hold_from + 0.3]
        if late:
            issues.append(('H', 'RENDER', f'cắt cảnh trong lúc giữ hình cuối ({", ".join(map(str, late))}s)'))
        if len(cs) > expect + 1:
            issues.append(('H', 'RENDER', f'{len(cs)} lần cắt, prompt có {expect} (chèn cut / nhảy khung)'))
        heard = transcribe(f, a.model)
        got = ' '.join(w for w, _, _ in heard)
        for i in check_dialogue(p, heard):
            if not (i[1] == 'RENDER' and any(j[1] == 'PROMPT' and j[0] == 'F' for j in issues) and 'cụt' in i[2]):
                issues.append(i)
        frames(f, dur, os.path.join(qdir, 'khung', f'{n:03d}.jpg'))
        rows.append((info, issues, got))
        print(f'{n:03d} {len(issues)} lỗi' + (': ' + ' | '.join(f'[{c}/{s}] {t}' for c, s, t in issues) if issues else ''), flush=True)

    with open(os.path.join(qdir, 'QC-CLIP.csv'), 'w', encoding='utf-8-sig', newline='') as fh:
        w = csv.writer(fh)
        w.writerow(['clip', 'ma', 'nguon', 'loi', 'nghe_duoc'])
        for info, issues, got in rows:
            if not issues:
                w.writerow([info['clip'], '', '', 'ĐẠT (tự động)', got])
            for c, s, t in issues:
                w.writerow([info['clip'], c, s, t, got])
    by_src, by_code = {}, {}
    for _, issues, _ in rows:
        for c, s, _ in issues:
            by_src[s] = by_src.get(s, 0) + 1
            by_code[c] = by_code.get(c, 0) + 1
    ok = sum(1 for _, i, _ in rows if not i)
    md = ['# QC clip tự động', '', f'{len(rows)} clip · đạt phần tự động: {ok} · có lỗi: {len(rows) - ok}', '',
          'Phần tự động chỉ soát THOẠI (Whisper), viền đen, cắt cảnh thừa, thời lượng. Lỗi hình (mặt, người, đồ, vị trí) soát bằng mắt trên `khung/<số>.jpg`.', '',
          '| Nguồn | Số lỗi |', '|---|---|'] + [f'| {k} | {v} |' for k, v in sorted(by_src.items())] + ['',
          '| Mã | Số lỗi |', '|---|---|'] + [f'| {k} | {v} |' for k, v in sorted(by_code.items())] + ['', '## Từng clip', '']
    for info, issues, got in rows:
        md.append(f'**{info["clip"]}** — ' + ('đạt (tự động)' if not issues else '; '.join(f'[{c}·{s}] {t}' for c, s, t in issues)))
        md.append('')
    open(os.path.join(qdir, 'QC-CLIP.md'), 'w', encoding='utf-8').write('\n'.join(md))
    print(json.dumps({'clips': len(rows), 'ok': ok, 'nguon': by_src, 'ma': by_code}, ensure_ascii=False))


if __name__ == '__main__':
    main()
