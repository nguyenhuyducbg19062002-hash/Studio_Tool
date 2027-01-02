import { reactive, ref, watch } from 'vue'
import { dropDraft, readDraft, readPlace, saveDraft, savePlace } from './drafts'

const same = (a, b) => JSON.stringify(a) === JSON.stringify(b)
const copy = (v) => JSON.parse(JSON.stringify(v))

/**
 * Lấy nháp để sửa tiếp. Nội dung đã lưu khác lúc bắt đầu gõ (nơi khác vừa sửa) thì không đè: trả bản đã lưu kèm
 * `stale` = nháp cũ để người dùng tự chọn.
 */
function pickUp(key, server) {
  const d = readDraft(key)
  if (!d || same(d.v, server)) return { v: copy(server), stale: null }
  return same(d.base, server) ? { v: d.v, stale: null } : { v: copy(server), stale: d.v }
}

/** Nháp của trang Kịch bản: prompt clip, ô Làm lại + ghi chú, hộp Prompt ảnh, và chỗ đang làm. */
export function useScriptDrafts(currentId) {
  // ---------- clip ----------
  const drafts = reactive({})
  /** Nháp cũ không còn khớp bản đã lưu, chờ người dùng chọn. */
  const staleDrafts = reactive({})
  const base = {}
  const clipKey = (id) => 'clip:' + id

  function openDraft(row) {
    const server = { prompt: row.prompt, duration: row.duration, refCodes: [...(row.refCodes || [])] }
    const { v, stale } = pickUp(clipKey(row.id), server)
    base[row.id] = server
    if (stale) staleDrafts[row.id] = stale
    else delete staleDrafts[row.id]
    drafts[row.id] = v
  }
  watch(drafts, () => {
    for (const id of Object.keys(drafts)) {
      if (!same(drafts[id], base[id])) saveDraft(clipKey(id), drafts[id], base[id])
      else if (!staleDrafts[id]) dropDraft(clipKey(id))
    }
  }, { deep: true })
  /** Backend đã lưu nội dung này. */
  function draftSaved(id, saved) {
    base[id] = copy(saved)
    delete staleDrafts[id]
    if (!drafts[id] || same(drafts[id], base[id])) dropDraft(clipKey(id))
  }
  /** Tab khác đang gõ cùng clip: hai bên ghi chung một chỗ nháp nên phải cho thấy bản kia, không lặng lẽ đè. */
  const OTHER = 'draft:' + clipKey('')
  window.addEventListener('storage', (e) => {
    const id = e.key?.startsWith(OTHER) && e.key.slice(OTHER.length)
    if (!id || !drafts[id]) return
    if (!e.newValue) { // tab kia vừa lưu / bỏ nháp chung: chữ đang gõ ở đây phải còn khi tải lại
      if (!same(drafts[id], base[id])) saveDraft(clipKey(id), drafts[id], base[id])
      return
    }
    const v = JSON.parse(e.newValue).v
    if (!same(v, drafts[id])) staleDrafts[id] = { ...v, otherTab: true }
  })
  function takeStale(id) {
    const { otherTab, ...v } = staleDrafts[id]
    drafts[id] = v
    delete staleDrafts[id]
  }
  function dropStale(id) {
    const { otherTab } = staleDrafts[id]
    delete staleDrafts[id]
    if (!otherTab) dropDraft(clipKey(id)) // nháp của tab kia là của tab kia
  }

  // ---------- ô Làm lại ----------
  const redo = reactive({ codes: '', note: '' })
  watch(currentId, (id) => Object.assign(redo, { codes: '', note: '' }, id && readDraft('redo:' + id)?.v), { immediate: true })
  watch(redo, () => {
    if (!currentId.value) return
    if (redo.codes.trim() || redo.note.trim()) saveDraft('redo:' + currentId.value, redo)
    else dropDraft('redo:' + currentId.value)
  }, { deep: true })

  // ---------- hộp Prompt ảnh ----------
  const promptFor = ref(null)
  const promptDraft = ref('')
  const promptStale = ref(null)
  let promptBase = ''
  const promptKey = () => `refprompt:${currentId.value}:${promptFor.value.code}`
  function openPrompt(r) {
    promptFor.value = r
    promptBase = r.imagePrompt || ''
    const { v, stale } = pickUp(promptKey(), promptBase)
    promptStale.value = stale
    promptDraft.value = v
  }
  watch(promptDraft, (v) => {
    if (!promptFor.value) return
    if (v !== promptBase) saveDraft(promptKey(), v, promptBase)
    else if (!promptStale.value) dropDraft(promptKey())
  })
  function takePromptStale() {
    promptDraft.value = promptStale.value
    promptStale.value = null
  }
  /** Đã lưu hoặc bấm Huỷ: bỏ nháp. Đóng hộp bằng cách khác thì nháp còn. */
  function closePrompt() {
    dropDraft(promptKey())
    promptFor.value = null
  }

  return { drafts, staleDrafts, openDraft, draftSaved, takeStale, dropStale, redo, promptFor, promptDraft, promptStale, openPrompt, takePromptStale, closePrompt }
}

/**
 * Nhớ và mở lại chỗ đang làm. Trạng thái đầu (dự án, tab, lọc, trang) gán ngay khi tạo trang; dòng đang mở và hộp Prompt
 * phải chờ dữ liệu tải xong.
 */
export const lastScriptPlace = () => readPlace('script') || {}
export function useScriptPlace({ last, currentId, tab, filter, query, expanded, promptFor, clips, refs, openRow, openPrompt }) {
  watch([currentId, tab, filter, query, expanded, promptFor], () => {
    savePlace('script', { projectId: currentId.value, tab: tab.value, filter: filter.value, page: query.page, size: query.size, q: query.q,
      expanded: [...expanded.value], prompt: promptFor.value?.code || null })
  }, { deep: true })

  if (last.expanded?.length) {
    const stop = watch(() => clips.data.value.items, (items) => {
      stop()
      if (currentId.value === last.projectId) items.filter((c) => last.expanded.includes(c.id) && !expanded.value.includes(c.id)).forEach(openRow)
    })
  }
  if (last.prompt) {
    const stop = watch(() => refs.data.value, (list) => {
      stop()
      const r = currentId.value === last.projectId && list.find((x) => x.code === last.prompt)
      if (r && !promptFor.value) openPrompt(r)
    })
  }
}
