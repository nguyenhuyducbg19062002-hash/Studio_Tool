<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import PageHeader from '../components/PageHeader.vue'
import MuseAccountsTable from '../components/muse/MuseAccountsTable.vue'
import MuseLoginAllPanel from '../components/muse/MuseLoginAllPanel.vue'
import MuseImportPanel from '../components/muse/MuseImportPanel.vue'
import MuseSettingsForm from '../components/muse/MuseSettingsForm.vue'
import { useMuse } from '../composables/useMuse'

/**
 * Muse (muse.ai): nhiều tài khoản, mỗi tài khoản một hồ sơ Chrome riêng (tạo khi thêm, xoá khi xoá). Bảng tài khoản ở trên,
 * các việc theo thẻ: Đăng nhập tất cả · Nhập tài khoản · Cài đặt. Kịch bản hàng loạt chọn nguồn Muse ở Cấu hình chạy.
 */
const { busy, loading, load, addOne } = useMuse()
const tab = ref('login')
let timer = null

onMounted(() => {
  load(false)
  timer = setInterval(() => { if (!busy.value) load(false) }, 15000)
})
onUnmounted(() => clearInterval(timer))
</script>

<template>
  <div class="mx-auto max-w-7xl space-y-6 p-6 lg:p-8">
    <PageHeader title="Muse (muse.ai)" subtitle="Mỗi tài khoản một hồ sơ Chrome riêng · tạo video bằng lượt Muse (~5 video/tuần/tài khoản)" icon="VideoCamera">
      <el-button :loading="loading" @click="load(true, false)">Kiểm tra đăng nhập</el-button>
      <el-button :loading="busy === 'add'" @click="addOne">+ Thêm 1 tài khoản</el-button>
    </PageHeader>

    <MuseAccountsTable />

    <section class="card p-4 sm:p-6">
      <el-tabs v-model="tab">
        <el-tab-pane label="Đăng nhập tất cả" name="login"><MuseLoginAllPanel /></el-tab-pane>
        <el-tab-pane label="Nhập tài khoản" name="import"><MuseImportPanel /></el-tab-pane>
        <el-tab-pane label="Cài đặt" name="settings"><MuseSettingsForm /></el-tab-pane>
      </el-tabs>
    </section>
  </div>
</template>
