<script setup>
import { computed, watch } from 'vue'
import { useVeo } from '../../composables/useVeo'

/**
 * Phần “Nền tảng tạo video” trong Cấu hình chạy của dự án: Veo / Seedance, model + tài khoản Veo,
 * “Veo lỗi thì chuyển sang Seedance”. Sửa các trường engine / veoModel / veoAccounts / veoFallback của settings.
 */
const props = defineProps({ settings: { type: Object, required: true } })
const veo = useVeo()
const s = props.settings

watch(() => s.engine, (e) => e === 'VEO' && veo.load(), { immediate: true })
const model = computed(() => veo.models.value.find((m) => m.id === s.veoModel))
const accountOptions = computed(() => veo.accountsFor(s.veoModel))
</script>

<template>
  <div class="mb-4 rounded-xl bg-sky-50/70 p-4 ring-1 ring-inset ring-sky-100 dark:bg-sky-500/5 dark:ring-sky-500/20">
    <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div class="sm:col-span-2">
        <label class="field-label">Nền tảng tạo video</label>
        <el-radio-group v-model="s.engine">
          <el-radio-button value="VEO">Veo (Google Flow)</el-radio-button>
          <el-radio-button value="SEEDANCE">Seedance</el-radio-button>
        </el-radio-group>
      </div>
      <template v-if="s.engine === 'VEO'">
        <div class="sm:col-span-2">
          <label class="field-label">Model Veo</label>
          <el-select v-model="s.veoModel" class="w-full">
            <el-option v-for="m in veo.models.value" :key="m.id" :label="m.name" :value="m.id">
              <span>{{ m.name }}</span><span class="hint ml-2">{{ m.note }}</span>
            </el-option>
          </el-select>
        </div>
        <div class="sm:col-span-2">
          <label class="field-label">Tài khoản Google Flow</label>
          <el-select v-model="s.veoAccounts" class="w-full" multiple collapse-tags collapse-tags-tooltip clearable
            :placeholder="veo.running.value ? 'Mọi tài khoản Pro / Ultra' : 'Engine Veo chưa chạy'">
            <el-option v-for="a in accountOptions" :key="a.name" :label="a.name" :value="a.name">
              <span>{{ a.name }}</span><span class="hint ml-2">{{ a.type }}<template v-if="a.status === 'expired'"> · hết phiên</template></span>
            </el-option>
          </el-select>
        </div>
      </template>
    </div>
    <template v-if="s.engine === 'VEO'">
      <div class="mt-3 flex flex-wrap items-center gap-3">
        <el-checkbox v-model="s.veoFallback">Veo lỗi không làm được video thì tự chuyển clip đó sang Seedance (nguồn chọn bên dưới)</el-checkbox>
        <span class="hint">
          Engine Veo:
          <b v-if="veo.running.value" class="text-emerald-600">đang chạy</b>
          <b v-else class="text-amber-600">{{ veo.status.value?.state || 'chưa rõ' }}</b>
          · {{ veo.accounts.value.length }} tài khoản ·
          <router-link to="/veo" class="text-sky-600 underline">quản lý tài khoản / proxy</router-link>
          · <a class="cursor-pointer text-sky-600 underline" @click="veo.load()">tải lại</a>
        </span>
      </div>
      <p class="hint mt-2">
        Veo: ảnh tham chiếu gửi thẳng từ máy (engine tự tải lên đúng tài khoản nhận clip), video 720p.
        {{ model ? model.name + ': ' + model.note + '.' : '' }}
        Engine tự chia clip cho các tài khoản rảnh và bỏ qua tài khoản lỗi đăng nhập / hết credit.
        <template v-if="s.veoFallback">Clip Veo không làm được (nội dung bị chặn, hết lượt thử, hết tài khoản, quá số ảnh…) được chạy lại bằng Seedance – cấu hình Seedance bên dưới dùng cho các clip đó.</template>
        <template v-else>Tắt chuyển Seedance: clip Veo lỗi sẽ báo lỗi; lỗi tài khoản thì dự án tạm dừng.</template>
        Bấm “Làm lại” một clip đã chuyển thì clip thử Veo lại từ đầu.
      </p>
    </template>
  </div>
  <div v-if="s.engine === 'SEEDANCE' || s.veoFallback" class="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
    {{ s.engine === 'VEO' ? 'Seedance dự phòng (khi Veo lỗi)' : 'Seedance' }}
  </div>
</template>
