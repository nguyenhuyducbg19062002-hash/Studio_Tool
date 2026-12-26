<script setup>
import { computed } from 'vue'
import { useMuse } from '../../composables/useMuse'

/**
 * Đăng nhập tất cả: làm xong 1 tài khoản (Urban VPN Mỹ + đăng nhập) → hồ sơ đó thành mẫu, app chép Urban VPN sang các hồ sơ
 * khác rồi đăng nhập lần lượt (cookie / mã qua likemmo / link hộp thư tạm).
 */
const { status, busy, setupLog, setupRun, loginParallel, setLoginParallel, accounts, addOne, loginAll, connectAll, openAll, cleanProfiles } = useMuse()

const template = computed(() => status.value?.vpnTemplate)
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
      <li class="rounded-xl p-4 ring-1 ring-inset ring-slate-200 dark:ring-zinc-700">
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
      <el-button size="small" :disabled="busy === 'loginAll'" @click="loginAll({ onlyNotReady: false })">Làm lại cho mọi tài khoản</el-button>
      <el-button v-if="status?.orphanProfiles" size="small" type="danger" plain :loading="busy === 'clean'" @click="cleanProfiles">
        Dọn {{ status.orphanProfiles }} hồ sơ Chrome thừa
      </el-button>
    </div>
  </div>
</template>
