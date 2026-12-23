# Graph Report - Studio_tool  (2026-12-23)

## Corpus Check
- 304 files · ~240,710 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 3902 nodes · 11950 edges · 144 communities (107 shown, 37 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1526 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `a2efb3fb`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- ScriptView.vue
- ScriptService
- ArkClient
- Api888Client
- .get
- ScriptImportService
- ProjectFolderService
- VeoAccount
- TasksView.vue
- org.springframework.http.ResponseEntity
- JobDto
- .describe
- ioexception
- BoyesirService
- ScriptRunner
- lombok.RequiredArgsConstructor
- org.springframework.transaction.annotation.Transactional
- org.junit.jupiter.api.Test
- MuseService
- GeneratedFile
- FileLibraryService
- VeoAccount
- VideoView.vue
- VeoRunConfig.vue
- MuseAccounts
- VeoFallbackTest.java
- design_system.py
- Api888Service
- ScriptProject
- VeoException
- useMuse.js
- Api888Accounts
- VeoAccountsPanel.vue
- core.py
- lombok.Data
- BoyesirClient
- useApi888Accounts.js
- act
- .shortBody
- Api888Pool
- vue
- vue
- api.js
- RefFolderImport.vue
- .generate
- .parse
- FlowRpcGate
- App.vue
- lombok.extern.slf4j.Slf4j
- qc-clips.py
- DesktopLauncher
- ArkClient
- BotsdService
- AppVersion
- org.springframework.web.bind.annotation.PostMapping
- RefPicker.vue
- with
- TosClient
- .parse
- AssetsView.vue
- DesktopShell
- FlowVideoService
- FlowException
- .all
- ScriptReference
- validate_data.py
- VeoAccountKeeper
- BotsdClient
- FlowImages
- BoyesirCard.vue
- .generate
- ScriptSelectedRunTest
- useApi888Models.js
- Status
- VeoLoginService
- ScriptFileMatcher
- .status
- .setup
- Các bước (làm lần lượt)
- BoyesirVideoForm.vue
- UpdateService
- preview.py
- VeoFallbackTest
- VeoSettings
- ArkStudioApplication.java
- No Slop UI
- MailAccount
- ScriptBlockAnalyzer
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
- Api888Exception
- Config.java
- RefCheck
- .getPasswordAuthentication
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- MuseMailboxes
- list
- Common Rules for Professional UI + Pre-Delivery Checklist
- Api888Card.vue
- Quick Reference
- PageResponse
- BM25
- .imageLimit
- .parseRelease
- BoyesirClientTest.java
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- Api888TaskRefTest.java
- refresh
- WebConfig.java
- ProjectFolderNamesTest
- Totp
- reasoning_contract.py
- .str
- State
- Stack Recipes
- ScriptImportService.java
- ClipEngineTag.vue
- push
- free-port.cjs
- Status
- Network
- VeoGaveUp
- .run
- runPicked
- refState
- folderName
- limitParams
- checkImageHost
- clipSummary
- ark:studio-tool-backend
- Colour Palettes

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 137 edges
2. `Config` - 120 edges
3. `ScriptRunner` - 104 edges
4. `ScriptService` - 86 edges
5. `GeneratedFile` - 82 edges
6. `ScriptReference` - 76 edges
7. `MuseService` - 76 edges
8. `Api888Service` - 71 edges
9. `ScriptClip` - 67 edges
10. `ScriptImageRunner` - 67 edges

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

## Communities (144 total, 37 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (83): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+75 more)

### Community 1 - "ScriptService"
Cohesion: 0.06
Nodes (8): ScriptProjectController, ScriptClipDto, ScriptProjectDto, ScriptReferenceDto, ScriptRunClipsRequest, ScriptService, Limits, 4. Các bước làm

### Community 2 - "ArkClient"
Cohesion: 0.10
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoGenerator, Params (+1 more)

### Community 3 - "Api888Client"
Cohesion: 0.09
Nodes (5): Api888Client, Multipart, Api888SubmitRejected, Api888Uncertain, Api888ImageTest

### Community 4 - ".get"
Cohesion: 0.08
Nodes (6): Config, SettingsService, FakeConfig, FakeConfig, FakeConfig, FakeConfig

### Community 5 - "ScriptImportService"
Cohesion: 0.13
Nodes (9): ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip, ParsedRef, Source (+1 more)

### Community 6 - "ProjectFolderService"
Cohesion: 0.08
Nodes (11): ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder, SyncResult (+3 more)

### Community 7 - "VeoAccount"
Cohesion: 0.13
Nodes (12): JobRecord, Status, CANCELLED, FAILED, RUNNING, SUCCEEDED, VeoAccount, Status (+4 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.04
Nodes (35): formatTime(), emit, job, logBox, poll(), pollError, props, confirm() (+27 more)

### Community 9 - "org.springframework.http.ResponseEntity"
Cohesion: 0.10
Nodes (3): ApiError, GlobalExceptionHandler, ArkException

### Community 10 - "JobDto"
Cohesion: 0.08
Nodes (11): ImageGenerationRequest, JobDto, PushFilesRequest, PushUrlRequest, VideoGenerationRequest, GenerationService, JobContext, JobService (+3 more)

### Community 11 - ".describe"
Cohesion: 0.12
Nodes (3): ConnectionTestDto, AssetApi, OpenApiClient

### Community 12 - "ioexception"
Cohesion: 0.10
Nodes (3): name, permissions, contents

### Community 13 - "BoyesirService"
Cohesion: 0.13
Nodes (6): BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest

### Community 14 - "ScriptRunner"
Cohesion: 0.08
Nodes (9): ScriptClip, Model, BotsdModel, ScriptRunner, Api888RefUnreadable, ark.service.veo.VeoClipRunner.Hooks, TaskFailed, ScriptClipWarningsTest (+1 more)

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.11
Nodes (10): Api888AccountController, AssetController, BoyesirController, FileController, GenerationController, JobController, SettingsController, VideoTaskController (+2 more)

### Community 16 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.07
Nodes (17): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, GeneratedFileRepository (+9 more)

### Community 17 - "org.junit.jupiter.api.Test"
Cohesion: 0.07
Nodes (5): SchemaFixesTest, FlowErrorsFriendlyTest, Api888RelinkRotationTest, ImageNetworkErrorTest, ScriptHelpersTest

### Community 19 - "MuseService"
Cohesion: 0.13
Nodes (4): QuotaReached, RegionBlocked, Session, WebSocket.Listener

### Community 20 - "GeneratedFile"
Cohesion: 0.10
Nodes (4): GeneratedFile, AssetLibraryService, RefBlocked, ProjectLibraryScopeTest

### Community 21 - "FileLibraryService"
Cohesion: 0.11
Nodes (6): GeneratedFileDto, MediaKind, AUDIO, IMAGE, VIDEO, FileLibraryService

### Community 22 - "VeoAccount"
Cohesion: 0.09
Nodes (12): VeoAccountDto, VeoAccountRequest, Type, FREE, PRO, ULTRA, VeoAccountRepository, FlowSessionService (+4 more)

### Community 23 - "VideoView.vue"
Cohesion: 0.10
Nodes (23): emit, imageUrls, props, push(), refs, remove(), router, toggle() (+15 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.09
Nodes (24): veo, accountOptions, effectiveThreads, { list: IMAGE_MODELS }, model, perAccount, props, usableCount (+16 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.14
Nodes (3): MuseAccounts, Account, MuseAccountsTest

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 28 - "Api888Service"
Cohesion: 0.10
Nodes (7): Api888Service, Fallback, HostedUrl, Multipart, Unreadable, Upload, Api888RelinkDemoteTest

### Community 30 - "VeoException"
Cohesion: 0.13
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.07
Nodes (42): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table (+34 more)

### Community 32 - "Api888Accounts"
Cohesion: 0.10
Nodes (8): Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK, Api888PoolTest

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.08
Nodes (25): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+17 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 35 - "lombok.Data"
Cohesion: 0.14
Nodes (8): CreateAssetGroupRequest, ScriptClipUpdateRequest, ScriptGenerateRefsRequest, ScriptProjectUpdateRequest, ScriptRedoRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest, SettingsUpdateRequest

### Community 36 - "BoyesirClient"
Cohesion: 0.09
Nodes (4): BoyesirClient, BoyesirException, BoyesirUncertain, BoyesirClientTest

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.12
Nodes (22): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+14 more)

### Community 38 - "act"
Cohesion: 0.07
Nodes (30): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+22 more)

### Community 40 - "Api888Pool"
Cohesion: 0.14
Nodes (6): 888API: nhiều tài khoản, chia luồng (23/12/2026), Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 41 - "vue"
Cohesion: 0.08
Nodes (23): ctx, ctx, ctx, ctx, ctx, families, { models, family, load }, shown (+15 more)

### Community 42 - "vue"
Cohesion: 0.09
Nodes (27): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, vue@^3.5.16, vue-router@^4.5.1, devDependencies, tailwindcss@^4.3.5 (+19 more)

### Community 43 - "api.js"
Cohesion: 0.08
Nodes (27): api, formatSize(), available, checking, checkNow(), download(), install(), load() (+19 more)

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 45 - ".generate"
Cohesion: 0.13
Nodes (4): Exhausted, NotLoggedIn, Result, MuseServiceTest

### Community 46 - ".parse"
Cohesion: 0.15
Nodes (3): Relay, Spec, MuseProxyRelayTest

### Community 47 - "FlowRpcGate"
Cohesion: 0.14
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "App.vue"
Cohesion: 0.07
Nodes (31): pinia@^3.0.4, BULBS, groups, lights, route, settings, ui, canvas (+23 more)

### Community 49 - "lombok.extern.slf4j.Slf4j"
Cohesion: 0.12
Nodes (3): SchemaFixes, FlowErrors, AppChromeCleaner

### Community 50 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 52 - "ArkClient"
Cohesion: 0.13
Nodes (6): ArkClient, ImageGenerator, Params, Models, ImageModel, VideoModel

### Community 55 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.06
Nodes (7): AppController, SystemController, UpdateController, VeoAccountController, VeoController, VeoFlowController, ScriptImportResult

### Community 56 - "RefPicker.vue"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 57 - "with"
Cohesion: 0.08
Nodes (24): arch, runner, jobs, mac, runs-on, steps, strategy, include (+16 more)

### Community 59 - ".parse"
Cohesion: 0.06
Nodes (7): Parser, FlowImageRequests, ImageModel, FlowVideoRequests, ModelCatalogService, FlowVideoRequestsTest, ModelCatalogTest

### Community 60 - "AssetsView.vue"
Cohesion: 0.10
Nodes (15): refFromAsset(), activeSelection(), assets, createGroup(), groups, jobId, loadAll(), query (+7 more)

### Community 62 - "FlowVideoService"
Cohesion: 0.10
Nodes (7): FlowClient, Credits, RpcFrame, FlowSession, FlowVideoService, Request, Result

### Community 63 - "FlowException"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 65 - "ScriptReference"
Cohesion: 0.08
Nodes (6): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ScriptImageRunner, PamSeedanceInputsTest, PamLocationBoardTest, VariantWaitsForBaseTest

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

### Community 74 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 75 - "VeoLoginService"
Cohesion: 0.20
Nodes (3): VeoLoginService, AutoFill, Job

### Community 76 - "ScriptFileMatcher"
Cohesion: 0.16
Nodes (11): ScriptFileMatchDto, ScriptFileMatchRequest, FileItem, Kind, CHARACTER, LOCATION, OTHER, PROP (+3 more)

### Community 79 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 80 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 81 - "UpdateService"
Cohesion: 0.37
Nodes (3): UpdateService, Release, Status

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 83 - "VeoFallbackTest"
Cohesion: 0.10
Nodes (10): FlowGenerationService, AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker (+2 more)

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 87 - "MailAccount"
Cohesion: 0.16
Nodes (6): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox

### Community 88 - "ScriptBlockAnalyzer"
Cohesion: 0.24
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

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
Cohesion: 0.14
Nodes (3): ChromeLauncher, FlowCaptchaService, Worker

### Community 93 - ".otpAttempt"
Cohesion: 0.15
Nodes (8): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), OtpMailbox, SessionExpired, ArchitectureMapTest

### Community 94 - "VeoCaptchaPanel.vue"
Cohesion: 0.22
Nodes (12): browsers, busy, close(), fieldError, form, hide(), loadStatus(), restart() (+4 more)

### Community 95 - "Studio Tool 2.0"
Cohesion: 0.13
Nodes (14): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+6 more)

### Community 96 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.08
Nodes (23): 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+15 more)

### Community 97 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 98 - "draftSpec"
Cohesion: 0.17
Nodes (13): botsdModelName(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), modelIdOf(), rowWarnings() (+5 more)

### Community 99 - "Api888Exception"
Cohesion: 0.20
Nodes (4): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888RefUnreadableTest

### Community 103 - "shots.js"
Cohesion: 0.17
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 104 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 105 - "BotsdCard.vue"
Cohesion: 0.20
Nodes (9): checking, emit, form, loading, login(), logout(), MODELS, props (+1 more)

### Community 106 - "MuseMailboxes"
Cohesion: 0.28
Nodes (3): MuseMailboxes, Parsed, MuseHotmailTest

### Community 108 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 109 - "Api888Card.vue"
Cohesion: 0.22
Nodes (8): checking, clear(), emit, form, props, save(), saving, status

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 117 - "BoyesirClientTest.java"
Cohesion: 0.12
Nodes (4): Api888ClientTest, BotsdClientTest, Api888ImageTaskTest, MuseProfilesTest

### Community 118 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 120 - "refresh"
Cohesion: 0.25
Nodes (8): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), refresh(), rescan(), runAll(), tick()

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 130 - ".str"
Cohesion: 0.10
Nodes (4): TempMailInbox, ChromeReader, ReferencesJson, Api888ImageSizeTest

### Community 131 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 134 - "ClipEngineTag.vue"
Cohesion: 0.33
Nodes (5): props, SOURCE, tag, TONE, VEO_MODEL

### Community 135 - "push"
Cohesion: 0.33
Nodes (6): on, push, workflow_dispatch, branches, paths, tags

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 138 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 141 - "Network"
Cohesion: 0.50
Nodes (4): Network, MAYBE_SENT, NONE, NOT_SENT

### Community 143 - ".run"
Cohesion: 0.19
Nodes (6): VeoClipRunner, Hooks, Result, VeoModels, VeoModel, VeoPromptBuilder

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

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 961 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **37 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `.get` to `ScriptService`, `JobDto`, `.describe`, `ioexception`, `BoyesirService`, `ScriptRunner`, `lombok.RequiredArgsConstructor`, `org.junit.jupiter.api.Test`, `ScriptRunner.java`, `GeneratedFile`, `FileLibraryService`, `VeoFallbackTest.java`, `Api888Service`, `Api888Accounts`, `Api888Pool`, `.generate`, `lombok.extern.slf4j.Slf4j`, `ArkClient`, `BotsdService`, `DesktopShell`, `ScriptReference`, `.status`, `.setup`, `VeoFallbackTest`, `VeoSettings`, `ScriptBlockAnalyzer`, `Config.java`, `list`?**
  _High betweenness centrality (0.067) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.019230769230769232 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `ScriptService`, `.str`, `Api888Client`, `.get`, `ProjectFolderService`, `BoyesirService`, `.run`, `org.springframework.transaction.annotation.Transactional`, `lombok.RequiredArgsConstructor`, `ScriptRunner.java`, `GeneratedFile`, `FileLibraryService`, `VeoFallbackTest.java`, `Api888Service`, `ScriptProject`, `BoyesirClient`, `Api888Pool`, `lombok.extern.slf4j.Slf4j`, `BotsdService`, `ScriptReference`, `VeoAccountKeeper`, `ScriptSelectedRunTest`, `.setup`, `Các bước (làm lần lượt)`, `ScriptBlockAnalyzer`, `Studio Tool 2.0`, `B. Tính năng theo từng nguồn video`, `Api888Exception`, `RefCheck`, `list`?**
  _High betweenness centrality (0.042) - this node is a cross-community bridge._
- **Are the 5 inferred relationships involving `ScriptRunner` (e.g. with `How this project applies the rules` and `3.1 Dữ liệu`) actually correct?**
  _`ScriptRunner` has 5 INFERRED edges - model-reasoned connections that need verification._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.05595959595959596 - nodes in this community are weakly interconnected._