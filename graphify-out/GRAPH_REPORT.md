# Graph Report - Studio_tool  (2026-12-23)

## Corpus Check
- 315 files · ~249,718 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4047 nodes · 12444 edges · 150 communities (105 shown, 45 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1597 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `fc176b68`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- ScriptView.vue
- ScriptService
- ArkClient
- Api888Client
- Api888Exception
- .readSegments
- BotsdClient
- VeoAccount
- TasksView.vue
- org.springframework.http.ResponseEntity
- JobService
- .describe
- ioexception
- AppController
- ScriptRunner
- lombok.RequiredArgsConstructor
- org.springframework.transaction.annotation.Transactional
- FlowImageRequests
- MuseService
- ScriptProject
- FileLibraryService
- .create
- api
- VeoRunConfig.vue
- MuseAccounts
- VeoAccountService
- design_system.py
- Api888Service
- ScriptBlockAnalyzer
- VeoException
- useMuse.js
- Api888Pool
- VeoAccountsPanel.vue
- core.py
- .parse
- BoyesirClient
- useApi888Accounts.js
- act
- FlowSessionServiceTest
- ScriptSelectedRunTest
- vue
- vue
- AssetLibraryService
- RefFolderImport.vue
- .str
- .parse
- FlowRpcGate
- App.vue
- ArkException
- qc-clips.py
- UpdateService
- .from
- LibraryView.vue
- OneRouteService
- VeoFallbackTest
- Api888Card.vue
- with
- TosClient
- FlowVideoRequests
- api.js
- FlowVideoService
- GeneratedFile
- FlowException
- .all
- ScriptReference
- validate_data.py
- VeoAccountDto
- ModelCatalogService
- BoyesirCard.vue
- .generate
- RefCheck
- useApi888Models.js
- DesktopLauncher
- SystemController
- .status
- Các bước (làm lần lượt)
- BoyesirVideoForm.vue
- DesktopShell
- preview.py
- .connect
- lombok.extern.slf4j.Slf4j
- MuseAccountsTest
- No Slop UI
- MailAccount
- mac.yml
- UI/UX Pro Max - Design Intelligence
- NoCacheIndexFilter.java
- format_ascii_box
- Worker
- .otpAttempt
- VeoCaptchaPanel.vue
- Studio Tool 2.0
- B. Tính năng theo từng nguồn video
- ProjectFolderDialog.vue
- draftSpec
- Type
- .creditsBack
- Status
- FlowClient
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- ChromeCdp
- TempMailPlusInbox
- Common Rules for Professional UI + Pre-Delivery Checklist
- .picksGoogleCookiesOnlyWhenLoggedIn
- Quick Reference
- .run
- BM25
- VeoAccountKeeper
- Api888TaskRefTest.java
- Api888Accounts
- ArkClient
- ArkStudioApplication.java
- refresh
- WebConfig.java
- Config
- Totp
- reasoning_contract.py
- org.springframework.web.bind.annotation.PostMapping
- VeoAccount
- State
- TempMailInbox
- push
- Stack Recipes
- ArchitectureMapTest
- ClipEngineTag.vue
- free-port.cjs
- org.junit.jupiter.api.Test
- VeoGaveUp
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- runPicked
- refState
- ChristmasSnow.vue
- folderName
- limitParams
- checkImageHost
- clipSummary
- ark:studio-tool-backend
- Colour Palettes
- ScriptService
- Status
- .getPasswordAuthentication
- UpdateController

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 143 edges
2. `Config` - 126 edges
3. `ScriptRunner` - 108 edges
4. `ScriptService` - 87 edges
5. `GeneratedFile` - 82 edges
6. `MuseService` - 78 edges
7. `ScriptReference` - 76 edges
8. `Api888Service` - 71 edges
9. `ScriptClip` - 69 edges
10. `ScriptImageRunner` - 68 edges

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

## Communities (150 total, 45 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (86): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+78 more)

### Community 1 - "ScriptService"
Cohesion: 0.09
Nodes (4): ScriptProjectController, ScriptFileMatchDto, ScriptProjectDto, ScriptReferenceDto

### Community 2 - "ArkClient"
Cohesion: 0.06
Nodes (19): ScriptClipUpdateRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptRedoRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest, SettingsUpdateRequest (+11 more)

### Community 3 - "Api888Client"
Cohesion: 0.10
Nodes (3): Api888Client, Multipart, Api888ImageTest

### Community 4 - "Api888Exception"
Cohesion: 0.12
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.05
Nodes (21): ScriptImportResult, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+13 more)

### Community 6 - "BotsdClient"
Cohesion: 0.13
Nodes (3): BotsdClient, BotsdException, BotsdClientTest

### Community 7 - "VeoAccount"
Cohesion: 0.10
Nodes (10): JobRecord, Status, CANCELLED, FAILED, RUNNING, SUCCEEDED, VeoUpload, GeneratedFileRepository (+2 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.03
Nodes (57): formatTime(), emit, imageUrls, props, push(), refs, remove(), router (+49 more)

### Community 10 - "JobService"
Cohesion: 0.26
Nodes (3): JobContext, JobService, Work

### Community 11 - ".describe"
Cohesion: 0.11
Nodes (4): CreateAssetGroupRequest, PushUrlRequest, AssetApi, OpenApiClient

### Community 14 - "ScriptRunner"
Cohesion: 0.06
Nodes (12): ScriptClip, SavedOutput, ScriptRunner, Api888RefUnreadable, Api888SubmitRejected, Api888Uncertain, OneRouteUncertain, RefBlocked (+4 more)

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.08
Nodes (15): AssetController, BoyesirController, FileController, GenerationController, JobController, OneRouteController, SettingsController, VideoTaskController (+7 more)

### Community 18 - "FlowImageRequests"
Cohesion: 0.19
Nodes (3): FlowImageRequests, ImageModel, ModelCatalogTest

### Community 19 - "MuseService"
Cohesion: 0.11
Nodes (7): MuseService, Exhausted, NotLoggedIn, QuotaReached, RegionBlocked, Result, Session

### Community 20 - "ScriptProject"
Cohesion: 0.09
Nodes (7): ScriptProject, Status, DONE, DRAFT, PAUSED, RUNNING, ProjectArkDir

### Community 21 - "FileLibraryService"
Cohesion: 0.11
Nodes (8): GeneratedFileDto, MediaKind, AUDIO, IMAGE, VIDEO, FileLibraryService, Deleted, MoveOverStaleRowTest

### Community 23 - "api"
Cohesion: 0.06
Nodes (33): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+25 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.09
Nodes (24): veo, accountOptions, effectiveThreads, { list: IMAGE_MODELS }, model, perAccount, props, usableCount (+16 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.11
Nodes (6): MuseMailboxes, MuseAccounts, Account, Parsed, MuseHotmailTest, MuseTempMailPlusTest

### Community 26 - "VeoAccountService"
Cohesion: 0.15
Nodes (6): FlowSessionService, VeoAccountService, VeoCookieStore, VeoLoginService, AutoFill, Job

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 28 - "Api888Service"
Cohesion: 0.11
Nodes (6): Api888Service, Fallback, HostedUrl, Multipart, Unreadable, Upload

### Community 29 - "ScriptBlockAnalyzer"
Cohesion: 0.23
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

### Community 30 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.07
Nodes (43): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table (+35 more)

### Community 32 - "Api888Pool"
Cohesion: 0.14
Nodes (5): Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.08
Nodes (25): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+17 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 36 - "BoyesirClient"
Cohesion: 0.06
Nodes (10): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest (+2 more)

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.12
Nodes (22): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+14 more)

### Community 38 - "act"
Cohesion: 0.07
Nodes (30): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+22 more)

### Community 41 - "vue"
Cohesion: 0.05
Nodes (37): ctx, ctx, ctx, ctx, ctx, families, { models, family, load }, shown (+29 more)

### Community 42 - "vue"
Cohesion: 0.09
Nodes (27): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, vue@^3.5.16, vue-router@^4.5.1, devDependencies, tailwindcss@^4.3.5 (+19 more)

### Community 43 - "AssetLibraryService"
Cohesion: 0.18
Nodes (3): AssetLibraryService, ProjectLibraryScopeTest, 2. Hiện trạng (đã kiểm tra trong code 1.04)

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 45 - ".str"
Cohesion: 0.10
Nodes (4): Model, ReferencesJson, Api888ClientTest, Api888ImageSizeTest

### Community 47 - "FlowRpcGate"
Cohesion: 0.13
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "App.vue"
Cohesion: 0.07
Nodes (27): pinia@^3.0.4, BULBS, groups, lights, route, settings, ui, appSettings (+19 more)

### Community 50 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "UpdateService"
Cohesion: 0.19
Nodes (4): UpdateService, Release, Status, UpdateServiceTest

### Community 52 - ".from"
Cohesion: 0.26
Nodes (4): FakeConfig, FakeConfig, FakeConfig, FakeConfig

### Community 53 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 54 - "OneRouteService"
Cohesion: 0.07
Nodes (8): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteServiceTest

### Community 55 - "VeoFallbackTest"
Cohesion: 0.08
Nodes (12): FlowGenerationService, AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker (+4 more)

### Community 56 - "Api888Card.vue"
Cohesion: 0.22
Nodes (8): checking, clear(), emit, form, props, save(), saving, status

### Community 57 - "with"
Cohesion: 0.08
Nodes (24): arch, runner, jobs, mac, runs-on, steps, strategy, include (+16 more)

### Community 60 - "api.js"
Cohesion: 0.08
Nodes (27): api, formatSize(), available, checking, checkNow(), download(), install(), load() (+19 more)

### Community 61 - "FlowVideoService"
Cohesion: 0.18
Nodes (4): FlowImages, FlowVideoService, Request, Result

### Community 63 - "FlowException"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 65 - "ScriptReference"
Cohesion: 0.05
Nodes (26): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW (+18 more)

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 70 - "BoyesirCard.vue"
Cohesion: 0.22
Nodes (9): checkError, checking, clear(), emit, form, props, save(), saving (+1 more)

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 74 - "DesktopLauncher"
Cohesion: 0.12
Nodes (3): DesktopLauncher, DesktopLauncherRedirectTest, InstalledCopyRedirectTest

### Community 79 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 80 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 84 - "lombok.extern.slf4j.Slf4j"
Cohesion: 0.09
Nodes (4): ScriptProjectUpdateRequest, Models, ScriptProjectRepository, MuseProxyRelay

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 87 - "MailAccount"
Cohesion: 0.16
Nodes (6): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox

### Community 88 - "mac.yml"
Cohesion: 0.33
Nodes (3): name, permissions, contents

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 90 - "NoCacheIndexFilter.java"
Cohesion: 0.21
Nodes (3): NoCacheIndexFilter, ZipExport, Item

### Community 91 - "format_ascii_box"
Cohesion: 0.15
Nodes (9): ansi_ljust(), _char_display_width(), display_width(), format_ascii_box(), add_wrapped(), wrap_text(), hex_to_ansi(), section_header() (+1 more)

### Community 92 - "Worker"
Cohesion: 0.12
Nodes (3): AppChromeCleaner, ChromeLauncher, Worker

### Community 93 - ".otpAttempt"
Cohesion: 0.17
Nodes (8): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), OtpMailbox, SessionExpired

### Community 94 - "VeoCaptchaPanel.vue"
Cohesion: 0.22
Nodes (12): browsers, busy, close(), fieldError, form, hide(), loadStatus(), restart() (+4 more)

### Community 95 - "Studio Tool 2.0"
Cohesion: 0.12
Nodes (15): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kiến trúc, Kịch bản hàng loạt (Excel → video tự động) (+7 more)

### Community 96 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.08
Nodes (22): 1. Mục tiêu, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án, 3. Thiết kế (+14 more)

### Community 97 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 98 - "draftSpec"
Cohesion: 0.17
Nodes (13): botsdModelName(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), modelIdOf(), rowWarnings() (+5 more)

### Community 99 - "Type"
Cohesion: 0.40
Nodes (4): Type, FREE, PRO, ULTRA

### Community 101 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 102 - "FlowClient"
Cohesion: 0.14
Nodes (4): FlowClient, Credits, RpcFrame, FlowSession

### Community 103 - "shots.js"
Cohesion: 0.17
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 104 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 105 - "BotsdCard.vue"
Cohesion: 0.20
Nodes (9): checking, emit, form, loading, login(), logout(), MODELS, props (+1 more)

### Community 108 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 111 - ".run"
Cohesion: 0.31
Nodes (4): VeoClipRunner, Hooks, Result, VeoPromptBuilder

### Community 116 - "Api888Accounts"
Cohesion: 0.11
Nodes (9): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+1 more)

### Community 117 - "ArkClient"
Cohesion: 0.10
Nodes (6): ConnectionTestDto, ImageGenerationRequest, ArkClient, ImageGenerator, Params, ImageModel

### Community 120 - "refresh"
Cohesion: 0.25
Nodes (8): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), refresh(), rescan(), runAll(), tick()

### Community 122 - "Config"
Cohesion: 0.07
Nodes (5): Config, BotsdService, BotsdModel, Call, SettingsService

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 127 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.09
Nodes (4): VeoController, VeoFlowController, FlowCaptchaService, VeoSettings

### Community 128 - "VeoAccount"
Cohesion: 0.07
Nodes (6): SchemaFixes, AppVersion, VeoAccount, FlowErrors, VeoAccountRepository, SchemaFixesTest

### Community 129 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 131 - "push"
Cohesion: 0.33
Nodes (6): on, push, workflow_dispatch, branches, paths, tags

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 133 - "ArchitectureMapTest"
Cohesion: 0.32
Nodes (4): ArchitectureMapTest, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 134 - "ClipEngineTag.vue"
Cohesion: 0.33
Nodes (5): props, SOURCE, tag, TONE, VEO_MODEL

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 139 - "org.junit.jupiter.api.Test"
Cohesion: 0.06
Nodes (10): FlowErrorsFriendlyTest, Api888HostTest, Api888RelinkDemoteTest, Api888RelinkRotationTest, ImageNetworkErrorTest, ImageParallelLimitTest, MuseProxyRelayTest, MuseServiceTest (+2 more)

### Community 143 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 144 - "runPicked"
Cohesion: 0.50
Nodes (4): clearSelection(), runPicked(), runScenes(), runSelectedClips()

### Community 145 - "refState"
Cohesion: 0.50
Nodes (4): refGroups, refState(), refSummary, sortedRefs

### Community 146 - "ChristmasSnow.vue"
Cohesion: 0.39
Nodes (7): canvas, draw(), flake(), flakes, onVisibility(), resize(), step()

### Community 148 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 149 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

### Community 153 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 154 - "ScriptService"
Cohesion: 0.10
Nodes (5): ScriptClipDto, ScriptService, Limits, HeroNameFolderImportTest, 4. Các bước làm

### Community 155 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 982 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **45 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `Config` to `VeoAccount`, `.describe`, `ioexception`, `ScriptRunner`, `lombok.RequiredArgsConstructor`, `list`, `MuseService`, `FileLibraryService`, `ScriptService`, `Api888Service`, `ScriptBlockAnalyzer`, `Api888Pool`, `BoyesirClient`, `AssetLibraryService`, `.parse`, `.from`, `OneRouteService`, `VeoFallbackTest`, `ScriptReference`, `.status`, `.get`, `DesktopShell`, `lombok.extern.slf4j.Slf4j`, `Api888Accounts`, `ArkClient`, `org.springframework.web.bind.annotation.PostMapping`?**
  _High betweenness centrality (0.061) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.018691588785046728 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `Api888Client`, `Api888Exception`, `.readSegments`, `ioexception`, `lombok.RequiredArgsConstructor`, `org.springframework.transaction.annotation.Transactional`, `MuseService`, `ScriptProject`, `FileLibraryService`, `ScriptService`, `Api888Service`, `ScriptBlockAnalyzer`, `Api888Pool`, `BoyesirClient`, `ScriptSelectedRunTest`, `AssetLibraryService`, `.str`, `OneRouteService`, `GeneratedFile`, `ScriptReference`, `RefCheck`, `Các bước (làm lần lượt)`, `lombok.extern.slf4j.Slf4j`, `Worker`, `Studio Tool 2.0`, `B. Tính năng theo từng nguồn video`, `.run`, `VeoAccountKeeper`, `Config`?**
  _High betweenness centrality (0.035) - this node is a cross-community bridge._
- **Are the 5 inferred relationships involving `ScriptRunner` (e.g. with `How this project applies the rules` and `3.1 Dữ liệu`) actually correct?**
  _`ScriptRunner` has 5 INFERRED edges - model-reasoned connections that need verification._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.09074410163339383 - nodes in this community are weakly interconnected._