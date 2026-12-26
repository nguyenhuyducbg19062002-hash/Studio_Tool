<script setup>
import { computed } from 'vue'
import { useMuse } from '../../composables/useMuse'

/**
 * Đăng nhập tất cả: làm xong 1 tài khoản (Urban VPN Mỹ + đăng nhập) → hồ sơ đó thành mẫu, app chép Urban VPN sang các hồ sơ
 * khác rồi đăng nhập lần lượt (cookie / mã qua likemmo / link hộp thư tạm).
 */
const { status, busy, setupLog, setupRun, loginParallel, setLoginParallel, accounts, addOne, loginAll, connectAll, openAll, cleanProfiles } = useMuse()

const template = computed(() => status.value?.vpnTemplate)
const rot = computed(() => status.value?.rotation)
const notReady = computed(() => accounts().filter((a) => a.enabled && !a.exhaustedUntil && (!a.cookieApplied || !a.ip)).length)
</script>

<template>
  <div class="space-y-4">
    <ol class="grid gap-3 md:grid-cols-2">
      <li class="rounded-xl p-4 ring-1 ring-inset" :class="template ? 'bg-emerald-50/60 ring-emerald-200 dark:bg-emerald-500/5 dark:ring-emerald-500/30' : 'ring-slate-200 dark:ring-zinc-700'">
        <div class="text-sm font-semibold">1. Làm mẫu 1 tài khoản</div>
        <p v-if="template" class="hint mt-1">Đã có hồ sơ mẫu cài Urban VPN: <b>{{ template }}</b>. Các tài khoản khác sẽ chép từ hồ sơ này.</p>
        <p v-else class="hint mt-1">
          Chưa có hồ sơ nào cài Urban VPN. Bấm <b>Mở Chrome</b> ở một tài khoản (hoặc thêm mới), cài Urban VPN, chọn United States,
          đăng nhập muse.ai. Chỉ cần làm một lần.
        </p>
        <el-button v-if="!template" class="mt-2" size="small" :loading="busy === 'add'" @click="addOne">+ Thêm 1 tài khoản & mở Chrome</el-button>
      </li>
      <li v-if="rot?.on" class="rounded-xl p-4 ring-1 ring-inset ring-sky-200 bg-sky-50/60 dark:bg-sky-500/5 dark:ring-sky-500/30">
        <div class="text-sm font-semibold">2. Hàng chờ đang bật – app tự đăng nhập</div>
        <p class="hint mt-1">
          Chỉ mở tối đa <b>{{ rot.limit }}</b> Chrome, không chạy video 3 phút thì đóng Chrome (chạy thì tự mở lại); tài khoản dư đóng Chrome, tài khoản chờ chưa có hồ sơ (đỡ RAM, ổ đĩa), đăng nhập {{ rot.parallel }} tài khoản một lượt. Hết lượt tuần hoặc lỗi
          đăng nhập 2 lần → xoá hồ sơ, chuyển sang tài khoản kế tiếp. Không cần bấm Đăng nhập tất cả.
        </p>
        <div class="mt-2 flex flex-wrap gap-2 text-sm">
          <span class="rounded-full bg-emerald-100 px-2.5 py-0.5 text-emerald-700 dark:bg-emerald-500/15 dark:text-emerald-300">Đang dùng {{ rot.active }}/{{ rot.limit }}</span>
          <span v-if="rot.standby" class="rounded-full bg-teal-100 px-2.5 py-0.5 text-teal-700 dark:bg-teal-500/15 dark:text-teal-300" title="Đã đăng nhập, Chrome đóng – tới lượt thì mở">Đã đăng nhập, chờ lượt {{ rot.standby }}</span>
                    <span v-if="rot.loggingIn" class="rounded-full bg-sky-100 px-2.5 py-0.5 text-sky-700 dark:bg-sky-500/15 dark:text-sky-300">Đang đăng nhập {{ rot.loggingIn }}</span>
          <span class="rounded-full bg-slate-100 px-2.5 py-0.5 text-slate-700 dark:bg-zinc-700 dark:text-zinc-200">Chờ {{ rot.waiting }}</span>
          <span class="rounded-full bg-amber-100 px-2.5 py-0.5 text-amber-700 dark:bg-amber-500/15 dark:text-amber-300">Hết lượt {{ rot.spent }}</span>
          <span v-if="rot.failed" class="rounded-full bg-rose-100 px-2.5 py-0.5 text-rose-700 dark:bg-rose-500/15 dark:text-rose-300">Lỗi {{ rot.failed }}</span>
        </div>
        <p class="hint mt-2">Đổi số hồ sơ / tắt hàng chờ ở thẻ Cài đặt.</p>
      </li>
      <li v-else class="rounded-xl p-4 ring-1 ring-inset ring-slate-200 dark:ring-zinc-700">
        <div class="text-sm font-semibold">2. Đăng nhập tất cả</div>
        <p class="hint mt-1">
          Các tài khoản chưa sẵn sàng ({{ notReady }}), làm cùng lúc {{ loginParallel }} tài khoản: chép Urban VPN từ mẫu (hoặc dùng proxy riêng) → bật IP Mỹ → đăng nhập.
        </p>
        <div class="mt-2 flex flex-wrap items-center gap-2">
          <el-button type="primary" :loading="busy === 'loginAll'" :disabled="!notReady" @click="loginAll()">Đăng nhập tất cả</el-button>
          <el-button v-if="busy === 'loginAll'" @click="setupRun.stop = true">Dừng (xong các tài khoản đang làm)</el-button>
          <span class="hint">Cùng lúc</span>
          <el-input-number :model-value="loginParallel" :min="1" :max="10" size="small" :disabled="busy === 'loginAll'"
                           style="width: 100px" @update:model-value="(v) => setLoginParallel(v || 1)" />
          <span v-if="setupRun.total" class="hint">{{ setupRun.done }}/{{ setupRun.total }}</span>
        </div>
      </li>
    </ol>

    <div v-if="setupLog.length" class="max-h-60 space-y-1 overflow-auto rounded-lg bg-slate-50 p-3 text-xs dark:bg-zinc-800">
      <div v-for="(l, i) in setupLog" :key="i">
        <b :class="l.ok === true ? 'text-emerald-600' : l.ok === false ? 'text-rose-600' : ''">{{ l.ok === true ? '✓' : l.ok === false ? '✗' : '…' }} {{ l.name }}</b>
        <span class="hint">: {{ l.steps.join(' · ') }}</span>
      </div>
    </div>

    <div class="flex flex-wrap items-center gap-2 border-t border-slate-200 pt-3 dark:border-zinc-700">
      <span class="hint mr-1">Khác:</span>
      <el-button size="small" :loading="busy === 'connectAll'" @click="connectAll">Bật VPN (US) tất cả</el-button>
      <el-button size="small" :loading="busy === 'openAll'" @click="openAll">Mở Chrome tất cả</el-button>
      <el-button v-if="!rot?.on" size="small" :disabled="busy === 'loginAll'" @click="loginAll({ onlyNotReady: false })">Làm lại cho mọi tài khoản</el-button>
      <el-button v-if="status?.orphanProfiles" size="small" type="danger" plain :loading="busy === 'clean'" @click="cleanProfiles">
        Dọn {{ status.orphanProfiles }} hồ sơ Chrome thừa
      </el-button>
    </div>
  </div>
</template>
