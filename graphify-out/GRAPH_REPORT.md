# Graph Report - Studio_tool  (2026-12-31)

## Corpus Check
- 400 files · ~295,192 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4917 nodes · 15714 edges · 188 communities (128 shown, 60 thin omitted)
- Extraction: 88% EXTRACTED · 12% INFERRED · 0% AMBIGUOUS · INFERRED: 1958 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `26def1cd`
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
- list
- .dispatch
- ImageDecode.java
- lombok.RequiredArgsConstructor
- MuseService
- AssetLibraryService
- FlowVideoRequests
- Session
- ProjectFolderService
- BoyesirVideoForm.vue
- VeoAccount
- api.js
- VeoRunConfig.vue
- MuseAccounts
- VippromptCatalog
- design_system.py
- Api888ImageHosts
- ScriptProject
- VeoException
- useMuse.js
- LoginGate.vue
- VeoAccountsPanel.vue
- core.py
- BotsdService
- Upscale4kService
- useApi888Accounts.js
- act
- .parse
- Api888Accounts
- vue
- vue
- org.springframework.http.ResponseEntity
- RefFolderImport.vue
- lombok.extern.slf4j.Slf4j
- .parse
- FlowRpcGate
- MuseRotation
- ScriptFileMatcher
- qc-clips.py
- UpdateService
- AssetLibraryService
- BoyesirService
- OneRouteService
- rtxvsr_lite.py
- App.vue
- with
- TosClient
- DesktopShell
- ModelCatalogService
- VippromptService
- FileLibraryService
- FlowErrors
- MuseProfiles
- instant
- validate_data.py
- .makeImage
- SchemaFixes
- VeoLoginService
- UpscaleEngine
- .generate
- BotsdClient
- useApi888Models.js
- DesktopLauncher
- ScriptClip
- ScriptImageRunner
- SettingsController
- Status
- Api888DownloadRescue
- .outputDir
- preview.py
- org.springframework.web.bind.annotation.PostMapping
- BM25
- .path
- No Slop UI
- UpscaleInstaller
- VeoAccountKeeper
- UI/UX Pro Max - Design Intelligence
- jakarta.servlet.http.HttpServletRequest
- BackgroundMusic.vue
- Config
- MusicController
- LicenseClient
- Studio Tool 2.0
- Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án
- ProjectFolderDialog.vue
- draftSpec
- ChristmasSnow.vue
- VeoCaptchaPanel.vue
- LikemmoClient
- ArkClient
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- .status
- UpscaleSettings
- Common Rules for Professional UI + Pre-Delivery Checklist
- ScriptProjectDto
- Quick Reference
- TempMailPlusInbox
- .parse
- Các bước (làm lần lượt)
- Status
- ChromeCdp
- .approve
- VippromptCard.vue
- .install
- refresh
- WebConfig.java
- .get
- FlowClient
- PamBoardMaker
- Kind
- reasoning_contract.py
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- Status
- State
- .network
- Api888Outage
- Stack Recipes
- .read
- .handleError
- LibraryView.vue
- free-port.cjs
- MuseAccountsTable.vue
- .getPasswordAuthentication
- ark.service.veo.VeoClipRunner.Hooks
- ScriptBlockAnalyzer
- syncReferenceOrder
- VeoGaveUp
- Api888Service
- runPicked
- refState
- ArchitectureMapTest
- ScriptClipDto
- folderName
- limitParams
- ReleasePageReader
- VeoAccountPool
- ark:studio-tool-backend
- Colour Palettes
- FlowCaptchaService
- org.junit.jupiter.api.Test
- Status
- checkImageHost
- UpdateRateLimitTest
- com.sun.net.httpserver.HttpExchange
- clipSummary
- VeoFallbackTest
- Totp
- GeneratedFile
- TempMailInbox
- LicenseService
- .call
- .isPipelineStep
- LikemmoInbox
- .parseRelease
- ArkStudioApplication.java
- .fileForAsset
- .picksGoogleCookiesOnlyWhenLoggedIn
- Api888Card.vue
- BoyesirCard.vue
- Engine
- _query_wants_dark
- VippromptException
- .update
- ScriptDtoParts
- FlowGenerationService
- LicenseGateFilter
- .notOlder
- .parseRegValue
- State
- ZipExport
- Status

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 170 edges
2. `Config` - 163 edges
3. `ScriptClip` - 108 edges
4. `GeneratedFile` - 103 edges
5. `ScriptReference` - 94 edges
6. `ScriptRunner` - 92 edges
7. `ScriptService` - 86 edges
8. `vue` - 75 edges
9. `MuseService` - 68 edges
10. `Json` - 64 edges

## Surprising Connections (you probably didn't know these)
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `4. Các bước làm` --references--> `ScriptService`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/service/ScriptService.java
- `3. Bản đồ code (Codebase Map)` --references--> `ScriptImportService`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/ScriptImportService.java
- `PAM Seedance: ảnh tạo theo đợt (18/12/2026)` --references--> `ScriptImportService`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/ScriptImportService.java

## Import Cycles
- None detected.

## Communities (188 total, 60 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (92): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+84 more)

### Community 2 - ".buildBody"
Cohesion: 0.10
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, Params (+1 more)

### Community 3 - "Api888Client"
Cohesion: 0.10
Nodes (3): Api888Client, Multipart, Api888ClientTest

### Community 4 - "Api888Exception"
Cohesion: 0.08
Nodes (7): Api888Exception, ClipRunnerApi888, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888PromptLimitTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.10
Nodes (15): ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip (+7 more)

### Community 6 - "lombok.Data"
Cohesion: 0.14
Nodes (10): CreateAssetGroupRequest, ImageGenerationRequest, PushFilesRequest, PushUrlRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptReferencePromptRequest (+2 more)

### Community 7 - "Upscale4kBar.vue"
Cohesion: 0.05
Nodes (44): byCode, emit, escapeRe(), list, options, picking, props, set() (+36 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.03
Nodes (59): formatSize(), formatTime(), emit, imageUrls, props, push(), refs, remove() (+51 more)

### Community 9 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 10 - "JobDto"
Cohesion: 0.09
Nodes (9): AssetController, JobController, JobDto, GenerationService, JobContext, JobService, Work, VideoTaskService (+1 more)

### Community 12 - "list"
Cohesion: 0.06
Nodes (3): VeoAccountRequest, VeoAccountRepository, VeoAccountServiceTest

### Community 13 - ".dispatch"
Cohesion: 0.12
Nodes (8): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, VariantWaitsForBaseTest

### Community 14 - "ImageDecode.java"
Cohesion: 0.09
Nodes (5): FlowImages, ImageDecode, Decoded, ImageDecodeTest, ImageParallelLimitTest

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.19
Nodes (4): BoyesirController, GenerationController, OneRouteController, VideoTaskController

### Community 16 - "MuseService"
Cohesion: 0.13
Nodes (5): MuseService, Exhausted, QuotaReached, RegionBlocked, SessionExpired

### Community 19 - "Session"
Cohesion: 0.09
Nodes (7): OtpMailbox, MuseAccountPicker, MuseLoginSteps, MusePage, NotLoggedIn, Result, Session

### Community 20 - "ProjectFolderService"
Cohesion: 0.07
Nodes (12): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+4 more)

### Community 21 - "BoyesirVideoForm.vue"
Cohesion: 0.05
Nodes (37): emit, error, families, family, form, keySet, loadingModels, model (+29 more)

### Community 22 - "VeoAccount"
Cohesion: 0.11
Nodes (7): Type, FREE, PRO, ULTRA, FlowSessionService, VeoAccountService, VeoCookieStore

### Community 23 - "api.js"
Cohesion: 0.04
Nodes (56): api, fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full (+48 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.13
Nodes (17): veo, accountOptions, effectiveThreads, { list: IMAGE_MODELS }, model, perAccount, props, usableCount (+9 more)

### Community 26 - "VippromptCatalog"
Cohesion: 0.14
Nodes (4): VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (31): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+23 more)

### Community 28 - "Api888ImageHosts"
Cohesion: 0.14
Nodes (4): Api888ImageHosts, Multipart, Api888RelinkDemoteTest, Api888RelinkRotationTest

### Community 30 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.09
Nodes (37): autoLogin, { busy, importText, assignProxies, loginAll }, doImport(), doProxies(), proxyOnlyEmpty, proxyText, text, notReady (+29 more)

### Community 32 - "LoginGate.vue"
Cohesion: 0.09
Nodes (26): COLORS, pieces, canvas, COLORS, drawPetal(), frame(), onVisibility(), petals (+18 more)

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.07
Nodes (27): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+19 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 38 - "act"
Cohesion: 0.08
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 39 - ".parse"
Cohesion: 0.18
Nodes (4): MuseMailboxes, Parsed, MuseHotmailTest, MuseTempMailPlusTest

### Community 40 - "Api888Accounts"
Cohesion: 0.07
Nodes (14): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+6 more)

### Community 41 - "vue"
Cohesion: 0.06
Nodes (34): ctx, ctx, ctx, ctx, families, { models, family, load }, shown, ctx (+26 more)

### Community 42 - "vue"
Cohesion: 0.07
Nodes (34): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+26 more)

### Community 43 - "org.springframework.http.ResponseEntity"
Cohesion: 0.08
Nodes (3): AppController, UpdateController, ApiError

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 46 - ".parse"
Cohesion: 0.27
Nodes (3): MuseProxyRelay, Relay, Spec

### Community 47 - "FlowRpcGate"
Cohesion: 0.15
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 49 - "ScriptFileMatcher"
Cohesion: 0.18
Nodes (9): ScriptFileMatchDto, Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn (+1 more)

### Community 50 - "qc-clips.py"
Cohesion: 0.23
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 53 - "BoyesirService"
Cohesion: 0.05
Nodes (10): SafeFiles, BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded (+2 more)

### Community 54 - "OneRouteService"
Cohesion: 0.06
Nodes (10): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteImageResumeTest (+2 more)

### Community 55 - "rtxvsr_lite.py"
Cohesion: 0.08
Nodes (11): ck(), CudaFrame, DLDataType, DLDevice, DLManagedTensor, DLTensor, download(), main() (+3 more)

### Community 56 - "App.vue"
Cohesion: 0.10
Nodes (24): BULBS, groups, lights, route, settings, ui, xmas, announce() (+16 more)

### Community 57 - "with"
Cohesion: 0.06
Nodes (31): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+23 more)

### Community 60 - "ModelCatalogService"
Cohesion: 0.14
Nodes (3): ImageModel, ModelCatalogService, ModelCatalogTest

### Community 61 - "VippromptService"
Cohesion: 0.10
Nodes (6): VippromptController, VippromptClient, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 62 - "FileLibraryService"
Cohesion: 0.10
Nodes (6): FileController, GeneratedFileDto, PageResponse, FileLibraryService, Deleted, ThumbnailService

### Community 63 - "FlowErrors"
Cohesion: 0.14
Nodes (7): Explanation, Friendly, FlowException, VeoClipRunner, Hooks, Result, FlowClientTest

### Community 64 - "MuseProfiles"
Cohesion: 0.11
Nodes (3): MuseProfiles, MuseAccountsSafeSaveTest, MuseProfilesTest

### Community 65 - "instant"
Cohesion: 0.09
Nodes (7): ClipUpscaleDto, ClipUpscale, JobRecord, ScriptReference, VeoAccount, VeoUpload, ClipRefEdit

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 68 - "SchemaFixes"
Cohesion: 0.15
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 69 - "VeoLoginService"
Cohesion: 0.12
Nodes (5): VeoAccountController, VeoAccountDto, VeoLoginService, AutoFill, Job

### Community 70 - "UpscaleEngine"
Cohesion: 0.21
Nodes (3): UpscaleEngine, Cancelled, Probe

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 72 - "BotsdClient"
Cohesion: 0.09
Nodes (3): BotsdClient, BotsdException, Call

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 75 - "ScriptClip"
Cohesion: 0.05
Nodes (18): ScriptClip, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ClipRunnerVipprompt, ScriptRunner (+10 more)

### Community 78 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, FAILED, QUEUED, RUNNING

### Community 80 - "Api888DownloadRescue"
Cohesion: 0.17
Nodes (3): Api888DownloadRescue, Api888DownloadRescueTest, Api888TaskRefTest

### Community 81 - ".outputDir"
Cohesion: 0.18
Nodes (6): FakeConfig, FakeConfig, MoveOverStaleRowTest, FakeConfig, FakeConfig, FakeConfig

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (20): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+12 more)

### Community 83 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.07
Nodes (6): LicenseController, SystemController, UpscaleController, VeoController, VeoFlowController, FlowCaptchaService

### Community 85 - ".path"
Cohesion: 0.19
Nodes (3): Api888ModelSpecs, Model, Api888ImageSizeTest

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 88 - "VeoAccountKeeper"
Cohesion: 0.17
Nodes (3): VeoAccountKeeper, FlowSessionServiceTest, VeoAccountKeeperCreditsTest

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 90 - "jakarta.servlet.http.HttpServletRequest"
Cohesion: 0.17
Nodes (4): ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter, LocalOriginFilterTest

### Community 91 - "BackgroundMusic.vue"
Cohesion: 0.22
Nodes (13): load(), name, on, picker, play(), playing, setVolume(), toggle() (+5 more)

### Community 92 - "Config"
Cohesion: 0.13
Nodes (9): Config, GlobalExceptionHandler, ArkException, ImageGenerator, Json, Models, SavedOutput, VideoGenerator (+1 more)

### Community 95 - "Studio Tool 2.0"
Cohesion: 0.13
Nodes (14): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+6 more)

### Community 96 - "Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án"
Cohesion: 0.15
Nodes (11): A. Thư viện ảnh riêng cho từng dự án, B0. Bảng so sánh (theo tài liệu từng API), B1. Cấu hình chạy: hiện / ẩn theo nguồn, B2. Tab Ảnh tham chiếu: hiện / ẩn theo nguồn, B3. Danh sách clip / chạy clip, B4. Video / âm thanh tham chiếu, B5. Trang Cài đặt, B. Tính năng theo từng nguồn video (+3 more)

### Community 97 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 98 - "draftSpec"
Cohesion: 0.13
Nodes (16): botsdModelName(), computeRowWarnings(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), fitOfCached() (+8 more)

### Community 99 - "ChristmasSnow.vue"
Cohesion: 0.39
Nodes (7): canvas, draw(), flake(), flakes, onVisibility(), resize(), step()

### Community 100 - "VeoCaptchaPanel.vue"
Cohesion: 0.20
Nodes (13): browsers, busy, close(), fieldError, form, hide(), loadStatus(), props (+5 more)

### Community 101 - "LikemmoClient"
Cohesion: 0.27
Nodes (5): LikemmoClient, Mail, MailAccount, Pending, Result

### Community 102 - "ArkClient"
Cohesion: 0.17
Nodes (3): ArkClient, Params, ImageModel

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

### Community 109 - "ScriptProjectDto"
Cohesion: 0.06
Nodes (8): ScriptProjectDto, ScriptRunClipsRequest, ScriptClipRepository, ScriptCodes, ScriptService, CachedDto, ScriptSelectedRunTest, How this project applies the rules

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 114 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 115 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 118 - "VippromptCard.vue"
Cohesion: 0.10
Nodes (20): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+12 more)

### Community 120 - "refresh"
Cohesion: 0.22
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 122 - ".get"
Cohesion: 0.12
Nodes (3): SettingsDto, SettingsUpdateRequest, SettingsService

### Community 123 - "FlowClient"
Cohesion: 0.10
Nodes (7): FlowClient, Credits, RpcFrame, FlowSession, FlowVideoService, Request, Result

### Community 125 - "Kind"
Cohesion: 0.17
Nodes (12): Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT, DAILY_QUOTA, FORBIDDEN (+4 more)

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 127 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 128 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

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

### Community 135 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 137 - "MuseAccountsTable.vue"
Cohesion: 0.15
Nodes (8): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table

### Community 140 - "ScriptBlockAnalyzer"
Cohesion: 0.29
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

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

### Community 146 - "ArchitectureMapTest"
Cohesion: 0.20
Nodes (7): 1. Kiến trúc, 3. Bản đồ code (Codebase Map), Kiến trúc Studio Tool, ArchitectureMapTest, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 147 - "ScriptClipDto"
Cohesion: 0.10
Nodes (4): ScriptClipDto, ScriptClipUpdateRequest, RefCheck, Limits

### Community 148 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 149 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

### Community 151 - "VeoAccountPool"
Cohesion: 0.13
Nodes (9): AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker, VeoSettings (+1 more)

### Community 153 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 154 - "FlowCaptchaService"
Cohesion: 0.08
Nodes (4): AppChromeCleaner, ChromeLauncher, Worker, ChromeKillProfileTest

### Community 155 - "org.junit.jupiter.api.Test"
Cohesion: 0.06
Nodes (8): FlowErrorsFriendlyTest, Api888HostTest, Api888ImageHostsTest, MuseProxyRelayTest, MuseServiceTest, ProjectFolderNamesTest, ScriptHelpersTest, VideoNameTest

### Community 156 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 159 - "com.sun.net.httpserver.HttpExchange"
Cohesion: 0.12
Nodes (3): Api888ImageTest, BotsdClientTest, ClipRunnerApi888DownloadTest

### Community 161 - "VeoFallbackTest"
Cohesion: 0.14
Nodes (3): VeoModels, VeoModel, VeoFallbackTest

### Community 163 - "GeneratedFile"
Cohesion: 0.08
Nodes (12): ScriptProjectUpdateRequest, ScriptRedoRequest, GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, ClipUpscaleRepository (+4 more)

### Community 167 - ".isPipelineStep"
Cohesion: 0.20
Nodes (5): 2. Luồng dữ liệu (kịch bản hàng loạt), 888API: nhiều tài khoản, chia luồng (23/12/2026), Muse: đăng nhập bằng mã email (23/12/2026), PAM Seedance: ảnh tạo theo đợt (18/12/2026), PamSeedanceInputsTest

### Community 171 - ".fileForAsset"
Cohesion: 0.15
Nodes (7): ProjectLibraryScopeTest, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án

### Community 173 - "Api888Card.vue"
Cohesion: 0.22
Nodes (8): checking, clear(), emit, form, props, save(), saving, status

### Community 174 - "BoyesirCard.vue"
Cohesion: 0.22
Nodes (9): checkError, checking, clear(), emit, form, props, save(), saving (+1 more)

### Community 176 - "Engine"
Cohesion: 0.20
Nodes (6): Engine, FAST, QUALITY, RTX, SEEDVR2, UpscaleEngineTest

### Community 177 - "_query_wants_dark"
Cohesion: 0.20
Nodes (6): _is_negated_dark(), _query_wants_dark(), _resolve_color_mode(), _strip_negated_dark(), _style_is_dark_primary(), _style_suits_light_mode()

### Community 185 - "State"
Cohesion: 0.40
Nodes (5): State, NEED_CHANGE, NEED_LOGIN, OFFLINE_OK, OK

### Community 187 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

## Knowledge Gaps
- **84 isolated node(s):** `CANCELLED`, `FAILED`, `RUNNING`, `SUCCEEDED`, `AUTHENTICATION` (+79 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1183 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **60 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `Config` to `JobDto`, `standardcharsets`, `ScriptBlockAnalyzer`, `list`, `Api888Service`, `MuseService`, `AssetLibraryService`, `lombok.RequiredArgsConstructor`, `VeoAccountPool`, `BotsdService`, `GeneratedFile`, `Upscale4kService`, `.call`, `Api888Accounts`, `lombok.extern.slf4j.Slf4j`, `MuseRotation`, `BoyesirService`, `OneRouteService`, `FlowGenerationService`, `DesktopShell`, `VippromptService`, `FileLibraryService`, `instant`, `BotsdClient`, `ScriptClip`, `ScriptImageRunner`, `.outputDir`, `.status`, `UpscaleSettings`, `ScriptProjectDto`, `.get`?**
  _High betweenness centrality (0.048) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `CANCELLED`, `FAILED`, `RUNNING` to the rest of the system?**
  _84 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.017857142857142856 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `ScriptService`, `Api888Exception`, `.readSegments`, `.handleError`, `list`, `ScriptBlockAnalyzer`, `ImageDecode.java`, `.dispatch`, `ScriptClipDto`, `ProjectFolderService`, `VeoAccountPool`, `Status`, `VeoFallbackTest`, `GeneratedFile`, `.fileForAsset`, `lombok.extern.slf4j.Slf4j`, `.update`, `AssetLibraryService`, `FlowErrors`, `instant`, `ScriptClip`, `ScriptImageRunner`, `Api888DownloadRescue`, `VeoAccountKeeper`, `Config`, `ScriptProjectDto`, `.approve`?**
  _High betweenness centrality (0.031) - this node is a cross-community bridge._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.08506493506493507 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptClip` to `ScriptService`, `Api888Outage`, `Api888Exception`, `.handleError`, `ScriptBlockAnalyzer`, `.dispatch`, `Api888Service`, `MuseService`, `AssetLibraryService`, `lombok.RequiredArgsConstructor`, `ScriptClipDto`, `ProjectFolderService`, `FlowCaptchaService`, `GeneratedFile`, `BotsdService`, `Api888Accounts`, `.fileForAsset`, `lombok.extern.slf4j.Slf4j`, `BoyesirService`, `OneRouteService`, `VippromptService`, `FileLibraryService`, `FlowErrors`, `SchemaFixes`, `ScriptImageRunner`, `Api888DownloadRescue`, `.outputDir`, `VeoAccountKeeper`, `Config`, `Studio Tool 2.0`, `ScriptProjectDto`, `Các bước (làm lần lượt)`?**
  _High betweenness centrality (0.024) - this node is a cross-community bridge._