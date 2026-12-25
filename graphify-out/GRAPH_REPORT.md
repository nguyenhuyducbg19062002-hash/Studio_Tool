# Graph Report - Studio_tool  (2026-12-25)

## Corpus Check
- 349 files · ~260,723 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4258 nodes · 13683 edges · 163 communities (119 shown, 44 thin omitted)
- Extraction: 88% EXTRACTED · 12% INFERRED · 0% AMBIGUOUS · INFERRED: 1693 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `33e6f24e`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- ScriptView.vue
- ScriptService
- ArkClient
- Api888Client
- .run
- .readSegments
- lombok.Data
- GeneratedFile
- TasksView.vue
- org.springframework.http.ResponseEntity
- JobDto
- standardcharsets
- ioexception
- FlowCaptchaService
- AssetsView.vue
- lombok.RequiredArgsConstructor
- org.springframework.transaction.annotation.Transactional
- org.junit.jupiter.api.Test
- .parse
- Session
- ProjectFolderService
- OneRouteCard.vue
- VeoAccountService
- api
- VeoRunConfig.vue
- MuseAccounts
- VeoLoginService
- design_system.py
- Api888ImageHosts
- ScriptProject
- VeoException
- useMuse.js
- Api888Pool
- VeoAccountsPanel.vue
- core.py
- HeroNameFolderImportTest.java
- BoyesirClient
- useApi888Accounts.js
- act
- org.springframework.stereotype.Component
- VeoAccountKeeper
- vue
- vue
- AssetLibraryService
- RefFolderImport.vue
- Api888Service
- .parse
- FlowRpcGate
- App.vue
- ScriptFileMatcher
- qc-clips.py
- UpdateService
- .call
- BoyesirService
- OneRouteService
- VeoAccountPool
- UpdateBanner.vue
- with
- TosClient
- DesktopShell
- SettingsView.vue
- .makeImage
- FileLibraryService
- FlowException
- .all
- instant
- validate_data.py
- org.springframework.web.bind.annotation.PostMapping
- ThumbnailService.java
- RefPicker.vue
- BotsdClient
- .generate
- .dispatch
- useApi888Models.js
- DesktopLauncher
- ScriptRunner
- TempMailPlusInbox
- .status
- OneRouteClient
- ScriptReferenceRepository
- BoyesirVideoForm.vue
- ScriptReference
- preview.py
- FlowVideoService
- ScriptClip
- .otpAttempt
- No Slop UI
- .parse
- .imageLimit
- UI/UX Pro Max - Design Intelligence
- NoCacheIndexFilter.java
- format_ascii_box
- ArkStudioApplication.java
- ClipRefEditor.vue
- Studio Tool 2.0
- B. Tính năng theo từng nguồn video
- ProjectFolderDialog.vue
- draftSpec
- VeoCaptchaPanel.vue
- LikemmoClient
- FlowVideoService
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- .setup
- .notOlder
- Common Rules for Professional UI + Pre-Delivery Checklist
- Quick Reference
- .run
- BM25
- Các bước (làm lần lượt)
- Status
- Api888Accounts
- org.springframework.web.bind.annotation.GetMapping
- ProjectFolderNamesTest
- BoyesirClientTest
- refresh
- WebConfig.java
- Config
- .network
- ImageStatus
- reasoning_contract.py
- FlowCaptchaService
- ScriptImportService.java
- State
- TempMailInbox
- ArkClient
- Stack Recipes
- Api888ImageTaskTest
- ClipEngineTag.vue
- Status
- free-port.cjs
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- Api888ImageTest
- VeoFallbackTest
- ScriptBlockAnalyzer
- syncReferenceOrder
- VeoGaveUp
- Api888Service
- runPicked
- refState
- BoyesirException
- Status
- folderName
- limitParams
- checkImageHost
- clipSummary
- ark:studio-tool-backend
- Colour Palettes
- .getPasswordAuthentication
- Status
- .from
- Totp
- SystemController
- VeoController
- .parseRelease
- push
- .shortBody

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 159 edges
2. `Config` - 146 edges
3. `GeneratedFile` - 98 edges
4. `ScriptReference` - 93 edges
5. `ScriptClip` - 92 edges
6. `ScriptRunner` - 86 edges
7. `ScriptService` - 78 edges
8. `vue` - 62 edges
9. `Json` - 59 edges
10. `FileLibraryService` - 58 edges

## Surprising Connections (you probably didn't know these)
- `3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`)` --references--> `SchemaFixes`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/config/SchemaFixes.java
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `4. Các bước làm` --references--> `FileController`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/controller/FileController.java
- `Bước 2 – Trang tài khoản Muse` --references--> `MuseController`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/controller/MuseController.java

## Import Cycles
- None detected.

## Communities (163 total, 44 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (86): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+78 more)

### Community 1 - "ScriptService"
Cohesion: 0.06
Nodes (6): ScriptProjectController, ScriptProjectDto, ScriptReferenceDto, ScriptCodes, ScriptService, ScriptSelectedRunTest

### Community 2 - "ArkClient"
Cohesion: 0.08
Nodes (12): Params, Media, ImageModel, TextModel, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI (+4 more)

### Community 3 - "Api888Client"
Cohesion: 0.11
Nodes (3): Api888Client, Multipart, Api888ClientTest

### Community 4 - ".run"
Cohesion: 0.08
Nodes (8): Api888Exception, ClipRunnerApi888, ClipRunnerBoyesir, ark.service.veo.VeoClipRunner.Hooks, Api888FetchFailTest, Api888GuardrailTest, Api888PromptLimitTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.07
Nodes (21): ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip (+13 more)

### Community 6 - "lombok.Data"
Cohesion: 0.14
Nodes (11): CreateAssetGroupRequest, ImageGenerationRequest, PushUrlRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest (+3 more)

### Community 7 - "GeneratedFile"
Cohesion: 0.09
Nodes (11): GeneratedFileDto, ScriptClipDto, ScriptClipUpdateRequest, ScriptProjectUpdateRequest, ScriptRedoRequest, GeneratedFile, MediaKind, AUDIO (+3 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.06
Nodes (24): formatTime(), emit, job, logBox, poll(), pollError, props, DOTS (+16 more)

### Community 9 - "org.springframework.http.ResponseEntity"
Cohesion: 0.11
Nodes (3): ApiError, GlobalExceptionHandler, ArkException

### Community 10 - "JobDto"
Cohesion: 0.09
Nodes (7): AssetController, JobDto, PushFilesRequest, JobContext, JobService, Work, VideoTaskService

### Community 11 - "standardcharsets"
Cohesion: 0.12
Nodes (4): AppVersion, name, permissions, contents

### Community 14 - "AssetsView.vue"
Cohesion: 0.10
Nodes (15): refFromAsset(), activeSelection(), assets, createGroup(), groups, jobId, loadAll(), query (+7 more)

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.19
Nodes (6): Api888AccountController, BoyesirController, GenerationController, JobController, OneRouteController, VideoTaskController

### Community 16 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.13
Nodes (3): JobRecordRepository, ScriptClipRepository, VeoUploadRepository

### Community 17 - "org.junit.jupiter.api.Test"
Cohesion: 0.09
Nodes (6): LocalOriginFilterTest, FlowErrorsFriendlyTest, Api888RelinkRotationTest, Api888TaskRefTest, MuseServiceTest, ChromeKillProfileTest

### Community 18 - ".parse"
Cohesion: 0.06
Nodes (6): Parser, ImageModel, FlowVideoRequests, ModelCatalogService, FlowVideoRequestsTest, ModelCatalogTest

### Community 19 - "Session"
Cohesion: 0.09
Nodes (7): MuseAccountPicker, MuseLoginSteps, MusePage, NotLoggedIn, Result, Session, WebSocket.Listener

### Community 20 - "ProjectFolderService"
Cohesion: 0.10
Nodes (10): ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder, SyncResult (+2 more)

### Community 21 - "OneRouteCard.vue"
Cohesion: 0.14
Nodes (13): appSettings, form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy, clear(), load() (+5 more)

### Community 22 - "VeoAccountService"
Cohesion: 0.10
Nodes (9): VeoAccountDto, VeoAccountRequest, Type, FREE, PRO, ULTRA, VeoAccountService, VeoCookieStore (+1 more)

### Community 23 - "api"
Cohesion: 0.06
Nodes (40): api, emit, imageUrls, props, push(), refs, remove(), router (+32 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.07
Nodes (30): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+22 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.13
Nodes (4): MuseAccounts, Account, MuseAccountsSafeSaveTest, MuseTempMailPlusTest

### Community 26 - "VeoLoginService"
Cohesion: 0.17
Nodes (4): VeoLoginService, AutoFill, Job, VeoLoginServiceTest

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 28 - "Api888ImageHosts"
Cohesion: 0.18
Nodes (3): Api888ImageHosts, Multipart, Api888RelinkDemoteTest

### Community 29 - "ScriptProject"
Cohesion: 0.07
Nodes (5): ScriptProject, ProjectArkDir, ScriptDtoParts, ScriptPromptWriter, ScriptRunChecks

### Community 30 - "VeoException"
Cohesion: 0.13
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.11
Nodes (33): autoLogin, { busy, importText, assignProxies, loginAll }, doImport(), doProxies(), proxyOnlyEmpty, proxyText, text, notReady (+25 more)

### Community 32 - "Api888Pool"
Cohesion: 0.13
Nodes (5): Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.08
Nodes (25): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+17 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 35 - "HeroNameFolderImportTest.java"
Cohesion: 0.19
Nodes (5): FakeConfig, FakeConfig, FakeConfig, FakeConfig, FakeConfig

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 38 - "act"
Cohesion: 0.08
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 39 - "org.springframework.stereotype.Component"
Cohesion: 0.12
Nodes (3): SchemaFixes, AppChromeCleaner, SchemaFixesTest

### Community 40 - "VeoAccountKeeper"
Cohesion: 0.13
Nodes (4): VeoAccountKeeper, Bench, FlowSessionServiceTest, VeoAccountKeeperCreditsTest

### Community 41 - "vue"
Cohesion: 0.04
Nodes (39): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table (+31 more)

### Community 42 - "vue"
Cohesion: 0.09
Nodes (26): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, devDependencies, tailwindcss@^4.3.5 (+18 more)

### Community 43 - "AssetLibraryService"
Cohesion: 0.12
Nodes (8): AssetLibraryService, ProjectLibraryScopeTest, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 45 - "Api888Service"
Cohesion: 0.09
Nodes (4): Api888ModelSpecs, Model, ReferencesJson, Api888ImageSizeTest

### Community 46 - ".parse"
Cohesion: 0.19
Nodes (4): MuseProxyRelay, Relay, Spec, MuseProxyRelayTest

### Community 47 - "FlowRpcGate"
Cohesion: 0.14
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "App.vue"
Cohesion: 0.06
Nodes (31): vue-router@^4.5.1, BULBS, groups, lights, route, settings, ui, canvas (+23 more)

### Community 49 - "ScriptFileMatcher"
Cohesion: 0.18
Nodes (9): ScriptFileMatchDto, Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn (+1 more)

### Community 50 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "UpdateService"
Cohesion: 0.31
Nodes (3): UpdateService, Release, Status

### Community 53 - "BoyesirService"
Cohesion: 0.16
Nodes (6): BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest

### Community 54 - "OneRouteService"
Cohesion: 0.09
Nodes (7): OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteImageResumeTest, Memo, OneRouteServiceTest

### Community 55 - "VeoAccountPool"
Cohesion: 0.14
Nodes (7): VeoAccountPool, Kind, IMAGE, VIDEO, VeoImageMaker, VeoSettings, FlowBusySwitchTest

### Community 56 - "UpdateBanner.vue"
Cohesion: 0.23
Nodes (11): formatSize(), available, checking, checkNow(), download(), install(), load(), open (+3 more)

### Community 57 - "with"
Cohesion: 0.08
Nodes (24): arch, runner, jobs, mac, runs-on, steps, strategy, include (+16 more)

### Community 60 - "SettingsView.vue"
Cohesion: 0.07
Nodes (29): checking, clear(), emit, form, props, save(), saving, status (+21 more)

### Community 62 - "FileLibraryService"
Cohesion: 0.15
Nodes (3): FileLibraryService, Deleted, MoveOverStaleRowTest

### Community 63 - "FlowException"
Cohesion: 0.10
Nodes (15): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+7 more)

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 67 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.10
Nodes (4): AppController, UpdateController, VeoAccountController, ConnectionTestDto

### Community 68 - "ThumbnailService.java"
Cohesion: 0.10
Nodes (3): FlowImages, ImageDecode, Decoded

### Community 69 - "RefPicker.vue"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 70 - "BotsdClient"
Cohesion: 0.13
Nodes (3): BotsdClient, BotsdException, BotsdClientTest

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 75 - "ScriptRunner"
Cohesion: 0.04
Nodes (21): ClipErrorPolicy, ClipRunnerBotsd, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ScriptRunner, Api888RefUnreadable, Api888SubmitRejected (+13 more)

### Community 78 - "OneRouteClient"
Cohesion: 0.13
Nodes (3): OneRouteClient, OneRouteException, OneRouteClientTest

### Community 79 - "ScriptReferenceRepository"
Cohesion: 0.25
Nodes (6): ImageGenerator, Models, SavedOutput, VideoGenerator, ScriptProjectRepository, ScriptReferenceRepository

### Community 80 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 81 - "ScriptReference"
Cohesion: 0.07
Nodes (10): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ImageErrorPolicy, PamBoardMaker, ReferenceFiles, ScriptImageRunner, ImageJobMemo, PamSeedanceInputsTest (+2 more)

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 83 - "FlowVideoService"
Cohesion: 0.22
Nodes (4): FlowException, FlowVideoService, Request, Result

### Community 85 - ".otpAttempt"
Cohesion: 0.20
Nodes (7): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), OtpMailbox

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 87 - ".parse"
Cohesion: 0.14
Nodes (3): MuseMailboxes, Parsed, MuseAccountsTest

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 90 - "NoCacheIndexFilter.java"
Cohesion: 0.19
Nodes (4): LocalOriginFilter, NoCacheIndexFilter, ZipExport, Item

### Community 91 - "format_ascii_box"
Cohesion: 0.15
Nodes (9): ansi_ljust(), _char_display_width(), display_width(), format_ascii_box(), add_wrapped(), wrap_text(), hex_to_ansi(), section_header() (+1 more)

### Community 93 - "ClipRefEditor.vue"
Cohesion: 0.15
Nodes (9): byCode, emit, escapeRe(), list, options, picking, props, set() (+1 more)

### Community 95 - "Studio Tool 2.0"
Cohesion: 0.13
Nodes (14): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+6 more)

### Community 96 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.15
Nodes (11): A. Thư viện ảnh riêng cho từng dự án, B0. Bảng so sánh (theo tài liệu từng API), B1. Cấu hình chạy: hiện / ẩn theo nguồn, B2. Tab Ảnh tham chiếu: hiện / ẩn theo nguồn, B3. Danh sách clip / chạy clip, B4. Video / âm thanh tham chiếu, B5. Trang Cài đặt, B. Tính năng theo từng nguồn video (+3 more)

### Community 97 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 98 - "draftSpec"
Cohesion: 0.17
Nodes (13): botsdModelName(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), modelIdOf(), rowWarnings() (+5 more)

### Community 100 - "VeoCaptchaPanel.vue"
Cohesion: 0.22
Nodes (12): browsers, busy, close(), fieldError, form, hide(), loadStatus(), restart() (+4 more)

### Community 101 - "LikemmoClient"
Cohesion: 0.14
Nodes (7): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox, MuseHotmailTest

### Community 102 - "FlowVideoService"
Cohesion: 0.15
Nodes (5): FlowClient, Credits, RpcFrame, FlowSession, FlowSessionService

### Community 103 - "shots.js"
Cohesion: 0.17
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 104 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 105 - "BotsdCard.vue"
Cohesion: 0.20
Nodes (9): checking, emit, form, loading, login(), logout(), MODELS, props (+1 more)

### Community 106 - ".setup"
Cohesion: 0.11
Nodes (6): MuseService, Exhausted, QuotaReached, RegionBlocked, SessionExpired, ChromeCdp

### Community 108 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 111 - ".run"
Cohesion: 0.31
Nodes (4): VeoClipRunner, Hooks, Result, VeoPromptBuilder

### Community 114 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 115 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 116 - "Api888Accounts"
Cohesion: 0.13
Nodes (8): Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK, Api888PoolTest

### Community 117 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.09
Nodes (5): FileController, SettingsController, PageResponse, SettingsDto, ThumbnailService

### Community 120 - "refresh"
Cohesion: 0.22
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 122 - "Config"
Cohesion: 0.06
Nodes (6): Config, BotsdService, BotsdModel, Call, SettingsService, Kiến trúc

### Community 124 - ".network"
Cohesion: 0.28
Nodes (5): Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

### Community 125 - "ImageStatus"
Cohesion: 0.22
Nodes (7): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 128 - "ScriptImportService.java"
Cohesion: 0.10
Nodes (5): VeoAccount, FlowErrors, FlowImageRequests, VeoAccountRepository, ClipRefEdit

### Community 129 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 134 - "ClipEngineTag.vue"
Cohesion: 0.33
Nodes (5): props, SOURCE, tag, TONE, VEO_MODEL

### Community 135 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 137 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 139 - "VeoFallbackTest"
Cohesion: 0.13
Nodes (5): FlowGenerationService, AccountTask, VeoModels, VeoModel, VeoFallbackTest

### Community 141 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 143 - "Api888Service"
Cohesion: 0.13
Nodes (5): Api888Service, Fallback, HostedUrl, Unreadable, Upload

### Community 144 - "runPicked"
Cohesion: 0.50
Nodes (4): clearSelection(), runPicked(), runScenes(), runSelectedClips()

### Community 145 - "refState"
Cohesion: 0.50
Nodes (4): refGroups, refState(), refSummary, sortedRefs

### Community 147 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 148 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 149 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

### Community 153 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 155 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 161 - "push"
Cohesion: 0.33
Nodes (6): on, push, workflow_dispatch, branches, paths, tags

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1032 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **44 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `Config` to `ScriptService`, `GeneratedFile`, `JobDto`, `standardcharsets`, `ioexception`, `ScriptBlockAnalyzer`, `VeoFallbackTest`, `Api888Service`, `lombok.RequiredArgsConstructor`, `org.junit.jupiter.api.Test`, `Session`, `.from`, `ScriptProject`, `Api888Pool`, `HeroNameFolderImportTest.java`, `org.springframework.stereotype.Component`, `AssetLibraryService`, `.call`, `BoyesirService`, `OneRouteService`, `VeoAccountPool`, `DesktopShell`, `FileLibraryService`, `ScriptRunner`, `.status`, `ScriptReferenceRepository`, `ScriptReference`, `.setup`, `DesktopShell.java`, `Api888Accounts`, `.client`?**
  _High betweenness centrality (0.051) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.018867924528301886 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `ScriptService`, `.run`, `.readSegments`, `ScriptBlockAnalyzer`, `ioexception`, `Api888Service`, `org.springframework.transaction.annotation.Transactional`, `lombok.RequiredArgsConstructor`, `ProjectFolderService`, `ScriptProject`, `Api888Pool`, `VeoAccountKeeper`, `AssetLibraryService`, `BoyesirService`, `OneRouteService`, `FileLibraryService`, `.dispatch`, `ScriptReferenceRepository`, `ScriptReference`, `Studio Tool 2.0`, `.setup`, `.run`, `Các bước (làm lần lượt)`, `Config`, `FlowCaptchaService`?**
  _High betweenness centrality (0.040) - this node is a cross-community bridge._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.05586477015048444 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `ScriptImportService.java`, `ScriptService`, `.run`, `.readSegments`, `GeneratedFile`, `VeoFallbackTest`, `ioexception`, `org.junit.jupiter.api.Test`, `Status`, `ProjectFolderService`, `HeroNameFolderImportTest.java`, `VeoAccountKeeper`, `AssetLibraryService`, `.call`, `VeoAccountPool`, `FileLibraryService`, `instant`, `.dispatch`, `ScriptRunner`, `ScriptReferenceRepository`, `ScriptReference`, `ScriptClip`, `.imageLimit`, `VeoFallbackTest.java`, `DesktopShell.java`, `.run`?**
  _High betweenness centrality (0.038) - this node is a cross-community bridge._