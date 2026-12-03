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
/** Luồng video thực tế = min(Chạy song song của dự án, số tài khoản dùng được × luồng mỗi tài khoản). */
const perAccount = computed(() => veo.status.value?.videoThreadsPerAccount ?? 20)
const usableCount = computed(() => {
  const chosen = s.veoAccounts?.length ? s.veoAccounts : null
  return accountOptions.value.filter((a) => a.status !== 'expired' && !a.benchedUntil && (!chosen || chosen.includes(a.name))).length
})
const effectiveThreads = computed(() => Math.min(s.maxParallel || 1, usableCount.value * perAccount.value))
/** Model ảnh Banana trên Google Flow. */
const IMAGE_MODELS = [
  { id: 'banana-2.1', name: 'Banana 2.1', note: 'mới nhất' },
  { id: 'banana-pro', name: 'Banana Pro', note: 'chất lượng cao' },
  { id: 'banana-2-lite', name: 'Banana 2 Lite', note: 'nhanh' }
]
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
            :placeholder="veo.running.value ? 'Mọi tài khoản Pro / Ultra' : 'Chưa có tài khoản dùng được'">
            <el-option v-for="a in accountOptions" :key="a.name" :label="a.name" :value="a.name">
              <span>{{ a.name }}</span><span class="hint ml-2">{{ a.type }}<template v-if="a.status === 'expired'"> · hết phiên</template></span>
            </el-option>
          </el-select>
        </div>
      </template>
    </div>
    <template v-if="s.engine === 'VEO'">
      <div class="mt-4 grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
        <div class="sm:col-span-2">
          <label class="field-label">Tạo ảnh tham chiếu – Google Flow</label>
          <el-select v-model="s.veoImageModel" class="w-full">
            <el-option v-for="m in IMAGE_MODELS" :key="m.id" :label="m.name" :value="m.id">
              <span>{{ m.name }}</span><span class="hint ml-2">{{ m.note }}</span>
            </el-option>
          </el-select>
        </div>
        <p class="hint self-end pb-1.5 sm:col-span-4">Ảnh tham chiếu của dự án Veo tạo bằng Banana trên Google Flow (tài khoản Google ở trên, tỉ lệ ảnh theo tỉ lệ video) – không dùng BytePlus.</p>
      </div>
      <div class="mt-3 flex flex-wrap items-center gap-3">
        <span class="w-full rounded-lg bg-white/70 px-3 py-1.5 text-xs ring-1 ring-inset ring-sky-100 dark:bg-zinc-900/40 dark:ring-sky-500/20">
          ⚡ Luồng video chạy thực tế: <b>{{ effectiveThreads }}</b>
          = nhỏ nhất của “Chạy song song” dự án (<b>{{ s.maxParallel }}</b>) và {{ usableCount }} tài khoản × {{ perAccount }} luồng/tài khoản.
          <router-link to="/veo" class="text-sky-600 underline">Đổi luồng mỗi tài khoản</router-link>
        </span>
        <el-checkbox v-model="s.veoFallback">Veo lỗi không làm được video thì tự chuyển clip đó sang Seedance (nguồn chọn bên dưới)</el-checkbox>
        <span class="hint">
          Google Flow:
          <b :class="veo.running.value ? 'text-emerald-600' : 'text-amber-600'">{{ veo.status.value?.state || 'chưa rõ' }}</b> ·
          <router-link to="/veo" class="text-sky-600 underline">quản lý tài khoản / captcha / proxy</router-link>
          · <a class="cursor-pointer text-sky-600 underline" @click="veo.load()">tải lại</a>
        </span>
      </div>
      <p class="hint mt-2">
        Veo: ảnh tham chiếu gửi thẳng từ máy (app tự tải lên đúng tài khoản nhận clip), video 720p.
        {{ model ? model.name + ': ' + model.note + '.' : '' }}
        App tự chia clip cho các tài khoản rảnh; tài khoản hết phiên / hết credit / hết lượt ngày bị loại tạm và clip chuyển sang tài khoản khác.
        <template v-if="s.veoFallback">Clip Veo không làm được (nội dung bị chặn, hết lượt thử, hết tài khoản, quá số ảnh…) được chạy lại bằng Seedance – cấu hình ở mục “Seedance dự phòng” bên dưới dùng cho các clip đó.</template>
        <template v-else>Đang <b>tắt</b> chuyển Seedance (mặc định): clip Veo lỗi chỉ báo lỗi / thử lại bằng Veo; lỗi tài khoản (hết quota, hết phiên…) thì dự án tạm dừng. Tick ô trên nếu muốn clip lỗi tự chạy bằng Seedance.</template>
        Bấm “Làm lại” một clip đã chuyển thì clip thử Veo lại từ đầu.
      </p>
    </template>
  </div>
</template>
