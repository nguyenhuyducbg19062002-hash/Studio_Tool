<script setup>
// Hai lồng đèn đỏ – gold treo đung đưa hai góc đầu màn đăng nhập Tết (SVG + CSS).
// Chỉ CSS animation nên tự tắt chuyển động khi máy bật "giảm chuyển động".
</script>

<template>
  <div class="pointer-events-none absolute inset-x-0 top-0" aria-hidden="true">
    <svg class="lantern left" viewBox="0 0 60 96" fill="none">
      <line x1="30" y1="0" x2="30" y2="12" stroke="#b8860b" stroke-width="2" />
      <ellipse cx="30" cy="48" rx="22" ry="27" fill="#d4213b" />
      <ellipse cx="30" cy="48" rx="22" ry="27" fill="url(#tlg)" />
      <rect x="16" y="18" width="28" height="7" rx="3" fill="#e6b94f" />
      <rect x="16" y="71" width="28" height="7" rx="3" fill="#e6b94f" />
      <path d="M26 24 V72 M34 24 V72" stroke="#f3c969" stroke-width="1.4" opacity=".6" />
      <path d="M30 78 V92 M26 78 V90 M34 78 V90" stroke="#e6b94f" stroke-width="2" stroke-linecap="round" />
      <defs>
        <radialGradient id="tlg" cx="40%" cy="38%" r="70%">
          <stop offset="0%" stop-color="#ff6b78" />
          <stop offset="100%" stop-color="#9c0c1f" />
        </radialGradient>
      </defs>
    </svg>
    <svg class="lantern right" viewBox="0 0 60 96" fill="none">
      <line x1="30" y1="0" x2="30" y2="12" stroke="#b8860b" stroke-width="2" />
      <ellipse cx="30" cy="48" rx="22" ry="27" fill="#d4213b" />
      <ellipse cx="30" cy="48" rx="22" ry="27" fill="url(#tlg2)" />
      <rect x="16" y="18" width="28" height="7" rx="3" fill="#e6b94f" />
      <rect x="16" y="71" width="28" height="7" rx="3" fill="#e6b94f" />
      <path d="M26 24 V72 M34 24 V72" stroke="#f3c969" stroke-width="1.4" opacity=".6" />
      <path d="M30 78 V92 M26 78 V90 M34 78 V90" stroke="#e6b94f" stroke-width="2" stroke-linecap="round" />
      <defs>
        <radialGradient id="tlg2" cx="40%" cy="38%" r="70%">
          <stop offset="0%" stop-color="#ff6b78" />
          <stop offset="100%" stop-color="#9c0c1f" />
        </radialGradient>
      </defs>
    </svg>
  </div>
</template>

<style scoped>
.lantern {
  position: absolute;
  top: -6px;
  width: 46px;
  filter: drop-shadow(0 6px 10px rgba(90, 7, 20, 0.22));
  transform-origin: 50% -8px;
}
.lantern.left { left: 18px; animation: tet-sway 4.6s ease-in-out infinite; }
.lantern.right { right: 18px; animation: tet-sway 4.6s ease-in-out infinite reverse; animation-delay: -1.4s; }
@keyframes tet-sway {
  0%, 100% { transform: rotate(-5deg); }
  50% { transform: rotate(5deg); }
}
/* màn hẹp: giấu để lồng đèn không chạm thẻ đăng nhập */
@media (max-width: 480px) { .lantern { display: none; } }
@media (prefers-reduced-motion: reduce) {
  .lantern { animation: none !important; }
}
</style>
