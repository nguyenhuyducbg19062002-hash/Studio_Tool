# Graph Report - Studio_tool  (2026-12-25)

## Corpus Check
- 345 files · ~259,095 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4232 nodes · 13605 edges · 151 communities (109 shown, 42 thin omitted)
- Extraction: 88% EXTRACTED · 12% INFERRED · 0% AMBIGUOUS · INFERRED: 1692 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `2a2ee37e`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- ScriptView.vue
- ScriptService
- ArkClient
- Api888Client
- Api888Exception
- .readSegments
- lombok.Data
- VeoAccount
- TasksView.vue
- org.springframework.http.ResponseEntity
- JobDto
- ScriptService
- ioexception
- VeoSettings
- AssetsView.vue
- lombok.RequiredArgsConstructor
- org.springframework.transaction.annotation.Transactional
- FlowVideoRequests
- Session
- ProjectFolderService
- OneRouteCard.vue
- VeoAccountService
- api
- VeoRunConfig.vue
- MuseAccounts
- .picksGoogleCookiesOnlyWhenLoggedIn
- design_system.py
- Api888ImageHosts
- ScriptProject
- VeoException
- useMuse.js
- Api888Pool
- VeoAccountsPanel.vue
- core.py
- .save
- BoyesirClient
- useApi888Accounts.js
- act
- org.springframework.context.event.EventListener
- VeoFallbackTest
- vue
- vue
- .str
- RefFolderImport.vue
- Api888Service
- .parse
- FlowRpcGate
- App.vue
- ScriptFileMatcher
- qc-clips.py
- UpdateService
- .call
- FlowGenerationService.java
- OneRouteService
- VeoAccountPool
- UpdateBanner.vue
- with
- TosClient
- DesktopShell
- SettingsView.vue
- .makeImage
- GeneratedFile
- FlowException
- .all
- validate_data.py
- SystemController
- RefPicker.vue
- 3. Thiết kế
- .generate
- .dispatch
- useApi888Models.js
- DesktopLauncher
- ScriptClip
- TempMailPlusInbox
- .status
- .from
- ScriptReferenceRepository
- BoyesirVideoForm.vue
- ScriptReference
- preview.py
- ModelCatalogService
- .otpAttempt
- No Slop UI
- .parse
- ModelCatalogService
- UI/UX Pro Max - Design Intelligence
- NoCacheIndexFilter.java
- format_ascii_box
- ArkStudioApplication.java
- ClipRefEditor.vue
- FlowVideoService
- Studio Tool 2.0
- B. Tính năng theo từng nguồn video
- ProjectFolderDialog.vue
- draftSpec
- VeoCaptchaPanel.vue
- LikemmoClient
- FlowClient
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- .setup
- .notOlder
- Common Rules for Professional UI + Pre-Delivery Checklist
- Api888ClientTest
- Quick Reference
- .run
- BM25
- Các bước (làm lần lượt)
- Status
- Api888Accounts
- SettingsController
- .parse
- .parseRegValue
- refresh
- WebConfig.java
- Config
- ZipExport
- .network
- Cách sửa
- reasoning_contract.py
- FlowCaptchaService
- ScriptCodes.java
- State
- TempMailInbox
- Stack Recipes
- ArchitectureMapTest
- ClipEngineTag.vue
- Status
- free-port.cjs
- org.junit.jupiter.api.Test
- ScriptBlockAnalyzer
- syncReferenceOrder
- VeoGaveUp
- Api888Service
- runPicked
- refState
- folderName
- limitParams
- checkImageHost
- clipSummary
- ark:studio-tool-backend
- Colour Palettes
- Status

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
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `Bước 2 – Trang tài khoản Muse` --references--> `MuseController`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/controller/MuseController.java
- `Bước 2 – Trang tài khoản Muse` --references--> `SettingsController`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/controller/SettingsController.java
- `3. Bản đồ code (Codebase Map)` --references--> `ApiError`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/dto/ApiError.java

## Import Cycles
- None detected.

## Communities (151 total, 42 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (86): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+78 more)

### Community 2 - "ArkClient"
Cohesion: 0.09
Nodes (10): Media, ImageModel, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel (+2 more)

### Community 3 - "Api888Client"
Cohesion: 0.11
Nodes (3): Api888Client, Multipart, Api888ImageTest

### Community 4 - "Api888Exception"
Cohesion: 0.11
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.12
Nodes (11): ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip (+3 more)

### Community 6 - "lombok.Data"
Cohesion: 0.15
Nodes (10): CreateAssetGroupRequest, PushFilesRequest, PushUrlRequest, ScriptClipUpdateRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptReferencePromptRequest (+2 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.06
Nodes (24): formatTime(), emit, job, logBox, poll(), pollError, props, DOTS (+16 more)

### Community 9 - "org.springframework.http.ResponseEntity"
Cohesion: 0.06
Nodes (4): ApiError, BotsdClient, BotsdException, BotsdClientTest

### Community 10 - "JobDto"
Cohesion: 0.07
Nodes (11): AssetController, ImageGenerationRequest, JobDto, PageResponse, VideoGenerationRequest, Params, JobContext, JobService (+3 more)

### Community 11 - "ScriptService"
Cohesion: 0.06
Nodes (9): ScriptClipDto, ScriptProjectDto, ScriptRunClipsRequest, ScriptCodes, ScriptDtoParts, ScriptService, Limits, HeroNameFolderImportTest (+1 more)

### Community 13 - "VeoSettings"
Cohesion: 0.09
Nodes (3): VeoFlowController, FlowCaptchaService, VeoSettings

### Community 14 - "AssetsView.vue"
Cohesion: 0.10
Nodes (15): refFromAsset(), activeSelection(), assets, createGroup(), groups, jobId, loadAll(), query (+7 more)

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.12
Nodes (10): AppController, BoyesirController, GenerationController, JobController, OneRouteController, UpdateController, VeoController, VideoTaskController (+2 more)

### Community 16 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.11
Nodes (10): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, JobRecordRepository (+2 more)

### Community 19 - "Session"
Cohesion: 0.09
Nodes (7): MuseAccountPicker, MuseLoginSteps, MusePage, NotLoggedIn, Result, Session, WebSocket.Listener

### Community 20 - "ProjectFolderService"
Cohesion: 0.08
Nodes (11): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+3 more)

### Community 21 - "OneRouteCard.vue"
Cohesion: 0.14
Nodes (13): appSettings, form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy, clear(), load() (+5 more)

### Community 22 - "VeoAccountService"
Cohesion: 0.05
Nodes (18): VeoAccountController, VeoAccountDto, VeoAccountRequest, VeoAccount, Type, FREE, PRO, ULTRA (+10 more)

### Community 23 - "api"
Cohesion: 0.06
Nodes (40): api, emit, imageUrls, props, push(), refs, remove(), router (+32 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.07
Nodes (30): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+22 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.13
Nodes (4): MuseAccounts, Account, MuseAccountsSafeSaveTest, MuseTempMailPlusTest

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 29 - "ScriptProject"
Cohesion: 0.07
Nodes (9): ScriptProject, Status, DONE, DRAFT, PAUSED, RUNNING, TextModel, ScriptPromptWriter (+1 more)

### Community 30 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.11
Nodes (33): autoLogin, { busy, importText, assignProxies, loginAll }, doImport(), doProxies(), proxyOnlyEmpty, proxyText, text, notReady (+25 more)

### Community 32 - "Api888Pool"
Cohesion: 0.14
Nodes (5): Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.08
Nodes (25): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+17 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 35 - ".save"
Cohesion: 0.12
Nodes (3): BotsdService, BotsdModel, Call

### Community 36 - "BoyesirClient"
Cohesion: 0.06
Nodes (9): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest (+1 more)

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 38 - "act"
Cohesion: 0.08
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 39 - "org.springframework.context.event.EventListener"
Cohesion: 0.10
Nodes (3): SchemaFixes, AppChromeCleaner, SchemaFixesTest

### Community 41 - "vue"
Cohesion: 0.04
Nodes (39): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table (+31 more)

### Community 42 - "vue"
Cohesion: 0.09
Nodes (26): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, devDependencies, tailwindcss@^4.3.5 (+18 more)

### Community 43 - ".str"
Cohesion: 0.12
Nodes (3): AssetApi, AssetLibraryService, ProjectLibraryScopeTest

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 45 - "Api888Service"
Cohesion: 0.15
Nodes (4): Api888ModelSpecs, Model, ReferencesJson, Api888ImageSizeTest

### Community 46 - ".parse"
Cohesion: 0.20
Nodes (3): Relay, Spec, MuseProxyRelayTest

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
Cohesion: 0.18
Nodes (4): UpdateService, Release, Status, UpdateServiceTest

### Community 54 - "OneRouteService"
Cohesion: 0.06
Nodes (10): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteImageResumeTest (+2 more)

### Community 55 - "VeoAccountPool"
Cohesion: 0.13
Nodes (10): AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker, VeoModel (+2 more)

### Community 56 - "UpdateBanner.vue"
Cohesion: 0.23
Nodes (11): formatSize(), available, checking, checkNow(), download(), install(), load(), open (+3 more)

### Community 57 - "with"
Cohesion: 0.05
Nodes (35): Totp, TotpTest, arch, runner, jobs, mac, runs-on, steps (+27 more)

### Community 60 - "SettingsView.vue"
Cohesion: 0.07
Nodes (29): checking, clear(), emit, form, props, save(), saving, status (+21 more)

### Community 62 - "GeneratedFile"
Cohesion: 0.06
Nodes (14): FileController, GeneratedFileDto, GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, GeneratedFileRepository (+6 more)

### Community 63 - "FlowException"
Cohesion: 0.10
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 69 - "RefPicker.vue"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 70 - "3. Thiết kế"
Cohesion: 0.18
Nodes (11): 1. Mục tiêu, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án, 3. Thiết kế (+3 more)

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 75 - "ScriptClip"
Cohesion: 0.04
Nodes (19): ScriptClip, ClipErrorPolicy, ClipRunnerApi888, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo (+11 more)

### Community 78 - ".from"
Cohesion: 0.19
Nodes (5): FakeConfig, FakeConfig, FakeConfig, FakeConfig, FakeConfig

### Community 79 - "ScriptReferenceRepository"
Cohesion: 0.22
Nodes (9): GlobalExceptionHandler, ArkClient, ArkException, ImageGenerator, Models, SavedOutput, VideoGenerator, ScriptProjectRepository (+1 more)

### Community 80 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 81 - "ScriptReference"
Cohesion: 0.07
Nodes (10): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ImageErrorPolicy, PamBoardMaker, ReferenceFiles, ScriptImageRunner, ImageJobMemo, PamSeedanceInputsTest (+2 more)

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 84 - "ModelCatalogService"
Cohesion: 0.19
Nodes (3): FlowImageRequests, ImageModel, ModelCatalogTest

### Community 85 - ".otpAttempt"
Cohesion: 0.20
Nodes (7): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), OtpMailbox

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 87 - ".parse"
Cohesion: 0.13
Nodes (4): MuseMailboxes, Parsed, MuseHotmailTest, MuseAccountsTest

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 91 - "format_ascii_box"
Cohesion: 0.15
Nodes (9): ansi_ljust(), _char_display_width(), display_width(), format_ascii_box(), add_wrapped(), wrap_text(), hex_to_ansi(), section_header() (+1 more)

### Community 93 - "ClipRefEditor.vue"
Cohesion: 0.15
Nodes (9): byCode, emit, escapeRe(), list, options, picking, props, set() (+1 more)

### Community 94 - "FlowVideoService"
Cohesion: 0.13
Nodes (4): FlowImages, FlowGenerationService, FlowVideoService, Result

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
Cohesion: 0.16
Nodes (6): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox

### Community 102 - "FlowClient"
Cohesion: 0.11
Nodes (5): FlowClient, Credits, java.net.Authenticator, RpcFrame, FlowSession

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
Cohesion: 0.21
Nodes (6): Request, VeoClipRunner, Hooks, Result, VeoModels, VeoPromptBuilder

### Community 114 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 115 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 116 - "Api888Accounts"
Cohesion: 0.11
Nodes (9): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+1 more)

### Community 117 - "SettingsController"
Cohesion: 0.13
Nodes (3): SettingsController, ConnectionTestDto, SettingsDto

### Community 120 - "refresh"
Cohesion: 0.22
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 124 - ".network"
Cohesion: 0.28
Nodes (5): Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

### Community 125 - "Cách sửa"
Cohesion: 0.40
Nodes (4): Chưa làm (để sau nếu cần), Cách sửa, Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026), Vấn đề

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 127 - "FlowCaptchaService"
Cohesion: 0.17
Nodes (3): ChromeLauncher, Worker, ChromeKillProfileTest

### Community 128 - "ScriptCodes.java"
Cohesion: 0.09
Nodes (3): ScriptProjectUpdateRequest, ScriptRedoRequest, ClipRefEdit

### Community 129 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 133 - "ArchitectureMapTest"
Cohesion: 0.32
Nodes (4): ArchitectureMapTest, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 134 - "ClipEngineTag.vue"
Cohesion: 0.33
Nodes (5): props, SOURCE, tag, TONE, VEO_MODEL

### Community 135 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 139 - "org.junit.jupiter.api.Test"
Cohesion: 0.05
Nodes (11): FlowErrorsFriendlyTest, Api888HostTest, Api888PromptLimitTest, Api888RelinkDemoteTest, Api888RelinkRotationTest, Api888TaskRefTest, ImageParallelLimitTest, MuseServiceTest (+3 more)

### Community 141 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 143 - "Api888Service"
Cohesion: 0.08
Nodes (12): Api888Service, Fallback, HostedUrl, Unreadable, Upload, Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse (+4 more)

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

### Community 153 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 155 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1029 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **42 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ScriptProject` connect `ScriptProject` to `ScriptCodes.java`, `ScriptService`, `.readSegments`, `VeoAccount`, `ScriptService`, `ioexception`, `org.junit.jupiter.api.Test`, `org.junit.jupiter.api.Test`, `ProjectFolderService`, `VeoFallbackTest`, `.str`, `FlowGenerationService.java`, `VeoAccountPool`, `GeneratedFile`, `DesktopShell.java`, `.dispatch`, `ScriptClip`, `ScriptReferenceRepository`, `ScriptReference`, `.run`?**
  _High betweenness centrality (0.049) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.018867924528301886 - nodes in this community are weakly interconnected._
- **Why does `Config` connect `Config` to `ScriptCodes.java`, `JobDto`, `ScriptService`, `ioexception`, `VeoSettings`, `ScriptBlockAnalyzer`, `lombok.RequiredArgsConstructor`, `Api888Service`, `org.junit.jupiter.api.Test`, `Session`, `ScriptProject`, `Api888Pool`, `.save`, `BoyesirClient`, `.str`, `.call`, `FlowGenerationService.java`, `OneRouteService`, `TosClient`, `DesktopShell`, `GeneratedFile`, `DesktopShell.java`, `ScriptClip`, `.status`, `.from`, `ScriptReferenceRepository`, `ScriptReference`, `FlowVideoService`, `.setup`, `Api888Accounts`?**
  _High betweenness centrality (0.046) - this node is a cross-community bridge._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.10452961672473868 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptClip` to `ScriptService`, `ScriptBlockAnalyzer`, `ioexception`, `Api888Service`, `org.springframework.transaction.annotation.Transactional`, `lombok.RequiredArgsConstructor`, `ProjectFolderService`, `VeoAccountService`, `ScriptProject`, `Api888Pool`, `.save`, `BoyesirClient`, `org.springframework.context.event.EventListener`, `.str`, `OneRouteService`, `GeneratedFile`, `3. Thiết kế`, `.dispatch`, `ScriptReferenceRepository`, `ScriptReference`, `Studio Tool 2.0`, `.setup`, `.run`, `Các bước (làm lần lượt)`, `Config`?**
  _High betweenness centrality (0.033) - this node is a cross-community bridge._