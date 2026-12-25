# Graph Report - Studio_tool  (2026-12-25)

## Corpus Check
- 320 files · ~252,227 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4086 nodes · 12535 edges · 155 communities (112 shown, 43 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1611 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `e386c85f`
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
- .call
- ioexception
- VeoSettings
- ScriptRunner
- lombok.RequiredArgsConstructor
- org.springframework.transaction.annotation.Transactional
- assertequals
- FlowImageRequests
- MuseService
- ProjectFolderService
- .apiKey
- VeoAccountService
- api
- VeoRunConfig.vue
- MuseAccounts
- VeoLoginService
- design_system.py
- Api888Service
- ScriptProject
- VeoException
- useMuse.js
- Api888Pool
- VeoAccountsPanel.vue
- core.py
- .parse
- BoyesirClient
- useApi888Accounts.js
- act
- org.springframework.web.bind.annotation.ResponseStatus
- vue
- vue
- .str
- RefFolderImport.vue
- .str
- .parse
- FlowRpcGate
- App.vue
- ScriptFileMatcher
- qc-clips.py
- ArkClient
- AssetLibraryService
- LibraryView.vue
- OneRouteService
- VeoFallbackTest
- BotsdClient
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
- org.springframework.web.bind.annotation.PostMapping
- RefPicker.vue
- BoyesirCard.vue
- .generate
- RefCheck
- useApi888Models.js
- DesktopShell
- AssetsView.vue
- ScriptImportService.java
- .status
- .imageLimit
- Các bước (làm lần lượt)
- BoyesirVideoForm.vue
- DesktopShell.java
- preview.py
- ChromeCdp
- list
- MuseMailboxes
- No Slop UI
- MailAccount
- OneRouteCard.vue
- UI/UX Pro Max - Design Intelligence
- NoCacheIndexFilter.java
- format_ascii_box
- FlowVideoRequests
- ClipRefEditor.vue
- FlowImages
- Studio Tool 2.0
- B. Tính năng theo từng nguồn video
- ProjectFolderDialog.vue
- draftSpec
- VeoAccountKeeper
- VeoCaptchaPanel.vue
- Status
- FlowClient
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- MuseService
- ModelCatalogService
- Common Rules for Professional UI + Pre-Delivery Checklist
- Api888ClientTest
- Quick Reference
- .run
- BM25
- VeoAccountPool
- Status
- Api888Accounts
- org.springframework.web.bind.annotation.GetMapping
- ScriptBlockAnalyzer
- Status
- refresh
- WebConfig.java
- Config
- Totp
- Network
- .read
- reasoning_contract.py
- FlowCaptchaService
- lombok.extern.slf4j.Slf4j
- mac.yml
- TempMailInbox
- push
- Stack Recipes
- ArchitectureMapTest
- ClipEngineTag.vue
- Api888ImageTest
- free-port.cjs
- PamLocationBoardTest
- .getPasswordAuthentication
- org.junit.jupiter.api.Test
- MuseTempMailPlusTest
- syncReferenceOrder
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
- ScriptSelectedRunTest
- Status

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 144 edges
2. `Config` - 126 edges
3. `ScriptRunner` - 108 edges
4. `ScriptService` - 87 edges
5. `GeneratedFile` - 82 edges
6. `ScriptReference` - 78 edges
7. `MuseService` - 78 edges
8. `ScriptClip` - 76 edges
9. `Api888Service` - 71 edges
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

## Communities (155 total, 43 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (86): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+78 more)

### Community 1 - "ScriptService"
Cohesion: 0.05
Nodes (10): ScriptProjectController, ScriptClipDto, ScriptClipUpdateRequest, ScriptFileMatchDto, ScriptImportResult, ScriptProjectDto, ScriptReferenceDto, ScriptRunClipsRequest (+2 more)

### Community 2 - "ArkClient"
Cohesion: 0.10
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoGenerator, Params (+1 more)

### Community 3 - "Api888Client"
Cohesion: 0.10
Nodes (4): Api888Client, Multipart, Api888SubmitRejected, Api888Uncertain

### Community 4 - "Api888Exception"
Cohesion: 0.12
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.11
Nodes (13): ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip, ParsedRef, Source (+5 more)

### Community 6 - "lombok.Data"
Cohesion: 0.14
Nodes (10): ImageGenerationRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptProjectUpdateRequest, ScriptRedoRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest (+2 more)

### Community 7 - "VeoAccount"
Cohesion: 0.21
Nodes (3): JobRecord, VeoAccount, VeoUpload

### Community 8 - "TasksView.vue"
Cohesion: 0.06
Nodes (24): formatTime(), emit, job, logBox, poll(), pollError, props, DOTS (+16 more)

### Community 9 - "org.springframework.http.ResponseEntity"
Cohesion: 0.11
Nodes (3): ApiError, GlobalExceptionHandler, ArkException

### Community 10 - "JobDto"
Cohesion: 0.09
Nodes (9): JobController, VideoTaskController, GeneratedFileDto, JobDto, PageResponse, JobContext, JobService, Work (+1 more)

### Community 14 - "ScriptRunner"
Cohesion: 0.09
Nodes (7): SavedOutput, ScriptRunner, Api888RefUnreadable, OneRouteUncertain, RefBlocked, ark.service.veo.VeoClipRunner.Hooks, TaskFailed

### Community 16 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.08
Nodes (14): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, JobRecordRepository (+6 more)

### Community 19 - "MuseService"
Cohesion: 0.12
Nodes (5): OtpMailbox, QuotaReached, RegionBlocked, SessionExpired, Session

### Community 20 - "ProjectFolderService"
Cohesion: 0.06
Nodes (14): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+6 more)

### Community 21 - ".apiKey"
Cohesion: 0.26
Nodes (4): FakeConfig, FakeConfig, FakeConfig, 2. Hiện trạng (đã kiểm tra trong code 1.04)

### Community 22 - "VeoAccountService"
Cohesion: 0.08
Nodes (11): VeoAccountController, VeoAccountDto, VeoAccountRequest, Type, FREE, PRO, ULTRA, VeoAccountService (+3 more)

### Community 23 - "api"
Cohesion: 0.06
Nodes (39): api, emit, imageUrls, props, push(), refs, remove(), router (+31 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.07
Nodes (30): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+22 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.15
Nodes (3): MuseAccounts, Account, Parsed

### Community 26 - "VeoLoginService"
Cohesion: 0.19
Nodes (3): VeoLoginService, AutoFill, Job

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 28 - "Api888Service"
Cohesion: 0.10
Nodes (7): Api888Service, Fallback, HostedUrl, Multipart, Unreadable, Upload, Api888HostTest

### Community 29 - "ScriptProject"
Cohesion: 0.12
Nodes (3): ScriptProject, TextModel, ScriptPromptWriter

### Community 30 - "VeoException"
Cohesion: 0.13
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.07
Nodes (43): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table (+35 more)

### Community 32 - "Api888Pool"
Cohesion: 0.13
Nodes (6): 888API: nhiều tài khoản, chia luồng (23/12/2026), Api888Pool, Kind, IMAGE, VIDEO, Lease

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
Nodes (21): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+13 more)

### Community 38 - "act"
Cohesion: 0.07
Nodes (30): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+22 more)

### Community 40 - "org.springframework.web.bind.annotation.ResponseStatus"
Cohesion: 0.22
Nodes (5): AssetController, GenerationController, CreateAssetGroupRequest, PushFilesRequest, PushUrlRequest

### Community 41 - "vue"
Cohesion: 0.07
Nodes (27): ctx, ctx, ctx, ctx, families, { models, family, load }, shown, ctx (+19 more)

### Community 42 - "vue"
Cohesion: 0.09
Nodes (27): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, vue@^3.5.16, vue-router@^4.5.1, devDependencies, tailwindcss@^4.3.5 (+19 more)

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 45 - ".str"
Cohesion: 0.12
Nodes (3): Model, TempMailPlusInbox, Api888ImageSizeTest

### Community 46 - ".parse"
Cohesion: 0.20
Nodes (3): MuseProxyRelay, Relay, Spec

### Community 47 - "FlowRpcGate"
Cohesion: 0.14
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "App.vue"
Cohesion: 0.08
Nodes (24): pinia@^3.0.4, BULBS, groups, lights, route, settings, ui, app (+16 more)

### Community 49 - "ScriptFileMatcher"
Cohesion: 0.23
Nodes (8): Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn, Ref

### Community 50 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "ArkClient"
Cohesion: 0.13
Nodes (5): ArkClient, ImageGenerator, Params, ImageModel, GenerationService

### Community 53 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 54 - "OneRouteService"
Cohesion: 0.07
Nodes (8): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteServiceTest

### Community 57 - "with"
Cohesion: 0.08
Nodes (24): arch, runner, jobs, mac, runs-on, steps, strategy, include (+16 more)

### Community 60 - "api.js"
Cohesion: 0.09
Nodes (22): formatSize(), checking, clear(), emit, form, props, save(), saving (+14 more)

### Community 61 - "FlowVideoService"
Cohesion: 0.17
Nodes (4): FlowGenerationService, FlowVideoService, Request, Result

### Community 62 - "GeneratedFile"
Cohesion: 0.07
Nodes (12): GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, ScriptClip, GeneratedFileRepository, FileLibraryService (+4 more)

### Community 63 - "FlowException"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 65 - "ScriptReference"
Cohesion: 0.10
Nodes (5): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ScriptImageRunner, PamSeedanceInputsTest, VariantWaitsForBaseTest

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 67 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.16
Nodes (4): AppController, SystemController, UpdateController, ConnectionTestDto

### Community 69 - "RefPicker.vue"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 70 - "BoyesirCard.vue"
Cohesion: 0.22
Nodes (9): checkError, checking, clear(), emit, form, props, save(), saving (+1 more)

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 74 - "DesktopShell"
Cohesion: 0.05
Nodes (14): DesktopLauncher, DesktopShell, UpdateService, Release, State, DOWNLOADING, ERROR, IDLE (+6 more)

### Community 75 - "AssetsView.vue"
Cohesion: 0.10
Nodes (15): refFromAsset(), activeSelection(), assets, createGroup(), groups, jobId, loadAll(), query (+7 more)

### Community 79 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 80 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 84 - "list"
Cohesion: 0.11
Nodes (5): Models, VideoModel, FlowErrors, FlowImageRequests, VeoImageMaker

### Community 85 - "MuseMailboxes"
Cohesion: 0.23
Nodes (6): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), MuseMailboxes

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 87 - "MailAccount"
Cohesion: 0.15
Nodes (7): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox, MuseHotmailTest

### Community 88 - "OneRouteCard.vue"
Cohesion: 0.15
Nodes (12): appSettings, form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy, clear(), load() (+4 more)

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 90 - "NoCacheIndexFilter.java"
Cohesion: 0.21
Nodes (3): NoCacheIndexFilter, ZipExport, Item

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
Cohesion: 0.08
Nodes (22): 1. Mục tiêu, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án, 3. Thiết kế (+14 more)

### Community 97 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 98 - "draftSpec"
Cohesion: 0.17
Nodes (13): botsdModelName(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), modelIdOf(), rowWarnings() (+5 more)

### Community 100 - "VeoCaptchaPanel.vue"
Cohesion: 0.22
Nodes (12): browsers, busy, close(), fieldError, form, hide(), loadStatus(), restart() (+4 more)

### Community 101 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 102 - "FlowClient"
Cohesion: 0.11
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

### Community 106 - "MuseService"
Cohesion: 0.12
Nodes (5): MuseService, Exhausted, NotLoggedIn, Result, MuseServiceTest

### Community 108 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 111 - ".run"
Cohesion: 0.22
Nodes (5): VeoClipRunner, Hooks, Result, VeoModels, VeoPromptBuilder

### Community 114 - "VeoAccountPool"
Cohesion: 0.13
Nodes (9): VeoController, AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoModel (+1 more)

### Community 115 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 116 - "Api888Accounts"
Cohesion: 0.10
Nodes (9): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+1 more)

### Community 117 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.10
Nodes (3): FileController, SettingsController, SettingsDto

### Community 119 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 120 - "refresh"
Cohesion: 0.25
Nodes (8): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), refresh(), rescan(), runAll(), tick()

### Community 122 - "Config"
Cohesion: 0.06
Nodes (6): Config, BotsdService, BotsdModel, Call, SettingsService, Kiến trúc

### Community 124 - "Network"
Cohesion: 0.50
Nodes (4): Network, MAYBE_SENT, NONE, NOT_SENT

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 127 - "FlowCaptchaService"
Cohesion: 0.09
Nodes (4): VeoFlowController, ChromeLauncher, FlowCaptchaService, Worker

### Community 128 - "lombok.extern.slf4j.Slf4j"
Cohesion: 0.10
Nodes (3): SchemaFixes, AppChromeCleaner, SchemaFixesTest

### Community 129 - "mac.yml"
Cohesion: 0.33
Nodes (3): name, permissions, contents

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
Cohesion: 0.04
Nodes (13): ScriptClipWarningsTest, FlowErrorsFriendlyTest, Api888PromptLimitTest, Api888RelinkDemoteTest, Api888RelinkRotationTest, Api888TaskRefTest, ImageNetworkErrorTest, MuseAccountsTest (+5 more)

### Community 141 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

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

### Community 155 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 997 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **43 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `Config` to `lombok.extern.slf4j.Slf4j`, `ScriptService`, `org.springframework.http.ResponseEntity`, `JobDto`, `.call`, `ioexception`, `VeoSettings`, `ScriptRunner`, `lombok.RequiredArgsConstructor`, `assertequals`, `.apiKey`, `Api888Service`, `ScriptProject`, `Api888Pool`, `BoyesirClient`, `VeoFallbackTest.java`, `.parse`, `ArkClient`, `AssetLibraryService`, `OneRouteService`, `FlowVideoService`, `GeneratedFile`, `ScriptReference`, `DesktopShell`, `ScriptImportService.java`, `.status`, `DesktopShell.java`, `list`, `MuseService`, `Api888Accounts`, `ScriptBlockAnalyzer`?**
  _High betweenness centrality (0.068) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.018867924528301886 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `lombok.extern.slf4j.Slf4j`, `ScriptService`, `Api888Client`, `Api888Exception`, `org.springframework.transaction.annotation.Transactional`, `ProjectFolderService`, `ScriptSelectedRunTest`, `Api888Service`, `ScriptProject`, `Api888Pool`, `BoyesirClient`, `.str`, `AssetLibraryService`, `OneRouteService`, `GeneratedFile`, `ScriptReference`, `RefCheck`, `Các bước (làm lần lượt)`, `list`, `Studio Tool 2.0`, `B. Tính năng theo từng nguồn video`, `VeoAccountKeeper`, `FlowClient`, `MuseService`, `.run`, `ScriptBlockAnalyzer`, `Config`?**
  _High betweenness centrality (0.039) - this node is a cross-community bridge._
- **Are the 5 inferred relationships involving `ScriptRunner` (e.g. with `How this project applies the rules` and `3.1 Dữ liệu`) actually correct?**
  _`ScriptRunner` has 5 INFERRED edges - model-reasoned connections that need verification._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.04972667959795451 - nodes in this community are weakly interconnected._