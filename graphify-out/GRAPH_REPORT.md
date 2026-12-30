# Graph Report - Studio_tool  (2026-12-30)

## Corpus Check
- 386 files · ~286,979 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4742 nodes · 15267 edges · 166 communities (124 shown, 42 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1918 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `6a1a7450`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- ScriptView.vue
- ScriptService
- .buildBody
- Api888Client
- Api888Exception
- .readSegments
- lombok.Data
- Upscale4kBar.vue
- TasksView.vue
- steps
- JobDto
- map
- assertequals
- FlowCaptchaService
- list
- lombok.RequiredArgsConstructor
- .setup0
- .findByProjectIdAndCode
- FlowVideoRequests
- Session
- ProjectFolderService
- OneRouteCard.vue
- VeoAccount
- api
- VeoRunConfig.vue
- MuseAccounts
- .str
- design_system.py
- Api888ImageHosts
- ScriptProject
- VeoException
- useMuse.js
- Api888Pool
- VeoAccountsPanel.vue
- core.py
- BotsdService
- Upscale4kService
- useApi888Accounts.js
- act
- .parse
- RefPicker.vue
- vue
- vue
- org.springframework.http.ResponseEntity
- RefFolderImport.vue
- TempMailInbox
- .parse
- FlowRpcGate
- LibraryView.vue
- ScriptFileMatcher
- qc-clips.py
- UpdateService
- AssetApi
- BoyesirService
- OneRouteService
- FlowImageRequests
- api.js
- with
- TosClient
- DesktopShell
- .str
- .str
- FileLibraryService
- FlowErrors
- MuseProfiles
- VeoAccount
- validate_data.py
- Account
- SchemaFixes
- VeoLoginService
- UpscaleEngine
- .generate
- org.springframework.transaction.annotation.Transactional
- useApi888Models.js
- DesktopLauncher
- ScriptRunner
- .approve
- org.springframework.web.bind.annotation.GetMapping
- Status
- ScriptReferenceRepository
- Status
- preview.py
- .nameMatchesCode
- ImageDecode.java
- ScriptDtoParts
- No Slop UI
- UpscaleInstaller
- BoyesirVideoForm.vue
- UI/UX Pro Max - Design Intelligence
- NoCacheIndexFilter.java
- format_ascii_box
- Config
- .call
- org.junit.jupiter.api.Test
- Studio Tool 2.0
- Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án
- ProjectFolderDialog.vue
- draftSpec
- App.vue
- VeoCaptchaPanel.vue
- LikemmoClient
- AssetLibraryService
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- SettingsView.vue
- MuseService
- Upscale4kService
- Common Rules for Professional UI + Pre-Delivery Checklist
- ScriptProjectDto
- Quick Reference
- TempMailPlusInbox
- BM25
- Các bước (làm lần lượt)
- Status
- ScriptReference
- .generate
- VippromptCard.vue
- HeroNameFolderImportTest.java
- refresh
- WebConfig.java
- SettingsController
- FlowClient
- VeoFallbackTest.java
- .run
- reasoning_contract.py
- VeoSettings
- Parser
- State
- .network
- Api888Outage
- Stack Recipes
- .byAssetId
- VippromptException
- ModelCatalogService
- free-port.cjs
- MuseAccountsTable.vue
- Api888ImageTest
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- ScriptBlockAnalyzer
- syncReferenceOrder
- VeoGaveUp
- Api888Service
- runPicked
- refState
- FlowImages
- ZipExport
- folderName
- limitParams
- ReleasePageReader
- VeoAccountPool
- ark:studio-tool-backend
- Colour Palettes
- Worker
- .save
- Status
- checkImageHost
- UpdateRateLimitTest
- ClipRunnerApi888DownloadTest
- clipSummary
- FlowVideoService
- Totp
- .str
- ScriptClip

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 170 edges
2. `Config` - 163 edges
3. `ScriptClip` - 108 edges
4. `GeneratedFile` - 103 edges
5. `ScriptReference` - 94 edges
6. `ScriptRunner` - 92 edges
7. `ScriptService` - 86 edges
8. `vue` - 70 edges
9. `MuseService` - 68 edges
10. `Json` - 64 edges

## Surprising Connections (you probably didn't know these)
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`)` --references--> `SchemaFixes`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/config/SchemaFixes.java
- `4. Các bước làm` --references--> `FileController`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/controller/FileController.java
- `Bước 2 – Trang tài khoản Muse` --references--> `MuseController`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/controller/MuseController.java

## Import Cycles
- None detected.

## Communities (166 total, 42 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (92): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+84 more)

### Community 1 - "ScriptService"
Cohesion: 0.07
Nodes (6): ScriptProjectController, ScriptClipDto, ScriptReferenceDto, ScriptCodes, ScriptService, Limits

### Community 2 - ".buildBody"
Cohesion: 0.08
Nodes (11): Params, Media, ImageModel, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT (+3 more)

### Community 3 - "Api888Client"
Cohesion: 0.08
Nodes (6): Api888Client, Multipart, Api888ImageTasks, ImageJobMemo, Api888ClientTest, Api888ImageTaskTest

### Community 4 - "Api888Exception"
Cohesion: 0.10
Nodes (6): Api888Exception, ClipRunnerApi888, Api888FetchFailTest, Api888GuardrailTest, Api888PromptLimitTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.08
Nodes (18): 1. Kiến trúc, Kiến trúc Studio Tool, ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES (+10 more)

### Community 6 - "lombok.Data"
Cohesion: 0.12
Nodes (10): CreateAssetGroupRequest, PushUrlRequest, ScriptClipUpdateRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest (+2 more)

### Community 7 - "Upscale4kBar.vue"
Cohesion: 0.05
Nodes (44): byCode, emit, escapeRe(), list, options, picking, props, set() (+36 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.04
Nodes (40): formatTime(), emit, job, logBox, poll(), pollError, props, {
  IMAGE_STATUS, KIND, NEED_IMG_KEY, NEED_KEY, REF_STATE, aiProgress, aiTargets, aiWriteAll,
  api888HostNote, appSettings, approveAll, approveRef, autoMatch, busy, canMakeImages, clearFace,
  downloadZip, failedRefs, flashRef, folderImport, folderImportFiles, generateRefs, hasBytePlusKey, imageMaker,
  isBytePlus, isVeoProject, jumpToRef, matchVpAssets, openPrompt, pickerFor, project, promptWriterName,
  prov, pushCharactersToVp, refFilter, refGroups, refState, refSummary, refs, rejectRef,
  setRef, showVp, sortedRefs, stopRefs, syncOutfits, uploadFace, uploadRef, variantsOf,
  vpPending
} (+32 more)

### Community 9 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 10 - "JobDto"
Cohesion: 0.10
Nodes (10): AssetController, JobController, ImageGenerationRequest, JobDto, PageResponse, PushFilesRequest, VideoGenerationRequest, JobContext (+2 more)

### Community 11 - "map"
Cohesion: 0.08
Nodes (6): ArkStudioApplication, name, on, workflow_dispatch, permissions, contents

### Community 13 - "FlowCaptchaService"
Cohesion: 0.09
Nodes (4): AppController, SystemController, VeoFlowController, FlowCaptchaService

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.19
Nodes (5): BoyesirController, GenerationController, OneRouteController, VippromptController, GenerationService

### Community 17 - ".findByProjectIdAndCode"
Cohesion: 0.29
Nodes (4): Chưa làm (để sau nếu cần), Cách sửa, Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026), Vấn đề

### Community 19 - "Session"
Cohesion: 0.13
Nodes (5): OtpMailbox, MuseLoginSteps, MusePage, Session, WebSocket.Listener

### Community 20 - "ProjectFolderService"
Cohesion: 0.07
Nodes (10): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+2 more)

### Community 21 - "OneRouteCard.vue"
Cohesion: 0.14
Nodes (13): appSettings, form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy, clear(), load() (+5 more)

### Community 22 - "VeoAccount"
Cohesion: 0.06
Nodes (19): VeoAccountDto, VeoAccountRequest, VeoAccount, Status, ACTIVE, EXPIRED, UNKNOWN, Type (+11 more)

### Community 23 - "api"
Cohesion: 0.05
Nodes (38): emit, imageUrls, props, push(), refs, remove(), router, toggle() (+30 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.10
Nodes (22): veo, accountOptions, effectiveThreads, { list: IMAGE_MODELS }, model, perAccount, props, usableCount (+14 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.11
Nodes (3): MuseAccounts, MuseAccountsSafeSaveTest, MuseAccountsTest

### Community 26 - ".str"
Cohesion: 0.12
Nodes (3): VideoTaskController, ConnectionTestDto, VideoTaskService

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 28 - "Api888ImageHosts"
Cohesion: 0.15
Nodes (3): Api888ImageHosts, Multipart, Api888RelinkDemoteTest

### Community 29 - "ScriptProject"
Cohesion: 0.09
Nodes (3): ScriptProject, ScriptRunChecks, ProjectVideoFolderTest

### Community 30 - "VeoException"
Cohesion: 0.13
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.09
Nodes (37): autoLogin, { busy, importText, assignProxies, loginAll }, doImport(), doProxies(), proxyOnlyEmpty, proxyText, text, notReady (+29 more)

### Community 32 - "Api888Pool"
Cohesion: 0.06
Nodes (16): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+8 more)

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.07
Nodes (27): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+19 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 35 - "BotsdService"
Cohesion: 0.07
Nodes (5): BotsdClient, BotsdException, BotsdService, BotsdModel, Call

### Community 36 - "Upscale4kService"
Cohesion: 0.15
Nodes (3): 3. Bản đồ code (Codebase Map), ClipUpscaleRepository, Upscale4kService

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 38 - "act"
Cohesion: 0.08
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 39 - ".parse"
Cohesion: 0.22
Nodes (5): 2. Luồng dữ liệu (kịch bản hàng loạt), 888API: nhiều tài khoản, chia luồng (23/12/2026), Muse: đăng nhập bằng mã email (23/12/2026), MuseMailboxes, Parsed

### Community 40 - "RefPicker.vue"
Cohesion: 0.08
Nodes (28): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+20 more)

### Community 41 - "vue"
Cohesion: 0.06
Nodes (33): ctx, ctx, ctx, ctx, families, { models, family, load }, shown, ctx (+25 more)

### Community 42 - "vue"
Cohesion: 0.07
Nodes (33): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+25 more)

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 46 - ".parse"
Cohesion: 0.23
Nodes (3): MuseProxyRelay, Relay, Spec

### Community 47 - "FlowRpcGate"
Cohesion: 0.13
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 49 - "ScriptFileMatcher"
Cohesion: 0.18
Nodes (9): ScriptFileMatchDto, Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn (+1 more)

### Community 50 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "UpdateService"
Cohesion: 0.20
Nodes (3): UpdateService, Status, UpdateServiceTest

### Community 53 - "BoyesirService"
Cohesion: 0.06
Nodes (9): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest (+1 more)

### Community 54 - "OneRouteService"
Cohesion: 0.06
Nodes (9): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, Memo (+1 more)

### Community 55 - "FlowImageRequests"
Cohesion: 0.17
Nodes (3): FlowImageRequests, ImageModel, ModelCatalogTest

### Community 56 - "api.js"
Cohesion: 0.09
Nodes (27): api, formatSize(), checkError, checking, clear(), emit, form, props (+19 more)

### Community 57 - "with"
Cohesion: 0.08
Nodes (26): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+18 more)

### Community 60 - ".str"
Cohesion: 0.14
Nodes (4): VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 61 - ".str"
Cohesion: 0.11
Nodes (5): VippromptClient, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 62 - "FileLibraryService"
Cohesion: 0.13
Nodes (3): FileLibraryService, Deleted, ThumbnailService

### Community 63 - "FlowErrors"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 65 - "VeoAccount"
Cohesion: 0.13
Nodes (3): ClipUpscale, JobRecord, VeoUpload

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 68 - "SchemaFixes"
Cohesion: 0.15
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 69 - "VeoLoginService"
Cohesion: 0.13
Nodes (5): VeoAccountController, VeoLoginService, AutoFill, Job, VeoLoginServiceTest

### Community 70 - "UpscaleEngine"
Cohesion: 0.17
Nodes (4): UpscaleEngine, Cancelled, Probe, UpscaleEngineTest

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 74 - "DesktopLauncher"
Cohesion: 0.11
Nodes (4): AppVersion, DesktopLauncher, DesktopLauncherRedirectTest, InstalledCopyRedirectTest

### Community 75 - "ScriptRunner"
Cohesion: 0.05
Nodes (16): ClipErrorPolicy, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ark.service.veo.VeoClipRunner.Hooks, ClipRunnerVipprompt (+8 more)

### Community 76 - ".approve"
Cohesion: 0.14
Nodes (4): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ReferenceFiles, ScriptImageRunner, ImageJobMemo

### Community 77 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.12
Nodes (3): FileController, UpscaleController, VeoController

### Community 78 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, FAILED, QUEUED, RUNNING

### Community 79 - "ScriptReferenceRepository"
Cohesion: 0.22
Nodes (9): GlobalExceptionHandler, ArkClient, ArkException, ImageGenerator, Models, SavedOutput, VideoGenerator, ScriptProjectRepository (+1 more)

### Community 80 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 84 - "ImageDecode.java"
Cohesion: 0.14
Nodes (3): ImageDecode, Decoded, PamLocationBoardTest

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 88 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 90 - "NoCacheIndexFilter.java"
Cohesion: 0.19
Nodes (3): ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter

### Community 91 - "format_ascii_box"
Cohesion: 0.15
Nodes (9): ansi_ljust(), _char_display_width(), display_width(), format_ascii_box(), add_wrapped(), wrap_text(), hex_to_ansi(), section_header() (+1 more)

### Community 94 - "org.junit.jupiter.api.Test"
Cohesion: 0.04
Nodes (16): LocalOriginFilterTest, ScriptClipWarningsTest, FlowErrorsFriendlyTest, Api888DownloadRescueTest, Api888HostTest, Api888ImageHostsTest, Api888ImageSizeTest, Api888RelinkRotationTest (+8 more)

### Community 95 - "Studio Tool 2.0"
Cohesion: 0.13
Nodes (14): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+6 more)

### Community 96 - "Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án"
Cohesion: 0.11
Nodes (16): 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án, A. Thư viện ảnh riêng cho từng dự án, B0. Bảng so sánh (theo tài liệu từng API), B1. Cấu hình chạy: hiện / ẩn theo nguồn (+8 more)

### Community 97 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 98 - "draftSpec"
Cohesion: 0.13
Nodes (16): botsdModelName(), computeRowWarnings(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), fitOfCached() (+8 more)

### Community 99 - "App.vue"
Cohesion: 0.13
Nodes (17): BULBS, groups, lights, route, settings, ui, canvas, draw() (+9 more)

### Community 100 - "VeoCaptchaPanel.vue"
Cohesion: 0.20
Nodes (13): browsers, busy, close(), fieldError, form, hide(), loadStatus(), props (+5 more)

### Community 101 - "LikemmoClient"
Cohesion: 0.15
Nodes (7): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox, MuseHotmailTest

### Community 102 - "AssetLibraryService"
Cohesion: 0.16
Nodes (3): AssetLibraryService, RefBlocked, 4. Các bước làm

### Community 103 - "shots.js"
Cohesion: 0.17
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 104 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 105 - "SettingsView.vue"
Cohesion: 0.07
Nodes (26): checking, clear(), emit, form, props, save(), saving, status (+18 more)

### Community 106 - "MuseService"
Cohesion: 0.07
Nodes (6): MuseController, MuseService, Exhausted, QuotaReached, RegionBlocked, SessionExpired

### Community 107 - "Upscale4kService"
Cohesion: 0.15
Nodes (6): UpscaleSettings, Engine, FAST, QUALITY, SEEDVR2, Getter

### Community 108 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 109 - "ScriptProjectDto"
Cohesion: 0.11
Nodes (3): ScriptProjectDto, CachedDto, ScriptSelectedRunTest

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 114 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 115 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 116 - "ScriptReference"
Cohesion: 0.12
Nodes (10): ScriptReference, ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED (+2 more)

### Community 117 - ".generate"
Cohesion: 0.10
Nodes (4): MuseAccountPicker, NotLoggedIn, Result, MuseServiceTest

### Community 118 - "VippromptCard.vue"
Cohesion: 0.10
Nodes (20): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+12 more)

### Community 119 - "HeroNameFolderImportTest.java"
Cohesion: 0.13
Nodes (7): FolderDeletedFilesTest, FakeConfig, FakeConfig, MoveOverStaleRowTest, FakeConfig, FakeConfig, FakeConfig

### Community 120 - "refresh"
Cohesion: 0.22
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 122 - "SettingsController"
Cohesion: 0.09
Nodes (4): SettingsController, SettingsDto, SettingsService, Kiến trúc

### Community 123 - "FlowClient"
Cohesion: 0.12
Nodes (5): FlowClient, Credits, java.net.Authenticator, RpcFrame, FlowSession

### Community 125 - ".run"
Cohesion: 0.19
Nodes (6): VeoClipRunner, Hooks, Result, VeoModels, VeoModel, VeoPromptBuilder

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 129 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 130 - ".network"
Cohesion: 0.20
Nodes (6): ImageErrorPolicy, Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

### Community 131 - "Api888Outage"
Cohesion: 0.26
Nodes (4): Api888Outage, Decision, State, Api888OutageTest

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 137 - "MuseAccountsTable.vue"
Cohesion: 0.15
Nodes (8): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table

### Community 139 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 140 - "ScriptBlockAnalyzer"
Cohesion: 0.22
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

### Community 141 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 143 - "Api888Service"
Cohesion: 0.11
Nodes (6): Api888Service, Fallback, HostedUrl, Model, Unreadable, Upload

### Community 144 - "runPicked"
Cohesion: 0.50
Nodes (4): clearSelection(), runPicked(), runScenes(), runSelectedClips()

### Community 145 - "refState"
Cohesion: 0.50
Nodes (4): refGroups, refState(), refSummary, sortedRefs

### Community 148 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 149 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

### Community 151 - "VeoAccountPool"
Cohesion: 0.14
Nodes (8): AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker, FlowBusySwitchTest

### Community 153 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 154 - "Worker"
Cohesion: 0.15
Nodes (3): AppChromeCleaner, ChromeLauncher, Worker

### Community 156 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 161 - "FlowVideoService"
Cohesion: 0.16
Nodes (4): FlowGenerationService, FlowVideoService, Request, Result

### Community 166 - "ScriptClip"
Cohesion: 0.08
Nodes (13): ClipUpscaleDto, GeneratedFileDto, ScriptProjectUpdateRequest, ScriptRedoRequest, GeneratedFile, MediaKind, AUDIO, IMAGE (+5 more)

## Knowledge Gaps
- **79 isolated node(s):** `ark:studio-tool-backend`, `QUEUED`, `RUNNING`, `DONE`, `FAILED` (+74 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1125 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **42 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ScriptRunner` connect `ScriptRunner` to `ScriptService`, `Api888Outage`, `Api888Exception`, `.byAssetId`, `.readSegments`, `ScriptBlockAnalyzer`, `list`, `Api888Service`, `lombok.RequiredArgsConstructor`, `ProjectFolderService`, `VeoAccount`, `ScriptProject`, `Api888Pool`, `BotsdService`, `ScriptClip`, `BoyesirService`, `OneRouteService`, `.str`, `FileLibraryService`, `SchemaFixes`, `org.springframework.transaction.annotation.Transactional`, `.approve`, `ScriptReferenceRepository`, `.findByProjectIdOrderByKindAscCodeAsc`, `Config`, `Studio Tool 2.0`, `AssetLibraryService`, `MuseService`, `ScriptProjectDto`, `Các bước (làm lần lượt)`, `ScriptReference`, `HeroNameFolderImportTest.java`, `.run`?**
  _High betweenness centrality (0.057) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `QUEUED`, `RUNNING` to the rest of the system?**
  _79 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.017857142857142856 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `ScriptService`, `Api888Exception`, `.readSegments`, `.byAssetId`, `ScriptBlockAnalyzer`, `list`, `ProjectFolderService`, `VeoAccount`, `VeoAccountPool`, `Status`, `Api888Pool`, `.str`, `ScriptClip`, `AssetApi`, `FileLibraryService`, `VeoAccount`, `org.springframework.transaction.annotation.Transactional`, `ScriptRunner`, `.approve`, `ScriptReferenceRepository`, `.findByProjectIdOrderByKindAscCodeAsc`, `Config`, `org.junit.jupiter.api.Test`, `AssetLibraryService`, `ScriptProjectDto`, `ScriptReference`, `HeroNameFolderImportTest.java`, `VeoFallbackTest.java`, `.run`?**
  _High betweenness centrality (0.055) - this node is a cross-community bridge._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.06865401987353206 - nodes in this community are weakly interconnected._
- **Why does `Config` connect `Config` to `ScriptService`, `map`, `ScriptBlockAnalyzer`, `assertequals`, `list`, `Api888Service`, `.setup0`, `lombok.RequiredArgsConstructor`, `.str`, `.save`, `Api888Pool`, `FlowVideoService`, `BotsdService`, `Upscale4kService`, `ScriptClip`, `BoyesirService`, `OneRouteService`, `DesktopShell`, `.str`, `FileLibraryService`, `VeoAccount`, `Account`, `ScriptRunner`, `.approve`, `ScriptReferenceRepository`, `.call`, `AssetLibraryService`, `MuseService`, `Upscale4kService`, `.generate`, `HeroNameFolderImportTest.java`, `SettingsController`, `VeoSettings`?**
  _High betweenness centrality (0.055) - this node is a cross-community bridge._