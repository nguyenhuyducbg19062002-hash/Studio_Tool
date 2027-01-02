# Graph Report - Studio_Tool_BaoMat  (2027-01-02)

## Corpus Check
- 457 files · ~331,819 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 16 file(s) not represented in the graph (top: (none) 7, .properties 4, .bat 3)

## Summary
- 5857 nodes · 20099 edges · 183 communities (125 shown, 58 thin omitted)
- Extraction: 82% EXTRACTED · 18% INFERRED · 0% AMBIGUOUS · INFERRED: 3604 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `8805814e`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- path
- map
- ScriptView.vue
- ScriptReference
- ScriptProject
- Config
- ScriptProjectController
- JobService
- TasksView.vue
- .generateImage
- ProjectFolderService
- Api888Service
- ScriptImportService
- VeoAccountKeeper
- .parse
- Api888ImageHosts
- ChromeLauncher
- core.py
- MuseService
- design_system.py
- GeneratedFile.java
- ProjectFolderNamesTest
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
- QueueStopTest
- FileLibraryService
- Api888Client
- VeoAccountPool
- VeoImageForm.vue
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
- AssetLibraryService
- Api888Pool
- RequestGateTest.java
- rtxvsr_lite.py
- WorkGate
- FlowException
- VeoAccountsPanel.vue
- MuseProfiles
- LoginGate.vue
- FakeLicenseServer
- .assetsNeverCrossProjects
- FlowCaptchaService
- VeoAccount
- steps
- steps
- OneRouteService
- VippromptCatalog
- ScriptClip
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
- BoyesirService
- ApiError
- UpscaleEngine
- .makeImage
- VippromptCard.vue
- DesktopLauncher
- .get
- UpdateService
- drafts.js
- org.springframework.web.bind.annotation.PostMapping
- .build
- Studio Tool 2.0
- useApi888Models.js
- DesktopShell
- org.springframework.web.bind.annotation.GetMapping
- ProviderSubmitTest
- UI/UX Pro Max - Design Intelligence
- ScriptFileMatcher
- org.springframework.context.annotation.Primary
- TosClient
- ProjectFolderDialog.vue
- ArchitectureMapTest
- OpenApiClient
- SchemaFixes
- AccessGuardTest
- ScriptRunner
- vue
- qc-clips.py
- .login
- Relay
- BotsdClient
- Các bước (làm lần lượt)
- PageResponse
- BM25
- .notSent
- Common Rules for Professional UI + Pre-Delivery Checklist
- Quick Reference
- shots.js
- BackgroundMusic.vue
- Api888DownloadRescue
- Api888Outage
- B. Tính năng theo từng nguồn video
- ArkStudioApplication.java
- ReleasePageReader
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- api.js
- MusicController
- .close
- FileController
- .from
- UpdateRateLimitTest
- TetPetals.vue
- .imageLimit
- search.py
- VeoMoneyTest
- Totp
- TaskFailedException.java
- State
- .notOlder
- Status
- Status
- .FlowClient
- AccessGuard
- Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026)
- on
- Stack Recipes
- Status
- Sổ lỗi đã sửa
- .open
- free-port.cjs
- Status
- ark.service.veo.VeoClipRunner.Hooks
- Colour Palettes
- VeoGaveUp
- MuseServiceTest
- ark:studio-tool-backend
- ThumbnailService.java
- GeneratedFile

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 221 edges
2. `ScriptClip` - 199 edges
3. `Config` - 181 edges
4. `ScriptReference` - 127 edges
5. `GeneratedFile` - 126 edges
6. `ScriptRunner` - 110 edges
7. `ScriptService` - 104 edges
8. `vue` - 79 edges
9. `ScriptClipRepository` - 72 edges
10. `Json` - 69 edges

## Surprising Connections (you probably didn't know these)
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `888API: nhiều tài khoản, chia luồng (23/12/2026)` --references--> `Api888Pool`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/api888/Api888Pool.java
- `3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`)` --references--> `SchemaFixes`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/config/SchemaFixes.java
- `Kiến trúc` --references--> `JobRecord`  [INFERRED]
  README.md → backend/src/main/java/ark/entity/JobRecord.java
- `Kiến trúc` --references--> `GlobalExceptionHandler`  [INFERRED]
  README.md → backend/src/main/java/ark/exception/GlobalExceptionHandler.java

## Import Cycles
- None detected.

## Communities (183 total, 58 thin omitted)

### Community 0 - "path"
Cohesion: 0.04
Nodes (11): Api888Exception, ScriptClipRepository, FlowErrorsFriendlyTest, Api888FetchFailTest, Api888GuardrailTest, Api888RelinkRotationTest, FolderDeletedFilesTest, FakeConfig (+3 more)

### Community 1 - "map"
Cohesion: 0.05
Nodes (6): Json, FlowErrors, ClipRefEdit, name, permissions, contents

### Community 2 - "ScriptView.vue"
Cohesion: 0.01
Nodes (178): holdRows(), typingInRow(), whenLeft(), askBeforePayingAgain(), syncReferenceOrder(), act(), aiProgress, aiTargets (+170 more)

### Community 3 - "ScriptReference"
Cohesion: 0.05
Nodes (10): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ImageErrorPolicy, PamBoardMaker, ReferenceFiles, ScriptImageRunner, ImageJobMemo, RefCheck (+2 more)

### Community 4 - "ScriptProject"
Cohesion: 0.05
Nodes (6): ScriptProject, ClipRunnerApi888, ScriptRunChecks, Api888PromptLimitTest, Api888RefUnreadableTest, Api888TaskRefTest

### Community 5 - "Config"
Cohesion: 0.13
Nodes (14): Config, GlobalExceptionHandler, ArkClient, ArkException, LinkExpired, Models, SavedOutput, VideoGenerator (+6 more)

### Community 6 - "ScriptProjectController"
Cohesion: 0.06
Nodes (6): ScriptProjectController, ScriptFileMatchDto, ScriptProjectDto, ScriptReferenceDto, CachedDto, 4. Các bước làm

### Community 7 - "JobService"
Cohesion: 0.13
Nodes (4): JobRecord, JobService, Work, JobStopTest

### Community 8 - "TasksView.vue"
Cohesion: 0.08
Nodes (17): attach(), attachClip, attachFor, attaching, candidates, deleting, detach(), detaching (+9 more)

### Community 9 - ".generateImage"
Cohesion: 0.09
Nodes (6): ImageGenerator, Params, ImageModel, SubmitRefused, ClipRunnerBotsd, Api888SubmitRejected

### Community 10 - "ProjectFolderService"
Cohesion: 0.07
Nodes (15): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+7 more)

### Community 11 - "Api888Service"
Cohesion: 0.07
Nodes (13): Api888Service, Fallback, HostedUrl, Model, Unreadable, Upload, Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web) (+5 more)

### Community 12 - "ScriptImportService"
Cohesion: 0.09
Nodes (8): ScriptImportResult, ScriptExcelReaders, ScriptImportService, ParsedClip, ParsedRef, Source, ScriptPromptBuilder, ScriptHelpersTest

### Community 13 - "VeoAccountKeeper"
Cohesion: 0.10
Nodes (7): VeoAccountRepository, FlowSessionService, VeoAccountService, VeoLoginService, AutoFill, Job, VeoLoginServiceTest

### Community 14 - ".parse"
Cohesion: 0.07
Nodes (4): Parser, TextModel, FlowVideoRequests, FlowVideoRequestsTest

### Community 15 - "Api888ImageHosts"
Cohesion: 0.11
Nodes (5): Api888ImageHosts, Multipart, Api888HostTest, Api888ImageHostsTest, Api888RelinkDemoteTest

### Community 16 - "ChromeLauncher"
Cohesion: 0.15
Nodes (3): AppChromeCleaner, ChromeLauncher, ChromeKillProfileTest

### Community 17 - "core.py"
Cohesion: 0.06
Nodes (31): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _legacy_successor_guidance() (+23 more)

### Community 19 - "design_system.py"
Cohesion: 0.05
Nodes (29): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+21 more)

### Community 22 - "useMuse.js"
Cohesion: 0.06
Nodes (48): newestFirst, page, pageSize, removeSelected(), rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll } (+40 more)

### Community 23 - "useUpscale4k.js"
Cohesion: 0.05
Nodes (48): byCode, emit, escapeRe(), list, options, picking, props, set() (+40 more)

### Community 25 - "LicenseService"
Cohesion: 0.15
Nodes (3): LicenseController, LicenseService, LicenseServiceTest

### Community 26 - ".write"
Cohesion: 0.08
Nodes (11): MuseAccountPicker, MuseLoginSteps, MusePage, Exhausted, NotLoggedIn, QuotaReached, RegionBlocked, Result (+3 more)

### Community 27 - "validate_data.py"
Cohesion: 0.08
Nodes (41): _object_without_duplicates(), parse_decision_rules(), _validate_action(), _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract() (+33 more)

### Community 28 - "MuseAccounts"
Cohesion: 0.11
Nodes (4): MuseAccounts, Account, MuseAccountsSafeSaveTest, MuseTempMailPlusTest

### Community 29 - "RequestGateTest.java"
Cohesion: 0.14
Nodes (6): LicenseGateFilter, ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter, RequestPaths, LocalOriginFilterTest

### Community 30 - "AppStopper"
Cohesion: 0.14
Nodes (3): AppExit, AppStopper, LastClose

### Community 32 - "ScriptService"
Cohesion: 0.05
Nodes (12): ScriptClipDto, ScriptClipUpdateRequest, ScriptRunClipsRequest, ScriptCodes, ScriptService, Limits, BytePlusSubmitTest, ExcelRescanTest (+4 more)

### Community 33 - ".generate"
Cohesion: 0.06
Nodes (15): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _is_negated_dark(), _light_mode_search_query(), _pattern_is_landing(), _query_wants_dark() (+7 more)

### Community 34 - "lombok.RequiredArgsConstructor"
Cohesion: 0.15
Nodes (4): Api888AccountController, BoyesirController, OneRouteController, VippromptController

### Community 35 - "Upscale4kService"
Cohesion: 0.09
Nodes (6): 3. Bản đồ code (Codebase Map), ClipUpscaleDto, ClipUpscale, ClipUpscaleRepository, Upscale4kService, UpscaleStopTest

### Community 36 - "ScriptProjectController.java"
Cohesion: 0.17
Nodes (8): CreateAssetGroupRequest, PushFilesRequest, PushUrlRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest

### Community 37 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.11
Nodes (3): SettingsController, VeoController, Probe

### Community 40 - "Api888Client"
Cohesion: 0.06
Nodes (6): Api888Client, Multipart, Api888ClientTest, Api888ImageTest, Api888ImageTaskTest, ClipRunnerApi888DownloadTest

### Community 41 - "VeoAccountPool"
Cohesion: 0.08
Nodes (11): AccountTask, VeoAccountKeeper, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker (+3 more)

### Community 42 - "VeoImageForm.vue"
Cohesion: 0.08
Nodes (29): emit, error, form, { list: MODELS, defaultModel }, submit(), submitted, submitting, veo (+21 more)

### Community 43 - "JobDto"
Cohesion: 0.14
Nodes (8): AssetController, GenerationController, JobController, ImageGenerationRequest, JobDto, VideoGenerationRequest, GenerationService, ImageFetcher

### Community 44 - "preview.py"
Cohesion: 0.08
Nodes (22): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+14 more)

### Community 45 - "AssetsView.vue"
Cohesion: 0.03
Nodes (66): vue-router@^4.5.1, formatTime(), emit, imageUrls, props, push(), refs, remove() (+58 more)

### Community 46 - "VippromptService"
Cohesion: 0.13
Nodes (5): VippromptClient, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 47 - "LikemmoClient"
Cohesion: 0.06
Nodes (14): 2. Luồng dữ liệu (kịch bản hàng loạt), 888API: nhiều tài khoản, chia luồng (23/12/2026), Muse: đăng nhập bằng mã email (23/12/2026), LikemmoClient, Mail, MailAccount, Pending, Result (+6 more)

### Community 48 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.09
Nodes (8): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, How this project applies the rules

### Community 50 - ".generateVideo"
Cohesion: 0.10
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, Params (+1 more)

### Community 51 - "App.vue"
Cohesion: 0.08
Nodes (28): BULBS, groups, lights, route, settings, ui, xmas, canvas (+20 more)

### Community 52 - "FlowImageRequests"
Cohesion: 0.15
Nodes (4): FlowImageRequests, ImageModel, ModelCatalogService, ModelCatalogTest

### Community 53 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 54 - "JobContext"
Cohesion: 0.11
Nodes (3): JobContext, Saver, JobResumer

### Community 56 - "Api888Pool"
Cohesion: 0.06
Nodes (14): SafeFiles, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+6 more)

### Community 57 - "RequestGateTest.java"
Cohesion: 0.12
Nodes (3): WebConfig, RequestGateTest, App

### Community 58 - "rtxvsr_lite.py"
Cohesion: 0.08
Nodes (11): ck(), CudaFrame, DLDataType, DLDevice, DLManagedTensor, DLTensor, download(), main() (+3 more)

### Community 59 - "WorkGate"
Cohesion: 0.11
Nodes (10): Mất quyền / mất mạng (02/01/2027), WorkGate, Mode, CLOSED, DRAINING, OPEN, Stopped, WorkGateTest (+2 more)

### Community 60 - "FlowException"
Cohesion: 0.08
Nodes (19): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+11 more)

### Community 61 - "VeoAccountsPanel.vue"
Cohesion: 0.05
Nodes (43): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+35 more)

### Community 62 - "MuseProfiles"
Cohesion: 0.10
Nodes (3): MuseProfiles, MuseRotation, MuseProfilesTest

### Community 63 - "LoginGate.vue"
Cohesion: 0.07
Nodes (30): clock, ending, left, props, text, timer, title, COLORS (+22 more)

### Community 64 - "FakeLicenseServer"
Cohesion: 0.14
Nodes (3): FakeLicenseServer, Answer, LicenseClientTest

### Community 66 - "FlowCaptchaService"
Cohesion: 0.14
Nodes (3): FlowCaptchaService, Worker, FlowBusySwitchTest

### Community 67 - "VeoAccount"
Cohesion: 0.06
Nodes (15): VeoAccountController, VeoAccountDto, VeoAccountRequest, VeoAccount, Status, ACTIVE, EXPIRED, UNKNOWN (+7 more)

### Community 68 - "steps"
Cohesion: 0.08
Nodes (26): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+18 more)

### Community 69 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 70 - "OneRouteService"
Cohesion: 0.07
Nodes (8): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteServiceTest

### Community 71 - "VippromptCatalog"
Cohesion: 0.15
Nodes (4): VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 72 - "ScriptClip"
Cohesion: 0.05
Nodes (5): ScriptClip, PayAgain, ScriptDtoParts, TaskClips, ScriptClipWarningsTest

### Community 73 - "UpscaleInstaller"
Cohesion: 0.14
Nodes (3): UpscaleInstaller, Tool, UpscaleInstallerTest

### Community 74 - "package.json"
Cohesion: 0.08
Nodes (25): @element-plus/icons-vue@^2.3.1, devDependencies, tailwindcss@^4.3.5, @tailwindcss/vite@^4.3.5, vite@^6.3.5, @vitejs/plugin-vue@^5.2.4, name, private (+17 more)

### Community 75 - ".str"
Cohesion: 0.09
Nodes (6): Api888ModelSpecs, TempMailInbox, ChromeReader, TempMailPlusInbox, ReferencesJson, Api888ImageSizeTest

### Community 76 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (27): read(), addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput (+19 more)

### Community 77 - "VeoException"
Cohesion: 0.13
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 78 - "FlowVideoService"
Cohesion: 0.08
Nodes (10): FlowClient, Credits, RpcFrame, FlowSession, SendScope, FlowVideoService, ImageScope, Request (+2 more)

### Community 79 - "LicenseClient"
Cohesion: 0.16
Nodes (8): LicenseClient, State, NEED_CHANGE, NEED_LOGIN, OFFLINE_OK, OK, Status, KeepOffRealDataTest

### Community 80 - "UpscaleSettings"
Cohesion: 0.14
Nodes (8): GpuInfo, UpscaleSettings, Engine, FAST, QUALITY, RTX, SEEDVR2, Getter

### Community 81 - "FlowRpcGate"
Cohesion: 0.15
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 82 - "VideoView.vue"
Cohesion: 0.04
Nodes (52): fileToDataUrl(), emit, error, families, family, form, keySet, loadingModels (+44 more)

### Community 84 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (21): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+13 more)

### Community 85 - "SettingsService"
Cohesion: 0.18
Nodes (3): SettingsDto, SettingsUpdateRequest, SettingsService

### Community 86 - "BoyesirService"
Cohesion: 0.05
Nodes (14): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest (+6 more)

### Community 87 - "ApiError"
Cohesion: 0.08
Nodes (3): UpdateController, ApiError, PayAgainException

### Community 88 - "UpscaleEngine"
Cohesion: 0.17
Nodes (4): UpscaleEngine, Cancelled, Probe, UpscaleEngineTest

### Community 89 - ".makeImage"
Cohesion: 0.09
Nodes (7): Api888ImageTasks, ImageDecode, Decoded, ImageJobMemo, ImageDecodeTest, OneRouteImageResumeTest, Memo

### Community 90 - "VippromptCard.vue"
Cohesion: 0.11
Nodes (22): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+14 more)

### Community 91 - "DesktopLauncher"
Cohesion: 0.13
Nodes (3): AppVersion, DesktopLauncher, InstalledCopyRedirectTest

### Community 93 - "UpdateService"
Cohesion: 0.23
Nodes (3): UpdateService, Status, UpdateServiceTest

### Community 94 - "drafts.js"
Cohesion: 0.09
Nodes (38): logout(), draftCount(), draftKeys(), drop(), dropDraft(), dropWhenDone(), isRef(), keepable() (+30 more)

### Community 95 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.12
Nodes (4): AppController, SystemController, UpscaleController, VeoFlowController

### Community 97 - "Studio Tool 2.0"
Cohesion: 0.13
Nodes (14): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+6 more)

### Community 98 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 101 - "ProviderSubmitTest"
Cohesion: 0.12
Nodes (8): PlainError, Sent, MAYBE, NO, YES, Text, PlainErrorTest, ProviderSubmitTest

### Community 102 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 103 - "ScriptFileMatcher"
Cohesion: 0.23
Nodes (8): Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn, Ref

### Community 104 - "org.springframework.context.annotation.Primary"
Cohesion: 0.23
Nodes (3): NetworkProbe, SocketNetworkProbe, NoNetworkProbe

### Community 106 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 107 - "ArchitectureMapTest"
Cohesion: 0.22
Nodes (6): 1. Kiến trúc, Kiến trúc Studio Tool, ArchitectureMapTest, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 111 - "ScriptRunner"
Cohesion: 0.05
Nodes (13): BackgroundWork, ClipErrorPolicy, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ClipRunnerVipprompt, ClipSender (+5 more)

### Community 112 - "vue"
Cohesion: 0.05
Nodes (42): appSettings, doClear(), doSave(), form, { status, busy, models, load, save, clear }, ctx, ctx, ctx (+34 more)

### Community 113 - "qc-clips.py"
Cohesion: 0.25
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 114 - ".login"
Cohesion: 0.13
Nodes (3): BotsdService, BotsdModel, Call

### Community 115 - "Relay"
Cohesion: 0.19
Nodes (4): MuseProxyRelay, Relay, Spec, MuseProxyRelayTest

### Community 116 - "BotsdClient"
Cohesion: 0.14
Nodes (3): BotsdClient, BotsdException, BotsdClientTest

### Community 117 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 119 - "BM25"
Cohesion: 0.17
Nodes (3): BM25, _get_bm25(), _suggest_identities()

### Community 120 - ".notSent"
Cohesion: 0.24
Nodes (5): Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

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
Cohesion: 0.26
Nodes (4): Api888Outage, Decision, State, Api888OutageTest

### Community 127 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.08
Nodes (22): 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án, 3. Thiết kế (+14 more)

### Community 130 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 131 - "api.js"
Cohesion: 0.04
Nodes (62): dependencies, axios@^1.9.0, element-plus@^2.9.11, pinia@^3.0.4, vue@^3.5.16, api, formatSize(), toasts (+54 more)

### Community 134 - "FileController"
Cohesion: 0.18
Nodes (4): FileController, ThumbnailService, ZipExport, Item

### Community 135 - ".from"
Cohesion: 0.12
Nodes (4): VideoTaskController, ConnectionTestDto, VideoTaskService, Kiến trúc

### Community 137 - "TetPetals.vue"
Cohesion: 0.33
Nodes (9): canvas, COLORS, drawPetal(), frame(), onVisibility(), petals, rand(), resize() (+1 more)

### Community 139 - "search.py"
Cohesion: 0.22
Nodes (3): format_output(), _require_design_system(), validate_args()

### Community 144 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 146 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, FAILED, QUEUED, RUNNING

### Community 147 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 149 - "AccessGuard"
Cohesion: 0.16
Nodes (6): AccessGuard, Cause, LOGGED_OUT, OFFLINE, REVOKED, Countdown

### Community 150 - "Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026)"
Cohesion: 0.50
Nodes (3): Chưa làm (để sau nếu cần), Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026), Vấn đề

### Community 156 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 157 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 159 - "Sổ lỗi đã sửa"
Cohesion: 0.19
Nodes (5): DatabaseUrlTest, OldApp, ClosingAppTest, KeepOffRealData, Sổ lỗi đã sửa

### Community 161 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 165 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 168 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 192 - "GeneratedFile"
Cohesion: 0.08
Nodes (10): ScriptProjectUpdateRequest, ScriptRedoRequest, GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, GeneratedFileRepository (+2 more)

## Knowledge Gaps
- **96 isolated node(s):** `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED`, `PENDING` (+91 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1275 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **58 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ScriptProject` connect `ScriptProject` to `path`, `map`, `ScriptReference`, `Config`, `ScriptProjectController`, `ProjectFolderService`, `ScriptImportService`, `.parse`, `GeneratedFile.java`, `ScriptService`, `QueueStopTest`, `FileLibraryService`, `VeoAccountPool`, `org.springframework.transaction.annotation.Transactional`, `VeoFallbackTest`, `AssetLibraryService`, `FlowException`, `.assetsNeverCrossProjects`, `.build`, `org.springframework.web.bind.annotation.GetMapping`, `ScriptRunner`, `Api888DownloadRescue`, `.imageLimit`, `VeoMoneyTest`, `.open`, `Status`, `GeneratedFile`?**
  _High betweenness centrality (0.038) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptClip` (e.g. with `.dropsStoredModelLimitWarnings()` and `.onlyModelLimitMeansNoWarning()`) actually correct?**
  _`ScriptClip` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `RUNNING`, `SUCCEEDED`, `FAILED` to the rest of the system?**
  _96 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `path` be split into smaller, more focused modules?**
  _Cohesion score 0.04155407434095959 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `path`, `map`, `ScriptReference`, `ScriptProject`, `Config`, `ScriptProjectController`, `.generateImage`, `ProjectFolderService`, `Api888Service`, `MuseService`, `ScriptService`, `lombok.RequiredArgsConstructor`, `QueueStopTest`, `FileLibraryService`, `VeoAccountPool`, `VippromptService`, `org.springframework.transaction.annotation.Transactional`, `AssetLibraryService`, `Api888Pool`, `WorkGate`, `FlowException`, `OneRouteService`, `ScriptClip`, `BoyesirService`, `Studio Tool 2.0`, `org.springframework.web.bind.annotation.GetMapping`, `org.springframework.context.annotation.Primary`, `.login`, `Các bước (làm lần lượt)`, `Api888DownloadRescue`, `Api888Outage`?**
  _High betweenness centrality (0.032) - this node is a cross-community bridge._
- **Should `map` be split into smaller, more focused modules?**
  _Cohesion score 0.04841321243523316 - nodes in this community are weakly interconnected._
- **Why does `Config` connect `Config` to `path`, `map`, `ScriptReference`, `Api888Service`, `MuseService`, `GeneratedFile.java`, `.status`, `ScriptService`, `lombok.RequiredArgsConstructor`, `Upscale4kService`, `QueueStopTest`, `FileLibraryService`, `VeoAccountPool`, `JobDto`, `VippromptService`, `VeoFallbackTest`, `JobContext`, `AssetLibraryService`, `Api888Pool`, `WorkGate`, `MuseProfiles`, `OneRouteService`, `ScriptClip`, `UpscaleSettings`, `SettingsService`, `BoyesirService`, `.get`, `DesktopShell`, `org.springframework.web.bind.annotation.GetMapping`, `ProviderSubmitTest`, `OpenApiClient`, `ScriptRunner`, `.login`, `.close`, `.from`, `.open`, `GeneratedFile`?**
  _High betweenness centrality (0.028) - this node is a cross-community bridge._