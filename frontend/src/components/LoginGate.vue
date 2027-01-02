<template>
  <div class="gate">
    <TetPetals class="layer" />
    <TetLanterns />
    <TetConfetti v-if="celebrate" />

    <div class="box">
      <div class="badge">🧧</div>
      <div class="brand">Studio Tool</div>
      <p class="sub">Đăng nhập bằng tài khoản được cấp. Mỗi máy dùng một tài khoản.</p>

      <!-- Bị thu quyền giữa phiên: lời nhắc nhẹ nhàng (không phải lỗi) thay vì màn đăng nhập trống trơn.
           App không thoát, việc nền đang chạy vẫn chạy nốt và giữ kết quả. -->
      <div v-if="lastClose && !closing" class="ended">Lần trước app tự tắt. {{ lastClose }}</div>
      <div v-if="gone" class="ended">Studio Tool đã tắt. Mở lại app rồi đăng nhập.</div>
      <div v-else-if="closing || (!checking && (sessionEnded || why))" class="ended">
        {{ closing ? 'App đang lưu và tắt. Mở lại sau ít giây rồi đăng nhập.' : why || 'Phiên đã kết thúc. Đăng nhập lại để dùng tiếp.' }}
      </div>
      <AccessCountdown v-if="countdown && !closing && !gone" class="count" :countdown="countdown" />

      <div v-if="checking" class="muted center">Đang kiểm tra tài khoản…</div>

      <!-- đổi mật khẩu khi đăng nhập bằng mật khẩu tạm -->
      <div v-else-if="entering" class="muted center">{{ entering }}</div>

      <template v-else-if="mustChange">
        <p class="sub">Mật khẩu này là tạm thời. Đặt mật khẩu mới để vào app.</p>
        <form @submit.prevent="changePassword">
          <input v-model="newPass" type="password" placeholder="Mật khẩu mới (≥ 8 ký tự)" autocomplete="new-password" :disabled="busy" />
          <input v-model="newPass2" type="password" placeholder="Nhập lại mật khẩu mới" autocomplete="new-password" :disabled="busy" />
          <button :disabled="locked || !!passHint">{{ busy ? 'Đang đổi…' : 'Đổi mật khẩu & vào app' }}</button>
          <p v-if="passHint" class="muted">{{ passHint }}</p>
        </form>
        <div v-if="msg" class="msg">{{ msg }}</div>
      </template>

      <template v-else>
        <form @submit.prevent="submit">
          <input v-model="username" placeholder="Tên đăng nhập" autocomplete="username" :disabled="busy" />
          <input v-model="password" type="password" placeholder="Mật khẩu" autocomplete="current-password" :disabled="busy" />
          <button :disabled="locked || !username || !password">{{ busy ? 'Đang đăng nhập…' : 'Đăng nhập' }}</button>
        </form>
        <div v-if="msg" class="msg">{{ msg }}</div>
        <div class="foot">
          <a v-if="server" class="link" :href="server" target="_blank" rel="noopener">Quên mật khẩu?</a>
          <button class="link" :disabled="busy" @click="check('retry')">Thử lại</button>
        </div>
      </template>

      <div class="greeting">Chúc Mừng Năm Mới · Tết 2027</div>
    </div>
  </div>
</template>

<script setup>
// Cổng đăng nhập App Manager cho Studio Tool (giao diện Tết 2027). Ba trạng thái: kiểm tra / đăng nhập /
// đổi mật khẩu tạm. Mọi lệnh gọi API dùng { silent: true } để tự hiện lỗi trong màn này.
import { computed, onMounted, ref } from 'vue'
import api from '../api'
import AccessCountdown from './AccessCountdown.vue'
import TetPetals from './festive/TetPetals.vue'
import TetLanterns from './festive/TetLanterns.vue'
import TetConfetti from './festive/TetConfetti.vue'

const props = defineProps({
  sessionEnded: { type: Boolean, default: false },
  reason: { type: String, default: '' },
  countdown: { type: Object, default: null },
  closing: { type: Boolean, default: false },
  gone: { type: Boolean, default: false },
  lastClose: { type: String, default: '' },
})
const emit = defineEmits(['licensed'])
const reduce = !!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

const checking = ref(true)
const busy = ref(false)
const username = ref('')
const password = ref('')
const msg = ref('')
const server = ref('')
/** Vì sao đang ở màn đăng nhập (bị khóa, máy khác, hết hạn…): luôn hiện, riêng với lỗi của lần bấm Đăng nhập. */
const statusMsg = ref('')
const why = computed(() => statusMsg.value || props.reason)
const mustChange = ref(false)
const newPass = ref('')
const newPass2 = ref('')
const celebrate = ref(false)
/** Đã được vào: thay form bằng câu này trong lúc chờ pháo giấy. */
const entering = ref('')
const locked = computed(() => busy.value || props.closing)
/** Vì sao nút đổi mật khẩu đang mờ. */
const passHint = computed(() => {
  if (newPass.value.length < 8) return `Mật khẩu mới cần ít nhất 8 ký tự${newPass.value ? ` (đang có ${newPass.value.length})` : ''}.`
  if (!newPass2.value) return 'Nhập lại mật khẩu mới lần nữa.'
  return newPass.value !== newPass2.value ? 'Hai ô mật khẩu chưa giống nhau.' : ''
})

/** Pháo giấy một lần rồi mở app. Máy giảm chuyển động thì vào app ngay. */
function done(text, typed = true) {
  entering.value = text
  if (reduce) return emit('licensed', typed)
  celebrate.value = true
  setTimeout(() => emit('licensed', typed), 1100)
}

async function check(force) {
  checking.value = !force && checking.value
  busy.value = !!force
  try {
    const s = await api.get('/license/status', { params: { force: !!force }, silent: true })
    server.value = s.server || ''
    if (s.allowed) return done('Đang mở app…', force === 'retry')
    statusMsg.value = s.message || ''
  } catch {
    msg.value = 'Không kết nối được máy chủ đăng nhập. Kiểm tra mạng rồi bấm Thử lại.'
  } finally {
    checking.value = false
    busy.value = false
  }
}

async function submit() {
  busy.value = true
  msg.value = ''
  try {
    const s = await api.post('/license/login', { username: username.value.trim(), password: password.value }, { silent: true })
    server.value = s.server || server.value
    if (s.allowed) { password.value = ''; return done('Đang mở app…') }
    if (s.mustChange) { mustChange.value = true; msg.value = ''; return } // giữ mật khẩu hiện tại làm mật khẩu tạm để đổi
    msg.value = s.error || s.message || 'Đăng nhập không thành công.'
  } catch (e) {
    msg.value = e.message
  } finally {
    busy.value = false
  }
}

async function changePassword() {
  if (passHint.value) return
  busy.value = true
  msg.value = ''
  try {
    const s = await api.post('/license/change-password', { username: username.value.trim(), current: password.value, next: newPass.value }, { silent: true })
    if (s.allowed) { password.value = ''; newPass.value = ''; newPass2.value = ''; return done('Đã đổi mật khẩu, đang mở app…') }
    msg.value = s.error || 'Đổi mật khẩu không thành công.'
  } catch (e) {
    msg.value = e.message
  } finally {
    busy.value = false
  }
}

onMounted(() => check(true)) // mở app: hỏi trạng thái một lần có force theo hợp đồng backend
</script>

<style scoped>
.gate {
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: flex;
  overflow: hidden auto; /* cửa sổ thấp thì cuộn được */
  padding: 16px;
  background: var(--gate-bg);
  color: var(--gate-text, #3a0d12);
}
.layer { z-index: 0; }
.box {
  position: relative;
  z-index: 2;
  width: 100%;
  max-width: 372px;
  margin: auto;
  background: var(--gate-card, #fffdf9);
  border: 1px solid color-mix(in srgb, var(--accent-gold, #e6b94f) 60%, transparent);
  border-radius: 22px;
  padding: 30px 26px;
  box-shadow: 0 22px 50px rgba(90, 7, 20, 0.22), 0 0 0 1px color-mix(in srgb, var(--accent-gold, #e6b94f) 30%, transparent);
  text-align: center;
}
.badge {
  width: 48px;
  height: 48px;
  margin: 0 auto 10px;
  display: grid;
  place-items: center;
  font-size: 24px;
  border-radius: 16px;
  background: linear-gradient(135deg, #e23b4e, #9c0c1f);
  box-shadow: 0 4px 14px rgba(200, 16, 46, 0.4), 0 0 0 2px color-mix(in srgb, var(--accent-gold, #e6b94f) 55%, transparent);
}
.brand { font-size: 22px; font-weight: 800; color: var(--accent-red, #c8102e); }
.sub { color: var(--gate-muted, #8a5a52); margin: 6px 0 20px; font-size: 13px; }
form { display: flex; flex-direction: column; gap: 10px; text-align: left; }
input {
  font: inherit;
  padding: 10px 12px;
  border: 1px solid color-mix(in srgb, var(--accent-gold, #e6b94f) 50%, #d8c7a0);
  border-radius: 10px;
  background: #fffdfa;
  color: var(--gate-text, #3a0d12);
}
input:focus { outline: none; border-color: var(--accent-red, #c8102e); box-shadow: 0 0 0 3px rgba(200, 16, 46, 0.14); }
button {
  font: inherit;
  padding: 10px;
  border: none;
  border-radius: 10px;
  background: linear-gradient(135deg, var(--accent-red, #c8102e), #9c0c1f);
  color: #fff;
  font-weight: 700;
  cursor: pointer;
}
button:disabled { opacity: 0.5; cursor: default; }
.msg { margin-top: 12px; color: #b00; font-size: 13px; text-align: left; }
.ended {
  margin: 0 0 18px;
  padding: 9px 12px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--accent-red, #c8102e);
  background: color-mix(in srgb, var(--accent-gold, #e6b94f) 18%, transparent);
  border: 1px solid color-mix(in srgb, var(--accent-gold, #e6b94f) 55%, transparent);
}
.count { margin: 0 0 18px; text-align: left; }
.foot { display: flex; justify-content: space-between; align-items: center; margin-top: 16px; }
.muted { color: var(--gate-muted, #8a5a52); font-size: 12px; }
.center { text-align: center; padding: 20px 0; }
.link { background: none; color: var(--accent-red, #c8102e); padding: 0; font-size: 12px; width: auto; font-weight: 600; }
.greeting {
  margin-top: 20px;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.04em;
  color: var(--accent-red, #c8102e);
}
</style>
