<script setup>
/** Nội dung tab "refs" của trang Kịch bản – tách từ ScriptView.vue (25/12/2026), dữ liệu dùng chung qua provide('scriptView'). */
import { inject } from 'vue'
import AsyncState from '../../AsyncState.vue'
import StatusBadge from '../../StatusBadge.vue'

const {
  IMAGE_STATUS, KIND, NEED_IMG_KEY, NEED_KEY, REF_STATE, aiProgress, aiTargets, aiWriteAll,
  api888HostNote, appSettings, approveAll, approveRef, autoMatch, busy, canMakeImages, clearFace,
  downloadZip, failedRefs, flashRef, folderImport, folderImportFiles, generateRefs, hasBytePlusKey, imageMaker,
  isBytePlus, isVeoProject, jumpToRef, matchVpAssets, openPrompt, pickerFor, project, promptWriterName,
  prov, pushCharactersToVp, refFilter, refGroups, refState, refSummary, refs, rejectRef,
  setRef, showVp, sortedRefs, stopRefs, syncOutfits, uploadFace, uploadRef, variantsOf,
  vpPending
} = inject('scriptView')
</script>

<template>
  <div>
    <div class="mb-4 flex flex-wrap items-center gap-x-6 gap-y-1 rounded-xl px-4 py-3 text-sm ring-1 ring-inset"
      :class="isVeoProject ? 'bg-sky-50 ring-sky-100 dark:bg-sky-500/5 dark:ring-sky-500/20' : 'bg-emerald-50 ring-emerald-100 dark:bg-emerald-500/5 dark:ring-emerald-500/20'">
      <span>🖼 Tạo ảnh: <b>{{ imageMaker.model }}</b> <span class="hint">({{ imageMaker.source }}{{ isVeoProject ? ' – tài khoản Google của dự án' : ' – API key' }})</span></span>
      <span>✍ Viết prompt ảnh: <b>{{ promptWriterName }}</b> <span class="hint">(BytePlus – chỉ viết chữ, không tạo ảnh)</span></span>
      <span class="hint">Đổi model ở <b>Cấu hình chạy</b> › Chung.</span>
    </div>
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <el-button type="primary" :disabled="!canMakeImages || !project.refsMissing" :title="canMakeImages ? '' : NEED_IMG_KEY" :loading="busy === 'gen'" @click="generateRefs()">
        <el-icon><MagicStick /></el-icon>&nbsp;Tạo ảnh còn thiếu bằng {{ imageMaker.model }} ({{ project.refsMissing }})
      </el-button>
      <el-button v-if="failedRefs.length" type="danger" plain :disabled="!canMakeImages" :title="canMakeImages ? 'Đưa lại mọi mã đang Lỗi vào hàng đợi tạo ảnh: ' + failedRefs.join(', ') : NEED_IMG_KEY" :loading="busy === 'gen' + failedRefs[0]" @click="generateRefs(failedRefs, true)">
        <el-icon><RefreshRight /></el-icon>&nbsp;Tạo lại ảnh lỗi ({{ failedRefs.length }})
      </el-button>
      <el-button v-if="aiTargets.length || busy === 'aiAll'" type="primary" plain :disabled="!hasBytePlusKey" :title="hasBytePlusKey ? '' : NEED_KEY" :loading="busy === 'aiAll'" @click="aiWriteAll">
        <el-icon><EditPen /></el-icon>&nbsp;{{ busy === 'aiAll' ? `AI đang viết prompt ${aiProgress}` : `Viết prompt ảnh bằng AI (${aiTargets.length})` }}
      </el-button>
      <el-button v-if="project.imagesReview" type="success" :loading="busy === 'approveAll'" @click="approveAll">
        <el-icon><Select /></el-icon>&nbsp;Duyệt tất cả ({{ project.imagesReview }})
      </el-button>
      <el-button v-if="project.imagesPending" type="warning" plain :loading="busy === 'stopgen'" @click="stopRefs">Dừng tạo ảnh ({{ project.imagesPending }})</el-button>
      <el-button v-if="showVp && vpPending.length" type="warning" plain :loading="busy === 'vp'" @click="pushCharactersToVp">
        <el-icon><UploadFilled /></el-icon>&nbsp;Đẩy {{ vpPending.length }} ảnh nhân vật lên Virtual Portrait
      </el-button>
      <el-button plain @click="downloadZip('images')"><el-icon><Download /></el-icon>&nbsp;Tải hết ảnh về (.zip)</el-button>
      <el-button type="success" plain @click="(folderImportFiles = []), (folderImport = true)"><el-icon><FolderOpened /></el-icon>&nbsp;Nhập thư mục ảnh</el-button>
      <el-button :loading="busy === 'auto'" @click="autoMatch"><el-icon><Connection /></el-icon>&nbsp;Tự ghép theo tên file</el-button>
      <el-button v-if="showVp" type="primary" plain :loading="busy === 'vpmatch'" @click="matchVpAssets"><el-icon><Connection /></el-icon>&nbsp;Ghép asset VP theo tên</el-button>
      <p class="w-full text-xs text-slate-600 dark:text-zinc-300">
        Thư viện ảnh <b>riêng của dự án này</b>: “Tự ghép theo tên file” và lúc nhập Excel chỉ tìm ảnh của dự án này; chọn ảnh dự án khác trong Thư viện thì app chép thành ảnh riêng.
        <template v-if="isVeoProject"> · Veo: ảnh gửi thẳng từ máy lên Google Flow (app tự tải lên đúng tài khoản nhận clip), không cần Virtual Portrait.</template>
        <template v-else-if="prov === 'BOTSD'"> · BOTSD: ảnh gửi thẳng từ máy (jpg / png / webp ≤30MB), không cần Virtual Portrait<template v-if="project.botsdModel === 'muse'">; Muse AI chỉ nhận 1 ảnh</template>.</template>
        <template v-else-if="prov === 'MUSE'"> · Muse: ảnh gửi thẳng từ máy vào đoạn chat Muse (jpg / png / webp ≤30MB), không cần Virtual Portrait.</template>
        <template v-else-if="prov === 'VIPPROMPT'"> · Vipprompt: ảnh tải thẳng từ máy lên vipprompt.cn (ảnh lớn tự thu nhỏ, link giữ 24 giờ), không cần Virtual Portrait / chỗ để ảnh.</template>
        <template v-else-if="prov === 'API888'"> · 888API: {{ api888HostNote }}<template v-if="project.api888Model?.endsWith('-face')"> Model -face chỉ nhận PNG / JPEG ≤10MB.</template></template>
        <template v-else-if="prov === 'BOYESIR'"> · boyesir: ảnh trên máy được app tải lên kho tạm của boyesir (giữ 12 giờ), không cần Virtual Portrait<template v-if="!appSettings.settings?.boyesirKeySet"> – ⚠ chưa nhập API key (Cài đặt › boyesir)</template>.</template>
      </p>
      <p v-if="isVeoProject" class="hint max-w-3xl">
        Ảnh tạo bằng AI vào mục <b>chờ duyệt</b> trước: bấm <b>Duyệt</b> để dùng, hoặc <b>Tạo lại</b> / <b>Bỏ</b>. Nhân vật nhiều bộ đồ: ảnh chính (CHAR-X-1) tạo trước,
        các trang phục lấy mặt từ ảnh chính đã duyệt; bấm <b>🙂 Ảnh mặt</b> ở ảnh chính để tạo theo khuôn mặt bạn chọn, <b>↻ Đồng bộ trang phục</b> để tạo lại các trang phục theo mặt mới.
        Hoặc đặt tên file đúng mã rồi bấm “Tự ghép”, hoặc tải lên / chọn từ thư viện cho từng mã.
      </p>
      <p v-else-if="isBytePlus" class="hint max-w-3xl">
        Ảnh nhân vật lấy từ máy được app tự đẩy lên Virtual Portrait (asset group riêng của dự án, qua bucket TOS riêng tư) trước khi gửi clip – hoặc bấm nút đẩy trước cho nhanh.
        Ảnh tạo bằng AI vào mục <b>chờ duyệt</b> trước (<code>_cho-duyet/</code>): bấm <b>Duyệt</b> để đổi tên thành <code>MÃ.jpeg</code> trong thư mục ảnh tham chiếu của dự án (ảnh cũ chuyển vào <code>_cu/</code>; nếu chọn “thư mục riêng” trong Cấu hình chạy thì chép thêm vào đó theo loại), hoặc <b>Tạo lại</b> / <b>Bỏ</b>. Việc đẩy Virtual Portrait do phần chạy video tự làm khi gửi clip.
        Prompt ảnh được viết sẵn từ mô tả nhân vật / bối cảnh / đạo cụ trong Excel (bấm “Prompt” để xem, sửa). Nhân vật nhiều bộ đồ:
        bộ đầu được tạo trước và dùng làm tham chiếu khuôn mặt cho các bộ sau. Hoặc đặt tên file đúng mã (vd <code>CHAR_YVO_NAVYTEE_01.png</code>) rồi bấm “Tự ghép”, hoặc tải lên / chọn từ thư viện cho từng mã.
        Ảnh nhân vật là người thật nên đẩy vào <b>Virtual Portrait</b> trước – khi ảnh đã có asset Active, app gửi <code>asset://</code> để Seedance không chặn mặt người.
      </p>
      <p v-else class="hint max-w-3xl">
        Ảnh tạo bằng AI vào mục <b>chờ duyệt</b> trước: bấm <b>Duyệt</b> để dùng, hoặc <b>Tạo lại</b> / <b>Bỏ</b>. Hoặc đặt tên file đúng mã
        (vd <code>CHAR_YVO_NAVYTEE_01.png</code>) rồi bấm “Tự ghép”, hoặc tải lên / chọn từ thư viện cho từng mã. Ảnh gửi đi đúng thứ tự Ảnh 1, 2… của clip.
      </p>
    </div>
    <!-- dải tổng quan ảnh tham chiếu: theo loại, mã thiếu xếp đầu, bấm mã để nhảy tới thẻ ảnh -->
    <div v-if="refSummary.total" class="mb-5 rounded-xl bg-slate-50 p-4 ring-1 ring-slate-200/70 dark:bg-zinc-900/50 dark:ring-zinc-700/60">
      <div class="mb-3 flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
        <span class="font-semibold">{{ refSummary.ok + refSummary.blocked }}/{{ refSummary.total }} mã đã có ảnh</span>
        <span v-if="refSummary.missing" class="text-rose-600 dark:text-rose-400">· {{ refSummary.missing }} thiếu</span>
        <span v-if="refSummary.blocked" class="text-rose-600 dark:text-rose-400">· {{ refSummary.blocked }} bị chặn</span>
        <span v-if="refSummary.review" class="text-indigo-600 dark:text-indigo-400">· {{ refSummary.review }} chờ duyệt</span>
        <span v-if="refSummary.generating" class="text-amber-600 dark:text-amber-400">· {{ refSummary.generating }} đang tạo</span>
        <span v-if="refSummary.queued" class="text-slate-500 dark:text-zinc-400" title="Đã bấm tạo, đang xếp hàng chờ tới lượt (số ảnh tạo cùng lúc có giới hạn)">· {{ refSummary.queued }} chờ lượt</span>
        <el-radio-group v-model="refFilter" size="small" class="ml-auto">
          <el-radio-button value="">Tất cả ({{ refSummary.total }})</el-radio-button>
          <el-radio-button value="missing">Thiếu ({{ refSummary.missing + refSummary.blocked }})</el-radio-button>
          <el-radio-button value="review">Chờ duyệt ({{ refSummary.review }})</el-radio-button>
        </el-radio-group>
      </div>
      <div class="space-y-2">
        <div v-for="g in refGroups" :key="g.kind" class="flex gap-3">
          <div class="w-20 shrink-0 pt-0.5 text-xs font-medium text-slate-500 dark:text-zinc-400">{{ g.label }} ({{ g.items.length }})</div>
          <div class="flex flex-wrap gap-1">
            <button
              v-for="r in g.items"
              :key="r.code"
              type="button"
              class="rounded-md px-1.5 py-0.5 font-mono text-[11px] ring-1 ring-inset transition hover:brightness-95"
              :class="REF_STATE[refState(r)].chip"
              :title="`${r.code} – ${REF_STATE[refState(r)].label}${r.name ? ' · ' + r.name : ''} · ${r.usedBy} clip dùng`"
              @click="jumpToRef(r.code)"
            >{{ r.code }}</button>
          </div>
        </div>
      </div>
    </div>
    <AsyncState :loading="refs.loading.value && !refs.data.value.length" :error="refs.error.value" :empty="!refs.data.value.length" empty-text="Dự án chưa có mã ảnh tham chiếu" @retry="refs.run()">
      <p v-if="!sortedRefs.length" class="hint py-6 text-center">Không có mã nào trong mục này.</p>
      <div class="grid grid-cols-[repeat(auto-fill,minmax(250px,1fr))] gap-4">
        <div
          v-for="r in sortedRefs"
          :id="'ref-' + r.code"
          :key="r.code"
          class="scroll-mt-48 overflow-hidden rounded-xl bg-slate-50 ring-1 transition-shadow dark:bg-zinc-900/50"
          :class="flashRef === r.code ? 'ring-4 ring-amber-400' : r.pendingFile ? 'ring-2 ring-indigo-400 dark:ring-indigo-500/60' : r.file && !r.blockedReason ? 'ring-slate-200/70 dark:ring-zinc-700/60' : 'ring-2 ring-rose-400 dark:ring-rose-500/60'"
        >
          <div class="relative aspect-video bg-slate-100 dark:bg-zinc-800">
            <el-image
              v-if="r.pendingFile"
              :src="r.pendingFile.thumbUrl || r.pendingFile.url"
              :preview-src-list="r.file ? [r.pendingFile.url, r.file.url] : [r.pendingFile.url]"
              preview-teleported
              lazy
              fit="cover"
              class="h-full w-full"
            />
            <img v-else-if="r.file" :src="r.file.thumbUrl || r.file.url" loading="lazy" decoding="async" class="h-full w-full object-cover" />
            <div v-else class="grid h-full place-items-center text-sm text-rose-500"><span><el-icon><Picture /></el-icon> Chưa có ảnh</span></div>
            <div v-if="r.pendingFile && r.file" class="absolute bottom-2 right-2 overflow-hidden rounded-md ring-2 ring-white/90 dark:ring-zinc-900/90" title="Ảnh hiện tại (sẽ chuyển vào _cu/ khi duyệt ảnh mới)">
              <img :src="r.file.thumbUrl || r.file.url" loading="lazy" decoding="async" class="h-12 w-20 object-cover" />
              <span class="absolute inset-x-0 bottom-0 bg-black/55 text-center text-[10px] text-white">ảnh cũ</span>
            </div>
            <span class="absolute left-2 top-2 rounded-full bg-white/90 px-2 py-0.5 text-[11px] font-medium text-slate-600 dark:bg-zinc-900/90 dark:text-zinc-300">{{ KIND[r.kind] }} · {{ r.usedBy }} clip</span>
            <span v-if="IMAGE_STATUS[r.imageStatus] && r.imageStatus !== 'SUCCEEDED'" class="absolute bottom-2 left-2"><StatusBadge :status="r.maybeSent ? 'warning' : IMAGE_STATUS[r.imageStatus].status" :label="r.maybeSent ? 'Chưa chắc đã tạo' : IMAGE_STATUS[r.imageStatus].label" /></span>
            <span v-if="showVp && r.file?.assetId" class="absolute right-2 top-2"><StatusBadge :status="r.file.assetStatus" :label="'VP ' + (r.file.assetStatus || '')" /></span>
          </div>
          <div class="space-y-1 p-3">
            <div class="font-mono text-xs font-semibold">{{ r.code }}</div>
            <div class="line-clamp-1 text-sm" :title="r.name">{{ r.name }}</div>
            <div class="line-clamp-2 text-xs text-slate-500" :title="r.description">{{ r.description }}</div>
            <div v-if="r.blockedReason" class="rounded-md bg-rose-50 px-2 py-1 text-[11px] text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">
              ⛔ {{ r.blockedReason }}. Đẩy ảnh này lên Virtual Portrait (khi VP Active app gửi asset://) hoặc bấm “Tạo lại AI”.
            </div>
            <div v-if="r.file && r.file.projectId !== project.id" class="rounded-md bg-rose-50 px-2 py-1 text-[11px] text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">
              ⚠ Ảnh này {{ r.file.projectId ? 'thuộc dự án khác' : 'không thuộc dự án nào' }} – bấm “Thư viện” / “Tải lên” chọn lại ảnh cho dự án này.
            </div>
            <div v-if="r.identityCode" class="text-[11px] text-indigo-600 dark:text-indigo-400">{{ r.kind === 'LOCATION' ? '🏠 Sửa từ ảnh bối cảnh' : '👤 Mặt theo ảnh chính' }} {{ r.identityCode }}</div>
            <div v-else-if="r.faceFile" class="flex items-center gap-2 rounded-md bg-amber-50 px-2 py-1 text-[11px] text-amber-800 dark:bg-amber-500/10 dark:text-amber-300">
              <a :href="r.faceFile.url" target="_blank" title="Ảnh mặt tham chiếu"><img :src="r.faceFile.thumbUrl || r.faceFile.url" loading="lazy" class="h-9 w-9 rounded object-cover ring-1 ring-amber-200" alt=""></a>
              <span class="flex-1">🙂 Ảnh mặt tham chiếu<template v-if="variantsOf(r.code).length"> · {{ variantsOf(r.code).length }} trang phục lấy mặt từ ảnh này</template></span>
              <el-upload :show-file-list="false" accept="image/png,image/jpeg,image/webp" :auto-upload="false" :on-change="(f) => uploadFace(r, f.raw)">
                <a class="cursor-pointer underline">Đổi</a>
              </el-upload>
              <a class="cursor-pointer underline" @click="clearFace(r)">Bỏ mặt</a>
            </div>
            <div v-else-if="variantsOf(r.code).length" class="text-[11px] text-slate-500">👤 Ảnh chính của {{ variantsOf(r.code).length }} trang phục: {{ variantsOf(r.code).join(', ') }}</div>
            <div v-if="r.imageError" class="text-[11px]" :class="r.imageStatus === 'FAILED' ? 'text-rose-600' : 'line-clamp-2 text-slate-500'" :title="r.imageError">{{ r.imageError }}</div>
            <div v-if="r.imageStatus === 'REVIEW'" class="flex flex-wrap gap-1 rounded-lg bg-indigo-50 p-2 dark:bg-indigo-500/10">
              <el-button size="small" type="success" :loading="busy === 'approve' + r.code" @click="approveRef(r)"><el-icon><Select /></el-icon>&nbsp;Duyệt</el-button>
              <el-button size="small" type="primary" plain :disabled="!canMakeImages" :title="canMakeImages ? '' : NEED_IMG_KEY" :loading="busy === 'gen' + r.code" @click="generateRefs([r.code], true)"><el-icon><RefreshRight /></el-icon>&nbsp;Tạo lại</el-button>
              <el-button size="small" text type="danger" :loading="busy === 'reject' + r.code" @click="rejectRef(r)">Bỏ ảnh mới</el-button>
            </div>
            <div class="flex flex-wrap gap-1 pt-2">
              <el-upload :show-file-list="false" accept="image/*" :auto-upload="false" :on-change="(f) => uploadRef(r.code, f.raw)">
                <el-button size="small" :loading="busy === 'ref' + r.code"><el-icon><Upload /></el-icon>&nbsp;Tải lên</el-button>
              </el-upload>
              <el-button size="small" @click="pickerFor = r.code"><el-icon><Files /></el-icon>&nbsp;Thư viện</el-button>
              <el-button v-if="r.imageStatus !== 'REVIEW'" size="small" type="primary" plain :disabled="!canMakeImages || r.imageStatus === 'PENDING' || r.imageStatus === 'GENERATING'" :title="canMakeImages ? '' : NEED_IMG_KEY" :loading="busy === 'gen' + r.code" @click="generateRefs([r.code], true)">
                <el-icon><MagicStick /></el-icon>&nbsp;{{ r.file ? 'Tạo lại AI' : 'Tạo AI' }}
              </el-button>
              <el-button size="small" text @click="openPrompt(r)">Prompt</el-button>
              <el-upload v-if="r.kind === 'CHARACTER' && !r.identityCode && !r.faceFile" :show-file-list="false" accept="image/png,image/jpeg,image/webp"
                :auto-upload="false" :on-change="(f) => uploadFace(r, f.raw)">
                <el-button size="small" text :loading="busy === 'face' + r.code" title="Chọn ảnh khuôn mặt bạn thích làm tham chiếu khi tạo ảnh chính của nhân vật">🙂 Ảnh mặt</el-button>
              </el-upload>
              <el-button v-if="variantsOf(r.code).length && r.file" size="small" text :disabled="!canMakeImages" @click="syncOutfits(r)"
                title="Tạo lại các trang phục theo mặt hiện tại của ảnh này">↻ Đồng bộ trang phục ({{ variantsOf(r.code).length }})</el-button>
              <el-button v-if="r.file" size="small" text type="danger" @click="setRef(r.code, null)">Bỏ</el-button>
            </div>
          </div>
        </div>
      </div>
    </AsyncState>
  </div>
</template>
