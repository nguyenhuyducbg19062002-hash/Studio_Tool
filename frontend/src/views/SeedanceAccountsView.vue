<script setup>
import { onMounted } from 'vue'
import { usePolling } from '../composables/usePolling'
import PageHeader from '../components/PageHeader.vue'
import Api888AccountsTable from '../components/api888/Api888AccountsTable.vue'
import Api888ThreadsPanel from '../components/api888/Api888ThreadsPanel.vue'
import OneRouteCard from '../components/oneroute/OneRouteCard.vue'
import VippromptCard from '../components/vipprompt/VippromptCard.vue'
import { useApi888Accounts } from '../composables/useApi888Accounts'

/**
 * Tài khoản Seedance: nhiều tài khoản 888API chạy song song (tổng luồng chia đều, tự chia lại khi hết tiền / thêm tài khoản).
 * BytePlus / BOTSD / boyesir vẫn cấu hình ở Cài đặt.
 */
const { busy, load } = useApi888Accounts()
onMounted(() => load(false))
usePolling(() => { if (!busy.value) load() }, 5000)
</script>

<template>
  <div class="mx-auto max-w-7xl space-y-6 p-6 lg:p-8">
    <PageHeader title="Tài khoản Seedance" subtitle="888API nhiều tài khoản (tự chia luồng) · 1Route (video Seedance + ảnh) · Vipprompt 狼帧" icon="Key">
      <router-link to="/settings"><el-button>BytePlus · BOTSD · boyesir ở Cài đặt</el-button></router-link>
    </PageHeader>
    <Api888AccountsTable />
    <section class="card p-4 sm:p-6"><Api888ThreadsPanel /></section>
    <OneRouteCard />
    <VippromptCard />
  </div>
</template>
