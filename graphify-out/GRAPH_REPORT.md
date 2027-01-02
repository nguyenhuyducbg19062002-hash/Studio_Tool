# Graph Report - Studio_Tool_BaoMat  (2027-01-02)

## Corpus Check
- 453 files · ~326,876 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 16 file(s) not represented in the graph (top: (none) 7, .properties 4, .bat 3)

## Summary
- 5769 nodes · 19712 edges · 179 communities (107 shown, 72 thin omitted)
- Extraction: 82% EXTRACTED · 18% INFERRED · 0% AMBIGUOUS · INFERRED: 3476 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `f81981c2`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- path
- map
- ScriptView.vue
- ScriptReference
- ScriptProject
- Config
- ScriptReferenceDto
- .open
- AssetsView.vue
- BoyesirService
- ProjectFolderService
- Api888Service
- ScriptImportService
- VeoAccountKeeper
- .parse
- org.junit.jupiter.api.Test
- jakarta.annotation.PreDestroy
- core.py
- MuseService
- design_system.py
- GeneratedFile.java
- .describe
- useMuse.js
- useUpscale4k.js
- AssetApi
- LicenseService
- .write
- validate_data.py
- MuseAccounts
- RequestGateTest.java
- AppStopper
- .status
- ScriptService
- .generate
- lombok.RequiredArgsConstructor
- Upscale4kService
- ScriptProjectController.java
- org.springframework.web.bind.annotation.GetMapping
- ProviderSubmitTest
- FileLibraryService
- Api888Client
- VeoAccountPool
- ScriptProjectController
- JobDto
- preview.py
- AssetsView.vue
- VippromptService
- LikemmoClient
- org.springframework.transaction.annotation.Transactional
- VeoFallbackTest
- .generateVideo
- App.vue
- FlowImageRequests
- No Slop UI
- JobContext
- .get
- Api888Pool
- RequestGateTest.java
- rtxvsr_lite.py
- WorkGate
- FlowException
- VeoAccountsPanel.vue
- MuseProfiles
- LoginGate.vue
- MuseRotation
- .download
- FlowCaptchaService
- VeoAccount
- steps
- steps
- OneRouteService
- VippromptCatalog
- .getCode
- UpscaleInstaller
- package.json
- .str
- RefFolderImport.vue
- VeoException
- FlowVideoService
- LicenseClient
- UpscaleSettings
- FlowRpcGate
- VideoView.vue
- VippromptException
- useApi888Accounts.js
- SettingsService
- BoyesirClient
- ApiError
- UpscaleEngine
- .makeImage
- VippromptCard.vue
- UpdateService
- .write
- drafts.js
- org.springframework.web.bind.annotation.PostMapping
- FlowGenerationService
- Parser
- useApi888Models.js
- DesktopShell
- org.springframework.web.bind.annotation.GetMapping
- .of
- UI/UX Pro Max - Design Intelligence
- ScriptFileMatcher
- .getId
- TosClient
- .findByProjectIdOrderBySeq
- ScriptDtoParts
- SchemaFixes
- AccessGuardTest
- SubmitUncertain
- OneRouteCard.vue
- qc-clips.py
- .login
- Relay
- BotsdClient
- Các bước (làm lần lượt)
- PayAgainException
- BM25
- com.sun.net.httpserver.HttpExchange
- Common Rules for Professional UI + Pre-Delivery Checklist
- Quick Reference
- shots.js
- BackgroundMusic.vue
- Api888Outage
- B. Tính năng theo từng nguồn video
- ArkStudioApplication.java
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- api.js
- MusicController
- .toDto
- .download
- .from
- .videoDirOf
- BotsdException
- ProjectFolderNamesTest
- search.py
- VeoMoneyTest
- TaskFailedException.java
- AccessGuard
- BoyesirClientTest
- Stack Recipes
- ExcelRescanTest
- DatabaseUrlTest
- .open
- free-port.cjs
- ImageStatus
- Status
- ark.service.veo.VeoClipRunner.Hooks
- ScriptBlockAnalyzer
- Colour Palettes
- VeoGaveUp
- .manualGenerate
- ark:studio-tool-backend
- .await
- FlowVideoService
- ProjectSettingsCheck.java
- KeepOffRealData.java
- LinkExpired.java

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 221 edges
2. `ScriptClip` - 188 edges
3. `Config` - 179 edges
4. `ScriptReference` - 127 edges
5. `GeneratedFile` - 124 edges
6. `ScriptRunner` - 108 edges
7. `ScriptService` - 102 edges
8. `vue` - 79 edges
9. `ScriptClipRepository` - 72 edges
10. `MuseService` - 69 edges

## Surprising Connections (you probably didn't know these)
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `888API: nhiều tài khoản, chia luồng (23/12/2026)` --references--> `Api888Pool`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/api888/Api888Pool.java
- `Sổ lỗi đã sửa` --references--> `LocalOriginFilter`  [INFERRED]
  docs/SO-LOI.md → backend/src/main/java/ark/config/LocalOriginFilter.java
- `Sổ lỗi đã sửa` --references--> `WorkGate`  [INFERRED]
  docs/SO-LOI.md → backend/src/main/java/ark/service/access/WorkGate.java
- `Sổ lỗi đã sửa` --references--> `Tool`  [INFERRED]
  docs/SO-LOI.md → backend/src/main/java/ark/service/upscale/UpscaleInstaller.java

## Import Cycles
- None detected.

## Communities (179 total, 72 thin omitted)

### Community 2 - "ScriptView.vue"
Cohesion: 0.01
Nodes (170): syncReferenceOrder(), act(), aiProgress, aiTargets, aiWriteAll(), ALL_RATIOS, analyzeBlock(), api888HostNote (+162 more)

### Community 3 - "ScriptReference"
Cohesion: 0.05
Nodes (9): ScriptReference, ClipRefEdit, ImageErrorPolicy, PamBoardMaker, ReferenceFiles, ScriptImageRunner, RefCheck, PamSeedanceInputsTest (+1 more)

### Community 4 - "ScriptProject"
Cohesion: 0.04
Nodes (18): ScriptClip, ScriptProject, ClipErrorPolicy, ClipRunnerApi888, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo (+10 more)

### Community 5 - "Config"
Cohesion: 0.09
Nodes (16): Config, ScriptProjectUpdateRequest, GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, GlobalExceptionHandler (+8 more)

### Community 6 - "ScriptReferenceDto"
Cohesion: 0.09
Nodes (7): ScriptReferenceDto, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án

### Community 8 - "AssetsView.vue"
Cohesion: 0.04
Nodes (46): formatTime(), emit, job, logBox, poll(), pollError, props, {
  IMAGE_STATUS, KIND, NEED_IMG_KEY, NEED_KEY, REF_STATE, aiProgress, aiTargets, aiWriteAll,
  api888HostNote, appSettings, approveAll, approveRef, autoMatch, busy, canMakeImages, clearFace,
  downloadZip, failedRefs, flashRef, folderImport, folderImportFiles, generateRefs, hasBytePlusKey, imageMaker,
  isBytePlus, isVeoProject, jumpToRef, matchVpAssets, openPrompt, pickerFor, project, promptWriterName,
  prov, pushCharactersToVp, refFilter, refGroups, refState, refSummary, refs, rejectRef,
  setRef, showVp, sortedRefs, stopRefs, syncOutfits, uploadFace, uploadRef, variantsOf,
  vpPending
} (+38 more)

### Community 9 - "BoyesirService"
Cohesion: 0.19
Nodes (4): BoyesirService, Model, Uploaded, VideoRequest

### Community 10 - "ProjectFolderService"
Cohesion: 0.24
Nodes (7): ProjectFolderService, ExcelFile, OpenResult, ScanReport, Selection, SubFolder, SyncResult

### Community 11 - "Api888Service"
Cohesion: 0.05
Nodes (16): Api888ImageHosts, Api888Service, Fallback, HostedUrl, Model, Multipart, Unreadable, Upload (+8 more)

### Community 12 - "ScriptImportService"
Cohesion: 0.05
Nodes (27): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptImportResult, ScriptExcelReaders (+19 more)

### Community 13 - "VeoAccountKeeper"
Cohesion: 0.10
Nodes (6): VeoAccountController, VeoAccountKeeper, VeoLoginService, Job, VeoAccountKeeperCreditsTest, VeoLoginServiceTest

### Community 15 - "org.junit.jupiter.api.Test"
Cohesion: 0.05
Nodes (18): ImageDecode, Decoded, Network, MAYBE_SENT, NONE, NOT_SENT, LocalOriginFilterTest, ScriptClipWarningsTest (+10 more)

### Community 17 - "core.py"
Cohesion: 0.06
Nodes (31): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _legacy_successor_guidance() (+23 more)

### Community 18 - "MuseService"
Cohesion: 0.11
Nodes (3): MuseAccountPicker, MuseService, ChromeCdp

### Community 19 - "design_system.py"
Cohesion: 0.05
Nodes (29): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+21 more)

### Community 22 - "useMuse.js"
Cohesion: 0.04
Nodes (68): newestFirst, page, pageSize, removeSelected(), rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll } (+60 more)

### Community 23 - "useUpscale4k.js"
Cohesion: 0.05
Nodes (47): byCode, emit, escapeRe(), list, options, picking, props, set() (+39 more)

### Community 25 - "LicenseService"
Cohesion: 0.10
Nodes (6): LicenseController, LicenseService, RequestGateTest, ClosingAppTest, LicenseServiceTest, Sổ lỗi đã sửa

### Community 26 - ".write"
Cohesion: 0.07
Nodes (10): MuseLoginSteps, MusePage, NotLoggedIn, QuotaReached, RegionBlocked, Result, SessionExpired, Session (+2 more)

### Community 27 - "validate_data.py"
Cohesion: 0.08
Nodes (41): _object_without_duplicates(), parse_decision_rules(), _validate_action(), _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract() (+33 more)

### Community 28 - "MuseAccounts"
Cohesion: 0.08
Nodes (7): MuseMailboxes, MuseAccounts, Account, Parsed, MuseAccountsSafeSaveTest, MuseTempMailPlusTest, MuseAccountsTest

### Community 29 - "RequestGateTest.java"
Cohesion: 0.17
Nodes (5): LicenseGateFilter, ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter, RequestPaths

### Community 30 - "AppStopper"
Cohesion: 0.12
Nodes (3): AppExit, AppStopper, LastClose

### Community 32 - "ScriptService"
Cohesion: 0.13
Nodes (4): ScriptClipDto, ScriptCodes, ScriptService, Limits

### Community 33 - ".generate"
Cohesion: 0.06
Nodes (15): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _is_negated_dark(), _light_mode_search_query(), _pattern_is_landing(), _query_wants_dark() (+7 more)

### Community 34 - "lombok.RequiredArgsConstructor"
Cohesion: 0.15
Nodes (7): Api888AccountController, BoyesirController, GenerationController, OneRouteController, VeoController, VippromptController, GenerationService

### Community 35 - "Upscale4kService"
Cohesion: 0.06
Nodes (11): 3. Bản đồ code (Codebase Map), ClipUpscaleDto, ClipUpscale, Status, DONE, FAILED, QUEUED, RUNNING (+3 more)

### Community 36 - "ScriptProjectController.java"
Cohesion: 0.12
Nodes (13): CreateAssetGroupRequest, ImageGenerationRequest, PushFilesRequest, PushUrlRequest, ScriptClipUpdateRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest (+5 more)

### Community 37 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.11
Nodes (3): SettingsController, ConnectionTestDto, Probe

### Community 38 - "ProviderSubmitTest"
Cohesion: 0.16
Nodes (3): QueueStopTest, ProviderSubmitTest, ScriptFixtures

### Community 39 - "FileLibraryService"
Cohesion: 0.12
Nodes (4): GeneratedFileDto, FileLibraryService, Deleted, ThumbnailService

### Community 40 - "Api888Client"
Cohesion: 0.07
Nodes (6): Api888Client, Multipart, Api888ClientTest, Api888ImageTest, Api888ImageTaskTest, ClipRunnerApi888DownloadTest

### Community 41 - "VeoAccountPool"
Cohesion: 0.10
Nodes (7): VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoSettings, FlowBusySwitchTest

### Community 43 - "JobDto"
Cohesion: 0.11
Nodes (5): AssetController, JobController, VideoTaskController, JobDto, PageResponse

### Community 44 - "preview.py"
Cohesion: 0.08
Nodes (22): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+14 more)

### Community 45 - "AssetsView.vue"
Cohesion: 0.04
Nodes (45): formatSize(), emit, imageUrls, props, push(), refs, remove(), router (+37 more)

### Community 46 - "VippromptService"
Cohesion: 0.11
Nodes (5): VippromptClient, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 47 - "LikemmoClient"
Cohesion: 0.17
Nodes (7): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox, MuseHotmailTest

### Community 50 - ".generateVideo"
Cohesion: 0.10
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, Params (+1 more)

### Community 51 - "App.vue"
Cohesion: 0.08
Nodes (28): BULBS, groups, lights, route, settings, ui, xmas, canvas (+20 more)

### Community 52 - "FlowImageRequests"
Cohesion: 0.14
Nodes (4): FlowImageRequests, ImageModel, ModelCatalogService, ModelCatalogTest

### Community 53 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 54 - "JobContext"
Cohesion: 0.05
Nodes (27): JobRecord, Status, CANCELLED, FAILED, RUNNING, SUCCEEDED, JobRecordRepository, JobContext (+19 more)

### Community 55 - ".get"
Cohesion: 0.14
Nodes (6): AssetLibraryService, FakeConfig, FakeConfig, FakeConfig, FakeConfig, FakeConfig

### Community 56 - "Api888Pool"
Cohesion: 0.05
Nodes (18): SafeFiles, Api888Exception, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY (+10 more)

### Community 58 - "rtxvsr_lite.py"
Cohesion: 0.08
Nodes (11): ck(), CudaFrame, DLDataType, DLDevice, DLManagedTensor, DLTensor, download(), main() (+3 more)

### Community 59 - "WorkGate"
Cohesion: 0.09
Nodes (11): Mất quyền / mất mạng (02/01/2027), WorkGate, Mode, CLOSED, DRAINING, OPEN, Stopped, WorkGateTest (+3 more)

### Community 60 - "FlowException"
Cohesion: 0.09
Nodes (19): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+11 more)

### Community 61 - "VeoAccountsPanel.vue"
Cohesion: 0.04
Nodes (51): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+43 more)

### Community 63 - "LoginGate.vue"
Cohesion: 0.06
Nodes (39): clock, ending, left, props, text, timer, title, COLORS (+31 more)

### Community 66 - "FlowCaptchaService"
Cohesion: 0.08
Nodes (5): VeoFlowController, ChromeLauncher, FlowCaptchaService, Worker, ChromeKillProfileTest

### Community 67 - "VeoAccount"
Cohesion: 0.06
Nodes (16): VeoAccountDto, VeoAccountRequest, VeoAccount, Status, ACTIVE, EXPIRED, UNKNOWN, Type (+8 more)

### Community 68 - "steps"
Cohesion: 0.05
Nodes (33): Totp, TotpTest, GH_TOKEN, arch, runner, jobs, mac, runs-on (+25 more)

### Community 69 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 70 - "OneRouteService"
Cohesion: 0.07
Nodes (8): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteServiceTest

### Community 71 - "VippromptCatalog"
Cohesion: 0.13
Nodes (5): ImageModel, VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 73 - "UpscaleInstaller"
Cohesion: 0.15
Nodes (3): UpscaleInstaller, Tool, UpscaleInstallerTest

### Community 74 - "package.json"
Cohesion: 0.07
Nodes (33): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+25 more)

### Community 75 - ".str"
Cohesion: 0.07
Nodes (7): Api888ModelSpecs, OtpMailbox, TempMailInbox, ChromeReader, TempMailPlusInbox, ReferencesJson, Api888ImageSizeTest

### Community 76 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (27): read(), addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput (+19 more)

### Community 77 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 78 - "FlowVideoService"
Cohesion: 0.10
Nodes (5): FlowClient, Credits, java.net.Authenticator, RpcFrame, FlowSession

### Community 79 - "LicenseClient"
Cohesion: 0.08
Nodes (11): LicenseClient, State, NEED_CHANGE, NEED_LOGIN, OFFLINE_OK, OK, Status, FakeLicenseServer (+3 more)

### Community 80 - "UpscaleSettings"
Cohesion: 0.12
Nodes (8): GpuInfo, UpscaleSettings, Engine, FAST, QUALITY, RTX, SEEDVR2, Getter

### Community 81 - "FlowRpcGate"
Cohesion: 0.10
Nodes (8): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FakeArkServer, FlowRpcGateTest

### Community 82 - "VideoView.vue"
Cohesion: 0.03
Nodes (74): fileToDataUrl(), emit, error, families, family, form, keySet, loadingModels (+66 more)

### Community 84 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (21): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+13 more)

### Community 85 - "SettingsService"
Cohesion: 0.15
Nodes (3): SettingsDto, SettingsUpdateRequest, SettingsService

### Community 88 - "UpscaleEngine"
Cohesion: 0.16
Nodes (4): UpscaleEngine, Cancelled, Probe, UpscaleEngineTest

### Community 89 - ".makeImage"
Cohesion: 0.08
Nodes (7): SubmitRefused, Api888ImageTasks, ImageJobMemo, ImageJobMemo, Api888SubmitRejected, OneRouteImageResumeTest, Memo

### Community 90 - "VippromptCard.vue"
Cohesion: 0.11
Nodes (22): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+14 more)

### Community 91 - "UpdateService"
Cohesion: 0.05
Nodes (16): AppVersion, DesktopLauncher, ReleasePageReader, UpdateService, Release, State, DOWNLOADING, ERROR (+8 more)

### Community 94 - "drafts.js"
Cohesion: 0.12
Nodes (30): busy, logout(), name, draftCount(), draftKeys(), drop(), dropDraft(), dropWhenDone() (+22 more)

### Community 95 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.14
Nodes (4): AppController, SystemController, UpdateController, UpscaleController

### Community 96 - "FlowGenerationService"
Cohesion: 0.23
Nodes (4): FlowGenerationService, AccountTask, VeoModels, VeoModel

### Community 98 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 101 - ".of"
Cohesion: 0.17
Nodes (7): PlainError, Sent, MAYBE, NO, YES, Text, PlainErrorTest

### Community 102 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 103 - "ScriptFileMatcher"
Cohesion: 0.18
Nodes (9): ScriptFileMatchDto, Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn (+1 more)

### Community 109 - "SchemaFixes"
Cohesion: 0.12
Nodes (9): SchemaFixes, Api888DownloadRescue, SchemaFixesTest, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 111 - "SubmitUncertain"
Cohesion: 0.14
Nodes (3): SubmitUncertain, ClipRunnerBotsd, ClipSender

### Community 112 - "OneRouteCard.vue"
Cohesion: 0.10
Nodes (24): appSettings, doClear(), doSave(), form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy (+16 more)

### Community 113 - "qc-clips.py"
Cohesion: 0.25
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 114 - ".login"
Cohesion: 0.18
Nodes (3): BotsdService, BotsdModel, Call

### Community 115 - "Relay"
Cohesion: 0.18
Nodes (4): MuseProxyRelay, Relay, Spec, MuseProxyRelayTest

### Community 117 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (15): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+7 more)

### Community 119 - "BM25"
Cohesion: 0.17
Nodes (3): BM25, _get_bm25(), _suggest_identities()

### Community 121 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 122 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 123 - "shots.js"
Cohesion: 0.14
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 124 - "BackgroundMusic.vue"
Cohesion: 0.24
Nodes (13): load(), name, on, picker, play(), playing, setVolume(), toggle() (+5 more)

### Community 126 - "Api888Outage"
Cohesion: 0.29
Nodes (4): Api888Outage, Decision, State, Api888OutageTest

### Community 127 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.15
Nodes (11): A. Thư viện ảnh riêng cho từng dự án, B0. Bảng so sánh (theo tài liệu từng API), B1. Cấu hình chạy: hiện / ẩn theo nguồn, B2. Tab Ảnh tham chiếu: hiện / ẩn theo nguồn, B3. Danh sách clip / chạy clip, B4. Video / âm thanh tham chiếu, B5. Trang Cài đặt, B. Tính năng theo từng nguồn video (+3 more)

### Community 130 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 131 - "api.js"
Cohesion: 0.04
Nodes (63): api, toasts, checking, clear(), emit, form, props, save() (+55 more)

### Community 132 - "MusicController"
Cohesion: 0.23
Nodes (3): FileController, MusicController, MusicControllerTest

### Community 135 - ".from"
Cohesion: 0.13
Nodes (5): ArkClient, ImageGenerator, Params, TextModel, VideoTaskService

### Community 139 - "search.py"
Cohesion: 0.22
Nodes (3): format_output(), _require_design_system(), validate_args()

### Community 149 - "AccessGuard"
Cohesion: 0.12
Nodes (8): AccessGuard, Cause, LOGGED_OUT, OFFLINE, REVOKED, Countdown, NetworkProbe, SocketNetworkProbe

### Community 156 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 157 - "ExcelRescanTest"
Cohesion: 0.14
Nodes (7): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED, ExcelRescanTest

### Community 161 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 162 - "ImageStatus"
Cohesion: 0.22
Nodes (7): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED

### Community 165 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 168 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 189 - ".await"
Cohesion: 0.20
Nodes (3): BoyesirTaskFailed, Outcome, BoyesirClientTest

### Community 190 - "FlowVideoService"
Cohesion: 0.08
Nodes (8): FlowImages, SendScope, FlowVideoService, ImageScope, Request, Result, Sender, VeoImageMaker

## Knowledge Gaps
- **93 isolated node(s):** `MAYBE`, `NO`, `YES`, `CHARACTER`, `LOCATION` (+88 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1267 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **72 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ScriptRunner` connect `ScriptProject` to `path`, `map`, `ScriptReference`, `Config`, `ScriptReferenceDto`, `.open`, `BoyesirService`, `Api888Service`, `VeoAccountKeeper`, `jakarta.annotation.PreDestroy`, `MuseService`, `ScriptService`, `lombok.RequiredArgsConstructor`, `Upscale4kService`, `ProviderSubmitTest`, `FileLibraryService`, `ScriptProjectController`, `VippromptService`, `org.springframework.transaction.annotation.Transactional`, `JobContext`, `.get`, `Api888Pool`, `WorkGate`, `FlowException`, `.download`, `OneRouteService`, `.getCode`, `.makeImage`, `.ensureActiveAsset`, `org.springframework.web.bind.annotation.GetMapping`, `.getId`, `.findByProjectIdOrderBySeq`, `SchemaFixes`, `SubmitUncertain`, `.login`, `Api888Outage`, `.toDto`, `.from`, `.videoDirOf`, `AccessGuard`, `ScriptBlockAnalyzer`?**
  _High betweenness centrality (0.042) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptClip` (e.g. with `.dropsStoredModelLimitWarnings()` and `.onlyModelLimitMeansNoWarning()`) actually correct?**
  _`ScriptClip` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `MAYBE`, `NO`, `YES` to the rest of the system?**
  _93 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `path` be split into smaller, more focused modules?**
  _Cohesion score 0.06028993361333153 - nodes in this community are weakly interconnected._
- **Why does `Config` connect `Config` to `path`, `map`, `ScriptReference`, `ScriptProject`, `BoyesirService`, `Api888Service`, `MuseService`, `AssetApi`, `.write`, `RequestGateTest.java`, `.status`, `ScriptService`, `lombok.RequiredArgsConstructor`, `Upscale4kService`, `org.springframework.web.bind.annotation.GetMapping`, `ProviderSubmitTest`, `FileLibraryService`, `VeoAccountPool`, `VippromptService`, `JobContext`, `.get`, `Api888Pool`, `WorkGate`, `MuseRotation`, `OneRouteService`, `.getCode`, `UpscaleSettings`, `SettingsService`, `FlowGenerationService`, `DesktopShell`, `org.springframework.web.bind.annotation.GetMapping`, `.login`, `.client`, `.toDto`, `.from`, `ExcelRescanTest`, `.open`, `ScriptBlockAnalyzer`, `.manualGenerate`?**
  _High betweenness centrality (0.037) - this node is a cross-community bridge._
- **Should `map` be split into smaller, more focused modules?**
  _Cohesion score 0.05703146755778335 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `path`, `map`, `ScriptReference`, `Config`, `ScriptReferenceDto`, `.open`, `ProjectFolderService`, `ScriptImportService`, `org.junit.jupiter.api.Test`, `GeneratedFile.java`, `.describe`, `AssetApi`, `ProviderSubmitTest`, `ScriptProjectController`, `VeoFallbackTest`, `FlowException`, `.download`, `VeoAccount`, `.makeImage`, `.ensureActiveAsset`, `.write`, `DesktopShell`, `org.springframework.web.bind.annotation.GetMapping`, `.getId`, `SubmitUncertain`, `.getRootDir`, `.videoDirOf`, `.open`, `Status`, `ScriptBlockAnalyzer`?**
  _High betweenness centrality (0.036) - this node is a cross-community bridge._