<script setup>
import { ref, computed, watch } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import { useMuse } from '../../composables/useMuse'

/**
 * Bảng tài khoản Muse: tích chọn nhiều, một nút đảo Mới nhất / Cũ nhất (theo lúc thêm), phân trang, xoá các tài khoản đã chọn
 * (kèm hồ sơ Chrome). Thao tác hay dùng để ngoài, thao tác ít dùng gom vào menu "Thêm".
 */
const { status, busy, accounts, canLogin, label, act, remove, loginAll } = useMuse()

const newestFirst = ref(true)
const page = ref(1)
const pageSize = ref(20)
const selected = ref([])
const table = ref(null)

const sorted = computed(() => {
  const list = [...accounts()]
  const key = (a) => a.createdAt || Number(a.id) || 0
  list.sort((a, b) => (newestFirst.value ? key(b) - key(a) : key(a) - key(b)))
  return list
})
const rows = computed(() => sorted.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
watch([() => accounts().length, pageSize], () => {
  const last = Math.max(1, Math.ceil(accounts().length / pageSize.value))
  if (page.value > last) page.value = last
})

async function removeSelected() {
  if (await remove(selected.value)) {
    selected.value = []
    table.value?.clearSelection()
  }
}

function when(ms) {
  if (!ms) return ''
  const d = new Date(ms)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')} ${d.getDate()}/${d.getMonth() + 1}`
}

function badge(a) {
  if (!a.enabled) return { status: 'off', label: 'Đã tắt' }
  if (a.exhaustedUntil) return { status: 'failed', label: a.hasProfile ? 'Hết lượt' : 'Hết lượt · đã xoá hồ sơ' }
  if (a.running) return { status: 'running', label: `Đang chạy ${a.running}` }
  if (a.queue === 'dang-nhap') return { status: 'running', label: 'Đang đăng nhập' }
  if (a.queue === 'san-sang') return { status: 'queued', label: 'Đã đăng nhập · chờ lượt' }
  if (a.queue === 'loi') return { status: 'failed', label: 'Lỗi – bỏ qua' }
  if (a.queue === 'cho' && status.value?.rotation?.on) return { status: 'queued', label: 'Trong hàng chờ' }
  if (a.loggedIn === true || a.cookieApplied) return { status: 'ok', label: 'Sẵn sàng' }
  if (a.loggedIn === false) return { status: 'failed', label: 'Chưa đăng nhập' }
  if (a.hasCookie) return { status: 'queued', label: 'Có cookie' }
  if (a.email && a.hasHotmail) return { status: 'queued', label: 'Hotmail' }
  if (a.email && a.otpUrl) return { status: 'queued', label: 'Email + OTP' }
  return { status: 'off', label: 'Đăng nhập tay' }
}

const left = (a) => (status.value?.limit ? Math.max(0, status.value.limit - a.used) : '∞')
</script>

<template>
  <section class="card overflow-hidden">
    <!-- thanh công cụ: chọn / sắp xếp / xoá -->
    <div class="flex flex-wrap items-center gap-2 border-b border-slate-200 px-4 py-3 dark:border-zinc-700">
      <h2 class="mr-auto font-semibold">
        Tài khoản <span class="hint font-normal">{{ accounts().length }}</span>
      </h2>
      <template v-if="selected.length">
        <span class="text-sm">Đã chọn {{ selected.length }}</span>
        <el-button size="small" type="success" plain :disabled="busy === 'loginAll'" @click="loginAll({ onlyNotReady: false, ids: selected.map((a) => a.id) })">
          Đăng nhập các tài khoản này
        </el-button>
        <el-button size="small" type="danger" :loading="busy === 'delete'" @click="removeSelected">Xoá {{ selected.length }} tài khoản</el-button>
      </template>
      <el-button size="small" @click="newestFirst = !newestFirst">
        {{ newestFirst ? 'Mới nhất trước ↓' : 'Cũ nhất trước ↑' }}
      </el-button>
    </div>

    <el-table ref="table" :data="rows" row-key="id" size="small" class="w-full" empty-text="Chưa có tài khoản – dán ở thẻ Nhập tài khoản"
              @selection-change="(v) => (selected = v)">
      <el-table-column type="selection" width="42" reserve-selection />
      <el-table-column label="Tài khoản" min-width="200">
        <template #default="{ row }">
          <div class="font-medium">{{ label(row) }}</div>
          <div class="hint">Thêm lúc {{ when(row.createdAt) || '—' }}<span v-if="row.email && row.name !== row.email"> · {{ row.name }}</span></div>
          <div v-if="row.note && !row.exhaustedUntil" class="hint text-amber-600 dark:text-amber-400">{{ row.note }}</div>
          <div v-if="row.exhaustedUntil" class="hint">{{ row.note || 'Hết lượt' }} – có lại lúc {{ when(row.exhaustedUntil) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="Trạng thái" width="130">
        <template #default="{ row }"><StatusBadge :status="badge(row).status" :label="badge(row).label" /></template>
      </el-table-column>
      <el-table-column label="Mạng" width="190">
        <template #default="{ row }">
          <div v-if="row.proxy" class="hint">Proxy {{ row.proxy }}</div>
          <div v-else-if="row.hasVpn" class="flex items-center gap-1">
            <StatusBadge status="ok" label="Urban VPN" />
            <el-button size="small" text type="success" :loading="busy === 'connectvpn' + row.id" @click="act(row, 'connectvpn')">Bật US</el-button>
          </div>
          <el-button v-else size="small" text type="primary" :loading="busy === 'installvpn' + row.id" @click="act(row, 'installvpn')">Cài VPN</el-button>
          <div v-if="row.ip" class="hint" :class="row.ipShared ? 'font-semibold text-amber-600 dark:text-amber-400' : ''">
            {{ row.ip }}<span v-if="row.ipWhere"> ({{ row.ipWhere }})</span><span v-if="row.ipShared"> · trùng IP</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Tuần này" width="110" align="center">
        <template #default="{ row }">{{ row.used }}<span class="hint"> / {{ status?.limit || '∞' }} (còn {{ left(row) }})</span></template>
      </el-table-column>
      <el-table-column label="" min-width="260" align="right">
        <template #default="{ row }">
          <el-button v-if="canLogin(row)" size="small" type="primary" plain :loading="busy === 'login' + row.id" @click="act(row, 'login')">Đăng nhập</el-button>
          <el-button size="small" type="warning" plain :loading="busy === 'setup' + row.id" @click="act(row, 'setup')">Tự làm</el-button>
          <el-button size="small" :loading="busy === 'open' + row.id" @click="act(row, 'open')">Mở Chrome</el-button>
          <el-dropdown trigger="click" class="ml-2" @command="(c) => act(row, c)">
            <el-button size="small" text>Thêm ▾</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="proxy">Proxy riêng</el-dropdown-item>
                <el-dropdown-item command="reset">Đặt lại lượt</el-dropdown-item>
                <el-dropdown-item command="toggle">{{ row.enabled ? 'Tắt tài khoản' : 'Bật tài khoản' }}</el-dropdown-item>
                <el-dropdown-item command="rename">Đổi tên</el-dropdown-item>
                <el-dropdown-item command="delete" divided><span class="text-rose-600">Xoá (kèm hồ sơ Chrome)</span></el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="accounts().length > 10" class="flex justify-end border-t border-slate-200 px-4 py-3 dark:border-zinc-700">
      <el-pagination v-model:current-page="page" v-model:page-size="pageSize" :page-sizes="[10, 20, 50, 100]" :total="accounts().length"
                     layout="total, sizes, prev, pager, next" background small />
    </div>
  </section>
</template>
