# Graph Report - Studio_Tool_fix403  (2026-12-29)

## Corpus Check
- 374 files · ~281,263 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 14 file(s) not represented in the graph (top: (none) 7, .properties 3, .bat 3)

## Summary
- 4748 nodes · 15721 edges · 163 communities (115 shown, 48 thin omitted)
- Extraction: 84% EXTRACTED · 16% INFERRED · 0% AMBIGUOUS · INFERRED: 2560 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `8449cfe8`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- map
- GeneratedFile
- ScriptReference
- ScriptView.vue
- ScriptService
- ScriptRunner
- list
- ScriptProject
- Config
- BoyesirService
- ScriptClip
- ProjectFolderService
- design_system.py
- .write
- api.js
- MuseAccounts
- org.junit.jupiter.api.Test
- core.py
- OneRouteService
- VeoAccountService
- validate_data.py
- ScriptProjectController
- useMuse.js
- org.springframework.stereotype.Service
- FileLibraryService
- MuseService
- ScriptImportService
- VippromptService
- StatusBadge.vue
- ScriptReference.java
- Api888Client
- vue
- TasksView.vue
- AssetsView.vue
- JobDto
- preview.py
- VeoAccountPool
- .str
- element-plus
- org.springframework.web.bind.annotation.GetMapping
- .get
- FlowCaptchaService
- FlowSessionService
- .generate
- org.springframework.http.ResponseEntity
- .path
- No Slop UI
- BoyesirVideoForm.vue
- DesktopShell.java
- JobService
- org.springframework.web.bind.annotation.PostMapping
- DesktopLauncher
- FlowImageRequests
- Api888Service
- .parse
- FlowException
- VeoAccountsPanel.vue
- SchemaFixes
- VeoAccount
- .buildBody
- act
- .run
- steps
- steps
- .parse
- MuseProfiles
- .makeImage
- VeoException
- TempMailPlusInbox
- RefFolderImport.vue
- Api888Pool
- VeoLoginService
- Api888Exception
- BotsdClient
- LikemmoClient
- Api888ImageHosts
- UpdateService
- FlowRpcGate
- useApi888Accounts.js
- useVeo.js
- BotsdService
- VippromptCard.vue
- ImageDecode.java
- ListCacheResetFilter.java
- VeoFallbackTest
- App.vue
- useApi888Models.js
- .dispatch
- UI/UX Pro Max - Design Intelligence
- qc-clips.py
- Api888Accounts
- TosClient
- VeoSettings
- Parser
- ReleasePageReader
- Các bước (làm lần lượt)
- computeRowWarnings
- 3. Bản đồ code (Codebase Map)
- Api888Outage
- MuseProxyRelay
- ClipRefEditor.vue
- Studio Tool 2.0
- .save
- FileController
- ScriptFileMatcher
- Common Rules for Professional UI + Pre-Delivery Checklist
- Quick Reference
- shots.js
- UpdateBanner.vue
- .checkBalance
- VideoModel
- BM25
- ProjectFolderDialog.vue
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- search.py
- .leasesSpreadOverAccountsAndQuotaFailureMovesWork
- BoyesirVideoConfig.vue
- refresh
- .network
- ClipRunnerApi888DownloadTest
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- RefImageTab.vue
- ArkStudioApplication.java
- FlowGenerationService
- Totp
- Stack Recipes
- WebConfig.java
- SystemController
- Status
- State
- free-port.cjs
- Status
- ark.service.veo.VeoClipRunner.Hooks
- Colour Palettes
- Cách sửa
- .profilePattern
- VeoGaveUp
- .assetsNeverCrossProjects
- syncReferenceOrder
- runPicked
- refState
- ClipRefEdit.java
- .picksGoogleCookiesOnlyWhenLoggedIn
- folderName
- limitParams
- aiWriteAll
- ark:studio-tool-backend

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 201 edges
2. `Config` - 159 edges
3. `ScriptClip` - 133 edges
4. `GeneratedFile` - 119 edges
5. `ScriptReference` - 111 edges
6. `ScriptRunner` - 96 edges
7. `ScriptService` - 89 edges
8. `MuseService` - 69 edges
9. `vue` - 67 edges
10. `Json` - 65 edges

## Surprising Connections (you probably didn't know these)
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `888API: nhiều tài khoản, chia luồng (23/12/2026)` --references--> `Api888Pool`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/api888/Api888Pool.java
- `3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`)` --references--> `SchemaFixes`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/config/SchemaFixes.java
- `4. Các bước làm` --references--> `FileController`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/controller/FileController.java

## Import Cycles
- None detected.

## Communities (163 total, 48 thin omitted)

### Community 1 - "GeneratedFile"
Cohesion: 0.06
Nodes (28): BoyesirController, GenerationController, OneRouteController, VideoTaskController, VippromptController, CreateAssetGroupRequest, GeneratedFileDto, ImageGenerationRequest (+20 more)

### Community 2 - "ScriptReference"
Cohesion: 0.05
Nodes (18): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW (+10 more)

### Community 3 - "ScriptView.vue"
Cohesion: 0.02
Nodes (96): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+88 more)

### Community 4 - "ScriptService"
Cohesion: 0.05
Nodes (9): ScriptClipDto, ScriptProjectDto, JobRecordRepository, ScriptCodes, ScriptService, CachedDto, Limits, ScriptSelectedRunTest (+1 more)

### Community 5 - "ScriptRunner"
Cohesion: 0.05
Nodes (19): ClipRunnerApi888, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ClipRunnerVipprompt, ScriptRunner (+11 more)

### Community 7 - "ScriptProject"
Cohesion: 0.06
Nodes (4): ScriptProject, ClipErrorPolicy, ScriptRunChecks, VeoImageMaker

### Community 8 - "Config"
Cohesion: 0.15
Nodes (13): Config, GlobalExceptionHandler, ArkClient, ArkException, ImageGenerator, Models, SavedOutput, VideoGenerator (+5 more)

### Community 9 - "BoyesirService"
Cohesion: 0.06
Nodes (9): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest (+1 more)

### Community 10 - "ScriptClip"
Cohesion: 0.05
Nodes (8): ScriptImportResult, ScriptClip, Api888DownloadRescue, ScriptDtoParts, Source, ScriptClipWarningsTest, Api888DownloadRescueTest, HeroNameFolderImportTest

### Community 11 - "ProjectFolderService"
Cohesion: 0.06
Nodes (10): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+2 more)

### Community 12 - "design_system.py"
Cohesion: 0.05
Nodes (34): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+26 more)

### Community 13 - ".write"
Cohesion: 0.07
Nodes (11): MuseAccountPicker, MuseLoginSteps, MusePage, Exhausted, NotLoggedIn, QuotaReached, RegionBlocked, Result (+3 more)

### Community 14 - "api.js"
Cohesion: 0.04
Nodes (51): api, fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full (+43 more)

### Community 15 - "MuseAccounts"
Cohesion: 0.10
Nodes (4): MuseAccounts, Account, MuseRotation, MuseAccountsSafeSaveTest

### Community 16 - "org.junit.jupiter.api.Test"
Cohesion: 0.05
Nodes (11): FlowErrorsFriendlyTest, Api888HostTest, Api888ImageHostsTest, Api888PromptLimitTest, Api888RelinkRotationTest, ImageParallelLimitTest, MuseProxyRelayTest, MuseServiceTest (+3 more)

### Community 17 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 18 - "OneRouteService"
Cohesion: 0.07
Nodes (8): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteServiceTest

### Community 19 - "VeoAccountService"
Cohesion: 0.09
Nodes (11): VeoAccountController, VeoAccountDto, VeoAccountRequest, Type, FREE, PRO, ULTRA, VeoAccountService (+3 more)

### Community 20 - "validate_data.py"
Cohesion: 0.08
Nodes (41): _object_without_duplicates(), parse_decision_rules(), _validate_action(), _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract() (+33 more)

### Community 21 - "ScriptProjectController"
Cohesion: 0.08
Nodes (6): ScriptProjectController, ScriptFileMatchDto, ScriptReferenceDto, ScriptReferenceUpdateRequest, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm

### Community 22 - "useMuse.js"
Cohesion: 0.06
Nodes (46): newestFirst, page, pageSize, removeSelected(), rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll } (+38 more)

### Community 23 - "org.springframework.stereotype.Service"
Cohesion: 0.06
Nodes (3): FlowErrors, ScriptBlockAnalyzer, AppChromeCleaner

### Community 24 - "FileLibraryService"
Cohesion: 0.09
Nodes (4): FileLibraryService, Deleted, ThumbnailService, MoveOverStaleRowTest

### Community 26 - "ScriptImportService"
Cohesion: 0.13
Nodes (9): ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip, ParsedRef (+1 more)

### Community 27 - "VippromptService"
Cohesion: 0.08
Nodes (6): VippromptClient, VippromptException, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 28 - "StatusBadge.vue"
Cohesion: 0.05
Nodes (39): checking, clear(), emit, form, props, save(), saving, status (+31 more)

### Community 29 - "ScriptReference.java"
Cohesion: 0.11
Nodes (7): JobRecord, Status, CANCELLED, FAILED, RUNNING, SUCCEEDED, VeoUpload

### Community 30 - "Api888Client"
Cohesion: 0.09
Nodes (3): Api888Client, Multipart, Api888ImageTest

### Community 31 - "vue"
Cohesion: 0.07
Nodes (32): ctx, ctx, ctx, ctx, ctx, dots, providerMissing, seedanceUsed (+24 more)

### Community 32 - "TasksView.vue"
Cohesion: 0.05
Nodes (28): formatTime(), emit, job, logBox, poll(), pollError, props, useAsync() (+20 more)

### Community 33 - "AssetsView.vue"
Cohesion: 0.06
Nodes (33): emit, imageUrls, props, push(), refs, remove(), router, toggle() (+25 more)

### Community 34 - "JobDto"
Cohesion: 0.08
Nodes (3): AssetController, JobDto, Params

### Community 35 - "preview.py"
Cohesion: 0.07
Nodes (23): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+15 more)

### Community 36 - "VeoAccountPool"
Cohesion: 0.11
Nodes (9): VeoController, AccountTask, VeoAccountPool, Kind, IMAGE, VIDEO, VeoModels, VeoModel (+1 more)

### Community 37 - ".str"
Cohesion: 0.11
Nodes (3): AssetApi, OpenApiClient, AssetLibraryService

### Community 38 - "element-plus"
Cohesion: 0.07
Nodes (35): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+27 more)

### Community 39 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.08
Nodes (5): SettingsController, ConnectionTestDto, SettingsDto, SettingsUpdateRequest, SettingsService

### Community 40 - ".get"
Cohesion: 0.13
Nodes (5): FakeConfig, FakeConfig, FakeConfig, FakeConfig, FakeConfig

### Community 41 - "FlowCaptchaService"
Cohesion: 0.10
Nodes (4): VeoFlowController, ChromeLauncher, FlowCaptchaService, Worker

### Community 42 - "FlowSessionService"
Cohesion: 0.11
Nodes (6): FlowClient, Credits, java.net.Authenticator, RpcFrame, FlowSession, FlowSessionService

### Community 43 - ".generate"
Cohesion: 0.07
Nodes (9): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _pattern_is_landing(), _resolve_dial(), _style_is_blur_heavy() (+1 more)

### Community 45 - ".path"
Cohesion: 0.13
Nodes (5): ImageModel, Api888ModelSpecs, VippromptCatalog, ImageModel, Api888ImageSizeTest

### Community 46 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 47 - "BoyesirVideoForm.vue"
Cohesion: 0.07
Nodes (30): emit, error, families, family, form, keySet, loadingModels, model (+22 more)

### Community 49 - "JobService"
Cohesion: 0.13
Nodes (4): JobController, JobContext, JobService, Work

### Community 51 - "DesktopLauncher"
Cohesion: 0.11
Nodes (4): AppVersion, DesktopLauncher, DesktopLauncherRedirectTest, InstalledCopyRedirectTest

### Community 52 - "FlowImageRequests"
Cohesion: 0.12
Nodes (4): FlowImageRequests, ImageModel, ModelCatalogService, ModelCatalogTest

### Community 53 - "Api888Service"
Cohesion: 0.09
Nodes (7): Api888Service, Fallback, HostedUrl, Model, Unreadable, Upload, Api888ClientTest

### Community 55 - "FlowException"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 56 - "VeoAccountsPanel.vue"
Cohesion: 0.07
Nodes (27): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+19 more)

### Community 57 - "SchemaFixes"
Cohesion: 0.07
Nodes (23): SchemaFixes, SchemaFixesTest, 1. Mục tiêu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+15 more)

### Community 58 - "VeoAccount"
Cohesion: 0.12
Nodes (8): VeoAccount, Status, ACTIVE, EXPIRED, UNKNOWN, VeoAccountKeeper, Bench, VeoAccountKeeperCreditsTest

### Community 59 - ".buildBody"
Cohesion: 0.11
Nodes (9): Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, Params (+1 more)

### Community 60 - "act"
Cohesion: 0.07
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 61 - ".run"
Cohesion: 0.15
Nodes (6): FlowVideoService, Request, Result, VeoClipRunner, Hooks, Result

### Community 62 - "steps"
Cohesion: 0.06
Nodes (31): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+23 more)

### Community 63 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 64 - ".parse"
Cohesion: 0.11
Nodes (5): MuseMailboxes, Parsed, MuseHotmailTest, MuseTempMailPlusTest, MuseAccountsTest

### Community 66 - ".makeImage"
Cohesion: 0.16
Nodes (4): Api888ImageTasks, ImageJobMemo, OneRouteImageResumeTest, Memo

### Community 67 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 68 - "TempMailPlusInbox"
Cohesion: 0.12
Nodes (4): OtpMailbox, TempMailInbox, ChromeReader, TempMailPlusInbox

### Community 69 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (26): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+18 more)

### Community 70 - "Api888Pool"
Cohesion: 0.17
Nodes (5): Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 71 - "VeoLoginService"
Cohesion: 0.13
Nodes (3): VeoLoginService, AutoFill, Job

### Community 72 - "Api888Exception"
Cohesion: 0.12
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 73 - "BotsdClient"
Cohesion: 0.15
Nodes (3): BotsdClient, BotsdException, BotsdClientTest

### Community 74 - "LikemmoClient"
Cohesion: 0.18
Nodes (6): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox

### Community 75 - "Api888ImageHosts"
Cohesion: 0.17
Nodes (3): Api888ImageHosts, Multipart, Api888RelinkDemoteTest

### Community 76 - "UpdateService"
Cohesion: 0.19
Nodes (4): UpdateService, Release, Status, UpdateServiceTest

### Community 77 - "FlowRpcGate"
Cohesion: 0.14
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 78 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 79 - "useVeo.js"
Cohesion: 0.10
Nodes (22): veo, accountOptions, effectiveThreads, { list: IMAGE_MODELS }, model, perAccount, props, usableCount (+14 more)

### Community 80 - "BotsdService"
Cohesion: 0.13
Nodes (3): BotsdService, BotsdModel, Call

### Community 81 - "VippromptCard.vue"
Cohesion: 0.11
Nodes (22): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+14 more)

### Community 82 - "ImageDecode.java"
Cohesion: 0.10
Nodes (5): FlowImages, ImageDecode, Decoded, ImageDecodeTest, PamLocationBoardTest

### Community 83 - "ListCacheResetFilter.java"
Cohesion: 0.20
Nodes (4): ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter, LocalOriginFilterTest

### Community 85 - "App.vue"
Cohesion: 0.13
Nodes (17): BULBS, groups, lights, route, settings, ui, canvas, draw() (+9 more)

### Community 86 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 88 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 89 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 90 - "Api888Accounts"
Cohesion: 0.23
Nodes (6): Api888Accounts, Account, State, BAD_KEY, NO_MONEY, OK

### Community 96 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 97 - "computeRowWarnings"
Cohesion: 0.13
Nodes (16): botsdModelName(), computeRowWarnings(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), fitOfCached() (+8 more)

### Community 98 - "3. Bản đồ code (Codebase Map)"
Cohesion: 0.15
Nodes (10): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), ArchitectureMapTest, Backend (Spring Boot 3 + Java 17) (+2 more)

### Community 99 - "Api888Outage"
Cohesion: 0.24
Nodes (4): Api888Outage, Decision, State, Api888OutageTest

### Community 100 - "MuseProxyRelay"
Cohesion: 0.27
Nodes (3): MuseProxyRelay, Relay, Spec

### Community 101 - "ClipRefEditor.vue"
Cohesion: 0.15
Nodes (9): byCode, emit, escapeRe(), list, options, picking, props, set() (+1 more)

### Community 102 - "Studio Tool 2.0"
Cohesion: 0.13
Nodes (14): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+6 more)

### Community 104 - "FileController"
Cohesion: 0.21
Nodes (3): FileController, ZipExport, Item

### Community 105 - "ScriptFileMatcher"
Cohesion: 0.23
Nodes (8): Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn, Ref

### Community 106 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 107 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 108 - "shots.js"
Cohesion: 0.14
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 109 - "UpdateBanner.vue"
Cohesion: 0.24
Nodes (13): formatSize(), announce(), available, checking, checkNow(), install(), load(), open (+5 more)

### Community 113 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 114 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 115 - "BotsdCard.vue"
Cohesion: 0.20
Nodes (9): checking, emit, form, loading, login(), logout(), MODELS, props (+1 more)

### Community 116 - "search.py"
Cohesion: 0.22
Nodes (3): format_output(), _require_design_system(), validate_args()

### Community 119 - "BoyesirVideoConfig.vue"
Cohesion: 0.27
Nodes (8): ctx, families, { models, family, load }, shown, family, load(), models, useBoyesirModels()

### Community 120 - "refresh"
Cohesion: 0.20
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 121 - ".network"
Cohesion: 0.28
Nodes (5): Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

### Community 124 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 125 - "RefImageTab.vue"
Cohesion: 0.29
Nodes (6): ctx, current, options, source, sourceOf(), SOURCES

### Community 129 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 132 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 133 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 134 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 135 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 137 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 138 - "Cách sửa"
Cohesion: 0.40
Nodes (4): Chưa làm (để sau nếu cần), Cách sửa, Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026), Vấn đề

### Community 142 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 143 - "runPicked"
Cohesion: 0.50
Nodes (4): clearSelection(), runPicked(), runScenes(), runSelectedClips()

### Community 144 - "refState"
Cohesion: 0.50
Nodes (4): refGroups, refState(), refSummary, sortedRefs

### Community 147 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 148 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1099 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **48 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ScriptRunner` connect `ScriptRunner` to `map`, `GeneratedFile`, `ScriptReference`, `ScriptService`, `ScriptProject`, `Config`, `BoyesirService`, `ScriptClip`, `OneRouteService`, `ScriptProjectController`, `org.springframework.stereotype.Service`, `FileLibraryService`, `MuseService`, `VippromptService`, `.str`, `Api888Service`, `VeoAccount`, `.run`, `Api888Pool`, `BotsdService`, `.dispatch`, `Các bước (làm lần lượt)`, `Api888Outage`, `Studio Tool 2.0`?**
  _High betweenness centrality (0.053) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptClip` (e.g. with `.dropsStoredModelLimitWarnings()` and `.onlyModelLimitMeansNoWarning()`) actually correct?**
  _`ScriptClip` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `map` be split into smaller, more focused modules?**
  _Cohesion score 0.08439007967680395 - nodes in this community are weakly interconnected._
- **Why does `Config` connect `Config` to `map`, `GeneratedFile`, `ScriptReference`, `ScriptService`, `ScriptRunner`, `list`, `BoyesirService`, `.write`, `MuseAccounts`, `OneRouteService`, `org.springframework.stereotype.Service`, `FileLibraryService`, `MuseService`, `VippromptService`, `JobDto`, `.str`, `org.springframework.web.bind.annotation.GetMapping`, `.get`, `DesktopShell.java`, `JobService`, `org.springframework.web.bind.annotation.PostMapping`, `Api888Service`, `Api888Pool`, `BotsdService`, `Api888Accounts`, `VeoSettings`, `.save`, `.leasesSpreadOverAccountsAndQuotaFailureMovesWork`, `FlowGenerationService`?**
  _High betweenness centrality (0.049) - this node is a cross-community bridge._
- **Should `GeneratedFile` be split into smaller, more focused modules?**
  _Cohesion score 0.05682951146560319 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `map`, `GeneratedFile`, `ScriptReference`, `ScriptService`, `ScriptRunner`, `list`, `Config`, `ScriptClip`, `ProjectFolderService`, `org.junit.jupiter.api.Test`, `ScriptProjectController`, `org.springframework.stereotype.Service`, `FileLibraryService`, `ScriptImportService`, `ScriptReference.java`, `VeoAccountPool`, `DesktopShell.java`, `.run`, `VeoFallbackTest`, `.dispatch`, `Status`, `.assetsNeverCrossProjects`?**
  _High betweenness centrality (0.037) - this node is a cross-community bridge._