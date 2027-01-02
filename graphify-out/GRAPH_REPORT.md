# Graph Report - Studio_Tool_BaoMat  (2027-01-02)

## Corpus Check
- 426 files · ~307,414 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 14 file(s) not represented in the graph (top: (none) 7, .properties 3, .bat 3)

## Summary
- 5399 nodes · 17942 edges · 188 communities (131 shown, 57 thin omitted)
- Extraction: 83% EXTRACTED · 17% INFERRED · 0% AMBIGUOUS · INFERRED: 2985 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `ade41080`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- path
- map
- ScriptView.vue
- ScriptReference
- ScriptClip
- Config
- ScriptService
- ScriptProject
- AssetsView.vue
- BoyesirService
- ProjectFolderService
- .str
- ScriptImportService
- VeoAccountService
- FlowImageRequests
- org.junit.jupiter.api.Test
- list
- core.py
- MuseService
- design_system.py
- GeneratedFile
- ScriptRunner
- useMuse.js
- useUpscale4k.js
- AssetLibraryService
- LicenseService
- .write
- validate_data.py
- MuseAccounts
- RequestGateTest.java
- WorkGate
- .status
- ScriptProjectDto
- .generate
- lombok.RequiredArgsConstructor
- Upscale4kService
- org.springframework.web.bind.annotation.GetMapping
- QueueStopTest
- FileLibraryService
- Api888Client
- VeoAccountPool
- api.js
- JobDto
- preview.py
- VideoView.vue
- VippromptService
- LikemmoClient
- org.springframework.transaction.annotation.Transactional
- FlowVideoService
- .generateVideo
- App.vue
- vue
- No Slop UI
- JobContext
- .get
- Api888Accounts
- org.springframework.web.bind.annotation.PostMapping
- rtxvsr_lite.py
- Api888Pool
- FlowException
- VeoAccountsPanel.vue
- MuseProfiles
- LoginGate.vue
- useVeo.js
- act
- FlowCaptchaService
- VeoAccount
- steps
- steps
- OneRouteService
- VippromptCatalog
- Api888ImageHosts
- UpscaleInstaller
- package.json
- TempMailPlusInbox
- RefFolderImport.vue
- VeoException
- FlowSession
- LicenseClient
- UpscaleSettings
- FlowRpcGate
- BoyesirVideoForm.vue
- Api888Exception
- useApi888Accounts.js
- Account
- lombok.Data
- ApiError
- UpscaleEngine
- .makeImage
- VippromptCard.vue
- DesktopLauncher
- UpdateService
- RefPicker.vue
- org.springframework.http.ResponseEntity
- VeoCaptchaPanel.vue
- FakeLicenseServer
- useApi888Models.js
- DesktopShell
- VeoUpload
- ChromeLauncher
- UI/UX Pro Max - Design Intelligence
- ScriptFileMatcher
- .dispatch
- TosClient
- OneRouteClient
- .save
- SchemaFixes
- AccessGuardTest
- VeoLoginService
- OneRouteCard.vue
- qc-clips.py
- .login
- VeoSettings
- BotsdClient
- Các bước (làm lần lượt)
- computeRowWarnings
- BM25
- Studio Tool 2.0
- Common Rules for Professional UI + Pre-Delivery Checklist
- Quick Reference
- shots.js
- BackgroundMusic.vue
- LibraryView.vue
- Api888Outage
- B. Tính năng theo từng nguồn video
- ProjectFolderDialog.vue
- Parser
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- MusicController
- VeoFallbackTest
- Api888ClientTest
- BotsdService
- .run
- ArchitectureMapTest
- search.py
- ScriptDtoParts
- OneRouteException
- Api888DownloadRescue
- refresh
- UpdateRateLimitTest
- ClipRunnerApi888DownloadTest
- .read
- ReleasePageReader
- .imageLimit
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- ChristmasSnow.vue
- ArkStudioApplication.java
- BotsdException
- VippromptException
- Totp
- Stack Recipes
- Status
- State
- DatabaseUrlTest
- Api888ImageTest
- free-port.cjs
- .notOlder
- .parseRegValue
- Status
- Status
- ark.service.veo.VeoClipRunner.Hooks
- BotsdClientTest
- Colour Palettes
- VeoGaveUp
- .picksGoogleCookiesOnlyWhenLoggedIn
- syncReferenceOrder
- runPicked
- refState
- folderName
- limitParams
- aiWriteAll
- clipSummary
- ark:studio-tool-backend

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 207 edges
2. `Config` - 169 edges
3. `ScriptClip` - 148 edges
4. `GeneratedFile` - 120 edges
5. `ScriptReference` - 116 edges
6. `ScriptRunner` - 108 edges
7. `ScriptService` - 94 edges
8. `vue` - 76 edges
9. `MuseService` - 69 edges
10. `Json` - 66 edges

## Surprising Connections (you probably didn't know these)
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `888API: nhiều tài khoản, chia luồng (23/12/2026)` --references--> `Api888Pool`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/api888/Api888Pool.java
- `Sổ lỗi đã sửa` --references--> `LocalOriginFilter`  [INFERRED]
  docs/SO-LOI.md → backend/src/main/java/ark/config/LocalOriginFilter.java
- `3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`)` --references--> `SchemaFixes`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/config/SchemaFixes.java

## Import Cycles
- None detected.

## Communities (188 total, 57 thin omitted)

### Community 0 - "path"
Cohesion: 0.06
Nodes (3): MoveOverStaleRowTest, FakeConfig, ScriptFixtures

### Community 2 - "ScriptView.vue"
Cohesion: 0.02
Nodes (94): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+86 more)

### Community 3 - "ScriptReference"
Cohesion: 0.06
Nodes (10): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ImageErrorPolicy, PamBoardMaker, ReferenceFiles, ScriptImageRunner, ImageJobMemo, PamSeedanceInputsTest (+2 more)

### Community 4 - "ScriptClip"
Cohesion: 0.07
Nodes (6): ScriptClip, ClipRunnerApi888, VeoPromptBuilder, ScriptClipWarningsTest, Api888TaskRefTest, Bước 7 – Hàng đợi + nhiều tài khoản, nối vào Kịch bản hàng loạt ✅ (03/12/2026)

### Community 5 - "Config"
Cohesion: 0.15
Nodes (13): Config, ScriptProjectUpdateRequest, GlobalExceptionHandler, ArkClient, ArkException, ImageGenerator, Models, SavedOutput (+5 more)

### Community 6 - "ScriptService"
Cohesion: 0.05
Nodes (16): ScriptProjectController, ScriptClipDto, ScriptClipUpdateRequest, ScriptGenerateRefsRequest, ScriptReferenceDto, OpenResult, ScriptService, Limits (+8 more)

### Community 7 - "ScriptProject"
Cohesion: 0.07
Nodes (4): ScriptProject, TextModel, ScriptRunChecks, CachedDto

### Community 8 - "AssetsView.vue"
Cohesion: 0.04
Nodes (46): formatTime(), emit, job, logBox, poll(), pollError, props, confirm() (+38 more)

### Community 9 - "BoyesirService"
Cohesion: 0.06
Nodes (9): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest (+1 more)

### Community 10 - "ProjectFolderService"
Cohesion: 0.06
Nodes (17): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, ScanReport, Selection, SubFolder, SyncResult (+9 more)

### Community 11 - ".str"
Cohesion: 0.07
Nodes (8): Api888ModelSpecs, Api888Service, Fallback, HostedUrl, Model, Unreadable, Upload, ReferencesJson

### Community 12 - "ScriptImportService"
Cohesion: 0.09
Nodes (13): ScriptImportResult, ScriptExcelReaders, ScriptImportService, ParsedClip, ParsedRef, Source, ScriptPromptBuilder, HeroNameFolderImportTest (+5 more)

### Community 13 - "VeoAccountService"
Cohesion: 0.08
Nodes (12): VeoAccountDto, VeoAccountRequest, Type, FREE, PRO, ULTRA, VeoAccountRepository, FlowSessionService (+4 more)

### Community 14 - "FlowImageRequests"
Cohesion: 0.07
Nodes (6): FlowImageRequests, ImageModel, FlowVideoRequests, ModelCatalogService, FlowVideoRequestsTest, ModelCatalogTest

### Community 15 - "org.junit.jupiter.api.Test"
Cohesion: 0.05
Nodes (14): Network, MAYBE_SENT, NONE, NOT_SENT, FlowErrorsFriendlyTest, Api888HostTest, Api888ImageSizeTest, Api888PromptLimitTest (+6 more)

### Community 17 - "core.py"
Cohesion: 0.06
Nodes (31): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _legacy_successor_guidance() (+23 more)

### Community 18 - "MuseService"
Cohesion: 0.10
Nodes (3): MuseAccountPicker, MuseService, ChromeCdp

### Community 19 - "design_system.py"
Cohesion: 0.05
Nodes (29): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+21 more)

### Community 20 - "GeneratedFile"
Cohesion: 0.10
Nodes (6): GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, GeneratedFileRepository

### Community 21 - "ScriptRunner"
Cohesion: 0.05
Nodes (13): ClipErrorPolicy, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ClipRunnerVipprompt, ScriptRunner (+5 more)

### Community 22 - "useMuse.js"
Cohesion: 0.06
Nodes (48): newestFirst, page, pageSize, removeSelected(), rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll } (+40 more)

### Community 23 - "useUpscale4k.js"
Cohesion: 0.05
Nodes (47): byCode, emit, escapeRe(), list, options, picking, props, set() (+39 more)

### Community 24 - "AssetLibraryService"
Cohesion: 0.08
Nodes (4): AssetApi, OpenApiClient, AssetLibraryService, ProjectLibraryScopeTest

### Community 25 - "LicenseService"
Cohesion: 0.07
Nodes (12): AccessGuard, Cause, LOGGED_OUT, OFFLINE, REVOKED, Countdown, NetworkProbe, SocketNetworkProbe (+4 more)

### Community 26 - ".write"
Cohesion: 0.08
Nodes (10): MuseLoginSteps, MusePage, NotLoggedIn, QuotaReached, RegionBlocked, Result, SessionExpired, Session (+2 more)

### Community 27 - "validate_data.py"
Cohesion: 0.08
Nodes (41): _object_without_duplicates(), parse_decision_rules(), _validate_action(), _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract() (+33 more)

### Community 28 - "MuseAccounts"
Cohesion: 0.09
Nodes (4): MuseAccounts, MuseAccountsSafeSaveTest, MuseTempMailPlusTest, MuseAccountsTest

### Community 29 - "RequestGateTest.java"
Cohesion: 0.08
Nodes (8): LicenseGateFilter, ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter, RequestPaths, WebConfig, LocalOriginFilterTest, App

### Community 30 - "WorkGate"
Cohesion: 0.07
Nodes (12): Mất quyền / mất mạng (02/01/2027), AppExit, AppStopper, BackgroundWork, WorkGate, Mode, CLOSED, DRAINING (+4 more)

### Community 31 - ".status"
Cohesion: 0.07
Nodes (4): MuseController, MuseProxyRelay, Relay, Spec

### Community 32 - "ScriptProjectDto"
Cohesion: 0.09
Nodes (6): ScriptProjectDto, ScriptRedoRequest, ScriptRunClipsRequest, ScriptCodes, ScriptSelectedRunTest, FakeConfig

### Community 33 - ".generate"
Cohesion: 0.06
Nodes (15): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _is_negated_dark(), _light_mode_search_query(), _pattern_is_landing(), _query_wants_dark() (+7 more)

### Community 34 - "lombok.RequiredArgsConstructor"
Cohesion: 0.16
Nodes (5): BoyesirController, GenerationController, OneRouteController, VideoTaskController, VippromptController

### Community 35 - "Upscale4kService"
Cohesion: 0.08
Nodes (10): 3. Bản đồ code (Codebase Map), ClipUpscaleDto, ClipUpscale, Status, DONE, FAILED, QUEUED, RUNNING (+2 more)

### Community 37 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.06
Nodes (6): SettingsController, VeoController, ConnectionTestDto, SettingsDto, SettingsUpdateRequest, Probe

### Community 38 - "QueueStopTest"
Cohesion: 0.10
Nodes (3): QueueStopTest, BytePlusSubmitTest, FakeArkServer

### Community 39 - "FileLibraryService"
Cohesion: 0.10
Nodes (6): FileController, GeneratedFileDto, PageResponse, FileLibraryService, Deleted, ThumbnailService

### Community 40 - "Api888Client"
Cohesion: 0.10
Nodes (5): Api888Client, Multipart, Api888ImageTasks, Api888SubmitRejected, Api888Uncertain

### Community 41 - "VeoAccountPool"
Cohesion: 0.10
Nodes (11): AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker, Scope (+3 more)

### Community 42 - "api.js"
Cohesion: 0.07
Nodes (34): api, formatSize(), checking, clear(), emit, form, props, save() (+26 more)

### Community 43 - "JobDto"
Cohesion: 0.11
Nodes (10): JobController, ImageGenerationRequest, JobDto, JobRecord, Params, GenerationService, JobService, Work (+2 more)

### Community 44 - "preview.py"
Cohesion: 0.08
Nodes (22): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+14 more)

### Community 45 - "VideoView.vue"
Cohesion: 0.06
Nodes (33): emit, imageUrls, props, push(), refs, remove(), router, toggle() (+25 more)

### Community 46 - "VippromptService"
Cohesion: 0.12
Nodes (5): VippromptClient, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 47 - "LikemmoClient"
Cohesion: 0.11
Nodes (9): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox, MuseMailboxes, Parsed (+1 more)

### Community 48 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.07
Nodes (11): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, Backend (Spring Boot 3 + Java 17) (+3 more)

### Community 49 - "FlowVideoService"
Cohesion: 0.11
Nodes (6): FlowImages, SendScope, FlowGenerationService, FlowVideoService, Request, Result

### Community 50 - ".generateVideo"
Cohesion: 0.10
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, Params (+1 more)

### Community 51 - "App.vue"
Cohesion: 0.07
Nodes (29): BULBS, groups, lights, route, settings, ui, xmas, clock (+21 more)

### Community 52 - "vue"
Cohesion: 0.07
Nodes (27): ctx, ctx, ctx, ctx, families, { models, family, load }, shown, ctx (+19 more)

### Community 53 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 56 - "Api888Accounts"
Cohesion: 0.13
Nodes (9): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+1 more)

### Community 57 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.09
Nodes (5): AssetController, LicenseController, UpscaleController, VeoAccountController, PushFilesRequest

### Community 58 - "rtxvsr_lite.py"
Cohesion: 0.08
Nodes (11): ck(), CudaFrame, DLDataType, DLDevice, DLManagedTensor, DLTensor, download(), main() (+3 more)

### Community 59 - "Api888Pool"
Cohesion: 0.14
Nodes (5): Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 60 - "FlowException"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 61 - "VeoAccountsPanel.vue"
Cohesion: 0.07
Nodes (27): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+19 more)

### Community 63 - "LoginGate.vue"
Cohesion: 0.08
Nodes (29): COLORS, pieces, canvas, COLORS, drawPetal(), frame(), onVisibility(), petals (+21 more)

### Community 64 - "useVeo.js"
Cohesion: 0.08
Nodes (28): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+20 more)

### Community 65 - "act"
Cohesion: 0.07
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 66 - "FlowCaptchaService"
Cohesion: 0.12
Nodes (3): VeoFlowController, FlowCaptchaService, Worker

### Community 67 - "VeoAccount"
Cohesion: 0.12
Nodes (7): VeoAccount, Status, ACTIVE, EXPIRED, UNKNOWN, VeoAccountKeeper, VeoAccountKeeperCreditsTest

### Community 68 - "steps"
Cohesion: 0.06
Nodes (31): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+23 more)

### Community 69 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 70 - "OneRouteService"
Cohesion: 0.11
Nodes (5): OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteServiceTest

### Community 71 - "VippromptCatalog"
Cohesion: 0.13
Nodes (5): ImageModel, VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 72 - "Api888ImageHosts"
Cohesion: 0.13
Nodes (4): Api888ImageHosts, Multipart, Api888ImageHostsTest, Api888RelinkDemoteTest

### Community 73 - "UpscaleInstaller"
Cohesion: 0.15
Nodes (3): UpscaleInstaller, Tool, UpscaleInstallerTest

### Community 74 - "package.json"
Cohesion: 0.08
Nodes (28): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+20 more)

### Community 75 - "TempMailPlusInbox"
Cohesion: 0.12
Nodes (4): OtpMailbox, TempMailInbox, ChromeReader, TempMailPlusInbox

### Community 76 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (27): read(), addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput (+19 more)

### Community 77 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 78 - "FlowSession"
Cohesion: 0.12
Nodes (5): FlowClient, Credits, java.net.Authenticator, RpcFrame, FlowSession

### Community 79 - "LicenseClient"
Cohesion: 0.18
Nodes (7): LicenseClient, State, NEED_CHANGE, NEED_LOGIN, OFFLINE_OK, OK, Status

### Community 80 - "UpscaleSettings"
Cohesion: 0.14
Nodes (8): GpuInfo, UpscaleSettings, Engine, FAST, QUALITY, RTX, SEEDVR2, Getter

### Community 81 - "FlowRpcGate"
Cohesion: 0.13
Nodes (8): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, Sender, FlowRpcGateTest

### Community 82 - "BoyesirVideoForm.vue"
Cohesion: 0.08
Nodes (25): emit, error, families, family, form, keySet, loadingModels, model (+17 more)

### Community 83 - "Api888Exception"
Cohesion: 0.12
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 84 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (21): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+13 more)

### Community 85 - "Account"
Cohesion: 0.18
Nodes (3): Account, MuseRotation, Exhausted

### Community 86 - "lombok.Data"
Cohesion: 0.16
Nodes (7): CreateAssetGroupRequest, PushUrlRequest, ScriptFileMatchRequest, FileItem, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest, VideoGenerationRequest

### Community 88 - "UpscaleEngine"
Cohesion: 0.17
Nodes (4): UpscaleEngine, Cancelled, Probe, UpscaleEngineTest

### Community 89 - ".makeImage"
Cohesion: 0.17
Nodes (3): ImageJobMemo, OneRouteImageResumeTest, Memo

### Community 90 - "VippromptCard.vue"
Cohesion: 0.11
Nodes (22): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+14 more)

### Community 93 - "UpdateService"
Cohesion: 0.21
Nodes (4): UpdateService, Release, Status, UpdateServiceTest

### Community 94 - "RefPicker.vue"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 95 - "org.springframework.http.ResponseEntity"
Cohesion: 0.16
Nodes (3): AppController, SystemController, UpdateController

### Community 96 - "VeoCaptchaPanel.vue"
Cohesion: 0.14
Nodes (16): browsers, busy, close(), fieldError, form, hide(), loadStatus(), props (+8 more)

### Community 97 - "FakeLicenseServer"
Cohesion: 0.16
Nodes (3): FakeLicenseServer, Answer, LicenseClientTest

### Community 98 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 100 - "VeoUpload"
Cohesion: 0.17
Nodes (3): VeoUpload, JobRecordRepository, VeoUploadRepository

### Community 101 - "ChromeLauncher"
Cohesion: 0.15
Nodes (3): AppChromeCleaner, ChromeLauncher, ChromeKillProfileTest

### Community 102 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 103 - "ScriptFileMatcher"
Cohesion: 0.18
Nodes (9): ScriptFileMatchDto, Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn (+1 more)

### Community 109 - "SchemaFixes"
Cohesion: 0.15
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 111 - "VeoLoginService"
Cohesion: 0.24
Nodes (3): VeoLoginService, AutoFill, Job

### Community 112 - "OneRouteCard.vue"
Cohesion: 0.18
Nodes (14): appSettings, doClear(), doSave(), form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy (+6 more)

### Community 113 - "qc-clips.py"
Cohesion: 0.25
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 117 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (15): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+7 more)

### Community 118 - "computeRowWarnings"
Cohesion: 0.13
Nodes (16): botsdModelName(), computeRowWarnings(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), fitOfCached() (+8 more)

### Community 119 - "BM25"
Cohesion: 0.17
Nodes (3): BM25, _get_bm25(), _suggest_identities()

### Community 120 - "Studio Tool 2.0"
Cohesion: 0.13
Nodes (14): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+6 more)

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

### Community 125 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 126 - "Api888Outage"
Cohesion: 0.29
Nodes (4): Api888Outage, Decision, State, Api888OutageTest

### Community 127 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.15
Nodes (11): A. Thư viện ảnh riêng cho từng dự án, B0. Bảng so sánh (theo tài liệu từng API), B1. Cấu hình chạy: hiện / ẩn theo nguồn, B2. Tab Ảnh tham chiếu: hiện / ẩn theo nguồn, B3. Danh sách clip / chạy clip, B4. Video / âm thanh tham chiếu, B5. Trang Cài đặt, B. Tính năng theo từng nguồn video (+3 more)

### Community 128 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 130 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 131 - "BotsdCard.vue"
Cohesion: 0.20
Nodes (9): checking, emit, form, loading, login(), logout(), MODELS, props (+1 more)

### Community 137 - ".run"
Cohesion: 0.49
Nodes (3): VeoClipRunner, Hooks, Result

### Community 138 - "ArchitectureMapTest"
Cohesion: 0.24
Nodes (6): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), ArchitectureMapTest

### Community 139 - "search.py"
Cohesion: 0.22
Nodes (3): format_output(), _require_design_system(), validate_args()

### Community 144 - "refresh"
Cohesion: 0.20
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 147 - ".read"
Cohesion: 0.32
Nodes (3): ImageDecode, Decoded, ImageDecodeTest

### Community 150 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 151 - "ChristmasSnow.vue"
Cohesion: 0.39
Nodes (7): canvas, draw(), flake(), flakes, onVisibility(), resize(), step()

### Community 156 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 157 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 158 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 161 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 164 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 165 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 168 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 171 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 172 - "runPicked"
Cohesion: 0.50
Nodes (4): clearSelection(), runPicked(), runScenes(), runSelectedClips()

### Community 173 - "refState"
Cohesion: 0.50
Nodes (4): refGroups, refState(), refSummary, sortedRefs

### Community 175 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 176 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

## Knowledge Gaps
- **90 isolated node(s):** `ark:studio-tool-backend`, `QUEUED`, `RUNNING`, `DONE`, `FAILED` (+85 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1214 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **57 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `Config` to `path`, `map`, `ScriptReference`, `ScriptService`, `BoyesirService`, `.str`, `list`, `MuseService`, `ScriptRunner`, `AssetLibraryService`, `.write`, `.status`, `lombok.RequiredArgsConstructor`, `Upscale4kService`, `org.springframework.stereotype.Component`, `org.springframework.web.bind.annotation.GetMapping`, `QueueStopTest`, `FileLibraryService`, `JobDto`, `VippromptService`, `FlowVideoService`, `JobContext`, `.get`, `Api888Accounts`, `Api888Pool`, `OneRouteService`, `UpscaleSettings`, `Account`, `DesktopShell`, `.save`, `.login`, `VeoSettings`, `BotsdService`?**
  _High betweenness centrality (0.047) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptClip` (e.g. with `.dropsStoredModelLimitWarnings()` and `.onlyModelLimitMeansNoWarning()`) actually correct?**
  _`ScriptClip` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `QUEUED`, `RUNNING` to the rest of the system?**
  _90 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `path` be split into smaller, more focused modules?**
  _Cohesion score 0.05678926671293084 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `path`, `map`, `ScriptReference`, `ScriptClip`, `Config`, `ScriptService`, `ScriptProject`, `BoyesirService`, `ProjectFolderService`, `.str`, `ScriptImportService`, `MuseService`, `AssetLibraryService`, `WorkGate`, `ScriptProjectDto`, `lombok.RequiredArgsConstructor`, `org.springframework.stereotype.Component`, `QueueStopTest`, `FileLibraryService`, `Api888Client`, `VippromptService`, `org.springframework.transaction.annotation.Transactional`, `.generateVideo`, `Api888Pool`, `VeoAccount`, `OneRouteService`, `.ensureActiveAsset`, `.dispatch`, `OneRouteClient`, `SchemaFixes`, `Studio Tool 2.0`, `Api888Outage`, `BotsdService`, `.run`, `Api888DownloadRescue`?**
  _High betweenness centrality (0.043) - this node is a cross-community bridge._
- **Should `map` be split into smaller, more focused modules?**
  _Cohesion score 0.08881163084702907 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `path`, `map`, `ScriptReference`, `ScriptClip`, `Config`, `ScriptService`, `ProjectFolderService`, `ScriptImportService`, `VeoAccountService`, `list`, `GeneratedFile`, `ScriptRunner`, `AssetLibraryService`, `ScriptProjectDto`, `org.springframework.stereotype.Component`, `QueueStopTest`, `FileLibraryService`, `VeoAccountPool`, `org.springframework.transaction.annotation.Transactional`, `.ensureActiveAsset`, `.dispatch`, `.run`, `Api888DownloadRescue`, `.imageLimit`, `Status`?**
  _High betweenness centrality (0.031) - this node is a cross-community bridge._