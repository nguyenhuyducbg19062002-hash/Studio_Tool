<script setup>
import { computed } from 'vue'

// Pháo giấy một lần khi đăng nhập thành công — CSS thuần, tự dừng. Ẩn khi máy bật "giảm chuyển động".
const COLORS = ['#c8102e', '#e6b94f', '#f6b4c0', '#f3c969', '#ff6b78']
const pieces = computed(() =>
  Array.from({ length: 22 }, (_, i) => ({
    left: Math.round((i / 22) * 100 + (Math.random() * 5 - 2.5)),
    delay: (Math.random() * 0.5).toFixed(2),
    dur: (1.9 + Math.random() * 1.3).toFixed(2),
    rot: Math.round(Math.random() * 360),
    color: COLORS[i % COLORS.length],
    round: Math.random() > 0.5
  }))
)
</script>

<template>
  <div class="confetti" aria-hidden="true">
    <span
      v-for="(p, i) in pieces"
      :key="i"
      :style="{
        left: p.left + '%',
        background: p.color,
        animationDelay: p.delay + 's',
        animationDuration: p.dur + 's',
        transform: 'rotate(' + p.rot + 'deg)',
        borderRadius: p.round ? '50%' : '2px'
      }"
    />
  </div>
</template>

<style scoped>
.confetti { position: absolute; inset: -10px 0 auto 0; height: 0; pointer-events: none; z-index: 3; }
.confetti span {
  position: absolute;
  top: -12px;
  width: 8px;
  height: 10px;
  opacity: 0;
  animation-name: tet-drop;
  animation-timing-function: cubic-bezier(0.3, 0.2, 0.4, 1);
  animation-iteration-count: 1;
  animation-fill-mode: forwards;
}
@keyframes tet-drop {
  0% { opacity: 0; transform: translateY(-10px) rotate(0deg); }
  10% { opacity: 1; }
  100% { opacity: 0; transform: translateY(220px) rotate(320deg); }
}
@media (prefers-reduced-motion: reduce) { .confetti { display: none; } }
</style>
