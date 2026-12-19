<script setup>
import PageHeader from '../components/PageHeader.vue'
import MuseCard from '../components/MuseCard.vue'

/** Muse (muse.ai): quản lý nhiều tài khoản Muse (email + cookie), cài VPN, đăng nhập. Kịch bản hàng loạt chọn nguồn Muse ở Cấu hình chạy. */
</script>

<template>
  <div class="mx-auto max-w-7xl p-6 lg:p-8">
    <PageHeader title="Muse (muse.ai)" subtitle="Quản lý nhiều tài khoản Muse, cài VPN và đăng nhập bằng cookie" icon="VideoCamera" />
    <MuseCard />
  </div>
</template>
