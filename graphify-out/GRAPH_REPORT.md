# Graph Report - Studio_tool  (2026-12-23)

## Corpus Check
- 313 files · ~247,629 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4010 nodes · 12285 edges · 164 communities (119 shown, 45 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1578 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `bc6c9f4c`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- ScriptView.vue
- ScriptService
- ArkClient
- Api888Client
- Config
- .readSegments
- ProjectFolderService
- VeoAccount
- TasksView.vue
- org.springframework.http.ResponseEntity
- JobDto
- .describe
- ioexception
- SettingsController
- ScriptRunner
- lombok.RequiredArgsConstructor
- org.springframework.transaction.annotation.Transactional
- list
- org.springframework.stereotype.Service
- MuseService
- ScriptProject
- FileLibraryService
- VeoAccountService
- api
- VeoRunConfig.vue
- MuseAccounts
- .model
- design_system.py
- Api888Service
- ScriptBlockAnalyzer
- VeoException
- useMuse.js
- Api888Accounts
- VeoAccountsPanel.vue
- core.py
- .parse
- BoyesirClient
- useApi888Accounts.js
- act
- .shortBody
- ScriptProjectController
- vue
- vue
- .run
- RefFolderImport.vue
- .str
- .parse
- FlowRpcGate
- App.vue
- SchemaFixes
- qc-clips.py
- DesktopShell
- ArkClient
- LibraryView.vue
- OneRouteService
- VeoAccountPool
- api.js
- with
- TosClient
- FlowVideoRequests
- api
- ScriptImportService
- MediaKind
- FlowException
- .all
- ScriptImageRunner
- validate_data.py
- VeoAccountDto
- FlowImages
- BoyesirCard.vue
- .generate
- ScriptClip
- useApi888Models.js
- BoyesirService
- FlowVideoService
- ScriptFileMatcher
- .status
- .setup
- Các bước (làm lần lượt)
- BoyesirVideoForm.vue
- VeoSettings
- preview.py
- VeoFallbackTest
- org.springframework.stereotype.Component
- MuseMailboxes
- No Slop UI
- MailAccount
- lombok.Data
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
- ScriptReference
- AssetLibraryService
- FlowVideoService
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- .close
- Common Rules for Professional UI + Pre-Delivery Checklist
- Kind
- Quick Reference
- OneRouteException
- BM25
- VeoAccountKeeper
- org.junit.jupiter.api.Test
- org.springframework.web.bind.annotation.GetMapping
- Api888ClientTest
- ScriptReferenceRepository
- .runApi888
- refresh
- WebConfig.java
- BotsdService
- .run
- ProjectArkDir
- Totp
- reasoning_contract.py
- org.springframework.web.bind.annotation.PostMapping
- DesktopShell.java
- ScriptPromptBuilder
- TempMailInbox
- org.springframework.web.bind.annotation.ResponseStatus
- Stack Recipes
- How this project applies the rules
- ClipEngineTag.vue
- push
- free-port.cjs
- Status
- Status
- .imageLimit
- .demote
- Network
- VeoGaveUp
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- runPicked
- refState
- ChristmasSnow.vue
- VeoLoginService
- folderName
- limitParams
- checkImageHost
- clipSummary
- ark:studio-tool-backend
- Colour Palettes
- HeroNameFolderImportTest
- Status
- PamLocationBoardTest
- Status
- .getPasswordAuthentication
- UpdateController
- ArchitectureMapTest
- Type
- FolderDeletedFilesTest

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 141 edges
2. `Config` - 126 edges
3. `ScriptRunner` - 108 edges
4. `ScriptService` - 87 edges
5. `GeneratedFile` - 82 edges
6. `ScriptReference` - 76 edges
7. `MuseService` - 76 edges
8. `Api888Service` - 71 edges
9. `ScriptClip` - 69 edges
10. `ScriptImageRunner` - 68 edges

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

## Communities (164 total, 45 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (86): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+78 more)

### Community 1 - "ScriptService"
Cohesion: 0.07
Nodes (4): ScriptClipDto, ScriptReferenceDto, ScriptService, Limits

### Community 2 - "ArkClient"
Cohesion: 0.11
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoGenerator, Params (+1 more)

### Community 3 - "Api888Client"
Cohesion: 0.10
Nodes (5): Api888Client, Multipart, Api888SubmitRejected, Api888Uncertain, Api888ImageTest

### Community 4 - "Config"
Cohesion: 0.08
Nodes (6): Config, GenerationService, SettingsService, FakeConfig, FakeConfig, Kiến trúc

### Community 6 - "ProjectFolderService"
Cohesion: 0.11
Nodes (8): ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder, SyncResult

### Community 7 - "VeoAccount"
Cohesion: 0.20
Nodes (3): JobRecord, VeoAccount, VeoUpload

### Community 8 - "TasksView.vue"
Cohesion: 0.04
Nodes (39): formatTime(), emit, job, logBox, poll(), pollError, props, DOTS (+31 more)

### Community 9 - "org.springframework.http.ResponseEntity"
Cohesion: 0.06
Nodes (6): ApiError, GlobalExceptionHandler, BotsdClient, BotsdException, ArkException, BotsdClientTest

### Community 10 - "JobDto"
Cohesion: 0.11
Nodes (7): JobDto, PushFilesRequest, PushUrlRequest, JobContext, JobService, Work, FlowGenerationService

### Community 12 - "ioexception"
Cohesion: 0.11
Nodes (4): Json, name, permissions, contents

### Community 14 - "ScriptRunner"
Cohesion: 0.11
Nodes (5): SavedOutput, ScriptRunner, OneRouteUncertain, ark.service.veo.VeoClipRunner.Hooks, TaskFailed

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.21
Nodes (4): BoyesirController, JobController, OneRouteController, VideoTaskController

### Community 16 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.13
Nodes (3): JobRecordRepository, ScriptClipRepository, VeoUploadRepository

### Community 18 - "org.springframework.stereotype.Service"
Cohesion: 0.08
Nodes (4): Models, VideoModel, ScriptProjectRepository, AppChromeCleaner

### Community 19 - "MuseService"
Cohesion: 0.11
Nodes (7): MuseService, Exhausted, NotLoggedIn, QuotaReached, RegionBlocked, Result, Session

### Community 20 - "ScriptProject"
Cohesion: 0.11
Nodes (3): ScriptProject, VeoImageMaker, ProjectVideoFolderTest

### Community 21 - "FileLibraryService"
Cohesion: 0.08
Nodes (9): FileController, GeneratedFile, GeneratedFileRepository, FileLibraryService, Deleted, RefBlocked, ThumbnailService, MoveOverStaleRowTest (+1 more)

### Community 22 - "VeoAccountService"
Cohesion: 0.14
Nodes (4): FlowSessionService, VeoAccountService, VeoCookieStore, VeoAccountServiceTest

### Community 23 - "api"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.07
Nodes (30): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+22 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.14
Nodes (3): MuseAccounts, Account, MuseAccountsTest

### Community 26 - ".model"
Cohesion: 0.15
Nodes (4): FlowImageRequests, ImageModel, ModelCatalogService, ModelCatalogTest

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 28 - "Api888Service"
Cohesion: 0.10
Nodes (6): Api888Service, Fallback, HostedUrl, Multipart, Unreadable, Upload

### Community 29 - "ScriptBlockAnalyzer"
Cohesion: 0.24
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

### Community 30 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.07
Nodes (42): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table (+34 more)

### Community 32 - "Api888Accounts"
Cohesion: 0.10
Nodes (9): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+1 more)

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.08
Nodes (25): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+17 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 36 - "BoyesirClient"
Cohesion: 0.10
Nodes (4): BoyesirClient, BoyesirException, BoyesirUncertain, BoyesirClientTest

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.12
Nodes (21): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+13 more)

### Community 38 - "act"
Cohesion: 0.07
Nodes (30): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+22 more)

### Community 40 - "ScriptProjectController"
Cohesion: 0.11
Nodes (4): ScriptProjectController, ScriptProjectDto, ScriptRunClipsRequest, ScriptSelectedRunTest

### Community 41 - "vue"
Cohesion: 0.05
Nodes (40): appSettings, form, { status, busy, models, load, save, clear }, ctx, ctx, ctx, ctx, ctx (+32 more)

### Community 42 - "vue"
Cohesion: 0.09
Nodes (27): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, vue@^3.5.16, vue-router@^4.5.1, devDependencies, tailwindcss@^4.3.5 (+19 more)

### Community 43 - ".run"
Cohesion: 0.19
Nodes (3): ImageGenerator, Params, ImageModel

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 46 - ".parse"
Cohesion: 0.23
Nodes (3): MuseProxyRelay, Relay, Spec

### Community 47 - "FlowRpcGate"
Cohesion: 0.14
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "App.vue"
Cohesion: 0.08
Nodes (24): pinia@^3.0.4, BULBS, groups, lights, route, settings, ui, app (+16 more)

### Community 49 - "SchemaFixes"
Cohesion: 0.15
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 50 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "DesktopShell"
Cohesion: 0.05
Nodes (15): AppVersion, DesktopLauncher, DesktopShell, UpdateService, Release, State, DOWNLOADING, ERROR (+7 more)

### Community 52 - "ArkClient"
Cohesion: 0.16
Nodes (3): ConnectionTestDto, ArkClient, VideoTaskService

### Community 53 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 54 - "OneRouteService"
Cohesion: 0.10
Nodes (6): OneRouteClient, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteServiceTest

### Community 55 - "VeoAccountPool"
Cohesion: 0.19
Nodes (7): AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, FlowBusySwitchTest

### Community 56 - "api.js"
Cohesion: 0.11
Nodes (20): formatSize(), checking, clear(), emit, form, props, save(), saving (+12 more)

### Community 57 - "with"
Cohesion: 0.08
Nodes (24): arch, runner, jobs, mac, runs-on, steps, strategy, include (+16 more)

### Community 60 - "api"
Cohesion: 0.05
Nodes (39): api, emit, imageUrls, props, push(), refs, remove(), router (+31 more)

### Community 61 - "ScriptImportService"
Cohesion: 0.19
Nodes (7): ScriptImportResult, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, Source

### Community 62 - "MediaKind"
Cohesion: 0.18
Nodes (5): GeneratedFileDto, MediaKind, AUDIO, IMAGE, VIDEO

### Community 63 - "FlowException"
Cohesion: 0.19
Nodes (4): Explanation, Friendly, FlowException, FlowClientTest

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 67 - "VeoAccountDto"
Cohesion: 0.15
Nodes (4): VeoAccountController, VeoAccountDto, VeoAccountRequest, FlowSessionServiceTest

### Community 70 - "BoyesirCard.vue"
Cohesion: 0.22
Nodes (9): checkError, checking, clear(), emit, form, props, save(), saving (+1 more)

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 72 - "ScriptClip"
Cohesion: 0.11
Nodes (6): ScriptClip, Model, Api888RefUnreadable, RefCheck, VeoPromptBuilder, ScriptClipWarningsTest

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 74 - "BoyesirService"
Cohesion: 0.12
Nodes (6): BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest

### Community 75 - "FlowVideoService"
Cohesion: 0.25
Nodes (3): FlowVideoService, Request, Result

### Community 76 - "ScriptFileMatcher"
Cohesion: 0.16
Nodes (11): ScriptFileMatchDto, ScriptFileMatchRequest, FileItem, Kind, CHARACTER, LOCATION, OTHER, PROP (+3 more)

### Community 79 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 80 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 83 - "VeoFallbackTest"
Cohesion: 0.17
Nodes (3): VeoModels, VeoModel, VeoFallbackTest

### Community 85 - "MuseMailboxes"
Cohesion: 0.30
Nodes (3): MuseMailboxes, Parsed, MuseHotmailTest

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 87 - "MailAccount"
Cohesion: 0.16
Nodes (6): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox

### Community 88 - "lombok.Data"
Cohesion: 0.15
Nodes (10): CreateAssetGroupRequest, ImageGenerationRequest, ScriptClipUpdateRequest, ScriptGenerateRefsRequest, ScriptProjectUpdateRequest, ScriptRedoRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest (+2 more)

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 90 - "NoCacheIndexFilter.java"
Cohesion: 0.21
Nodes (3): NoCacheIndexFilter, ZipExport, Item

### Community 91 - "format_ascii_box"
Cohesion: 0.15
Nodes (9): ansi_ljust(), _char_display_width(), display_width(), format_ascii_box(), add_wrapped(), wrap_text(), hex_to_ansi(), section_header() (+1 more)

### Community 93 - ".otpAttempt"
Cohesion: 0.17
Nodes (7): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), OtpMailbox, SessionExpired

### Community 94 - "VeoCaptchaPanel.vue"
Cohesion: 0.22
Nodes (12): browsers, busy, close(), fieldError, form, hide(), loadStatus(), restart() (+4 more)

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

### Community 99 - "Api888Exception"
Cohesion: 0.11
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 100 - "ScriptReference"
Cohesion: 0.17
Nodes (4): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, PamSeedanceInputsTest, VariantWaitsForBaseTest

### Community 101 - "AssetLibraryService"
Cohesion: 0.13
Nodes (8): AssetLibraryService, ProjectLibraryScopeTest, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án

### Community 102 - "FlowVideoService"
Cohesion: 0.12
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

### Community 109 - "Kind"
Cohesion: 0.17
Nodes (12): Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT, DAILY_QUOTA, FORBIDDEN (+4 more)

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 115 - "org.junit.jupiter.api.Test"
Cohesion: 0.07
Nodes (9): FlowErrorsFriendlyTest, Api888ImageSizeTest, Api888PromptLimitTest, Api888TaskRefTest, ImageNetworkErrorTest, MuseProxyRelayTest, MuseServiceTest, ProjectFolderNamesTest (+1 more)

### Community 116 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.15
Nodes (3): AssetController, VeoController, PageResponse

### Community 118 - "ScriptReferenceRepository"
Cohesion: 0.19
Nodes (8): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, ScriptReferenceRepository

### Community 119 - ".runApi888"
Cohesion: 0.20
Nodes (6): 888API: nhiều tài khoản, chia luồng (23/12/2026), Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 120 - "refresh"
Cohesion: 0.25
Nodes (8): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), refresh(), rescan(), runAll(), tick()

### Community 122 - "BotsdService"
Cohesion: 0.11
Nodes (3): BotsdService, BotsdModel, Call

### Community 123 - ".run"
Cohesion: 0.47
Nodes (3): VeoClipRunner, Hooks, Result

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 127 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.11
Nodes (4): AppController, SystemController, VeoFlowController, FlowCaptchaService

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 133 - "How this project applies the rules"
Cohesion: 0.40
Nodes (4): Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), How this project applies the rules, Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 134 - "ClipEngineTag.vue"
Cohesion: 0.33
Nodes (5): props, SOURCE, tag, TONE, VEO_MODEL

### Community 135 - "push"
Cohesion: 0.33
Nodes (6): on, push, workflow_dispatch, branches, paths, tags

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 137 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 138 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 141 - "Network"
Cohesion: 0.50
Nodes (4): Network, MAYBE_SENT, NONE, NOT_SENT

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

### Community 147 - "VeoLoginService"
Cohesion: 0.12
Nodes (4): VeoLoginService, AutoFill, Job, VeoLoginServiceTest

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

### Community 158 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 162 - "Type"
Cohesion: 0.40
Nodes (4): Type, FREE, PRO, ULTRA

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 983 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **45 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `Config` to `DesktopShell.java`, `ScriptService`, `JobDto`, `.describe`, `ioexception`, `ScriptRunner`, `lombok.RequiredArgsConstructor`, `list`, `org.springframework.stereotype.Service`, `MuseService`, `FileLibraryService`, `Api888Service`, `ScriptBlockAnalyzer`, `Api888Accounts`, `DesktopShell`, `ArkClient`, `OneRouteService`, `TosClient`, `ScriptImageRunner`, `BoyesirService`, `.status`, `.setup`, `VeoSettings`, `org.springframework.stereotype.Component`, `AssetLibraryService`, `map`, `.runApi888`, `BotsdService`?**
  _High betweenness centrality (0.066) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.018691588785046728 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `ScriptService`, `Api888Client`, `Config`, `How this project applies the rules`, `lombok.RequiredArgsConstructor`, `org.springframework.transaction.annotation.Transactional`, `org.springframework.stereotype.Service`, `MuseService`, `ScriptProject`, `FileLibraryService`, `HeroNameFolderImportTest`, `Api888Service`, `ScriptBlockAnalyzer`, `FolderDeletedFilesTest`, `BoyesirClient`, `ScriptProjectController`, `.str`, `SchemaFixes`, `OneRouteService`, `ScriptImageRunner`, `ScriptClip`, `BoyesirService`, `Các bước (làm lần lượt)`, `Studio Tool 2.0`, `Api888Exception`, `ScriptReference`, `AssetLibraryService`, `FlowVideoService`, `VeoAccountKeeper`, `ScriptReferenceRepository`, `.runApi888`, `BotsdService`, `.run`?**
  _High betweenness centrality (0.038) - this node is a cross-community bridge._
- **Are the 5 inferred relationships involving `ScriptRunner` (e.g. with `How this project applies the rules` and `3.1 Dữ liệu`) actually correct?**
  _`ScriptRunner` has 5 INFERRED edges - model-reasoned connections that need verification._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.07412587412587412 - nodes in this community are weakly interconnected._