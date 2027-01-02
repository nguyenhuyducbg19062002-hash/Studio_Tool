# Graph Report - Studio_Tool_BaoMat  (2027-01-02)

## Corpus Check
- 447 files · ~319,812 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 16 file(s) not represented in the graph (top: (none) 7, .properties 4, .bat 3)

## Summary
- 5648 nodes · 19076 edges · 203 communities (132 shown, 71 thin omitted)
- Extraction: 83% EXTRACTED · 17% INFERRED · 0% AMBIGUOUS · INFERRED: 3290 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `20ca0ed1`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- path
- map
- ScriptView.vue
- ScriptReference
- ScriptProject
- Config
- ScriptService
- .toDto
- AssetsView.vue
- BoyesirService
- ProjectFolderService
- Api888Service
- ScriptImportService
- VeoAccountService
- FlowImageRequests
- org.junit.jupiter.api.Test
- org.springframework.stereotype.Component
- core.py
- MuseService
- design_system.py
- GeneratedFile.java
- ScriptRunner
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
- ScriptClip
- .generate
- lombok.RequiredArgsConstructor
- Upscale4kService
- .parse
- SettingsController
- QueueStopTest
- FileLibraryService
- Api888Client
- VeoAccountPool
- Api888Card.vue
- JobDto
- preview.py
- VideoView.vue
- VippromptService
- LikemmoClient
- org.springframework.transaction.annotation.Transactional
- VeoFallbackTest
- .generateVideo
- App.vue
- BoyesirVideoConfig.vue
- No Slop UI
- JobContext
- .get
- Api888Pool
- Upscale4kService
- rtxvsr_lite.py
- WorkGate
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
- .str
- RefFolderImport.vue
- VeoException
- FlowVideoService
- LicenseClient
- UpscaleSettings
- FlowRpcGate
- BoyesirVideoForm.vue
- Api888Exception
- useApi888Accounts.js
- MediaKind
- BoyesirClient
- ApiError
- UpscaleEngine
- .makeImage
- VippromptCard.vue
- DesktopLauncher
- GeneratedFile
- UpdateService
- drafts.js
- SystemController
- vue
- FakeLicenseServer
- useApi888Models.js
- DesktopShell
- org.springframework.web.bind.annotation.GetMapping
- .of
- UI/UX Pro Max - Design Intelligence
- ScriptFileMatcher
- .getFileId
- TosClient
- .save
- SchemaFixes
- AccessGuardTest
- SubmitUncertain
- OneRouteCard.vue
- qc-clips.py
- .login
- Relay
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
- ScriptImageRunner
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- SettingsView.vue
- MusicController
- .getStatus
- .kindOf
- .from
- .getCode
- .approve
- ArchitectureMapTest
- search.py
- VeoMoneyTest
- Api888DownloadRescue
- refresh
- UpdateRateLimitTest
- .read
- ReleasePageReader
- .AccessGuard
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- ProviderSubmitTest
- BoyesirClientTest
- ClipUpscaleRepository
- Totp
- Stack Recipes
- Status
- State
- DatabaseUrlTest
- FakeArkServer
- free-port.cjs
- ImageStatus
- Status
- Status
- ark.service.veo.VeoClipRunner.Hooks
- ScriptBlockAnalyzer
- Colour Palettes
- VeoGaveUp
- RefImageTab.vue
- syncReferenceOrder
- runPicked
- refState
- ImageGenerator
- folderName
- limitParams
- aiWriteAll
- .manualGenerate
- ark:studio-tool-backend
- LastClose
- .await
- FlowImages
- KeepOffRealData.java
- .FlowClient
- LinkExpired.java

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 216 edges
2. `Config` - 176 edges
3. `ScriptClip` - 173 edges
4. `ScriptReference` - 125 edges
5. `GeneratedFile` - 123 edges
6. `ScriptRunner` - 105 edges
7. `ScriptService` - 99 edges
8. `vue` - 79 edges
9. `MuseService` - 69 edges
10. `ScriptClipRepository` - 68 edges

## Surprising Connections (you probably didn't know these)
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `888API: nhiều tài khoản, chia luồng (23/12/2026)` --references--> `Api888Pool`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/api888/Api888Pool.java
- `Kiến trúc` --references--> `GlobalExceptionHandler`  [INFERRED]
  README.md → backend/src/main/java/ark/exception/GlobalExceptionHandler.java
- `PAM Seedance: ảnh tạo theo đợt (18/12/2026)` --references--> `ScriptImageRunner`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/ScriptImageRunner.java

## Import Cycles
- None detected.

## Communities (203 total, 71 thin omitted)

### Community 0 - "path"
Cohesion: 0.05
Nodes (5): ScriptRunClipsRequest, VeoAccountRequest, VeoAccountRepository, VeoModels, ScriptFixtures

### Community 2 - "ScriptView.vue"
Cohesion: 0.02
Nodes (96): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+88 more)

### Community 4 - "ScriptProject"
Cohesion: 0.08
Nodes (5): ScriptProject, BotsdModel, ClipRunnerApi888, ScriptRunChecks, Api888TaskRefTest

### Community 5 - "Config"
Cohesion: 0.14
Nodes (11): Config, ScriptClipUpdateRequest, ScriptRedoRequest, GlobalExceptionHandler, ArkClient, ArkException, Models, SavedOutput (+3 more)

### Community 6 - "ScriptService"
Cohesion: 0.06
Nodes (8): ScriptProjectController, ScriptClipDto, ScriptFileMatchDto, ScriptProjectDto, ScriptReferenceDto, ScriptReferenceUpdateRequest, ScriptService, Limits

### Community 8 - "AssetsView.vue"
Cohesion: 0.03
Nodes (52): formatTime(), emit, job, logBox, poll(), pollError, props, confirm() (+44 more)

### Community 9 - "BoyesirService"
Cohesion: 0.17
Nodes (4): BoyesirService, Model, Uploaded, VideoRequest

### Community 10 - "ProjectFolderService"
Cohesion: 0.07
Nodes (11): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+3 more)

### Community 11 - "Api888Service"
Cohesion: 0.10
Nodes (6): Api888Service, Fallback, HostedUrl, Model, Unreadable, Upload

### Community 12 - "ScriptImportService"
Cohesion: 0.12
Nodes (11): ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip (+3 more)

### Community 13 - "VeoAccountService"
Cohesion: 0.06
Nodes (14): VeoAccountController, VeoAccountDto, Type, FREE, PRO, ULTRA, FlowSessionService, VeoAccountKeeper (+6 more)

### Community 14 - "FlowImageRequests"
Cohesion: 0.06
Nodes (7): Parser, FlowImageRequests, ImageModel, FlowVideoRequests, ModelCatalogService, FlowVideoRequestsTest, ModelCatalogTest

### Community 15 - "org.junit.jupiter.api.Test"
Cohesion: 0.06
Nodes (14): Network, MAYBE_SENT, NONE, NOT_SENT, FlowErrorsFriendlyTest, Api888HostTest, Api888PromptLimitTest, Api888RelinkRotationTest (+6 more)

### Community 16 - "org.springframework.stereotype.Component"
Cohesion: 0.05
Nodes (5): FlowErrors, ClipRefEdit, MuseProxyRelay, AppChromeCleaner, VeoImageMaker

### Community 17 - "core.py"
Cohesion: 0.06
Nodes (31): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _legacy_successor_guidance() (+23 more)

### Community 19 - "design_system.py"
Cohesion: 0.05
Nodes (29): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+21 more)

### Community 21 - "ScriptRunner"
Cohesion: 0.06
Nodes (11): ClipErrorPolicy, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ClipRunnerVipprompt, ScriptRunner (+3 more)

### Community 22 - "useMuse.js"
Cohesion: 0.06
Nodes (46): newestFirst, page, pageSize, removeSelected(), rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll } (+38 more)

### Community 23 - "useUpscale4k.js"
Cohesion: 0.05
Nodes (47): byCode, emit, escapeRe(), list, options, picking, props, set() (+39 more)

### Community 24 - "AssetApi"
Cohesion: 0.10
Nodes (3): AssetController, AssetApi, OpenApiClient

### Community 25 - "LicenseService"
Cohesion: 0.11
Nodes (6): LicenseController, LicenseService, RequestGateTest, ClosingAppTest, LicenseServiceTest, Sổ lỗi đã sửa

### Community 26 - ".write"
Cohesion: 0.08
Nodes (11): MuseAccountPicker, MuseLoginSteps, MusePage, Exhausted, NotLoggedIn, QuotaReached, RegionBlocked, Result (+3 more)

### Community 27 - "validate_data.py"
Cohesion: 0.08
Nodes (41): _object_without_duplicates(), parse_decision_rules(), _validate_action(), _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract() (+33 more)

### Community 28 - "MuseAccounts"
Cohesion: 0.11
Nodes (3): MuseAccounts, Account, MuseAccountsSafeSaveTest

### Community 29 - "RequestGateTest.java"
Cohesion: 0.07
Nodes (9): ArkStudioApplication, LicenseGateFilter, ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter, RequestPaths, WebConfig, LocalOriginFilterTest (+1 more)

### Community 30 - "AppStopper"
Cohesion: 0.11
Nodes (3): AppExit, AppStopper, BackgroundWork

### Community 32 - "ScriptClip"
Cohesion: 0.04
Nodes (8): ScriptClip, PayAgain, ScriptCodes, ScriptDtoParts, VeoPromptBuilder, ScriptClipWarningsTest, HeroNameFolderImportTest, ScriptSelectedRunTest

### Community 33 - ".generate"
Cohesion: 0.06
Nodes (15): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _is_negated_dark(), _light_mode_search_query(), _pattern_is_landing(), _query_wants_dark() (+7 more)

### Community 34 - "lombok.RequiredArgsConstructor"
Cohesion: 0.09
Nodes (17): AppController, BoyesirController, JobController, OneRouteController, VippromptController, CreateAssetGroupRequest, ImageGenerationRequest, PageResponse (+9 more)

### Community 35 - "Upscale4kService"
Cohesion: 0.10
Nodes (8): ClipUpscaleDto, ClipUpscale, Status, DONE, FAILED, QUEUED, RUNNING, UpscaleStopTest

### Community 36 - ".parse"
Cohesion: 0.10
Nodes (5): MuseMailboxes, Parsed, MuseHotmailTest, MuseTempMailPlusTest, MuseAccountsTest

### Community 39 - "FileLibraryService"
Cohesion: 0.09
Nodes (8): FileController, GeneratedFileRepository, FileLibraryService, Deleted, ThumbnailService, ZipExport, Item, MoveOverStaleRowTest

### Community 40 - "Api888Client"
Cohesion: 0.06
Nodes (6): Api888Client, Multipart, Api888ClientTest, Api888ImageTest, Api888ImageTaskTest, ClipRunnerApi888DownloadTest

### Community 41 - "VeoAccountPool"
Cohesion: 0.09
Nodes (10): VeoController, AccountTask, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoModel (+2 more)

### Community 42 - "Api888Card.vue"
Cohesion: 0.22
Nodes (8): checking, clear(), emit, form, props, save(), saving, status

### Community 43 - "JobDto"
Cohesion: 0.12
Nodes (9): GenerationController, JobDto, JobRecord, JobRecordRepository, GenerationService, JobService, Work, JobStopTest (+1 more)

### Community 44 - "preview.py"
Cohesion: 0.08
Nodes (22): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+14 more)

### Community 45 - "VideoView.vue"
Cohesion: 0.05
Nodes (54): api, formatSize(), emit, imageUrls, props, push(), refs, remove() (+46 more)

### Community 46 - "VippromptService"
Cohesion: 0.09
Nodes (6): VippromptClient, VippromptException, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 47 - "LikemmoClient"
Cohesion: 0.09
Nodes (9): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox, OtpMailbox, TempMailInbox (+1 more)

### Community 48 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.06
Nodes (6): RefCheck, CachedDto, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), How this project applies the rules, Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 50 - ".generateVideo"
Cohesion: 0.09
Nodes (10): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, VideoGenerator (+2 more)

### Community 51 - "App.vue"
Cohesion: 0.09
Nodes (27): BULBS, groups, lights, route, settings, ui, xmas, canvas (+19 more)

### Community 52 - "BoyesirVideoConfig.vue"
Cohesion: 0.27
Nodes (8): ctx, families, { models, family, load }, shown, family, load(), models, useBoyesirModels()

### Community 53 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 55 - ".get"
Cohesion: 0.11
Nodes (7): SettingsService, FakeConfig, FakeConfig, FakeConfig, FakeConfig, FakeConfig, 2. Hiện trạng (đã kiểm tra trong code 1.04)

### Community 56 - "Api888Pool"
Cohesion: 0.07
Nodes (14): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+6 more)

### Community 57 - "Upscale4kService"
Cohesion: 0.16
Nodes (3): 3. Bản đồ code (Codebase Map), UpscaleController, Upscale4kService

### Community 58 - "rtxvsr_lite.py"
Cohesion: 0.08
Nodes (11): ck(), CudaFrame, DLDataType, DLDevice, DLManagedTensor, DLTensor, download(), main() (+3 more)

### Community 59 - "WorkGate"
Cohesion: 0.14
Nodes (9): Mất quyền / mất mạng (02/01/2027), WorkGate, Mode, CLOSED, DRAINING, OPEN, Stopped, WorkGateTest (+1 more)

### Community 60 - "FlowException"
Cohesion: 0.09
Nodes (19): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+11 more)

### Community 61 - "VeoAccountsPanel.vue"
Cohesion: 0.07
Nodes (27): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+19 more)

### Community 62 - "MuseProfiles"
Cohesion: 0.11
Nodes (3): MuseProfiles, MuseRotation, MuseProfilesTest

### Community 63 - "LoginGate.vue"
Cohesion: 0.06
Nodes (38): clock, left, props, text, timer, title, COLORS, pieces (+30 more)

### Community 64 - "useVeo.js"
Cohesion: 0.08
Nodes (29): emit, error, form, { list: MODELS, defaultModel }, submit(), submitted, submitting, veo (+21 more)

### Community 65 - "act"
Cohesion: 0.07
Nodes (34): askBeforePayingAgain(), act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace() (+26 more)

### Community 66 - "FlowCaptchaService"
Cohesion: 0.08
Nodes (5): VeoFlowController, ChromeLauncher, FlowCaptchaService, Worker, ChromeKillProfileTest

### Community 67 - "VeoAccount"
Cohesion: 0.09
Nodes (7): VeoAccount, Status, ACTIVE, EXPIRED, UNKNOWN, VeoCookieStore, VeoAccountServiceTest

### Community 68 - "steps"
Cohesion: 0.06
Nodes (31): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+23 more)

### Community 69 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 70 - "OneRouteService"
Cohesion: 0.07
Nodes (8): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteServiceTest

### Community 71 - "VippromptCatalog"
Cohesion: 0.14
Nodes (5): ImageModel, VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 72 - "Api888ImageHosts"
Cohesion: 0.12
Nodes (4): Api888ImageHosts, Multipart, Api888ImageHostsTest, Api888RelinkDemoteTest

### Community 73 - "UpscaleInstaller"
Cohesion: 0.15
Nodes (3): UpscaleInstaller, Tool, UpscaleInstallerTest

### Community 74 - "package.json"
Cohesion: 0.08
Nodes (28): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+20 more)

### Community 75 - ".str"
Cohesion: 0.13
Nodes (4): Api888ModelSpecs, TempMailPlusInbox, ReferencesJson, Api888ImageSizeTest

### Community 76 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (27): read(), addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput (+19 more)

### Community 77 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 78 - "FlowVideoService"
Cohesion: 0.08
Nodes (10): FlowClient, Credits, RpcFrame, FlowSession, SendScope, FlowVideoService, ImageScope, Request (+2 more)

### Community 79 - "LicenseClient"
Cohesion: 0.18
Nodes (7): LicenseClient, State, NEED_CHANGE, NEED_LOGIN, OFFLINE_OK, OK, Status

### Community 80 - "UpscaleSettings"
Cohesion: 0.13
Nodes (8): GpuInfo, UpscaleSettings, Engine, FAST, QUALITY, RTX, SEEDVR2, Getter

### Community 81 - "FlowRpcGate"
Cohesion: 0.14
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 82 - "BoyesirVideoForm.vue"
Cohesion: 0.07
Nodes (30): fileToDataUrl(), emit, error, families, family, form, keySet, loadingModels (+22 more)

### Community 83 - "Api888Exception"
Cohesion: 0.13
Nodes (5): Api888Exception, Api888SubmitRejected, Api888FetchFailTest, Api888GuardrailTest, Api888RefUnreadableTest

### Community 84 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 85 - "MediaKind"
Cohesion: 0.13
Nodes (6): GeneratedFileDto, SettingsDto, MediaKind, AUDIO, IMAGE, VIDEO

### Community 88 - "UpscaleEngine"
Cohesion: 0.17
Nodes (4): UpscaleEngine, Cancelled, Probe, UpscaleEngineTest

### Community 89 - ".makeImage"
Cohesion: 0.15
Nodes (4): Api888ImageTasks, ImageJobMemo, OneRouteImageResumeTest, Memo

### Community 90 - "VippromptCard.vue"
Cohesion: 0.11
Nodes (22): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+14 more)

### Community 91 - "DesktopLauncher"
Cohesion: 0.10
Nodes (5): AppVersion, DesktopLauncher, DesktopLauncherRedirectTest, InstalledCopyRedirectTest, KeepOffRealDataTest

### Community 92 - "GeneratedFile"
Cohesion: 0.08
Nodes (8): GeneratedFile, AssetLibraryService, ProjectLibraryScopeTest, 1. Mục tiêu, 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án

### Community 93 - "UpdateService"
Cohesion: 0.18
Nodes (4): UpdateController, UpdateService, Status, UpdateServiceTest

### Community 94 - "drafts.js"
Cohesion: 0.09
Nodes (35): busy, logout(), name, durations, emit, error, form, model (+27 more)

### Community 96 - "vue"
Cohesion: 0.06
Nodes (37): ctx, ctx, ctx, ctx, ctx, dots, providerMissing, seedanceUsed (+29 more)

### Community 97 - "FakeLicenseServer"
Cohesion: 0.16
Nodes (3): FakeLicenseServer, Answer, LicenseClientTest

### Community 98 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 101 - ".of"
Cohesion: 0.16
Nodes (7): PlainError, Sent, MAYBE, NO, YES, Text, PlainErrorTest

### Community 102 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 103 - "ScriptFileMatcher"
Cohesion: 0.23
Nodes (8): Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn, Ref

### Community 104 - ".getFileId"
Cohesion: 0.18
Nodes (4): Chưa làm (để sau nếu cần), Cách sửa, Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026), Vấn đề

### Community 109 - "SchemaFixes"
Cohesion: 0.14
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 110 - "AccessGuardTest"
Cohesion: 0.19
Nodes (7): AccessGuard, Cause, LOGGED_OUT, OFFLINE, REVOKED, Countdown, AccessGuardTest

### Community 112 - "OneRouteCard.vue"
Cohesion: 0.17
Nodes (15): appSettings, doClear(), doSave(), form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy (+7 more)

### Community 113 - "qc-clips.py"
Cohesion: 0.25
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 115 - "Relay"
Cohesion: 0.21
Nodes (3): Relay, Spec, MuseProxyRelayTest

### Community 116 - "BotsdClient"
Cohesion: 0.15
Nodes (3): BotsdClient, BotsdException, BotsdClientTest

### Community 117 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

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

### Community 129 - "ScriptImageRunner"
Cohesion: 0.18
Nodes (3): ImageErrorPolicy, ScriptImageRunner, ImageJobMemo

### Community 130 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 131 - "SettingsView.vue"
Cohesion: 0.07
Nodes (27): checking, emit, form, loading, login(), logout(), MODELS, props (+19 more)

### Community 134 - ".kindOf"
Cohesion: 0.16
Nodes (3): PAM Seedance: ảnh tạo theo đợt (18/12/2026), PamSeedanceInputsTest, PamLocationBoardTest

### Community 135 - ".from"
Cohesion: 0.09
Nodes (5): VideoTaskController, ConnectionTestDto, TextModel, TaskClips, VideoTaskService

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
Cohesion: 0.27
Nodes (3): ImageDecode, Decoded, ImageDecodeTest

### Community 150 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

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

### Community 162 - "ImageStatus"
Cohesion: 0.22
Nodes (7): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED

### Community 164 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 165 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 168 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 170 - "RefImageTab.vue"
Cohesion: 0.29
Nodes (6): ctx, current, options, source, sourceOf(), SOURCES

### Community 171 - "syncReferenceOrder"
Cohesion: 0.33
Nodes (5): syncReferenceOrder(), openDraft(), setDraftRefs(), toggle(), useFixedPrompt()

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
- **93 isolated node(s):** `PENDING`, `GENERATING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+88 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1247 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **71 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ScriptService` connect `ScriptService` to `map`, `ScriptProject`, `Config`, `.toDto`, `BoyesirService`, `ProjectFolderService`, `Api888Service`, `ScriptImportService`, `org.springframework.stereotype.Component`, `ScriptRunner`, `LicenseService`, `RequestGateTest.java`, `AppStopper`, `ScriptClip`, `lombok.RequiredArgsConstructor`, `FileLibraryService`, `VeoAccountPool`, `VippromptService`, `org.springframework.transaction.annotation.Transactional`, `VeoFallbackTest`, `Upscale4kService`, `OneRouteService`, `GeneratedFile`, `.login`, `ScriptImageRunner`, `.getStatus`, `.from`, `VeoMoneyTest`, `ScriptBlockAnalyzer`?**
  _High betweenness centrality (0.037) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptClip` (e.g. with `.dropsStoredModelLimitWarnings()` and `.onlyModelLimitMeansNoWarning()`) actually correct?**
  _`ScriptClip` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `PENDING`, `GENERATING`, `SUCCEEDED` to the rest of the system?**
  _93 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `path` be split into smaller, more focused modules?**
  _Cohesion score 0.051268992445463034 - nodes in this community are weakly interconnected._
- **Why does `Config` connect `Config` to `path`, `map`, `ScriptService`, `BoyesirService`, `Api888Service`, `org.springframework.stereotype.Component`, `MuseService`, `GeneratedFile.java`, `ScriptRunner`, `AssetApi`, `MuseAccounts`, `.status`, `lombok.RequiredArgsConstructor`, `SettingsController`, `QueueStopTest`, `FileLibraryService`, `VeoAccountPool`, `JobDto`, `VippromptService`, `VeoFallbackTest`, `JobContext`, `.get`, `Api888Pool`, `Upscale4kService`, `MuseProfiles`, `OneRouteService`, `UpscaleSettings`, `GeneratedFile`, `DesktopShell`, `org.springframework.web.bind.annotation.GetMapping`, `TosClient`, `.save`, `.login`, `ScriptImageRunner`, `.getStatus`, `.from`, `PayAgainTest.java`, `.close`, `ProviderSubmitTest`, `ScriptBlockAnalyzer`, `.manualGenerate`?**
  _High betweenness centrality (0.036) - this node is a cross-community bridge._
- **Should `map` be split into smaller, more focused modules?**
  _Cohesion score 0.0884297520661157 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `path`, `map`, `ScriptReference`, `Config`, `ScriptService`, `.toDto`, `ProjectFolderService`, `ScriptImportService`, `org.junit.jupiter.api.Test`, `org.springframework.stereotype.Component`, `GeneratedFile.java`, `ScriptRunner`, `ScriptClip`, `QueueStopTest`, `FileLibraryService`, `VeoAccountPool`, `org.springframework.transaction.annotation.Transactional`, `VeoFallbackTest`, `FlowException`, `VeoAccount`, `.makeImage`, `GeneratedFile`, `org.springframework.web.bind.annotation.GetMapping`, `.run`, `SubmitUncertain`, `.approve`, `VeoMoneyTest`, `PayAgainTest.java`, `Api888DownloadRescue`, `Status`?**
  _High betweenness centrality (0.034) - this node is a cross-community bridge._