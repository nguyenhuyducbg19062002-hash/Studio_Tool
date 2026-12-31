<script setup>
import { onMounted, onBeforeUnmount, ref } from 'vue'

/**
 * Cánh hoa mai/đào rơi nhẹ trên canvas (nền màn đăng nhập Tết).
 * Nhẹ máy: ít phần tử, chỉ transform + opacity, requestAnimationFrame, tạm dừng khi ẩn tab,
 * dọn sạch khi rời màn. Máy bật "giảm chuyển động" thì không vẽ gì (giữ tông màu tĩnh của nền).
 */
const canvas = ref(null)
const reduce = !!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
const COLORS = ['#f6b4c0', '#ef7f95', '#e23b4e', '#ffd36b', '#f3c969']

let ctx = null
let raf = 0
let w = 0
let h = 0
let last = 0
let petals = []

function rand(a, b) { return a + Math.random() * (b - a) }

function spawn(initial) {
  return {
    x: rand(0, w || window.innerWidth),
    y: initial ? rand(0, h || window.innerHeight) : rand(-40, -8),
    s: rand(5, 11),
    vy: rand(16, 42), // px/giây
    sway: rand(10, 26),
    phase: rand(0, Math.PI * 2),
    pSpeed: rand(0.5, 1.4),
    rot: rand(0, Math.PI * 2),
    rSpeed: rand(-0.8, 0.8),
    alpha: rand(0.45, 0.85),
    color: COLORS[(Math.random() * COLORS.length) | 0]
  }
}

function resize() {
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  w = canvas.value.clientWidth || window.innerWidth
  h = canvas.value.clientHeight || window.innerHeight
  canvas.value.width = Math.round(w * dpr)
  canvas.value.height = Math.round(h * dpr)
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  const target = Math.max(14, Math.min(34, Math.round((w * h) / 42000)))
  while (petals.length < target) petals.push(spawn(true))
  if (petals.length > target) petals.length = target
}

function drawPetal(p) {
  ctx.save()
  ctx.translate(p.x, p.y)
  ctx.rotate(p.rot)
  ctx.globalAlpha = p.alpha
  ctx.fillStyle = p.color
  const s = p.s
  ctx.beginPath()
  ctx.moveTo(0, -s)
  ctx.bezierCurveTo(s * 0.85, -s * 0.55, s * 0.85, s * 0.55, 0, s)
  ctx.bezierCurveTo(-s * 0.85, s * 0.55, -s * 0.85, -s * 0.55, 0, -s)
  ctx.fill()
  ctx.restore()
}

function frame(t) {
  raf = requestAnimationFrame(frame)
  const dt = Math.min(0.05, last ? (t - last) / 1000 : 0.016)
  last = t
  ctx.clearRect(0, 0, w, h)
  for (const p of petals) {
    p.phase += p.pSpeed * dt
    p.y += p.vy * dt
    p.x += Math.sin(p.phase) * p.sway * dt
    p.rot += p.rSpeed * dt
    if (p.y > h + 16) { Object.assign(p, spawn(false)); p.x = rand(0, w) }
    drawPetal(p)
  }
}

/** Chỉ chạy khi cửa sổ đang hiện (bấm sang app khác → đứng yên, không tốn CPU/GPU). */
function onVisibility() {
  cancelAnimationFrame(raf)
  raf = 0
  last = 0
  if (!document.hidden && !reduce) raf = requestAnimationFrame(frame)
}

onMounted(() => {
  ctx = canvas.value.getContext('2d')
  resize()
  window.addEventListener('resize', resize)
  document.addEventListener('visibilitychange', onVisibility)
  onVisibility()
})
onBeforeUnmount(() => {
  cancelAnimationFrame(raf)
  window.removeEventListener('resize', resize)
  document.removeEventListener('visibilitychange', onVisibility)
  petals = []
})
</script>

<template>
  <canvas ref="canvas" class="pointer-events-none absolute inset-0 h-full w-full" aria-hidden="true" />
</template>
