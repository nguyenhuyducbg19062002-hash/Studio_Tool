# Graph Report - Studio_Tool  (2026-12-28)

## Corpus Check
- 370 files · ~278,965 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 13 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4761 nodes · 15559 edges · 216 communities (118 shown, 98 thin omitted)
- Extraction: 84% EXTRACTED · 16% INFERRED · 0% AMBIGUOUS · INFERRED: 2545 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `960405a1`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- map
- ScriptView.vue
- StatusBadge.vue
- ScriptReference
- ScriptService
- AssetsView.vue
- ScriptClip
- list
- api.js
- lombok.RequiredArgsConstructor
- path
- .toDto
- ClipRunnerApi888DownloadTest
- design_system.py
- ScriptRunner
- FlowVideoRequests
- core.py
- ScriptClipRepository
- .write
- SettingsController
- ScriptImportService
- useMuse.js
- VeoLoginService
- validate_data.py
- AssetLibraryService
- VeoAccountPool
- JobDto
- VeoAccount
- vue
- instant
- MuseService
- FlowVideoService
- .dispatch
- OneRouteService
- .generate
- VippromptService
- MuseAccounts
- FlowCaptchaService
- ProjectFolderService
- .str
- Api888Client
- .status
- FlowException
- No Slop UI
- TempMailPlusInbox
- .makeImage
- steps
- BoyesirClient
- .buildBody
- App.vue
- VeoAccountsPanel.vue
- DesktopLauncher
- org.springframework.http.ResponseEntity
- GeneratedFile
- preview.py
- BotsdCard.vue
- act
- Api888Exception
- VippromptCatalog
- VeoFallbackTest
- RefFolderImport.vue
- org.junit.jupiter.api.Test
- .parse
- MuseProfiles
- FlowImageRequests
- org.springframework.web.bind.annotation.PostMapping
- .parse
- LikemmoClient
- VeoException
- FlowRpcGate
- useApi888Accounts.js
- useVeo.js
- BotsdService
- lombok.Data
- VippromptCard.vue
- .get
- UpdateService
- with
- App.vue
- Api888Service
- .from
- Api888Accounts
- Api888ImageHosts
- ListCacheResetFilter.java
- FlowVideoService
- MuseProxyRelay
- SchemaFixes
- useApi888Models.js
- OneRouteCard.vue
- VeoCaptchaPanel.vue
- UI/UX Pro Max - Design Intelligence
- qc-clips.py
- FileLibraryService
- ScriptFileMatcher
- DesktopShell
- ScriptBlockAnalyzer
- TosClient
- .save
- Lease
- B. Tính năng theo từng nguồn video
- element-plus
- Các bước (làm lần lượt)
- Api888DownloadRescue
- computeRowWarnings
- ClipRefEditor.vue
- Studio Tool 2.0
- Common Rules for Professional UI + Pre-Delivery Checklist
- Quick Reference
- shots.js
- ArchitectureMapTest
- BM25
- ProjectFolderDialog.vue
- BotsdException
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- PageResponse
- .notOlder
- BotsdClientTest
- search.py
- api.js
- Network
- Status
- refresh
- OneRouteException
- Totp
- 3. Bản đồ code (Codebase Map)
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- ArkStudioApplication.java
- Stack Recipes
- WebConfig.java
- Status
- State
- free-port.cjs
- Status
- ark.service.veo.VeoClipRunner.Hooks
- Colour Palettes
- VeoGaveUp
- syncReferenceOrder
- runPicked
- refState
- folderName
- limitParams
- aiWriteAll
- ark:studio-tool-backend

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 200 edges
2. `Config` - 159 edges
3. `ScriptClip` - 133 edges
4. `GeneratedFile` - 119 edges
5. `ScriptReference` - 111 edges
6. `ScriptRunner` - 95 edges
7. `ScriptService` - 89 edges
8. `MuseService` - 69 edges
9. `vue` - 67 edges
10. `Json` - 65 edges

## Surprising Connections (you probably didn't know these)
- `888API: nhiều tài khoản, chia luồng (23/12/2026)` --references--> `Api888Pool`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/api888/Api888Pool.java
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `Kiến trúc Studio Tool` --references--> `ArchitectureMapTest`  [INFERRED]
  ARCHITECTURE.md → backend/src/test/java/ark/ArchitectureMapTest.java
- `Muse: đăng nhập bằng mã email (23/12/2026)` --references--> `MuseMailboxes`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/muse/MuseMailboxes.java

## Import Cycles
- None detected.

## Communities (216 total, 98 thin omitted)

### Community 1 - "ScriptView.vue"
Cohesion: 0.02
Nodes (96): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+88 more)

### Community 2 - "StatusBadge.vue"
Cohesion: 0.05
Nodes (31): formatTime(), emit, job, logBox, poll(), pollError, props, {
  CLIP_STATUS, PROVIDER_LABEL, VEO_SPECS, analyzeBlock, busy, cancelClip, clearSelection, clipTable,
  clips, codesHint, currentVia, draftFit, draftSpec, drafts, expanded, filter,
  hasBytePlusKey, isBlockError, maxSeconds, onSelect, projMaxImages, projPromptMax, project, prov,
  query, redo, redoDone, refs, rowSummary, rowWarnings, runClip, runPicked,
  runScenes, runSelectedClips, saveClip, sceneSel, scenes, search, selectedClips, sentSeconds,
  setDraftRefs, settings, specUnsaved, submitRedo, taskSource, tick, tiles, toggle,
  useExcelPrompt, useFixedPrompt, veoOverflowNote
} (+23 more)

### Community 3 - "ScriptReference"
Cohesion: 0.06
Nodes (10): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ImageErrorPolicy, PamBoardMaker, ReferenceFiles, ScriptImageRunner, ImageJobMemo, RefCheck (+2 more)

### Community 4 - "ScriptService"
Cohesion: 0.06
Nodes (12): ScriptProjectController, ScriptProjectDto, ScriptReferenceDto, ScriptRunClipsRequest, ScriptCodes, ScriptService, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04) (+4 more)

### Community 5 - "AssetsView.vue"
Cohesion: 0.06
Nodes (33): emit, imageUrls, props, push(), refs, remove(), router, toggle() (+25 more)

### Community 6 - "ScriptClip"
Cohesion: 0.04
Nodes (15): ScriptClipDto, ScriptClipUpdateRequest, ScriptClip, ScriptDtoParts, Limits, VeoPromptBuilder, ScriptClipWarningsTest, HeroNameFolderImportTest (+7 more)

### Community 7 - "list"
Cohesion: 0.05
Nodes (4): FlowErrors, ClipRefEdit, MuseProxyRelay, AppChromeCleaner

### Community 8 - "api.js"
Cohesion: 0.06
Nodes (29): api, durations, emit, error, form, model, MODELS, submit() (+21 more)

### Community 9 - "lombok.RequiredArgsConstructor"
Cohesion: 0.13
Nodes (9): BoyesirController, FileController, GenerationController, JobController, OneRouteController, VeoController, VideoTaskController, VippromptController (+1 more)

### Community 10 - "path"
Cohesion: 0.07
Nodes (6): FolderDeletedFilesTest, FakeConfig, MoveOverStaleRowTest, FakeConfig, VariantWaitsForBaseTest, FakeConfig

### Community 11 - ".toDto"
Cohesion: 0.06
Nodes (4): ScriptProject, ScriptRunChecks, CachedDto, ProjectVideoFolderTest

### Community 13 - "design_system.py"
Cohesion: 0.05
Nodes (34): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+26 more)

### Community 14 - "ScriptRunner"
Cohesion: 0.05
Nodes (17): ClipErrorPolicy, ClipRunnerApi888, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ClipRunnerVipprompt, ScriptRunner (+9 more)

### Community 15 - "FlowVideoRequests"
Cohesion: 0.11
Nodes (3): Parser, FlowVideoRequests, FlowVideoRequestsTest

### Community 16 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 17 - "ScriptClipRepository"
Cohesion: 0.21
Nodes (10): Config, GlobalExceptionHandler, ArkClient, ArkException, ImageGenerator, Models, SavedOutput, VideoGenerator (+2 more)

### Community 18 - ".write"
Cohesion: 0.09
Nodes (9): MuseAccountPicker, MuseLoginSteps, MusePage, QuotaReached, RegionBlocked, Result, SessionExpired, Session (+1 more)

### Community 19 - "SettingsController"
Cohesion: 0.08
Nodes (3): SettingsController, SettingsDto, SettingsService

### Community 20 - "ScriptImportService"
Cohesion: 0.10
Nodes (16): ScriptImportResult, Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptExcelReaders, ScriptImportService (+8 more)

### Community 21 - "useMuse.js"
Cohesion: 0.07
Nodes (44): newestFirst, page, pageSize, removeSelected(), rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll } (+36 more)

### Community 22 - "VeoLoginService"
Cohesion: 0.11
Nodes (4): VeoLoginService, AutoFill, Job, VeoLoginServiceTest

### Community 23 - "validate_data.py"
Cohesion: 0.08
Nodes (41): _object_without_duplicates(), parse_decision_rules(), _validate_action(), _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract() (+33 more)

### Community 24 - "AssetLibraryService"
Cohesion: 0.08
Nodes (6): AssetController, PushFilesRequest, PushUrlRequest, AssetApi, OpenApiClient, AssetLibraryService

### Community 25 - "VeoAccountPool"
Cohesion: 0.08
Nodes (9): VeoAccountKeeper, VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoSettings, FlowBusySwitchTest (+1 more)

### Community 26 - "JobDto"
Cohesion: 0.09
Nodes (10): JobDto, JobRecord, Status, CANCELLED, FAILED, RUNNING, SUCCEEDED, JobContext (+2 more)

### Community 27 - "VeoAccount"
Cohesion: 0.07
Nodes (12): VeoAccountController, VeoAccountDto, VeoAccountRequest, VeoAccount, Type, FREE, PRO, ULTRA (+4 more)

### Community 28 - "vue"
Cohesion: 0.05
Nodes (35): form, { status, busy, saveSettings }, ctx, ctx, ctx, ctx, families, { models, family, load } (+27 more)

### Community 30 - "MuseService"
Cohesion: 0.10
Nodes (4): MuseService, Exhausted, NotLoggedIn, ChromeCdp

### Community 31 - "FlowVideoService"
Cohesion: 0.10
Nodes (6): FlowClient, Credits, java.net.Authenticator, RpcFrame, FlowSession, FlowSessionService

### Community 32 - ".dispatch"
Cohesion: 0.08
Nodes (9): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, JobRecordRepository (+1 more)

### Community 33 - "OneRouteService"
Cohesion: 0.14
Nodes (5): OneRouteClient, OneRouteService, VideoDone, VideoFailed, VideoModel

### Community 34 - ".generate"
Cohesion: 0.07
Nodes (9): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _pattern_is_landing(), _resolve_dial(), _style_is_blur_heavy() (+1 more)

### Community 35 - "VippromptService"
Cohesion: 0.10
Nodes (6): VippromptClient, VippromptException, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 36 - "MuseAccounts"
Cohesion: 0.10
Nodes (3): MuseAccounts, Account, MuseAccountsSafeSaveTest

### Community 37 - "FlowCaptchaService"
Cohesion: 0.10
Nodes (4): ChromeLauncher, FlowCaptchaService, Worker, ChromeKillProfileTest

### Community 38 - "ProjectFolderService"
Cohesion: 0.10
Nodes (8): ProjectArkDir, ProjectFolderService, ExcelFile, OpenResult, ScanReport, Selection, SubFolder, SyncResult

### Community 39 - ".str"
Cohesion: 0.09
Nodes (6): ImageModel, Api888ModelSpecs, Model, ClipRunnerBotsd, ReferencesJson, Api888ImageSizeTest

### Community 40 - "Api888Client"
Cohesion: 0.08
Nodes (5): Api888Client, Multipart, Api888ImageTasks, Api888ClientTest, Api888ImageTest

### Community 42 - "FlowException"
Cohesion: 0.10
Nodes (17): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+9 more)

### Community 43 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 44 - "TempMailPlusInbox"
Cohesion: 0.12
Nodes (4): OtpMailbox, TempMailInbox, ChromeReader, TempMailPlusInbox

### Community 45 - ".makeImage"
Cohesion: 0.17
Nodes (3): ImageJobMemo, OneRouteImageResumeTest, Memo

### Community 46 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 47 - "BoyesirClient"
Cohesion: 0.07
Nodes (9): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest (+1 more)

### Community 48 - ".buildBody"
Cohesion: 0.10
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, Params (+1 more)

### Community 49 - "App.vue"
Cohesion: 0.05
Nodes (41): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+33 more)

### Community 50 - "VeoAccountsPanel.vue"
Cohesion: 0.07
Nodes (27): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+19 more)

### Community 51 - "DesktopLauncher"
Cohesion: 0.13
Nodes (3): AppVersion, DesktopLauncher, InstalledCopyRedirectTest

### Community 53 - "GeneratedFile"
Cohesion: 0.09
Nodes (11): ScriptProjectUpdateRequest, ScriptRedoRequest, GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, GeneratedFileRepository (+3 more)

### Community 54 - "preview.py"
Cohesion: 0.07
Nodes (23): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+15 more)

### Community 55 - "BotsdCard.vue"
Cohesion: 0.20
Nodes (9): checking, emit, form, loading, login(), logout(), MODELS, props (+1 more)

### Community 56 - "act"
Cohesion: 0.07
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 58 - "Api888Exception"
Cohesion: 0.12
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 59 - "VippromptCatalog"
Cohesion: 0.14
Nodes (4): VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 60 - "VeoFallbackTest"
Cohesion: 0.13
Nodes (5): FlowGenerationService, AccountTask, VeoModels, VeoModel, VeoFallbackTest

### Community 61 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (26): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+18 more)

### Community 62 - "org.junit.jupiter.api.Test"
Cohesion: 0.04
Nodes (14): ImageDecode, Decoded, FlowErrorsFriendlyTest, Api888PromptLimitTest, ImageDecodeTest, ImageNetworkErrorTest, ImageParallelLimitTest, MuseTempMailPlusTest (+6 more)

### Community 63 - ".parse"
Cohesion: 0.23
Nodes (3): MuseMailboxes, Parsed, MuseHotmailTest

### Community 64 - "MuseProfiles"
Cohesion: 0.12
Nodes (3): MuseProfiles, MuseRotation, MuseProfilesTest

### Community 65 - "FlowImageRequests"
Cohesion: 0.12
Nodes (4): FlowImageRequests, ImageModel, ModelCatalogService, ModelCatalogTest

### Community 66 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.13
Nodes (4): AppController, SystemController, UpdateController, VeoFlowController

### Community 68 - "LikemmoClient"
Cohesion: 0.17
Nodes (6): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox

### Community 69 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 70 - "FlowRpcGate"
Cohesion: 0.15
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 71 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 72 - "useVeo.js"
Cohesion: 0.08
Nodes (28): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+20 more)

### Community 73 - "BotsdService"
Cohesion: 0.13
Nodes (3): BotsdService, BotsdModel, Call

### Community 74 - "lombok.Data"
Cohesion: 0.16
Nodes (7): CreateAssetGroupRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest, SettingsUpdateRequest

### Community 75 - "VippromptCard.vue"
Cohesion: 0.06
Nodes (38): emit, error, families, family, form, keySet, loadingModels, model (+30 more)

### Community 77 - "UpdateService"
Cohesion: 0.20
Nodes (4): UpdateService, Release, Status, UpdateServiceTest

### Community 78 - "with"
Cohesion: 0.06
Nodes (31): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+23 more)

### Community 79 - "App.vue"
Cohesion: 0.13
Nodes (17): BULBS, groups, lights, route, settings, ui, canvas, draw() (+9 more)

### Community 80 - "Api888Service"
Cohesion: 0.12
Nodes (5): Api888Service, Fallback, HostedUrl, Unreadable, Upload

### Community 81 - ".from"
Cohesion: 0.10
Nodes (6): ConnectionTestDto, ImageGenerationRequest, VideoGenerationRequest, Params, VideoTaskService, Kiến trúc

### Community 82 - "Api888Accounts"
Cohesion: 0.09
Nodes (13): Api888AccountController, Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK (+5 more)

### Community 83 - "Api888ImageHosts"
Cohesion: 0.08
Nodes (6): Api888ImageHosts, Multipart, Api888HostTest, Api888ImageHostsTest, Api888RelinkDemoteTest, Api888RelinkRotationTest

### Community 84 - "ListCacheResetFilter.java"
Cohesion: 0.20
Nodes (4): ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter, LocalOriginFilterTest

### Community 85 - "FlowVideoService"
Cohesion: 0.12
Nodes (7): FlowImages, FlowVideoService, Request, Result, VeoClipRunner, Hooks, Result

### Community 86 - "MuseProxyRelay"
Cohesion: 0.21
Nodes (3): Relay, Spec, MuseProxyRelayTest

### Community 87 - "SchemaFixes"
Cohesion: 0.15
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 88 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 89 - "OneRouteCard.vue"
Cohesion: 0.18
Nodes (14): appSettings, doClear(), doSave(), form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy (+6 more)

### Community 90 - "VeoCaptchaPanel.vue"
Cohesion: 0.20
Nodes (13): browsers, busy, close(), fieldError, form, hide(), loadStatus(), props (+5 more)

### Community 91 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 92 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 93 - "FileLibraryService"
Cohesion: 0.07
Nodes (7): FileLibraryService, Deleted, Disk, ThumbnailService, ZipExport, Item, ProjectLibraryScopeTest

### Community 94 - "ScriptFileMatcher"
Cohesion: 0.26
Nodes (4): ScriptFileMatchDto, ScriptFileMatcher, FileIn, Ref

### Community 96 - "ScriptBlockAnalyzer"
Cohesion: 0.19
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

### Community 100 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.15
Nodes (11): A. Thư viện ảnh riêng cho từng dự án, B0. Bảng so sánh (theo tài liệu từng API), B1. Cấu hình chạy: hiện / ẩn theo nguồn, B2. Tab Ảnh tham chiếu: hiện / ẩn theo nguồn, B3. Danh sách clip / chạy clip, B4. Video / âm thanh tham chiếu, B5. Trang Cài đặt, B. Tính năng theo từng nguồn video (+3 more)

### Community 101 - "element-plus"
Cohesion: 0.07
Nodes (26): checking, clear(), emit, form, props, save(), saving, status (+18 more)

### Community 102 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (15): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+7 more)

### Community 104 - "computeRowWarnings"
Cohesion: 0.13
Nodes (16): botsdModelName(), computeRowWarnings(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), fitOfCached() (+8 more)

### Community 105 - "ClipRefEditor.vue"
Cohesion: 0.15
Nodes (9): byCode, emit, escapeRe(), list, options, picking, props, set() (+1 more)

### Community 106 - "Studio Tool 2.0"
Cohesion: 0.13
Nodes (14): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+6 more)

### Community 107 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 108 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 109 - "shots.js"
Cohesion: 0.14
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 110 - "ArchitectureMapTest"
Cohesion: 0.32
Nodes (4): ArchitectureMapTest, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 112 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 114 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 118 - "search.py"
Cohesion: 0.22
Nodes (3): format_output(), _require_design_system(), validate_args()

### Community 120 - "api.js"
Cohesion: 0.09
Nodes (30): fileToDataUrl(), formatSize(), ACCEPT, add(), addUrl(), emit, fileInput, full (+22 more)

### Community 121 - "Network"
Cohesion: 0.50
Nodes (4): Network, MAYBE_SENT, NONE, NOT_SENT

### Community 122 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 123 - "refresh"
Cohesion: 0.20
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 127 - "3. Bản đồ code (Codebase Map)"
Cohesion: 0.29
Nodes (6): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026)

### Community 129 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 131 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 135 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 136 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 138 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 140 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 142 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 150 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 151 - "runPicked"
Cohesion: 0.50
Nodes (4): clearSelection(), runPicked(), runScenes(), runSelectedClips()

### Community 152 - "refState"
Cohesion: 0.50
Nodes (4): refGroups, refState(), refSummary, sortedRefs

### Community 153 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 154 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `IDLE`, `DOWNLOADING`, `READY`, `INSTALLING` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1153 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **98 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `ScriptClipRepository` to `map`, `ScriptReference`, `ScriptService`, `list`, `lombok.RequiredArgsConstructor`, `path`, `ScriptRunner`, `SettingsController`, `AssetLibraryService`, `VeoAccountPool`, `instant`, `MuseService`, `OneRouteService`, `VippromptService`, `MuseAccounts`, `.status`, `BoyesirClient`, `GeneratedFile`, `ThumbnailService.java`, `VeoFallbackTest`, `MuseProfiles`, `BotsdService`, `.get`, `Api888Service`, `.from`, `Api888Accounts`, `FileLibraryService`, `DesktopShell`, `ScriptBlockAnalyzer`, `.save`?**
  _High betweenness centrality (0.040) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptClip` (e.g. with `.dropsStoredModelLimitWarnings()` and `.onlyModelLimitMeansNoWarning()`) actually correct?**
  _`ScriptClip` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `IDLE`, `DOWNLOADING` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `map` be split into smaller, more focused modules?**
  _Cohesion score 0.09544423830138116 - nodes in this community are weakly interconnected._
- **Why does `MuseService` connect `MuseService` to `map`, `list`, `lombok.RequiredArgsConstructor`, `ScriptRunner`, `ScriptClipRepository`, `.write`, `MuseAccounts`, `.status`, `.parse`, `MuseProfiles`?**
  _High betweenness centrality (0.034) - this node is a cross-community bridge._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.01769641495041953 - nodes in this community are weakly interconnected._
- **Why does `ScriptService` connect `ScriptService` to `ScriptReference`, `ScriptClip`, `list`, `lombok.RequiredArgsConstructor`, `.toDto`, `ScriptRunner`, `ScriptClipRepository`, `ScriptImportService`, `AssetLibraryService`, `VeoAccountPool`, `.dispatch`, `OneRouteService`, `VippromptService`, `ProjectFolderService`, `BoyesirClient`, `GeneratedFile`, `VeoFallbackTest`, `BotsdService`, `Api888Service`, `ListCacheResetFilter.java`, `FileLibraryService`, `ScriptFileMatcher`, `ScriptBlockAnalyzer`?**
  _High betweenness centrality (0.033) - this node is a cross-community bridge._