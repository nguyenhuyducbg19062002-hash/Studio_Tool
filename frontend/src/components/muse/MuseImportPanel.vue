<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useMuse } from '../../composables/useMuse'

/** Nhập nhiều tài khoản một lần (mỗi tài khoản tạo luôn hồ sơ Chrome riêng) + chia proxy riêng. */
const { busy, importText, assignProxies, loginAll } = useMuse()

const text = ref('')
const autoLogin = ref(true)
const proxyText = ref('')
const proxyOnlyEmpty = ref(true)

async function doImport() {
  if (!text.value.trim()) return ElMessage.warning('Dán các dòng tài khoản vào ô trên')
  const r = await importText(text.value)
  if (!r) return
  text.value = ''
  if (autoLogin.value) await loginAll()
}

async function doProxies() {
  if (!proxyText.value.trim()) return ElMessage.warning('Dán danh sách proxy (mỗi dòng 1)')
  if (await assignProxies(proxyText.value, proxyOnlyEmpty.value)) proxyText.value = ''
}
</script>

<template>
  <div class="grid gap-6 lg:grid-cols-2">
    <div>
      <div class="mb-1 text-sm font-semibold">Dán tài khoản</div>
      <el-input v-model="text" type="textarea" :autosize="{ minRows: 6, maxRows: 14 }" spellcheck="false"
        placeholder="email@hotmail.com|mật khẩu|refresh_token|client_id&#10;email | https://…link đọc OTP…&#10;email | link OTP | hatch_sess=…&#10;(thêm | host:cổng:user:pass ở cuối nếu có proxy riêng)" />
      <ul class="hint mt-2 list-disc space-y-0.5 pl-5">
        <li><b>Hotmail/Outlook</b> <code>email|pass|refresh_token|client_id</code>: app đọc mã qua API likemmo, không mở web
          (mật khẩu + refresh token hộp thư được gửi sang likemmo.tech để đọc thư).</li>
        <li><b>Email + link OTP</b> (tuan89, tempmail.plus…): app đọc mã từ hộp thư tạm bên bán. Các cột ngăn bằng <code>|</code> hoặc Tab (dán thẳng từ Excel).</li>
        <li><b>Cookie</b> <code>hatch_sess=…</code>: đăng nhập ngay không cần mã.</li>
      </ul>
      <div class="mt-3 flex flex-wrap items-center gap-3">
        <el-button type="primary" :loading="busy === 'import'" :disabled="busy === 'loginAll'" @click="doImport">Nhập tài khoản</el-button>
        <el-checkbox v-model="autoLogin">Nhập xong đăng nhập tất cả</el-checkbox>
      </div>
    </div>

    <div>
      <div class="mb-1 text-sm font-semibold">Proxy riêng (tuỳ chọn)</div>
      <el-input v-model="proxyText" type="textarea" :autosize="{ minRows: 6, maxRows: 14 }" spellcheck="false"
        placeholder="Mỗi dòng 1 proxy Mỹ: host:cổng · host:cổng:user:pass · user:pass@host:cổng" />
      <p class="hint mt-2">
        Chia lần lượt proxy 1 → tài khoản 1, proxy 2 → tài khoản 2… Tài khoản có proxy thì Chrome đi qua proxy đó (mỗi tài khoản một IP
        riêng chắc chắn), không cần Urban VPN.
      </p>
      <div class="mt-3 flex flex-wrap items-center gap-3">
        <el-button :loading="busy === 'proxies'" @click="doProxies">Chia proxy</el-button>
        <el-checkbox v-model="proxyOnlyEmpty">Chỉ tài khoản chưa có proxy</el-checkbox>
      </div>
    </div>
  </div>
</template>
