# Graph Report - Studio_Tool  (2026-12-29)

## Corpus Check
- 372 files · ~280,320 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 13 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4783 nodes · 15611 edges · 222 communities (118 shown, 104 thin omitted)
- Extraction: 84% EXTRACTED · 16% INFERRED · 0% AMBIGUOUS · INFERRED: 2552 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `7e8a3f67`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- map
- ScriptView.vue
- StatusBadge.vue
- ScriptReference
- ScriptService
- AssetsView.vue
- ScriptSelectedRunTest
- FileLibraryService.java
- api.js
- lombok.RequiredArgsConstructor
- path
- .toDto
- ClipRunnerApi888DownloadTest
- design_system.py
- ScriptRunner
- FlowImageRequests
- core.py
- ScriptClipRepository
- .write
- FlowVideoService
- ScriptImportService
- useMuse.js
- VeoLoginService
- validate_data.py
- .str
- VeoAccountPool
- JobDto
- VeoAccount
- vue
- instant
- MuseService
- FlowSession
- Api888Outage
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
- ArkClient
- steps
- BoyesirClient
- .buildBody
- App.vue
- VeoAccountsPanel.vue
- DesktopLauncher
- org.springframework.http.ResponseEntity
- ScriptCodes.java
- preview.py
- ScriptClip
- act
- VeoFallbackTest.java
- Api888Exception
- VippromptCatalog
- VeoFallbackTest
- RefFolderImport.vue
- org.junit.jupiter.api.Test
- .parse
- MuseProfiles
- ModelCatalogService
- .checkBalance
- .parse
- LikemmoClient
- VeoException
- FlowRpcGate
- useApi888Accounts.js
- useVeo.js
- BotsdService
- VippromptCard.vue
- .get
- UpdateService
- with
- ChristmasSnow.vue
- Api888Service
- Config
- Api888Accounts
- Api888ImageHosts
- ListCacheResetFilter.java
- .run
- MuseProxyRelay
- SchemaFixes
- useApi888Models.js
- BoyesirVideoForm.vue
- .leasesSpreadOverAccountsAndQuotaFailureMovesWork
- UI/UX Pro Max - Design Intelligence
- qc-clips.py
- FileLibraryService
- ScriptFileMatcher
- DesktopShell
- .manualGenerate
- TosClient
- .save
- Api888Pool
- B. Tính năng theo từng nguồn video
- element-plus
- Các bước (làm lần lượt)
- SystemController
- computeRowWarnings
- ClipRefEditor.vue
- Studio Tool 2.0
- Common Rules for Professional UI + Pre-Delivery Checklist
- Quick Reference
- shots.js
- ArchitectureMapTest
- BM25
- ProjectFolderDialog.vue
- .ensureActiveAsset
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- VeoSettings
- .imageLimit
- Status
- search.py
- api.js
- .network
- VeoAccountKeeper
- refresh
- RefPicker.vue
- Totp
- ArkStudioApplication.java
- Stack Recipes
- TosClient.java
- WebConfig.java
- Status
- State
- free-port.cjs
- Status
- ark.service.veo.VeoClipRunner.Hooks
- Colour Palettes
- VeoGaveUp
- RunConfigPanel.vue
- MuseRotation
- syncReferenceOrder
- runPicked
- refState
- folderName
- limitParams
- Api888Pool
- aiWriteAll
- LibraryView.vue
- ark:studio-tool-backend
- .refCheck
- Parser
- ImageStatus
- Api888ImageTest
- Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án
- MuseTempMailPlusTest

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
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java
- `888API: nhiều tài khoản, chia luồng (23/12/2026)` --references--> `Api888Pool`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/service/api888/Api888Pool.java
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `How this project applies the rules` --references--> `ScriptRunner`  [INFERRED]
  CLAUDE.md → backend/src/main/java/ark/service/ScriptRunner.java
- `3.1 Dữ liệu` --references--> `ScriptRunner`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/service/ScriptRunner.java

## Import Cycles
- None detected.

## Communities (222 total, 104 thin omitted)

### Community 0 - "map"
Cohesion: 0.08
Nodes (3): Json, FlowErrors, ClipRefEdit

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
Nodes (14): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, Kind, CHARACTER, LOCATION, OTHER, PROP, ImageErrorPolicy (+6 more)

### Community 4 - "ScriptService"
Cohesion: 0.04
Nodes (12): ScriptProjectController, ScriptClipDto, ScriptFileMatchDto, ScriptProjectDto, ScriptReferenceDto, ScriptRunClipsRequest, JobRecordRepository, ScriptCodes (+4 more)

### Community 5 - "AssetsView.vue"
Cohesion: 0.10
Nodes (15): refFromAsset(), activeSelection(), assets, createGroup(), groups, jobId, loadAll(), query (+7 more)

### Community 6 - "ScriptSelectedRunTest"
Cohesion: 0.17
Nodes (5): ScriptSelectedRunTest, Chưa làm (để sau nếu cần), Cách sửa, Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026), Vấn đề

### Community 8 - "api.js"
Cohesion: 0.05
Nodes (39): api, emit, imageUrls, props, push(), refs, remove(), router (+31 more)

### Community 9 - "lombok.RequiredArgsConstructor"
Cohesion: 0.10
Nodes (11): AssetController, BoyesirController, GenerationController, JobController, OneRouteController, VideoTaskController, VippromptController, ScriptReferenceUpdateRequest (+3 more)

### Community 11 - ".toDto"
Cohesion: 0.07
Nodes (3): ScriptProject, ScriptRunChecks, ProjectVideoFolderTest

### Community 13 - "design_system.py"
Cohesion: 0.05
Nodes (34): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+26 more)

### Community 14 - "ScriptRunner"
Cohesion: 0.04
Nodes (14): ClipErrorPolicy, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ClipRunnerVipprompt, ScriptRunner (+6 more)

### Community 15 - "FlowImageRequests"
Cohesion: 0.06
Nodes (6): FlowImageRequests, ImageModel, FlowImages, FlowVideoRequests, FlowVideoRequestsTest, ModelCatalogTest

### Community 16 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 17 - "ScriptClipRepository"
Cohesion: 0.17
Nodes (10): GlobalExceptionHandler, ArkException, ImageGenerator, Models, SavedOutput, VideoGenerator, ScriptClipRepository, ScriptProjectRepository (+2 more)

### Community 18 - ".write"
Cohesion: 0.08
Nodes (9): MuseAccountPicker, MuseLoginSteps, MusePage, NotLoggedIn, QuotaReached, RegionBlocked, Result, SessionExpired (+1 more)

### Community 19 - "FlowVideoService"
Cohesion: 0.17
Nodes (4): FlowGenerationService, FlowVideoService, Request, Result

### Community 20 - "ScriptImportService"
Cohesion: 0.09
Nodes (12): ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip (+4 more)

### Community 21 - "useMuse.js"
Cohesion: 0.06
Nodes (48): newestFirst, page, pageSize, removeSelected(), rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll } (+40 more)

### Community 22 - "VeoLoginService"
Cohesion: 0.08
Nodes (8): VeoAccountController, VeoAccountDto, VeoAccountRequest, FlowSessionService, VeoLoginService, AutoFill, Job, FlowSessionServiceTest

### Community 23 - "validate_data.py"
Cohesion: 0.08
Nodes (41): _object_without_duplicates(), parse_decision_rules(), _validate_action(), _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract() (+33 more)

### Community 24 - ".str"
Cohesion: 0.14
Nodes (3): ConnectionTestDto, AssetApi, OpenApiClient

### Community 25 - "VeoAccountPool"
Cohesion: 0.11
Nodes (9): VeoController, AccountTask, VeoAccountPool, Kind, IMAGE, VIDEO, VeoImageMaker, VeoModel (+1 more)

### Community 26 - "JobDto"
Cohesion: 0.09
Nodes (5): JobDto, PushFilesRequest, JobContext, JobService, Work

### Community 27 - "VeoAccount"
Cohesion: 0.10
Nodes (9): VeoAccount, Type, FREE, PRO, ULTRA, VeoAccountRepository, VeoAccountService, VeoCookieStore (+1 more)

### Community 28 - "vue"
Cohesion: 0.07
Nodes (32): ctx, ctx, ctx, families, { models, family, load }, shown, ctx, ACCOUNT_PAGE (+24 more)

### Community 29 - "instant"
Cohesion: 0.10
Nodes (7): JobRecord, Status, CANCELLED, FAILED, RUNNING, SUCCEEDED, VeoUpload

### Community 30 - "MuseService"
Cohesion: 0.12
Nodes (3): MuseService, ChromeCdp, WebSocket.Listener

### Community 31 - "FlowSession"
Cohesion: 0.13
Nodes (5): FlowClient, Credits, java.net.Authenticator, RpcFrame, FlowSession

### Community 32 - "Api888Outage"
Cohesion: 0.29
Nodes (4): Api888Outage, Decision, State, Api888OutageTest

### Community 33 - "OneRouteService"
Cohesion: 0.06
Nodes (10): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteImageResumeTest (+2 more)

### Community 34 - ".generate"
Cohesion: 0.07
Nodes (9): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _pattern_is_landing(), _resolve_dial(), _style_is_blur_heavy() (+1 more)

### Community 35 - "VippromptService"
Cohesion: 0.09
Nodes (6): VippromptClient, VippromptException, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 36 - "MuseAccounts"
Cohesion: 0.14
Nodes (3): MuseAccounts, Account, MuseAccountsSafeSaveTest

### Community 37 - "FlowCaptchaService"
Cohesion: 0.09
Nodes (4): VeoFlowController, ChromeLauncher, FlowCaptchaService, Worker

### Community 38 - "ProjectFolderService"
Cohesion: 0.08
Nodes (11): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+3 more)

### Community 40 - "Api888Client"
Cohesion: 0.08
Nodes (7): Api888Client, Multipart, Api888ImageTasks, ImageJobMemo, Api888SubmitRejected, Api888Uncertain, Api888ClientTest

### Community 42 - "FlowException"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 43 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 44 - "TempMailPlusInbox"
Cohesion: 0.12
Nodes (4): OtpMailbox, TempMailInbox, ChromeReader, TempMailPlusInbox

### Community 46 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 47 - "BoyesirClient"
Cohesion: 0.07
Nodes (8): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest

### Community 48 - ".buildBody"
Cohesion: 0.09
Nodes (10): Params, Media, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel (+2 more)

### Community 49 - "App.vue"
Cohesion: 0.05
Nodes (44): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+36 more)

### Community 50 - "VeoAccountsPanel.vue"
Cohesion: 0.07
Nodes (27): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+19 more)

### Community 51 - "DesktopLauncher"
Cohesion: 0.11
Nodes (4): AppVersion, DesktopLauncher, DesktopLauncherRedirectTest, InstalledCopyRedirectTest

### Community 53 - "ScriptCodes.java"
Cohesion: 0.08
Nodes (18): CreateAssetGroupRequest, GeneratedFileDto, ImageGenerationRequest, PageResponse, PushUrlRequest, ScriptClipUpdateRequest, ScriptFileMatchRequest, FileItem (+10 more)

### Community 54 - "preview.py"
Cohesion: 0.07
Nodes (23): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+15 more)

### Community 55 - "ScriptClip"
Cohesion: 0.06
Nodes (5): ScriptClip, Api888DownloadRescue, ClipRunnerApi888, ScriptDtoParts, ScriptClipWarningsTest

### Community 56 - "act"
Cohesion: 0.07
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 57 - "VeoFallbackTest.java"
Cohesion: 0.10
Nodes (4): FolderDeletedFilesTest, FakeConfig, MoveOverStaleRowTest, FakeConfig

### Community 58 - "Api888Exception"
Cohesion: 0.12
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 59 - "VippromptCatalog"
Cohesion: 0.14
Nodes (5): ImageModel, VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 61 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (26): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+18 more)

### Community 62 - "org.junit.jupiter.api.Test"
Cohesion: 0.04
Nodes (15): LocalOriginFilterTest, FlowErrorsFriendlyTest, Api888DownloadRescueTest, Api888HostTest, Api888ImageHostsTest, Api888ImageSizeTest, Api888PromptLimitTest, Api888RelinkRotationTest (+7 more)

### Community 63 - ".parse"
Cohesion: 0.15
Nodes (3): MuseMailboxes, Parsed, MuseAccountsTest

### Community 68 - "LikemmoClient"
Cohesion: 0.18
Nodes (7): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox, MuseHotmailTest

### Community 69 - "VeoException"
Cohesion: 0.13
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 70 - "FlowRpcGate"
Cohesion: 0.19
Nodes (6): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State

### Community 71 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 72 - "useVeo.js"
Cohesion: 0.08
Nodes (28): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+20 more)

### Community 73 - "BotsdService"
Cohesion: 0.07
Nodes (11): SettingsController, BotsdService, BotsdModel, Call, Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song (+3 more)

### Community 75 - "VippromptCard.vue"
Cohesion: 0.11
Nodes (22): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+14 more)

### Community 76 - ".get"
Cohesion: 0.12
Nodes (3): AssetLibraryService, FakeConfig, FakeConfig

### Community 77 - "UpdateService"
Cohesion: 0.20
Nodes (4): UpdateService, Release, Status, UpdateServiceTest

### Community 78 - "with"
Cohesion: 0.08
Nodes (26): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+18 more)

### Community 79 - "ChristmasSnow.vue"
Cohesion: 0.39
Nodes (7): canvas, draw(), flake(), flakes, onVisibility(), resize(), step()

### Community 80 - "Api888Service"
Cohesion: 0.10
Nodes (6): Api888Service, Fallback, HostedUrl, Model, Unreadable, Upload

### Community 81 - "Config"
Cohesion: 0.11
Nodes (7): Config, SettingsDto, SettingsUpdateRequest, TextModel, ScriptBlockAnalyzer, ScriptPromptWriter, SettingsService

### Community 82 - "Api888Accounts"
Cohesion: 0.26
Nodes (6): Api888Accounts, Account, State, BAD_KEY, NO_MONEY, OK

### Community 83 - "Api888ImageHosts"
Cohesion: 0.17
Nodes (3): Api888ImageHosts, Multipart, Api888RelinkDemoteTest

### Community 84 - "ListCacheResetFilter.java"
Cohesion: 0.23
Nodes (3): ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter

### Community 85 - ".run"
Cohesion: 0.23
Nodes (5): VeoClipRunner, Hooks, Result, VeoModels, VeoPromptBuilder

### Community 86 - "MuseProxyRelay"
Cohesion: 0.24
Nodes (3): MuseProxyRelay, Relay, Spec

### Community 87 - "SchemaFixes"
Cohesion: 0.15
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 88 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 89 - "BoyesirVideoForm.vue"
Cohesion: 0.07
Nodes (30): emit, error, families, family, form, keySet, loadingModels, model (+22 more)

### Community 91 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 92 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 93 - "FileLibraryService"
Cohesion: 0.11
Nodes (6): FileController, FileLibraryService, Deleted, ThumbnailService, ZipExport, Item

### Community 94 - "ScriptFileMatcher"
Cohesion: 0.38
Nodes (3): ScriptFileMatcher, FileIn, Ref

### Community 99 - "Api888Pool"
Cohesion: 0.24
Nodes (4): Kind, IMAGE, VIDEO, Lease

### Community 100 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.15
Nodes (11): A. Thư viện ảnh riêng cho từng dự án, B0. Bảng so sánh (theo tài liệu từng API), B1. Cấu hình chạy: hiện / ẩn theo nguồn, B2. Tab Ảnh tham chiếu: hiện / ẩn theo nguồn, B3. Danh sách clip / chạy clip, B4. Video / âm thanh tham chiếu, B5. Trang Cài đặt, B. Tính năng theo từng nguồn video (+3 more)

### Community 101 - "element-plus"
Cohesion: 0.07
Nodes (26): checking, clear(), emit, form, props, save(), saving, status (+18 more)

### Community 102 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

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
Cohesion: 0.15
Nodes (10): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), ArchitectureMapTest, Backend (Spring Boot 3 + Java 17) (+2 more)

### Community 112 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 114 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 116 - ".imageLimit"
Cohesion: 0.10
Nodes (5): ImageDecode, Decoded, ImageDecodeTest, ImageParallelLimitTest, PamLocationBoardTest

### Community 117 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 118 - "search.py"
Cohesion: 0.22
Nodes (3): format_output(), _require_design_system(), validate_args()

### Community 120 - "api.js"
Cohesion: 0.09
Nodes (25): formatSize(), checking, emit, form, loading, login(), logout(), MODELS (+17 more)

### Community 121 - ".network"
Cohesion: 0.24
Nodes (5): Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

### Community 122 - "VeoAccountKeeper"
Cohesion: 0.32
Nodes (3): VeoAccountKeeper, Bench, VeoAccountKeeperCreditsTest

### Community 123 - "refresh"
Cohesion: 0.20
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 124 - "RefPicker.vue"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 131 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 132 - "TosClient.java"
Cohesion: 0.12
Nodes (5): name, on, workflow_dispatch, permissions, contents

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

### Community 148 - "RunConfigPanel.vue"
Cohesion: 0.13
Nodes (12): ctx, ctx, current, options, source, sourceOf(), SOURCES, ctx (+4 more)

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

### Community 157 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 227 - "ImageStatus"
Cohesion: 0.22
Nodes (7): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED

### Community 236 - "Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án"
Cohesion: 0.29
Nodes (6): 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `NONE`, `NOT_SENT`, `MAYBE_SENT`, `SCENES` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1157 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **104 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `Config` to `map`, `ScriptReference`, `ScriptService`, `FileLibraryService.java`, `lombok.RequiredArgsConstructor`, `path`, `ScriptRunner`, `ScriptClipRepository`, `FlowVideoService`, `.str`, `JobDto`, `MuseService`, `OneRouteService`, `VippromptService`, `.status`, `BoyesirClient`, `ScriptCodes.java`, `VeoFallbackTest.java`, `BotsdService`, `.get`, `Api888Service`, `.leasesSpreadOverAccountsAndQuotaFailureMovesWork`, `FileLibraryService`, `DesktopShell`, `.manualGenerate`, `.save`, `VeoSettings`, `TosClient.java`, `MuseRotation`, `Api888Pool`?**
  _High betweenness centrality (0.046) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptClip` (e.g. with `.dropsStoredModelLimitWarnings()` and `.onlyModelLimitMeansNoWarning()`) actually correct?**
  _`ScriptClip` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `NONE`, `NOT_SENT` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `map` be split into smaller, more focused modules?**
  _Cohesion score 0.07810894141829394 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `.toDto` to `map`, `ScriptReference`, `ScriptService`, `ScriptSelectedRunTest`, `ScriptRunner`, `ScriptClipRepository`, `ScriptImportService`, `VeoAccountPool`, `instant`, `ProjectFolderService`, `ScriptCodes.java`, `ScriptClip`, `VeoFallbackTest.java`, `VeoFallbackTest`, `.run`, `DesktopShell`, `.ensureActiveAsset`, `.imageLimit`, `Status`, `.refCheck`, `Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án`?**
  _High betweenness centrality (0.031) - this node is a cross-community bridge._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.01769641495041953 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `map`, `ScriptReference`, `ScriptService`, `ScriptSelectedRunTest`, `FileLibraryService.java`, `lombok.RequiredArgsConstructor`, `.toDto`, `ScriptClipRepository`, `MuseService`, `Api888Outage`, `OneRouteService`, `VippromptService`, `ProjectFolderService`, `Api888Client`, `BoyesirClient`, `ScriptClip`, `VeoFallbackTest.java`, `BotsdService`, `.get`, `Api888Service`, `Config`, `.run`, `SchemaFixes`, `FileLibraryService`, `Các bước (làm lần lượt)`, `Studio Tool 2.0`, `.ensureActiveAsset`, `VeoAccountKeeper`, `Api888Pool`, `.refCheck`, `Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án`?**
  _High betweenness centrality (0.030) - this node is a cross-community bridge._