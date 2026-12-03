// The studio's thread settings are per account (image 1–50, video 1–20; 1.3.6 raised them from 20 / 10). The queue's overall
// limit is that value times the number of accounts, so a run spread over several accounts
// gets every account's threads instead of sharing one account's worth.
const MAX = Object.freeze({ image: 50, video: 20 });
// Settings saved at the old maximum (20 images / 10 videos) meant "as many as allowed": raise them.
const OLD_MAX = Object.freeze({ image: 20, video: 10 });
const QUEUE_MAX = 1000;
function validate(values) {
    for (const kind of ['image', 'video']) {
        const n = values?.[kind];
        if (!Number.isInteger(n) || n < 1 || n > MAX[kind]) throw new Error(`Số luồng ${kind === 'image' ? 'ảnh' : 'video'} phải từ 1 đến ${MAX[kind]}.`);
        if (values.perAccount?.[kind] !== undefined && (!Number.isInteger(values.perAccount[kind]) || values.perAccount[kind] < 1 || values.perAccount[kind] > MAX[kind])) throw new Error(`Luồng mỗi tài khoản không vượt quá ${MAX[kind]} ${kind === 'image' ? 'ảnh' : 'video'}.`);
    }
    return values;
}
function totals(per, accountCount) {
    const n = Math.max(1, Number.isInteger(accountCount) ? accountCount : 1);
    return { image: Math.min(QUEUE_MAX, per.image * n), video: Math.min(QUEUE_MAX, per.video * n) };
}
function save(queue, values, accountCount = 1) {
    validate(values);
    const per = { image: values.perAccount?.image ?? values.image, video: values.perAccount?.video ?? values.video };
    const total = totals(per, accountCount);
    return queue.save({ image: total.image, video: total.video, vids: 1, perAccount: { ...per, vids: 1 } });
}
// Keep the overall limit in step with the number of accounts (in memory only).
function sync(queue, accountCount) {
    const per = { image: Math.min(queue.perAccount.image, MAX.image), video: Math.min(queue.perAccount.video, MAX.video) };
    const total = totals(per, accountCount);
    if (queue.limits.image !== total.image || queue.limits.video !== total.video || queue.perAccount.image !== per.image || queue.perAccount.video !== per.video) {
        queue.validate({ image: total.image, video: total.video, vids: 1, perAccount: { ...per, vids: 1 } });
    }
}
// Also clamps configuration saved by an earlier version of this studio.
function initialize(queue, accountCount = 1) {
    if (queue.perAccount.image === OLD_MAX.image && queue.perAccount.video === OLD_MAX.video) {
        try { save(queue, { image: MAX.image, video: MAX.video }, accountCount); return; } catch (_) {}
    }
    sync(queue, accountCount);
}
module.exports = { MAX, validate, save, sync, totals, initialize };
