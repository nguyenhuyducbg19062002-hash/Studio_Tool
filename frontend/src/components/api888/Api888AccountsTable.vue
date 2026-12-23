<script setup>
import { computed } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import { useApi888Accounts } from '../../composables/useApi888Accounts'

/** Bảng tài khoản 888API: luồng được chia / đang chạy, số dư, trạng thái; ghim luồng, bật/tắt, cho chạy lại, xoá. */
const { data, busy, edit, rename, remove, checkOne, checkAll } = useApi888Accounts()
const rows = computed(() => data.value?.accounts || [])

function badge(a) {
  if (!a.enabled) return { status: 'off', label: 'Tắt' }
  if (a.state === 'NO_MONEY') return { status: 'failed', label: 'Hết tiền' }
  if (a.state === 'BAD_KEY') return { status: 'failed', label: 'Lỗi key' }
  if (a.runningImages || a.runningVideos) return { status: 'running', label: 'Đang chạy' }
  return { status: 'ok', label: 'Sẵn sàng' }
}

function money(a) {
  if (a.balance == null) return '—'
  return `${Number(a.balance).toLocaleString('vi-VN', { maximumFractionDigits: 2 })} ${a.currency || ''}`
}

function when(ms) {
  if (!ms) return ''
  const d = new Date(ms)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')} ${d.getDate()}/${d.getMonth() + 1}`
}
</script>

<template>
  <section class="card overflow-hidden">
    <div class="flex flex-wrap items-center gap-2 border-b border-slate-200 px-4 py-3 dark:border-zinc-700">
      <h2 class="mr-auto font-semibold">Tài khoản 888API <span class="hint font-normal">{{ rows.length }}</span></h2>
      <el-button size="small" :loading="busy === 'check'" :disabled="!rows.length" @click="checkAll">Kiểm số dư tất cả</el-button>
    </div>
    <el-table :data="rows" row-key="id" size="small" class="w-full" empty-text="Chưa có tài khoản – dán API key ở khung bên dưới">
      <el-table-column label="Tài khoản" min-width="190">
        <template #default="{ row }">
          <div class="font-medium">{{ row.name }}</div>
          <div class="hint font-mono">{{ row.key }}</div>
          <div v-if="row.state !== 'OK' && row.stateNote" class="hint text-rose-600 dark:text-rose-400">{{ row.stateNote }}</div>
        </template>
      </el-table-column>
      <el-table-column label="Trạng thái" width="120">
        <template #default="{ row }"><StatusBadge :status="badge(row).status" :label="badge(row).label" /></template>
      </el-table-column>
      <el-table-column label="Luồng được chia" width="170">
        <template #default="{ row }">
          <div class="flex items-center gap-2">
            <b class="text-base tabular-nums">{{ row.threads }}</b>
            <span v-if="row.pinned" class="hint">(ghim)</span>
          </div>
          <el-input-number :model-value="row.pinned" :min="0" :max="200" size="small" controls-position="right" class="!w-28"
                           title="Ghim số luồng riêng cho tài khoản này (0 = để app tự chia)"
                           @change="(v) => edit(row, { pinned: v || 0 })" />
        </template>
      </el-table-column>
      <el-table-column label="Đang chạy" width="120" align="center">
        <template #default="{ row }">
          <span class="tabular-nums">{{ row.runningImages }}</span><span class="hint"> ảnh</span> ·
          <span class="tabular-nums">{{ row.runningVideos }}</span><span class="hint"> video</span>
        </template>
      </el-table-column>
      <el-table-column label="Số dư" width="140">
        <template #default="{ row }">
          <div class="tabular-nums">{{ money(row) }}</div>
          <div v-if="row.balanceAt" class="hint">lúc {{ when(row.balanceAt) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="" min-width="230" align="right">
        <template #default="{ row }">
          <el-button v-if="row.state !== 'OK'" size="small" type="success" plain @click="edit(row, { resume: true })">Cho chạy lại</el-button>
          <el-button size="small" :loading="busy === 'check' + row.id" @click="checkOne(row)">Số dư</el-button>
          <el-button size="small" text @click="edit(row, { enabled: !row.enabled })">{{ row.enabled ? 'Tắt' : 'Bật' }}</el-button>
          <el-button size="small" text @click="rename(row)">Đổi tên</el-button>
          <el-button size="small" text type="danger" @click="remove(row)">Xoá</el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>
