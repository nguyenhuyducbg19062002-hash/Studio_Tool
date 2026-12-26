<script setup>
import { ref, onActivated } from 'vue'
import { useVeo } from '../composables/useVeo'
import { usePolling } from '../composables/usePolling'
import PageHeader from '../components/PageHeader.vue'
import VeoAccountsPanel from '../components/veo/VeoAccountsPanel.vue'
import VeoCaptchaPanel from '../components/veo/VeoCaptchaPanel.vue'

/** Veo (Google Flow): tài khoản Google, Chrome captcha, cài đặt. Kịch bản hàng loạt chọn Veo ở Cấu hình chạy của dự án. */
const veo = useVeo()
const tab = ref('accounts')

onActivated(() => veo.load())
usePolling(veo.load, 8000) // rời trang / cửa sổ ẩn thì dừng; lượt trước chưa xong thì bỏ lượt

</script>

<template>
  <div class="mx-auto max-w-7xl p-6 lg:p-8">
    <PageHeader title="Veo (Google Flow)" subtitle="Tài khoản Google Flow, captcha và cài đặt tạo video Veo / Omni" icon="VideoPlay">
      <span class="text-sm" :class="veo.running.value ? 'text-emerald-600' : 'text-amber-600'">{{ veo.status.value?.state || '…' }}</span>
    </PageHeader>

    <el-tabs v-model="tab" class="card px-5 pb-5 pt-2">
      <el-tab-pane name="accounts" label="Tài khoản Google">
        <VeoAccountsPanel :active="tab === 'accounts'" />
      </el-tab-pane>
      <el-tab-pane name="captcha" label="Captcha & cài đặt" lazy>
        <VeoCaptchaPanel :active="tab === 'captcha'" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>
