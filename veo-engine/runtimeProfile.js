const os = require('os');
const PROFILES = {
    default: { name: 'Mặc định', vpsRamGB: null, heapMB: 4096 },
    '10': { name: 'VPS RAM 10 GB', vpsRamGB: 10, heapMB: 4096 },
    '20': { name: 'VPS RAM 20 GB', vpsRamGB: 20, heapMB: 8192 }
};
function selected(env = process.env) { return PROFILES[env.FLOW_VPS_PROFILE] || PROFILES.default; }
let previousCpu = process.cpuUsage(), previousTime = process.hrtime.bigint();
function snapshot() {
    const p = selected(), totalMemory = os.totalmem(), freeMemory = os.freemem();
    const now = process.hrtime.bigint(), cpu = process.cpuUsage(), elapsedUs = Number(now - previousTime) / 1000;
    const nodeCpuPercent = Math.round(100 * (cpu.user + cpu.system - previousCpu.user - previousCpu.system) / Math.max(1, elapsedUs));
    previousCpu = cpu; previousTime = now;
    return { ...p, totalMemory, freeMemory, usedMemoryPercent: Math.round((1 - freeMemory / totalMemory) * 100),
        nodeCpuPercent, logicalCores: typeof os.availableParallelism === 'function' ? os.availableParallelism() : os.cpus().length,
        actualHeapLimitMB: Math.round(require('v8').getHeapStatistics().heap_size_limit / 1048576),
        uvThreadpoolSize: Number(process.env.UV_THREADPOOL_SIZE || 4), note: 'RAM hệ thống gồm Chrome và các tiến trình khác; RAM Node được hiển thị riêng.' };
}
module.exports = { selected, snapshot, PROFILES };
