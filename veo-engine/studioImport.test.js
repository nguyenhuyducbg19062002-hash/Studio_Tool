const test = require('node:test');
const assert = require('node:assert/strict');
const XLSX = require('xlsx');
const importer = require('./promptImport');
test('Excel import detects segment prompt columns, skips unrelated columns and preserves each multiline cell', () => {
    const book = XLSX.utils.book_new();
    XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet([
        ['Kịch bản mẫu'], [], ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Nội dung prompt 2'],
        [1, 'First line\nSecond line', '@CHAR-1', 'Second cell'], [2, '', '@CHAR-2', 'Third cell'], [3, 'Fourth cell', '', '']
    ]), 'Video prompts');
    XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet([['Prompt', 'Ghi chú'], ['Image prompt', 'Ignore']]), 'Images');
    const result = importer.parse(XLSX.write(book, { type: 'buffer', bookType: 'xlsx' }), 'fixture.xlsx');
    assert.equal(result.count, 5); assert.equal(result.sheets.length, 2);
    assert.deepEqual(result.sheets[0].prompts, ['First line\nSecond line', 'Second cell', 'Third cell', 'Fourth cell']);
    assert.deepEqual(result.sheets[0].cells, ['B4', 'D4', 'D5', 'B6']);
    assert.deepEqual(result.sheets[0].columns.map(c => c.letter), ['B', 'D']);
});
test('CSV Unicode prompt header and quoted multiline cells work; missing headers do not fall back to the wrong column', () => {
    const csv = '\ufeffSTT,Nội dung prompt của segment,Reference IDs\r\n1,"A scene\nwith two lines",@CHAR\r\n2,Another scene,@LOC\r\n';
    assert.deepEqual(importer.parse(Buffer.from(csv)).sheets[0].prompts, ['A scene\nwith two lines', 'Another scene']);
    assert.throws(() => importer.parse(Buffer.from('STT,Ghi chú\n1,Not a prompt')), /Không tìm thấy cột/);
    assert.throws(() => importer.parse(Buffer.from('Nội dung prompt\n')), /đang trống/);
});
test('Google Sheet URLs keep exact gid, disallow arbitrary hosts and surface private-sheet errors', async () => {
    const id = '1TjI6KdigN0lHBWOXGc0t8BAdmoeCF99B';
    assert.equal(importer.sheetUrl(`https://docs.google.com/spreadsheets/d/${id}/edit#gid=1574548292`).gid, '1574548292');
    for (const url of ['http://127.0.0.1/a', 'https://docs.google.com.evil.test/spreadsheets/d/id/edit', 'https://docs.google.com/spreadsheets/d/id/edit?gid=abc']) assert.throws(() => importer.sheetUrl(url));
    const axios = require('axios'), get = axios.get;
    try {
        axios.get = async (url, options) => { assert.ok(url.endsWith('format=csv&gid=1574548292')); assert.throws(() => options.beforeRedirect({ protocol: 'https:', hostname: 'localhost' })); return { data: Buffer.from('Nội dung prompt của segment\nFetched scene'), headers: { 'content-type': 'text/csv' } }; };
        assert.deepEqual((await importer.fromLink(`https://docs.google.com/spreadsheets/d/${id}/edit?gid=1574548292`)).sheets[0].prompts, ['Fetched scene']);
        axios.get = async () => ({ data: Buffer.from('<html>Sign in</html>'), headers: { 'content-type': 'text/html' } });
        await assert.rejects(importer.fromLink(`https://docs.google.com/spreadsheets/d/${id}/edit`), /yêu cầu đăng nhập/);
    } finally { axios.get = get; }
});
test('image mode reads "Prompt tạo reference" and names files by Reference ID; wrong sheet kinds are rejected', () => {
    const csv = rows => Buffer.from(rows.map(r => r.map(v => `"${v}"`).join(',')).join('\n'));
    const reference = csv([['STT', 'Reference ID', 'Prompt tạo reference'], ['1', 'CHAR-LEO-1', 'Leo portrait'], ['2', 'LOC-27', 'Kitchen']]);
    const sheet = importer.parse(reference, 'ref.csv', 'image').sheets[0];
    assert.deepEqual(sheet.prompts, ['Leo portrait', 'Kitchen']);
    assert.deepEqual(sheet.segments, ['CHAR-LEO-1', 'LOC-27']);
    assert.equal(sheet.segmentColumn.title, 'Reference ID');
    // Any prompt header works in either mode, so the script tool can rename its column.
    for (const header of ['Prompt ', 'Nội dung prompt của segment', 'Prompt tạo reference']) {
        assert.deepEqual(importer.parse(csv([['STT', 'Reference ID', header], ['1', 'CHAR-LEO-1', 'Leo']]), 'r.csv', 'image').sheets[0].segments, ['CHAR-LEO-1']);
        assert.deepEqual(importer.parse(csv([['STT segment', header, 'Reference IDs'], ['7', 'Scene', 'CHAR-LEO-1']]), 'v.csv', 'video').sheets[0].prompts, ['Scene']);
    }
    assert.throws(() => importer.parse(reference, 'ref.csv', 'video'), /Tạo ảnh Banana/);
    const video = csv([['STT segment', 'Nội dung prompt của segment', 'Reference IDs'], ['1', 'Scene', 'CHAR-LEO-1']]);
    assert.throws(() => importer.parse(video, 'video.csv', 'image'), /Image \/ Text to Video/);
    assert.deepEqual(importer.parse(video, 'video.csv', 'video').sheets[0].segments, ['1']);
    const saver = require('./mediaSaver');
    assert.equal(saver.segmentName('CHAR-LEO-1'), 'CHAR-LEO-1');
});
