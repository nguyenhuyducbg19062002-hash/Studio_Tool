<template>
  <div class="countdown" role="status" aria-live="off">
    <b>{{ title }}</b> {{ left > 0 ? text : ending }} <span v-if="left > 0" class="left">{{ clock }}</span>
  </div>
</template>

<script setup>
// Đếm ngược khi bị thu quyền / đăng xuất / mất mạng. Giờ thật do backend đếm (AccessGuard); ở đây chỉ nhích từng giây giữa hai
// lần hỏi cho khỏi giật.
import { computed, onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps({ countdown: { type: Object, required: true } })
const left = ref(0)
watch(() => props.countdown, (c) => { left.value = c.secondsLeft }, { immediate: true })
const timer = setInterval(() => { if (left.value > 0) left.value-- }, 1000)
onBeforeUnmount(() => clearInterval(timer))

const clock = computed(() => `${Math.floor(left.value / 60)}:${String(left.value % 60).padStart(2, '0')}`)
const ending = computed(() => (props.countdown.cause === 'OFFLINE' || props.countdown.closesApp ? 'App đang lưu và tự tắt.' : 'Đang dừng việc.'))
const title = computed(() => (props.countdown.cause === 'OFFLINE' ? 'Mất kết nối mạng.' : 'Việc đang chờ vẫn chạy ngầm.'))
const text = computed(() => {
  if (props.countdown.cause === 'OFFLINE') return 'App vẫn dùng được; chưa có mạng lại thì app tự tắt sau'
  return props.countdown.closesApp ? 'Chưa đăng nhập lại thì dừng việc và tắt app sau' : 'Chưa đăng nhập lại thì dừng việc sau'
})
</script>

<style scoped>
.countdown {
  padding: 9px 12px;
  border-radius: 10px;
  font-size: 13px;
  line-height: 1.45;
  color: #7a2e00;
  background: #fff3d6;
  border: 1px solid #e6b94f;
}
.left { font-weight: 800; font-variant-numeric: tabular-nums; }
</style>
