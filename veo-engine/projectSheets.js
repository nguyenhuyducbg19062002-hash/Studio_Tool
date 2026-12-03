// Reads a project's two sheets row by row: the scene list (one row per video segment) and the
// reference list (one row per reference image). Header names follow promptImport so both tools
// accept the same files. Results are cached by file path + modification time.
const fs = require('fs');
const path = require('path');
const XLSX = require('xlsx');
const importer = require('./promptImport');

const normalize = value => String(value ?? '').normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/đ/gi, 'd').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
const isSegment = v => /^(?:stt|so thu tu)(?: segment| canh)?$|^(?:segment|canh)(?: so| stt)?$/.test(normalize(v));
const isSummary = v => /^tom tat/.test(normalize(v));
const isNote = v => /^(?:chu thich|ghi chu|note|thong tin nhan vat)/.test(normalize(v));
const cache = new Map();

function cellText(sheet, r, c) {
    const cell = sheet[XLSX.utils.encode_cell({ r, c })];
    if (!cell || cell.t === 'e') return '';
    return String(cell.v ?? '').replace(/\r\n?/g, '\n').trim();
}

// Finds the header row holding the prompt column and maps the other columns by name.
function readTable(file, wanted, required) {
    const book = XLSX.read(fs.readFileSync(file), { type: 'buffer', cellHTML: false, cellFormula: false, sheetRows: 50002 });
    for (const title of book.SheetNames) {
        const sheet = book.Sheets[title];
        if (!sheet['!ref']) continue;
        const range = XLSX.utils.decode_range(sheet['!ref']);
        for (let r = range.s.r; r <= Math.min(range.e.r, range.s.r + 99); r++) {
            const columns = {};
            for (let c = range.s.c; c <= range.e.c; c++) {
                const head = cellText(sheet, r, c);
                if (!head) continue;
                for (const [key, test] of Object.entries(wanted)) if (columns[key] === undefined && test(head)) { columns[key] = c; break; }
            }
            if (columns.prompt === undefined || !required.every(k => columns[k] !== undefined)) continue;
            const rows = [];
            for (let row = r + 1; row <= range.e.r; row++) {
                const value = {};
                for (const key of Object.keys(wanted)) if (columns[key] !== undefined) value[key] = cellText(sheet, row, columns[key]);
                if (Object.values(value).some(Boolean)) rows.push({ row: row + 1, ...value });
            }
            return { sheet: title, rows };
        }
    }
    return null;
}

function cached(file, reader) {
    const full = path.resolve(file);
    const mtime = fs.statSync(full).mtimeMs;
    const key = `${reader.name}:${full}`;
    const hit = cache.get(key);
    if (hit && hit.mtime === mtime) return hit.value;
    const value = reader(full);
    cache.set(key, { mtime, value });
    return value;
}

// Scene list: segment number, prompt, Reference IDs (in binding order), duration, summary, note.
function readScenesFile(file) {
    const table = readTable(file, {
        segment: isSegment, prompt: importer.isPromptHeader, refs: v => /^reference ids$/.test(normalize(v)),
        duration: importer.isDurationHeader, summary: isSummary, note: isNote
    }, ['refs']);
    if (!table) throw new Error('Không đọc được danh sách cảnh: cần cột prompt và cột “Reference IDs”.');
    const scenes = [], seen = new Set();
    for (const row of table.rows) {
        if (!row.prompt) continue;
        const segment = String(row.segment || scenes.length + 1).trim();
        const duration = parseFloat(String(row.duration || '').replace(',', '.'));
        scenes.push({
            segment, key: /^\d+$/.test(segment) ? segment.padStart(3, '0') : segment,
            prompt: row.prompt, refs: importer.referenceIds(row.refs),
            duration: Number.isFinite(duration) && duration > 0 ? duration : null,
            summary: row.summary || '', note: row.note || '', row: row.row,
            duplicate: seen.has(segment)
        });
        seen.add(segment);
    }
    return { sheet: table.sheet, scenes };
}

// Reference list: Reference ID, the prompt that makes its image, and a note (name / outfit).
function readReferencesFile(file) {
    const table = readTable(file, { id: importer.isReferenceIdHeader, prompt: importer.isPromptHeader, note: isNote }, ['id']);
    if (!table) throw new Error('Không đọc được danh sách ảnh tham chiếu: cần cột “Reference ID” và cột prompt.');
    const references = [];
    for (const row of table.rows) {
        const id = importer.referenceIds(row.id)[0];
        if (id) references.push({ id, prompt: row.prompt || '', note: row.note || '', row: row.row });
    }
    return { sheet: table.sheet, references };
}

// "1. CHAR-DANIEL-1" lines of reference-id-list.txt.
function readIdListFile(file) {
    const ids = [];
    for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
        const match = /^\s*(?:\d+[.)]\s*)?@?([A-Za-z][A-Za-z0-9]*(?:-[A-Za-z0-9]+)+)\s*$/.exec(line);
        if (match) ids.push(match[1].toUpperCase());
    }
    return [...new Set(ids)];
}

const readScenes = file => cached(file, readScenesFile);
const readReferences = file => cached(file, readReferencesFile);
const readIdList = file => cached(file, readIdListFile);

module.exports = { readScenes, readReferences, readIdList, normalize };
