# Graph Report - Studio_tool  (2026-12-25)

## Corpus Check
- 354 files · ~263,209 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4294 nodes · 13838 edges · 167 communities (119 shown, 48 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1738 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `855a7270`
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
- GeneratedFile
- TasksView.vue
- BotsdClient
- PageResponse
- map
- ScriptCodes.java
- FlowCaptchaService
- AssetsView.vue
- lombok.RequiredArgsConstructor
- .dispatch
- FlowVideoService
- FlowImageRequests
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
- assertequals
- BoyesirClient
- useApi888Accounts.js
- act
- FileLibraryService.java
- RefPicker.vue
- vue
- vue
- AssetLibraryService
- RefFolderImport.vue
- TempMailInbox
- .parse
- FlowRpcGate
- ChristmasSnow.vue
- ScriptFileMatcher
- qc-clips.py
- UpdateService
- AssetApi
- BoyesirService
- OneRouteService
- VeoAccountPool
- api.js
- with
- TosClient
- DesktopShell
- .path
- OneRouteImageResumeTest
- FileLibraryService
- FlowException
- .all
- instant
- validate_data.py
- org.springframework.http.ResponseEntity
- ImageDecode.java
- ScriptImageRunner
- org.springframework.web.bind.annotation.ResponseStatus
- .generate
- ScriptClipDto
- useApi888Models.js
- DesktopLauncher
- ScriptRunner
- TempMailPlusInbox
- .status
- .fileForAsset
- ScriptReferenceRepository
- ScriptClip
- ScriptReference
- preview.py
- .parse
- ChromeCdp
- BoyesirVideoForm.vue
- No Slop UI
- .parse
- VeoSettings
- UI/UX Pro Max - Design Intelligence
- NoCacheIndexFilter.java
- format_ascii_box
- ArkStudioApplication.java
- ClipRefEditor.vue
- SchemaFixes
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
- LibraryView.vue
- Common Rules for Professional UI + Pre-Delivery Checklist
- Quick Reference
- MediaKind
- BM25
- Các bước (làm lần lượt)
- Status
- Api888Accounts
- SettingsController
- org.junit.jupiter.api.Test
- JobDto
- refresh
- WebConfig.java
- BotsdService
- BoyesirCard.vue
- .network
- .approve
- reasoning_contract.py
- FlowCaptchaService
- ScriptImportService.java
- State
- ArchitectureMapTest
- ark.service.veo.VeoClipRunner.Hooks
- Stack Recipes
- ScriptSelectedRunTest
- StatusBadge.vue
- Status
- free-port.cjs
- .run
- Api888ClientTest
- VeoFallbackTest
- ScriptBlockAnalyzer
- syncReferenceOrder
- VeoGaveUp
- Api888Service
- runPicked
- refState
- SettingsService
- Status
- folderName
- limitParams
- .generateImage
- OneRouteException
- ark:studio-tool-backend
- Colour Palettes
- .getPasswordAuthentication
- Status
- .from
- ImageStatus
- ClipRunnerApi888DownloadTest
- PamBoardMaker
- .read
- .notOlder
- .parseRegValue
- checkImageHost
- clipSummary

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 162 edges
2. `Config` - 146 edges
3. `GeneratedFile` - 98 edges
4. `ScriptClip` - 98 edges
5. `ScriptReference` - 93 edges
6. `ScriptRunner` - 88 edges
7. `ScriptService` - 78 edges
8. `vue` - 64 edges
9. `Api888Client` - 60 edges
10. `Json` - 59 edges

## Surprising Connections (you probably didn't know these)
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`)` --references--> `SchemaFixes`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/config/SchemaFixes.java
- `4. Các bước làm` --references--> `FileController`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/controller/FileController.java
- `Bước 2 – Trang tài khoản Muse` --references--> `MuseController`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/controller/MuseController.java
- `Bước 2 – Trang tài khoản Muse` --references--> `SettingsController`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/controller/SettingsController.java

## Import Cycles
- None detected.

## Communities (167 total, 48 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (86): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+78 more)

### Community 1 - "ScriptService"
Cohesion: 0.06
Nodes (6): ScriptProjectController, ScriptProjectDto, ScriptReferenceDto, ScriptRunClipsRequest, ScriptCodes, ScriptService

### Community 2 - "ArkClient"
Cohesion: 0.09
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, Params (+1 more)

### Community 3 - "Api888Client"
Cohesion: 0.08
Nodes (5): Api888Client, Multipart, Api888ImageTasks, ImageJobMemo, Api888ImageTest

### Community 4 - "Api888Exception"
Cohesion: 0.12
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.10
Nodes (15): ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip (+7 more)

### Community 6 - "lombok.Data"
Cohesion: 0.15
Nodes (8): ScriptClipUpdateRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptRedoRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest, SettingsUpdateRequest

### Community 8 - "TasksView.vue"
Cohesion: 0.07
Nodes (18): formatTime(), emit, job, logBox, poll(), pollError, props, useAsync() (+10 more)

### Community 9 - "BotsdClient"
Cohesion: 0.06
Nodes (4): ApiError, BotsdClient, BotsdException, BotsdClientTest

### Community 10 - "PageResponse"
Cohesion: 0.09
Nodes (4): VideoTaskController, ConnectionTestDto, PageResponse, VideoTaskService

### Community 14 - "AssetsView.vue"
Cohesion: 0.10
Nodes (15): refFromAsset(), activeSelection(), assets, createGroup(), groups, jobId, loadAll(), query (+7 more)

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.16
Nodes (6): BoyesirController, GenerationController, JobController, OneRouteController, VeoController, GenerationService

### Community 17 - "FlowVideoService"
Cohesion: 0.17
Nodes (4): FlowImages, FlowVideoService, Request, Result

### Community 18 - "FlowImageRequests"
Cohesion: 0.07
Nodes (6): FlowImageRequests, ImageModel, FlowVideoRequests, ModelCatalogService, FlowVideoRequestsTest, ModelCatalogTest

### Community 19 - "Session"
Cohesion: 0.13
Nodes (4): OtpMailbox, MuseLoginSteps, MusePage, Session

### Community 20 - "ProjectFolderService"
Cohesion: 0.08
Nodes (10): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+2 more)

### Community 21 - "OneRouteCard.vue"
Cohesion: 0.09
Nodes (22): appSettings, form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy, clear(), load() (+14 more)

### Community 22 - "VeoAccountService"
Cohesion: 0.08
Nodes (10): VeoAccountDto, VeoAccountRequest, Type, FREE, PRO, ULTRA, VeoAccountService, VeoCookieStore (+2 more)

### Community 23 - "api"
Cohesion: 0.05
Nodes (39): api, emit, imageUrls, props, push(), refs, remove(), router (+31 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.07
Nodes (30): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+22 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.12
Nodes (4): MuseAccounts, Account, MuseAccountsSafeSaveTest, MuseTempMailPlusTest

### Community 26 - "VeoLoginService"
Cohesion: 0.13
Nodes (5): VeoAccountController, VeoLoginService, AutoFill, Job, VeoLoginServiceTest

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 28 - "Api888ImageHosts"
Cohesion: 0.19
Nodes (4): Api888ImageHosts, Multipart, Api888RelinkDemoteTest, Api888RelinkRotationTest

### Community 29 - "ScriptProject"
Cohesion: 0.11
Nodes (3): ScriptProject, ScriptDtoParts, ScriptRunChecks

### Community 30 - "VeoException"
Cohesion: 0.13
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.12
Nodes (30): autoLogin, { busy, importText, assignProxies, loginAll }, doImport(), doProxies(), proxyOnlyEmpty, proxyText, text, form (+22 more)

### Community 32 - "Api888Pool"
Cohesion: 0.13
Nodes (5): Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.08
Nodes (25): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+17 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 35 - "assertequals"
Cohesion: 0.07
Nodes (4): FolderDeletedFilesTest, FakeConfig, VariantWaitsForBaseTest, FakeConfig

### Community 36 - "BoyesirClient"
Cohesion: 0.09
Nodes (3): BoyesirClient, BoyesirException, BoyesirClientTest

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 38 - "act"
Cohesion: 0.08
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 40 - "RefPicker.vue"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 41 - "vue"
Cohesion: 0.05
Nodes (34): notReady, { status, busy, setupLog, setupRun, accounts, addOne, loginAll, connectAll, openAll, cleanProfiles }, template, ctx, ctx, ctx, ctx, families (+26 more)

### Community 42 - "vue"
Cohesion: 0.06
Nodes (41): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+33 more)

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 46 - ".parse"
Cohesion: 0.27
Nodes (3): MuseProxyRelay, Relay, Spec

### Community 47 - "FlowRpcGate"
Cohesion: 0.13
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "ChristmasSnow.vue"
Cohesion: 0.39
Nodes (7): canvas, draw(), flake(), flakes, onVisibility(), resize(), step()

### Community 49 - "ScriptFileMatcher"
Cohesion: 0.19
Nodes (9): ScriptFileMatchDto, Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn (+1 more)

### Community 50 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "UpdateService"
Cohesion: 0.18
Nodes (4): UpdateService, Release, Status, UpdateServiceTest

### Community 53 - "BoyesirService"
Cohesion: 0.13
Nodes (6): BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest

### Community 54 - "OneRouteService"
Cohesion: 0.10
Nodes (6): OneRouteClient, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteServiceTest

### Community 55 - "VeoAccountPool"
Cohesion: 0.09
Nodes (12): AccountTask, VeoAccountKeeper, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker (+4 more)

### Community 56 - "api.js"
Cohesion: 0.09
Nodes (22): formatSize(), checking, clear(), emit, form, props, save(), saving (+14 more)

### Community 57 - "with"
Cohesion: 0.05
Nodes (35): Totp, TotpTest, arch, runner, jobs, mac, runs-on, steps (+27 more)

### Community 60 - ".path"
Cohesion: 0.20
Nodes (3): Api888ModelSpecs, Model, Api888ImageSizeTest

### Community 62 - "FileLibraryService"
Cohesion: 0.13
Nodes (5): FileController, FileLibraryService, Deleted, ThumbnailService, MoveOverStaleRowTest

### Community 63 - "FlowException"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 65 - "instant"
Cohesion: 0.21
Nodes (3): JobRecord, VeoUpload, VeoUploadRepository

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 67 - "org.springframework.http.ResponseEntity"
Cohesion: 0.20
Nodes (3): AppController, SystemController, UpdateController

### Community 70 - "org.springframework.web.bind.annotation.ResponseStatus"
Cohesion: 0.19
Nodes (4): AssetController, CreateAssetGroupRequest, PushFilesRequest, PushUrlRequest

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 72 - "ScriptClipDto"
Cohesion: 0.08
Nodes (5): ScriptClipDto, RefCheck, Limits, HeroNameFolderImportTest, FakeConfig

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 75 - "ScriptRunner"
Cohesion: 0.06
Nodes (13): ClipErrorPolicy, ClipRunnerBotsd, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ScriptRunner, Api888RefUnreadable, Api888SubmitRejected (+5 more)

### Community 78 - ".fileForAsset"
Cohesion: 0.15
Nodes (7): ProjectLibraryScopeTest, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án

### Community 79 - "ScriptReferenceRepository"
Cohesion: 0.18
Nodes (10): Config, GlobalExceptionHandler, ArkClient, ArkException, Models, SavedOutput, VideoGenerator, ScriptClipRepository (+2 more)

### Community 80 - "ScriptClip"
Cohesion: 0.08
Nodes (7): ScriptClip, Api888DownloadRescue, ClipRunnerApi888, ClipRunnerBoyesir, ScriptClipWarningsTest, Api888DownloadRescueTest, Api888TaskRefTest

### Community 81 - "ScriptReference"
Cohesion: 0.15
Nodes (3): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, PamSeedanceInputsTest

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 85 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 87 - ".parse"
Cohesion: 0.10
Nodes (10): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), MuseMailboxes, Parsed (+2 more)

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 90 - "NoCacheIndexFilter.java"
Cohesion: 0.16
Nodes (5): LocalOriginFilter, NoCacheIndexFilter, ZipExport, Item, LocalOriginFilterTest

### Community 91 - "format_ascii_box"
Cohesion: 0.15
Nodes (9): ansi_ljust(), _char_display_width(), display_width(), format_ascii_box(), add_wrapped(), wrap_text(), hex_to_ansi(), section_header() (+1 more)

### Community 93 - "ClipRefEditor.vue"
Cohesion: 0.15
Nodes (9): byCode, emit, escapeRe(), list, options, picking, props, set() (+1 more)

### Community 94 - "SchemaFixes"
Cohesion: 0.15
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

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
Cohesion: 0.17
Nodes (6): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox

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
Cohesion: 0.10
Nodes (8): MuseAccountPicker, MuseService, Exhausted, NotLoggedIn, QuotaReached, RegionBlocked, Result, SessionExpired

### Community 107 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 108 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 111 - "MediaKind"
Cohesion: 0.16
Nodes (6): GeneratedFileDto, SettingsDto, MediaKind, AUDIO, IMAGE, VIDEO

### Community 114 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 115 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 116 - "Api888Accounts"
Cohesion: 0.11
Nodes (9): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+1 more)

### Community 118 - "org.junit.jupiter.api.Test"
Cohesion: 0.05
Nodes (12): ImageDecode, Decoded, FlowErrorsFriendlyTest, Api888HostTest, Api888PromptLimitTest, ImageDecodeTest, ImageParallelLimitTest, MuseProxyRelayTest (+4 more)

### Community 119 - "JobDto"
Cohesion: 0.13
Nodes (6): JobDto, VideoGenerationRequest, JobContext, JobService, Work, FlowGenerationService

### Community 120 - "refresh"
Cohesion: 0.22
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 122 - "BotsdService"
Cohesion: 0.11
Nodes (3): BotsdService, BotsdModel, Call

### Community 123 - "BoyesirCard.vue"
Cohesion: 0.22
Nodes (9): checkError, checking, clear(), emit, form, props, save(), saving (+1 more)

### Community 124 - ".network"
Cohesion: 0.20
Nodes (6): ImageErrorPolicy, Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 127 - "FlowCaptchaService"
Cohesion: 0.11
Nodes (3): ChromeLauncher, Worker, ChromeKillProfileTest

### Community 128 - "ScriptImportService.java"
Cohesion: 0.12
Nodes (4): VeoAccount, FlowErrors, VeoAccountRepository, ClipRefEdit

### Community 129 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 130 - "ArchitectureMapTest"
Cohesion: 0.32
Nodes (4): ArchitectureMapTest, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 134 - "StatusBadge.vue"
Cohesion: 0.07
Nodes (21): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table (+13 more)

### Community 135 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 137 - ".run"
Cohesion: 0.31
Nodes (4): VeoClipRunner, Hooks, Result, VeoPromptBuilder

### Community 140 - "ScriptBlockAnalyzer"
Cohesion: 0.24
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

### Community 141 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 143 - "Api888Service"
Cohesion: 0.09
Nodes (12): Api888Service, Fallback, HostedUrl, Unreadable, Upload, Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse (+4 more)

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

### Community 150 - ".generateImage"
Cohesion: 0.29
Nodes (4): ImageGenerationRequest, ImageGenerator, Params, ImageModel

### Community 153 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 155 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 158 - "ImageStatus"
Cohesion: 0.22
Nodes (7): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1035 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **48 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `ScriptReferenceRepository` to `ScriptImportService.java`, `ScriptService`, `PageResponse`, `map`, `ScriptBlockAnalyzer`, `ScriptCodes.java`, `lombok.RequiredArgsConstructor`, `Api888Service`, `SettingsService`, `.from`, `.save`, `Api888Pool`, `assertequals`, `FileLibraryService.java`, `AssetLibraryService`, `AssetApi`, `BoyesirService`, `OneRouteService`, `DesktopShell`, `FileLibraryService`, `ScriptImageRunner`, `ScriptRunner`, `.status`, `VeoSettings`, `.setup`, `DesktopShell.java`, `Api888Accounts`, `JobDto`, `BotsdService`?**
  _High betweenness centrality (0.053) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.018867924528301886 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `ScriptImportService.java`, `ScriptService`, `ScriptSelectedRunTest`, `.readSegments`, `GeneratedFile`, `.run`, `map`, `ScriptCodes.java`, `ScriptBlockAnalyzer`, `VeoFallbackTest`, `.dispatch`, `Status`, `ProjectFolderService`, `assertequals`, `AssetLibraryService`, `VeoAccountPool`, `instant`, `ScriptImageRunner`, `ScriptClipDto`, `ScriptRunner`, `.fileForAsset`, `ScriptReferenceRepository`, `ScriptClip`, `ScriptReference`, `ThumbnailService.java`, `DesktopShell.java`, `org.junit.jupiter.api.Test`, `.approve`?**
  _High betweenness centrality (0.041) - this node is a cross-community bridge._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.06484268125854993 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `ScriptImportService.java`, `ScriptService`, `ScriptSelectedRunTest`, `GeneratedFile`, `.run`, `map`, `ScriptBlockAnalyzer`, `Api888Service`, `.dispatch`, `lombok.RequiredArgsConstructor`, `Api888Pool`, `assertequals`, `FileLibraryService.java`, `AssetLibraryService`, `BoyesirService`, `OneRouteService`, `VeoAccountPool`, `FileLibraryService`, `ScriptImageRunner`, `ScriptClipDto`, `.fileForAsset`, `ScriptReferenceRepository`, `ScriptClip`, `SchemaFixes`, `Studio Tool 2.0`, `.setup`, `Các bước (làm lần lượt)`, `BotsdService`, `FlowCaptchaService`?**
  _High betweenness centrality (0.034) - this node is a cross-community bridge._