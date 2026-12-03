const XLSX = require('xlsx');
const axios = require('axios');
const MAX_BYTES = 12 * 1024 * 1024;
const MAX_PROMPTS = 10000;
const normalize = value => String(value ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/gi, 'd').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
// "Prompt tạo reference" = the reference-sheet column used to generate the film's reference images.
const isReferencePromptHeader = value => /^prompt tao (?:anh )?reference$/.test(normalize(value));
// Any of "Prompt", "Nội dung prompt…" or "Prompt tạo reference" works in every mode, so the
// script tool can rename its column freely. Image vs video sheets are told apart by their ID
// column ("Reference ID" vs "Reference IDs"), not by the prompt header.
function isPromptHeader(value) {
    const name = normalize(value);
    return /^noi dung prompt(?:\s|$)/.test(name) || /^prompt(?:\s*\d+)?$/.test(name) || isReferencePromptHeader(value);
}
// "Reference ID" (singular) names each image of the reference sheet, e.g. CHAR-LEO-1, LOC-27.
const isReferenceIdHeader = value => /^(?:reference id|ref id|ma reference)$/.test(normalize(value));
// "Reference IDs" lists the reference images a segment needs, in binding order.
const isReferenceHeader = value => /^reference ids$/.test(normalize(value));
// "STT segment" (or STT / Segment / Cảnh) numbers each prompt; used to name downloaded files.
const isSegmentHeader = value => /^(?:stt|so thu tu)(?: segment| canh)?$|^(?:segment|canh)(?: so| stt)?$/.test(normalize(value));
// "Thời lượng (giây)" / "Duration" = the scene length the script wants, in seconds.
const isDurationHeader = value => /^(?:thoi luong|duration)(?: giay| s| sec| seconds?)?$/.test(normalize(value));
const durationValue = value => { const n = parseFloat(String(value ?? '').replace(',', '.')); return Number.isFinite(n) && n > 0 ? n : null; };
const referenceIds = value => [...new Set(String(value ?? '').split(/[;,\s]+/).map(id => id.trim().replace(/^@/, '').toUpperCase()).filter(Boolean))];
// kind: 'image' names files by Reference ID and rejects scene sheets ("Reference IDs");
// 'video' rejects reference sheets ("Reference ID" only); omitted = no check (legacy callers).
function parse(buffer, name = 'workbook.xlsx', kind) {
    if (!Buffer.isBuffer(buffer) || !buffer.length || buffer.length > MAX_BYTES) throw new Error('File Excel / CSV phải có dữ liệu và không quá 12 MB.');
    const binary = buffer.subarray(0, 2).toString() === 'PK' || buffer.subarray(0, 4).equals(Buffer.from([0xd0, 0xcf, 0x11, 0xe0]));
    const input = binary ? buffer : buffer.toString('utf8').replace(/^\uFEFF/, '');
    const book = XLSX.read(input, { type: binary ? 'buffer' : 'string', codepage: 65001, cellHTML: false, cellFormula: false, sheetRows: 50002 });
    const sheets = [], wrongKind = []; let total = 0;
    for (const title of book.SheetNames) {
        const sheet = book.Sheets[title];
        if (!sheet['!ref']) continue;
        const range = XLSX.utils.decode_range(sheet['!ref']);
        if (range.e.r > 50000 || range.e.c > 199) throw new Error(`Sheet ${title} quá lớn (tối đa 50.000 hàng, 200 cột).`);
        let headerRow = -1, columns = [];
        for (let row = range.s.r; row <= Math.min(range.e.r, range.s.r + 99); row++) {
            const matches = [];
            for (let col = range.s.c; col <= range.e.c; col++) {
                const cell = sheet[XLSX.utils.encode_cell({ r: row, c: col })];
                const value = cell?.w ?? cell?.v;
                if (isPromptHeader(value)) matches.push({ index: col, title: String(value).trim(), letter: XLSX.utils.encode_col(col) });
            }
            if (matches.length > columns.length) { headerRow = row; columns = matches; }
        }
        if (headerRow < 0) continue;
        let referenceColumn = null;
        for (let col = range.s.c; col <= range.e.c && !referenceColumn; col++) {
            const cell = sheet[XLSX.utils.encode_cell({ r: headerRow, c: col })];
            if (isReferenceHeader(cell?.w ?? cell?.v)) referenceColumn = { index: col, title: String(cell.w ?? cell.v).trim(), letter: XLSX.utils.encode_col(col) };
        }
        let segmentColumn = null;
        for (let col = range.s.c; col <= range.e.c && !segmentColumn; col++) {
            const cell = sheet[XLSX.utils.encode_cell({ r: headerRow, c: col })];
            if (isSegmentHeader(cell?.w ?? cell?.v)) segmentColumn = { index: col, title: String(cell.w ?? cell.v).trim(), letter: XLSX.utils.encode_col(col) };
        }
        let referenceIdColumn = null;
        for (let col = range.s.c; col <= range.e.c && !referenceIdColumn; col++) {
            const cell = sheet[XLSX.utils.encode_cell({ r: headerRow, c: col })];
            if (isReferenceIdHeader(cell?.w ?? cell?.v)) referenceIdColumn = { index: col, title: String(cell.w ?? cell.v).trim(), letter: XLSX.utils.encode_col(col) };
        }
        // A reference sheet ("Reference ID" + "Prompt") is not a list of video scenes, and vice versa.
        if (kind === 'video' && referenceIdColumn && !referenceColumn) { wrongKind.push(`${title}: đây là sheet ảnh reference (cột “${referenceIdColumn.title}”) — chuyển sang “Tạo ảnh Banana”`); continue; }
        if (kind === 'image' && referenceColumn) { wrongKind.push(`${title}: đây là sheet prompt video (cột “${referenceColumn.title}”) — chuyển sang Image / Text to Video`); continue; }
        // Image files are named by Reference ID so the film's reference folder works directly.
        if (kind === 'image' && referenceIdColumn) segmentColumn = referenceIdColumn;
        let durationColumn = null;
        for (let col = range.s.c; col <= range.e.c && !durationColumn; col++) {
            const cell = sheet[XLSX.utils.encode_cell({ r: headerRow, c: col })];
            if (isDurationHeader(cell?.w ?? cell?.v)) durationColumn = { index: col, title: String(cell.w ?? cell.v).trim(), letter: XLSX.utils.encode_col(col) };
        }
        const prompts = [], cells = [], references = [], segments = [], durations = [];
        for (let row = headerRow + 1; row <= range.e.r; row++) for (const col of columns) {
            const address = XLSX.utils.encode_cell({ r: row, c: col.index });
            const cell = sheet[address];
            if (!cell || cell.t === 'e') continue;
            const text = String(cell.v ?? '').replace(/\r\n?/g, '\n').trim();
            if (!text || isPromptHeader(text)) continue;
            prompts.push(text); cells.push(address); total++;
            const stt = segmentColumn ? sheet[XLSX.utils.encode_cell({ r: row, c: segmentColumn.index })] : null;
            const sttText = stt && stt.t !== 'e' ? String(stt.w ?? stt.v ?? '').trim() : '';
            segments.push(sttText || String(prompts.length));
            if (durationColumn) { const dur = sheet[XLSX.utils.encode_cell({ r: row, c: durationColumn.index })]; durations.push(dur && dur.t !== 'e' ? durationValue(dur.v) : null); }
            if (referenceColumn) { const ref = sheet[XLSX.utils.encode_cell({ r: row, c: referenceColumn.index })]; references.push(referenceIds(ref && ref.t !== 'e' ? ref.v : '')); }
            if (total > MAX_PROMPTS) throw new Error(`Tối đa ${MAX_PROMPTS.toLocaleString('vi-VN')} prompt mỗi lần nhập.`);
        }
        sheets.push({ name: title, columns, headerRow: headerRow + 1, prompts, cells, count: prompts.length, segments, ...(segmentColumn ? { segmentColumn } : {}), ...(referenceIdColumn ? { referenceIdColumn } : {}), ...(durationColumn ? { durationColumn, durations } : {}), ...(referenceColumn ? { referenceColumn, references } : {}) });
    }
    if (!sheets.length && wrongKind.length) throw new Error(`Sai loại sheet. ${wrongKind.join(' · ')}.`);
    if (!sheets.length) throw new Error('Không tìm thấy cột prompt (“Prompt”, “Nội dung prompt của segment” hoặc “Prompt tạo reference”). Kiểm tra tên cột trong 100 hàng đầu.');
    if (!total) throw new Error('Tìm thấy cột prompt nhưng các ô trong cột đang trống.');
    return { source: name, sheets, count: total };
}
function sheetUrl(value) {
    let url; try { url = new URL(String(value).trim()); } catch (_) { throw new Error('Link Google Sheets không hợp lệ.'); }
    const match = /^\/spreadsheets\/d\/([A-Za-z0-9_-]+)(?:\/|$)/.exec(url.pathname);
    if (url.protocol !== 'https:' || url.hostname !== 'docs.google.com' || url.port || url.username || url.password || !match) throw new Error('Chỉ nhận link https://docs.google.com/spreadsheets/d/...');
    const hash = new URLSearchParams(url.hash.replace(/^#/, ''));
    const gid = url.searchParams.get('gid') || hash.get('gid') || '0';
    if (!/^\d+$/.test(gid)) throw new Error('gid của sheet không hợp lệ.');
    return { id: match[1], gid, download: `https://docs.google.com/spreadsheets/d/${match[1]}/export?format=csv&gid=${gid}` };
}
async function fromLink(link, kind) {
    const target = sheetUrl(link);
    let response;
    try {
        response = await axios.get(target.download, { responseType: 'arraybuffer', timeout: 30000, maxContentLength: MAX_BYTES, maxRedirects: 5,
            beforeRedirect(options) { if (options.protocol !== 'https:' || !/^(?:docs\.google\.com|(?:[a-z0-9-]+\.)*googleusercontent\.com)$/.test(options.hostname)) throw new Error('Sheet chuyển hướng sang địa chỉ không được hỗ trợ.'); } });
    } catch (error) {
        const status = error.response?.status;
        if (status === 401 || status === 403 || /chuyển hướng/.test(error.message)) throw new Error('Không có quyền đọc sheet qua link. Dùng sheet chia sẻ xem bằng link hoặc tải Excel và nhập file.');
        if (status === 404) throw new Error('Không tìm thấy Google Sheet hoặc tab gid đã chọn.');
        throw new Error('Không tải được Google Sheet. Kiểm tra kết nối, quyền xem bằng link hoặc nhập file Excel.');
    }
    const buffer = Buffer.from(response.data);
    if (/text\/html/i.test(response.headers['content-type'] || '') || /^\s*(?:<!doctype|<html)/i.test(buffer.subarray(0, 200).toString('utf8'))) throw new Error('Google yêu cầu đăng nhập để đọc sheet. Dùng sheet chia sẻ xem bằng link hoặc nhập file Excel.');
    return parse(buffer, `Google Sheets · gid ${target.gid}`, kind);
}
function install(app) {
    app.post('/api/studio/import-prompts', async (req, res) => {
        try {
            let result;
            const kind = ['image', 'video'].includes(req.body?.kind) ? req.body.kind : undefined;
            if (req.body?.url) result = await fromLink(req.body.url, kind);
            else {
                const file = req.body?.file;
                if (!file || !/\.(xlsx|xls|csv|tsv)$/i.test(file.name || '') || typeof file.base64 !== 'string' || file.base64.length > MAX_BYTES * 1.4) throw new Error('Chọn file .xlsx, .xls, .csv hoặc .tsv không quá 12 MB.');
                result = parse(Buffer.from(file.base64.replace(/^data:[^,]*,/, ''), 'base64'), file.name, kind);
            }
            return res.json({ success: true, ...result });
        } catch (error) { return res.status(400).json({ success: false, error: error.message }); }
    });
}
module.exports = { parse, fromLink, sheetUrl, isPromptHeader, isReferencePromptHeader, isReferenceIdHeader, isDurationHeader, referenceIds, install };
