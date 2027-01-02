<script setup>
/** Nội dung tab "clips" của trang Kịch bản – tách từ ScriptView.vue (25/12/2026), dữ liệu dùng chung qua provide('scriptView'). */
import { inject } from 'vue'
import AsyncState from '../../AsyncState.vue'
import StatusBadge from '../../StatusBadge.vue'
import ClipEngineTag from '../../veo/ClipEngineTag.vue'
import ClipRefEditor from '../../script/ClipRefEditor.vue'
import Upscale4kBar from '../../upscale/Upscale4kBar.vue'
import ClipUpscaleCell from '../../upscale/ClipUpscaleCell.vue'
import { useUpscale4k } from '../../../composables/useUpscale4k'

const { clipVideoUrl } = useUpscale4k()

const {
  clipBadge, staleDrafts, takeStale, dropStale, PROVIDER_LABEL, VEO_SPECS, analyzeBlock, busy, cancelClip, clearSelection, clipTable,
  clips, codesHint, currentVia, draftFit, draftSpec, drafts, expanded, filter,
  hasBytePlusKey, isBlockError, maxSeconds, onSelect, projMaxImages, projPromptMax, project, prov,
  query, redo, redoDone, refs, rowSummary, rowWarnings, runClip, followClip, runPicked,
  runScenes, runSelectedClips, saveClip, sceneSel, scenes, search, selectedClips, sentSeconds,
  setDraftRefs, settings, specUnsaved, submitRedo, taskSource, tick, tiles, toggle,
  useExcelPrompt, useFixedPrompt, veoOverflowNote
} = inject('scriptView')

/** Clip lỗi / đã dừng nhưng đã gửi và còn mã việc. */
const canFollow = (row) => (row.status === 'FAILED' || row.status === 'CANCELLED') && !!row.taskId
/** Bản Excel mới đang chờ khác bản đã gửi ở chỗ nào. */
function excelChange(row) {
  const list = (v) => (Array.isArray(v) ? v : (v || '').split(',')).filter(Boolean).join(', ') || 'không có'
  return [
    row.excelPrompt && !row.promptEdited && 'prompt',
    row.excelDuration && `thời lượng ${row.duration}s → ${row.excelDuration}s`,
    row.excelRefCodes != null && !row.refsEdited && `ảnh ${list(row.refCodes)} → ${list(row.excelRefCodes)}`
  ].filter(Boolean).join(', ')
}
</script>

<template>
  <div>
    <div class="mb-4 grid gap-3 rounded-xl bg-slate-50 p-4 lg:grid-cols-[220px_1fr_auto] dark:bg-zinc-900/50">
      <el-input v-model="redo.codes" placeholder="Làm lại: 005, 012-015, 019A" clearable />
      <el-input v-model="redo.note" placeholder="Ghi chú sửa (tuỳ chọn, tiếng Anh) – được ghép vào cuối prompt, vd: keep CHAR_YVO's backpack on her left shoulder" clearable />
      <el-button type="primary" :disabled="!redo.codes.trim()" :loading="busy === 'redo'" title="Gửi mới các clip này (tính tiền lại)" @click="submitRedo">
        <el-icon><RefreshRight /></el-icon>&nbsp;Làm lại các clip này
      </el-button>
    </div>

    <div class="mb-4 flex flex-wrap items-center gap-3 rounded-xl bg-indigo-50/70 p-3 ring-1 ring-inset ring-indigo-100 dark:bg-indigo-500/10 dark:ring-indigo-500/20">
      <span class="text-sm font-medium text-indigo-700 dark:text-indigo-300">Chạy riêng:</span>
      <el-select v-model="sceneSel" multiple collapse-tags collapse-tags-tooltip filterable clearable placeholder="Chọn cảnh…" class="!w-80">
        <el-option v-for="sc in scenes.data.value" :key="sc.scene" :value="sc.scene" :label="sc.scene">
          <div class="flex items-center justify-between gap-4">
            <span class="truncate">{{ sc.scene }}</span>
            <span class="shrink-0 text-xs text-slate-400">{{ sc.done }}/{{ sc.total }} xong{{ sc.failed ? ` · ${sc.failed} lỗi` : '' }}</span>
          </div>
        </el-option>
      </el-select>
      <el-button type="primary" :disabled="!sceneSel.length" :loading="busy === 'runPicked'" @click="runScenes">
        <el-icon><VideoPlay /></el-icon>&nbsp;Chạy {{ sceneSel.length > 1 ? sceneSel.length + ' cảnh' : 'cảnh' }} đã chọn
      </el-button>
      <el-divider direction="vertical" />
      <el-button type="primary" plain :disabled="!selectedClips.length" :loading="busy === 'runPicked'" @click="runSelectedClips">
        <el-icon><VideoPlay /></el-icon>&nbsp;Chạy {{ selectedClips.length || '' }} clip đã tick
      </el-button>
      <el-button v-if="selectedClips.length" text @click="clearSelection">Bỏ chọn</el-button>
      <el-checkbox v-model="redoDone" title="Mặc định bỏ qua clip đã có video">Tạo lại cả clip đã xong</el-checkbox>
      <span class="hint w-full">Tick ô đầu dòng (chọn được qua nhiều trang) hoặc chọn cảnh rồi bấm chạy – chỉ những clip đó được gửi, các clip khác giữ nguyên. “Chạy tất cả clip” ở trên mới chạy cả kịch bản.</span>
    </div>

    <Upscale4kBar :project-id="project?.id" @changed="clips.run()" />

    <div v-if="draftFit.total" class="mb-3 rounded-lg px-3 py-2 text-xs ring-1 ring-inset"
        :class="draftFit.ok === draftFit.total ? 'bg-emerald-50 text-emerald-700 ring-emerald-200 dark:bg-emerald-500/10 dark:text-emerald-300 dark:ring-emerald-500/30' : 'bg-amber-50 text-amber-800 ring-amber-200 dark:bg-amber-500/10 dark:text-amber-300 dark:ring-amber-500/30'">
        <b>Theo {{ draftSpec.label }}</b><template v-if="specUnsaved"> (đang xem thử – bấm <b>Lưu cấu hình</b> để áp dụng)</template>:
        vừa {{ draftFit.ok }}/{{ draftFit.total }} clip chưa xong<template v-if="draftFit.ok === draftFit.total"> ✓</template>
        <span v-if="draftFit.cut.length" class="ml-2" :title="codesHint(draftFit.cut)">· {{ draftFit.cut.length }} clip dài hơn {{ maxSeconds(draftSpec) }}s sẽ bị cắt về {{ maxSeconds(draftSpec) }}s</span>
        <span v-if="draftFit.images.length" class="ml-2" :title="codesHint(draftFit.images)">· {{ draftFit.images.length }} clip quá {{ draftSpec.maxImages }} ảnh<template v-if="draftSpec.veo">{{ veoOverflowNote }}</template></span>
        <span v-if="draftFit.prompt.length" class="ml-2" :title="codesHint(draftFit.prompt)">· {{ draftFit.prompt.length }} prompt quá {{ draftSpec.promptMax.toLocaleString() }} ký tự</span>
      </div>
    <div class="mb-3 flex flex-wrap items-center gap-3">
      <el-input v-model="query.q" placeholder="Tìm theo STT (2,3,4 · 10-15), mã, cảnh, mã ảnh, nội dung prompt…" clearable class="max-w-md" @keyup.enter="search" @clear="search">
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-tag v-if="filter" closable @close="filter = ''">Lọc: {{ tiles.find((t) => t.key === filter)?.label }}</el-tag>
    </div>

    <AsyncState
      :loading="clips.loading.value && !clips.data.value.items.length"
      :error="clips.error.value"
      :empty="!clips.data.value.items.length"
      :empty-text="filter || query.q ? 'Không có clip nào khớp bộ lọc' : 'Dự án chưa có clip'"
      empty-icon="Film"
      @retry="clips.run()"
    >
      <el-table
        ref="clipTable"
        :data="clips.data.value.items"
        row-key="id"
        :expand-row-keys="expanded"
        class="script-table"
        @row-click="toggle"
        @selection-change="onSelect"
      >
        <el-table-column type="selection" width="40" reserve-selection :selectable="(row) => row.status !== 'GENERATING'" />
        <el-table-column type="expand" width="1">
          <template #default="{ row }">
            <div class="grid gap-5 px-4 py-3 xl:grid-cols-[1fr_380px]" @click.stop>
              <div class="space-y-3">
                <div v-if="staleDrafts[row.id]" class="space-y-2 rounded-lg bg-amber-50 p-2 text-xs text-amber-800 ring-1 ring-inset ring-amber-200 dark:bg-amber-500/10 dark:text-amber-200 dark:ring-amber-500/30">
                  <div>{{ staleDrafts[row.id].otherTab ? 'Một tab khác cũng đang gõ clip này. App chỉ giữ một nháp: đóng bớt một tab, hoặc lấy bản bên kia.' : 'Có bản nháp bạn gõ dở, nhưng clip này đã đổi từ lúc đó nên app chưa dùng nháp.' }}</div>
                  <details><summary class="cursor-pointer select-none">Xem bản nháp</summary>
                    <pre class="mt-1 max-h-60 overflow-auto whitespace-pre-wrap font-mono">{{ staleDrafts[row.id].prompt }}</pre></details>
                  <el-button size="small" @click="takeStale(row.id)">Dùng bản nháp</el-button>
                  <el-button size="small" text @click="dropStale(row.id)">Bỏ nháp</el-button>
                </div>
                <div>
                  <label class="field-label">Seedance prompt (gửi nguyên văn)</label>
                  <el-input v-if="drafts[row.id]" v-model="drafts[row.id].prompt" type="textarea" :autosize="{ minRows: 8, maxRows: 22 }" class="font-mono" />
                  <div v-if="drafts[row.id] && projPromptMax" class="mt-1 text-right text-xs"
                    :class="drafts[row.id].prompt.length > projPromptMax ? 'font-semibold text-rose-600' : 'text-slate-400'">
                    {{ drafts[row.id].prompt.length.toLocaleString() }} / {{ projPromptMax.toLocaleString() }} ký tự ({{ draftSpec.label }})
                  </div>
                </div>
                <ClipRefEditor v-if="drafts[row.id]" :model-value="drafts[row.id].refCodes" :references="refs.data.value"
                  :prompt="drafts[row.id].prompt" :max-images="draftSpec?.maxImages || 0" :disabled="row.status === 'GENERATING'"
                  @update:model-value="setDraftRefs(row, $event)" />
                <p v-if="row.refsEdited || row.promptEdited" class="-mt-1 text-xs text-slate-400">
                  {{ [row.promptEdited && 'Prompt', row.refsEdited && 'Ảnh tham chiếu'].filter(Boolean).join(' và ') }} đã sửa tay – nhập lại Excel không ghi đè.
                </p>
                <div v-if="row.twinOf && !row.file && !row.taskId" class="rounded-lg bg-amber-50 p-2 text-xs text-amber-800 ring-1 ring-inset ring-amber-200 dark:bg-amber-500/10 dark:text-amber-200 dark:ring-amber-500/30">
                  Giống hệt clip đã trả tiền {{ row.twinOf }} vừa biến mất khỏi Excel, có thể chỉ là đổi mã. App sẽ hỏi trước khi gửi clip này.
                </div>
                <div v-if="excelChange(row)" class="rounded-lg bg-amber-50 p-2 text-xs text-amber-800 ring-1 ring-inset ring-amber-200 dark:bg-amber-500/10 dark:text-amber-200 dark:ring-amber-500/30">
                  Excel đã đổi {{ excelChange(row) }}, nhưng clip này {{ row.status === 'SUCCEEDED' ? 'đã có video' : 'đã gửi' }} nên app giữ bản đã gửi.
                  Bấm “Tạo lại” ở danh sách thì dùng bản Excel mới; “Lưu &amp; tạo lại” thì gửi đúng bản đang hiện ở đây.
                </div>
                <div v-if="row.excelPrompt" class="flex flex-wrap items-center gap-2 rounded-lg bg-amber-50 p-2 text-xs text-amber-800 ring-1 ring-inset ring-amber-200 dark:bg-amber-500/10 dark:text-amber-200 dark:ring-amber-500/30">
                  <span v-if="row.promptEdited">Excel lần nhập gần nhất có prompt khác bản sửa tay.</span>
                  <details class="w-full"><summary class="cursor-pointer select-none">Xem prompt trong Excel</summary>
                    <pre class="mt-1 max-h-60 overflow-auto whitespace-pre-wrap font-mono">{{ row.excelPrompt }}</pre></details>
                  <el-button v-if="row.promptEdited" size="small" :loading="busy === 'clip' + row.id" :disabled="row.status === 'GENERATING'" @click="useExcelPrompt(row)">Dùng prompt trong Excel</el-button>
                </div>
                <div class="flex flex-wrap items-center gap-3">
                  <span class="text-sm text-slate-500">Thời lượng</span>
                  <el-input-number v-if="drafts[row.id]" v-model="drafts[row.id].duration" :min="4" :max="30" size="small" />
                  <el-button size="small" :loading="busy === 'clip' + row.id" :disabled="row.status === 'GENERATING'" @click="saveClip(row, false)">Lưu</el-button>
                  <el-button size="small" type="primary" :loading="busy === 'clip' + row.id" :disabled="row.status === 'GENERATING'" @click="saveClip(row, true)">Lưu &amp; tạo lại</el-button>
                </div>
                <div v-if="row.errorTitle && row.status !== 'GENERATING'" class="space-y-1.5 rounded-xl bg-amber-50 p-3 text-sm ring-1 ring-inset ring-amber-200 dark:bg-amber-500/10 dark:ring-amber-500/30">
                  <div class="font-semibold text-amber-800 dark:text-amber-200">⚠ {{ row.errorTitle }}</div>
                  <div class="text-slate-700 dark:text-zinc-200"><b>Cách xử lý:</b> {{ row.errorHint }}</div>
                  <details class="text-xs text-slate-500">
                    <summary class="cursor-pointer select-none">Thông tin kỹ thuật (gửi khi cần hỗ trợ)</summary>
                    <div class="mt-1 break-all font-mono">{{ row.errorCode }} · {{ row.error }}</div>
                  </details>
                </div>
                <div v-if="row.blockAnalysis || row.analyzing || isBlockError(row)" class="space-y-2 rounded-xl bg-rose-50 p-3 text-sm ring-1 ring-inset ring-rose-200 dark:bg-rose-500/10 dark:ring-rose-500/30">
                  <div class="flex flex-wrap items-center justify-between gap-2">
                    <div class="font-semibold text-rose-700 dark:text-rose-300">
                      Vì sao bị chặn{{ row.blockAnalysis?.category ? ': ' + row.blockAnalysis.category : '' }}
                    </div>
                    <div class="flex gap-2">
                      <el-button v-if="row.blockAnalysis?.fixedPrompt" size="small" type="primary" plain @click="useFixedPrompt(row)">Dùng prompt đã sửa</el-button>
                      <el-button v-if="hasBytePlusKey" size="small" :loading="row.analyzing || busy === 'analyze' + row.id" @click="analyzeBlock(row)">
                        {{ row.analyzing ? 'AI đang phân tích…' : row.blockAnalysis ? 'Phân tích lại' : 'Phân tích vì sao bị chặn' }}
                      </el-button>
                    </div>
                  </div>
                  <p v-if="row.blockAnalysis?.summary" class="text-slate-700 dark:text-zinc-200">{{ row.blockAnalysis.summary }}</p>
                  <ol v-if="row.blockAnalysis?.issues?.length" class="space-y-2">
                    <li v-for="(it, i) in row.blockAnalysis.issues" :key="i" class="rounded-lg bg-white/70 p-2 dark:bg-zinc-900/60">
                      <div class="text-xs text-slate-400">{{ i + 1 }}. Trong {{ it.where || 'prompt' }}</div>
                      <mark class="rounded bg-rose-200/70 px-1 font-mono text-xs text-rose-900 dark:bg-rose-500/30 dark:text-rose-100">{{ it.quote }}</mark>
                      <div v-if="it.vi" class="mt-1 text-xs italic text-slate-500 dark:text-zinc-400">“{{ it.vi }}”</div>
                      <div v-if="it.reason" class="mt-1 text-xs text-slate-700 dark:text-zinc-200"><b>Lý do:</b> {{ it.reason }}</div>
                      <div v-if="it.fix" class="mt-1 text-xs text-emerald-700 dark:text-emerald-300"><b>Sửa thành:</b> {{ it.fix }}</div>
                    </li>
                  </ol>
                  <p v-if="!row.blockAnalysis && !row.analyzing" class="hint">
                    <template v-if="hasBytePlusKey">{{ taskSource(row.taskId) && taskSource(row.taskId) !== 'BytePlus' ? taskSource(row.taskId) : 'BytePlus' }} không nói đoạn nào bị chặn – bấm nút để AI (BytePlus) đọc prompt + lời thoại và chỉ ra bằng tiếng Việt.</template>
                    <template v-else>Thông báo của máy chủ ở cột Tiến độ / lỗi. Muốn AI phân tích vì sao bị chặn cần API key BytePlus.</template>
                  </p>
                </div>
                <ul v-if="rowWarnings(row).length" class="space-y-1 rounded-lg bg-indigo-50 p-3 text-xs text-indigo-700 dark:bg-indigo-500/10 dark:text-indigo-300">
                  <li v-for="w in rowWarnings(row)" :key="w">• {{ w }}</li>
                </ul>
                <details v-if="row.promptVi" class="text-sm">
                  <summary class="cursor-pointer text-slate-500">Prompt tiếng Việt (để đọc kiểm tra)</summary>
                  <pre class="mt-2 whitespace-pre-wrap font-sans text-slate-600 dark:text-zinc-300">{{ row.promptVi }}</pre>
                </details>
              </div>
              <div class="space-y-3">
                <video v-if="row.file" :src="clipVideoUrl(row)" controls preload="metadata" class="w-full rounded-xl bg-black" />
                <div v-if="row.dialogue">
                  <label class="field-label">Lời thoại</label>
                  <pre class="whitespace-pre-wrap rounded-lg bg-slate-50 p-3 font-sans text-xs text-slate-600 dark:bg-zinc-900/50 dark:text-zinc-300">{{ row.dialogue }}</pre>
                </div>
                <p v-if="row.note" class="text-xs text-slate-500"><b>Dàn dựng:</b> {{ row.note }}</p>
                <p v-if="row.taskId" class="font-mono text-xs text-slate-400">task ({{ taskSource(row.taskId) }}): {{ row.taskId }}</p>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="STT" width="50" align="right">
          <template #default="{ row }"><span class="font-mono text-slate-500" title="Số thứ tự trong danh sách kịch bản – gõ số vào ô tìm để nhảy tới">{{ row.seq }}</span></template>
        </el-table-column>
        <el-table-column label="Mã" width="80">
          <template #default="{ row }">
            <span class="whitespace-nowrap font-mono font-semibold">{{ row.code }}</span>
            <div v-if="row.removedFromSource" class="mt-0.5 text-[11px] text-slate-400" title="Lần nhập lại gần nhất Excel không còn clip này – không chạy nữa. Nhập lại file có clip này để chạy.">đã bỏ khỏi Excel</div>
          </template>
        </el-table-column>
        <el-table-column label="Cảnh" min-width="160">
          <template #default="{ row }">
            <div v-if="row.sceneTitle" class="text-sm">{{ row.sceneTitle }}</div>
            <!-- Tóm tắt: cột "Tóm tắt segment (tiếng Việt)" của Excel, không có thì câu tóm tắt trong prompt (bộ hero-name) -->
            <div v-if="rowSummary(row)" class="line-clamp-2 text-xs text-slate-600 dark:text-zinc-300" :title="rowSummary(row)">
              {{ rowSummary(row) }}
            </div>
            <div class="text-xs text-slate-400">{{ [row.timecode, row.duration ? row.duration + 's' : ''].filter(Boolean).join(' · ') }}</div>
            <template v-if="row.status !== 'SUCCEEDED' && row.duration">
              <div v-if="sentSeconds(row.duration) < row.duration" class="mt-0.5 text-[11px] font-medium text-rose-600"
                :title="`${draftSpec.label} không nhận ${row.duration}s – video chỉ dài ${sentSeconds(row.duration)}s, mất ${row.duration - sentSeconds(row.duration)}s cuối`">
                gửi {{ sentSeconds(row.duration) }}s – bị cắt {{ row.duration - sentSeconds(row.duration) }}s
              </div>
              <div v-else-if="sentSeconds(row.duration) > row.duration" class="mt-0.5 text-[11px] text-slate-400">gửi {{ sentSeconds(row.duration) }}s (làm tròn lên)</div>
            </template>
          </template>
        </el-table-column>
        <el-table-column label="Ảnh tham chiếu (theo thứ tự)" min-width="160">
          <template #default="{ row }">
            <div class="flex flex-wrap gap-1">
              <span
                v-for="(c, i) in row.refCodes"
                :key="c"
                class="rounded-md px-1.5 py-0.5 font-mono text-[11px] ring-1 ring-inset"
                :class="row.missingRefs.includes(c) ? 'bg-rose-50 text-rose-700 ring-rose-200 dark:bg-rose-500/10 dark:text-rose-300 dark:ring-rose-500/30' : 'bg-slate-50 text-slate-600 ring-slate-200 dark:bg-zinc-900 dark:text-zinc-300 dark:ring-zinc-700'"
                :title="row.missingRefs.includes(c) ? 'Chưa gán ảnh' : ''"
              >{{ i + 1 }}·{{ c }}</span>
            </div>
            <div v-if="projMaxImages && row.refCodes.length > projMaxImages" class="mt-1 text-[11px] font-medium text-rose-600">
              {{ row.refCodes.length }} ảnh > tối đa {{ projMaxImages }} của {{ draftSpec.label }}<template v-if="draftSpec.veo">{{ veoOverflowNote }}<template v-if="row.refCodes.length <= 10 && settings.veoModel !== 'omi-1.2'"> · Omni 1.2 nhận 10 ảnh</template></template><template v-else> – đổi model hoặc bớt ảnh</template>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="Trạng thái / tiến độ" min-width="210">
          <template #default="{ row }">
            <StatusBadge v-if="row.status === 'PENDING' && !row.taskId && row.missingRefs.length" status="missing" label="Chờ ảnh" />
            <StatusBadge v-else :status="clipBadge(row).status" :label="clipBadge(row).label" />
            <div v-if="row.attempt" class="mt-1 text-[11px] text-slate-400">lần thử {{ row.attempt }}</div>
            <div
              v-if="row.sentVia"
              class="mt-1 font-mono text-[11px]"
              :class="row.sentVia !== currentVia ? 'text-amber-600' : 'text-slate-500 dark:text-zinc-400'"
              :title="row.sentVia !== currentVia ? `Clip gửi bằng ${row.sentVia}, khác cấu hình hiện tại (${currentVia}) – lần tạo lại sẽ dùng cấu hình hiện tại` : 'Nguồn · model đã gửi clip này'"
            >▸ {{ row.sentVia }}</div>
            <div v-else-if="row.taskId && taskSource(row.taskId) !== PROVIDER_LABEL[prov]" class="mt-1 text-[11px] text-amber-600" title="Clip này đã gửi ở nguồn khác với nguồn hiện tại của dự án – app theo dõi tiếp ở đúng nguồn đã gửi">
              gửi qua {{ taskSource(row.taskId) }}
            </div>
            <div v-if="row.runSelected && (row.status === 'PENDING' || row.status === 'GENERATING')" class="mt-1 text-[11px] font-medium text-indigo-500">● trong lượt chạy riêng</div>
            <el-icon v-if="rowWarnings(row).length" class="ml-1 text-indigo-500" :title="rowWarnings(row).join('\n')"><WarningFilled /></el-icon>
            <!-- tiến độ / lỗi ngay dưới trạng thái (gọn bảng, không cần cuộn ngang để xem lỗi) -->
            <div v-if="row.blockAnalysis?.category" class="mt-1 text-xs font-semibold text-rose-700 dark:text-rose-300">⚠ Vi phạm: {{ row.blockAnalysis.category }} – bấm Chi tiết</div>
            <div v-else-if="row.analyzing" class="mt-1 text-xs text-amber-600">AI đang phân tích vì sao bị chặn…</div>
            <el-tooltip v-if="row.error && row.errorTitle" placement="left" :show-after="150" :append-to="'body'">
              <template #content>
                <div class="max-w-sm space-y-1 text-xs leading-relaxed">
                  <div class="font-semibold">{{ row.errorTitle }}</div>
                  <div><b>Cách xử lý:</b> {{ row.errorHint }}</div>
                  <div class="opacity-60">Mã lỗi: {{ row.errorCode }}</div>
                </div>
              </template>
              <div class="mt-1 cursor-help text-xs">
                <div v-if="!row.maybeSent" class="font-medium" :class="row.status === 'FAILED' ? 'text-rose-600' : 'text-amber-600'">{{ row.errorTitle }}</div>
                <!-- không cắt: câu này chỉ cách làm tiếp và nói có mất tiền không -->
                <div class="text-slate-500 dark:text-zinc-400">{{ row.errorHint }}</div>
              </div>
            </el-tooltip>
            <div v-else-if="row.error" class="mt-1 text-xs" :class="row.status === 'FAILED' ? 'text-rose-600' : 'text-slate-500'" :title="row.error">{{ row.error }}</div>
            <ClipUpscaleCell :clip="row" @changed="clips.run()" />
          </template>
        </el-table-column>
        <el-table-column label="Nền tảng" width="95">
          <template #default="{ row }">
            <ClipEngineTag :clip="row" :project="project" :veo-max-images="VEO_SPECS[project.veoModel]?.maxImages || VEO_SPECS.veo_3_lite.maxImages" />
          </template>
        </el-table-column>
        <el-table-column label="Thao tác" width="224" fixed="right" align="left" header-align="left">
          <template #default="{ row }">
            <!-- các nút luôn chung một dòng -->
            <div class="flex flex-nowrap items-center justify-start gap-1 whitespace-nowrap [&_.el-button]:!ml-0 [&_.el-button]:!px-1" @click.stop>
              <el-button v-if="row.file" size="small" text type="primary" tag="a" :href="clipVideoUrl(row)" target="_blank" :title="row.upscale?.hasFile && !row.upscale.stale ? 'Xem bản 4K' : 'Xem video'"><el-icon><VideoCamera /></el-icon></el-button>
              <el-button v-if="row.status === 'GENERATING' || row.status === 'PENDING'" size="small" text :loading="busy === 'clip' + row.id"
                :title="row.status === 'GENERATING' && taskSource(row.taskId) !== 'BytePlus' ? 'Nguồn này không có lệnh huỷ – chỉ ngừng theo dõi' : ''" @click="cancelClip(row)">
                {{ row.status === 'GENERATING' && taskSource(row.taskId) && taskSource(row.taskId) !== 'BytePlus' ? 'Ngừng theo dõi' : 'Dừng' }}
              </el-button>
              <el-button v-if="canFollow(row)" size="small" text type="success" :loading="busy === 'clip' + row.id" title="Clip đã gửi rồi: hỏi / tải tiếp đúng video đó, không gửi mới" @click="followClip(row)">Lấy tiếp</el-button>
              <el-button v-if="row.status !== 'GENERATING'" size="small" text type="primary" :loading="busy === 'clip' + row.id" :title="row.status === 'PENDING' ? (row.taskId ? 'Đã gửi rồi: lấy tiếp đúng video đó, không gửi mới' : 'Chỉ chạy clip này') : 'Gửi mới clip này (có thể tính tiền)'" @click="runClip(row)">{{ row.status === 'PENDING' ? (row.taskId ? 'Lấy tiếp' : 'Chạy ngay') : 'Tạo lại' }}</el-button>
              <el-button size="small" text @click="toggle(row)">Chi tiết</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div class="mt-4 flex items-center justify-between">
        <p class="hint">Bấm vào một dòng để xem / sửa prompt, xem video. Clip làm lại được ưu tiên chạy trước.</p>
        <el-pagination v-model:current-page="query.page" v-model:page-size="query.size" :page-sizes="[20, 50, 100]" :total="clips.data.value.total" layout="total, sizes, prev, pager, next" background @change="clips.run()" />
      </div>
    </AsyncState>
  </div>
</template>

<style scoped>
.script-table :deep(.el-table__expand-column .cell) {
  display: none;
}
.script-table :deep(.el-table__row) {
  cursor: pointer;
}
</style>
