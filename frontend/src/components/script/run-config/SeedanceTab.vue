<script setup>
import { inject } from 'vue'
import BytePlusVideoConfig from './providers/BytePlusVideoConfig.vue'
import Api888VideoConfig from './providers/Api888VideoConfig.vue'
import BotsdVideoConfig from './providers/BotsdVideoConfig.vue'
import BoyesirVideoConfig from './providers/BoyesirVideoConfig.vue'
import MuseVideoConfig from './providers/MuseVideoConfig.vue'
import OneRouteVideoConfig from './providers/OneRouteVideoConfig.vue'
import VippromptVideoConfig from './providers/VippromptVideoConfig.vue'
import FitSummary from './FitSummary.vue'

/** Thẻ Seedance: chọn loại tài khoản, mỗi loại một khung cấu hình riêng (chỉ hiện loại đang chọn) + clip có vừa model không. */
defineProps({ missing: String })
const ctx = inject('runConfig')
const s = ctx.settings
const PROVIDERS = [
  { value: 'BYTEPLUS', label: 'BytePlus' },
  { value: 'API888', label: '888API' },
  { value: 'BOTSD', label: 'BOTSD' },
  { value: 'BOYESIR', label: 'boyesir' },
  { value: 'ONEROUTE', label: '1Route' },
  { value: 'VIPPROMPT', label: 'Vipprompt' },
  { value: 'MUSE', label: 'Muse' }
]
const ACCOUNT_PAGE = { API888: '/seedance-accounts', ONEROUTE: '/seedance-accounts', VIPPROMPT: '/seedance-accounts', MUSE: '/muse', BOTSD: '/settings', BOYESIR: '/settings', BYTEPLUS: '/settings' }
</script>

<template>
  <div class="space-y-4">
    <div class="flex flex-wrap items-end gap-4">
      <div>
        <label class="field-label">Loại tài khoản Seedance</label>
        <el-radio-group v-model="s.provider">
          <el-radio-button v-for="p in PROVIDERS" :key="p.value" :value="p.value">{{ p.label }}</el-radio-button>
        </el-radio-group>
      </div>
      <div v-if="missing" class="rounded-lg bg-rose-50 px-3 py-1.5 text-sm text-rose-700 ring-1 ring-inset ring-rose-200 dark:bg-rose-500/10 dark:text-rose-300 dark:ring-rose-500/30">
        {{ missing }} – <router-link :to="ACCOUNT_PAGE[s.provider]" class="underline">mở trang tài khoản</router-link>
      </div>
    </div>

    <div class="rounded-xl p-4 ring-1 ring-inset ring-slate-200 dark:ring-zinc-700">
      <BytePlusVideoConfig v-if="s.provider === 'BYTEPLUS'" />
      <Api888VideoConfig v-else-if="s.provider === 'API888'" />
      <BotsdVideoConfig v-else-if="s.provider === 'BOTSD'" />
      <BoyesirVideoConfig v-else-if="s.provider === 'BOYESIR'" />
      <OneRouteVideoConfig v-else-if="s.provider === 'ONEROUTE'" />
      <VippromptVideoConfig v-else-if="s.provider === 'VIPPROMPT'" />
      <MuseVideoConfig v-else-if="s.provider === 'MUSE'" />
    </div>

    <FitSummary />
  </div>
</template>
