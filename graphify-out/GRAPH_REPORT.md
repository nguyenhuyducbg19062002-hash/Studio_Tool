# Graph Report - Studio_tool  (2026-12-25)

## Corpus Check
- 351 files · ~261,440 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4265 nodes · 13703 edges · 159 communities (118 shown, 41 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1731 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `cc2ab00d`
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
- MediaKind
- TasksView.vue
- org.springframework.http.ResponseEntity
- JobDto
- standardcharsets
- ioexception
- FlowCaptchaService
- AssetsView.vue
- lombok.RequiredArgsConstructor
- .dispatch
- FlowVideoRequests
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
- org.springframework.stereotype.Component
- VeoAccountKeeper
- vue
- vue
- AssetLibraryService
- RefFolderImport.vue
- .str
- .parse
- FlowRpcGate
- App.vue
- ScriptFileMatcher
- qc-clips.py
- UpdateService
- AssetApi
- BoyesirService
- OneRouteService
- VeoAccountPool
- FileGrid.vue
- with
- TosClient
- DesktopShell
- SettingsView.vue
- .makeImage
- FileLibraryService
- FlowException
- .all
- instant
- validate_data.py
- org.springframework.web.bind.annotation.PostMapping
- ImageDecode.java
- ScriptProjectController
- BotsdClient
- .generate
- .findByProjectIdOrderBySeq
- useApi888Models.js
- DesktopLauncher
- ScriptRunner
- TempMailPlusInbox
- .status
- FlowImageRequests
- ScriptReferenceRepository
- .pathOf
- ScriptReference
- preview.py
- .parse
- ChromeCdp
- .otpAttempt
- No Slop UI
- MuseAccountsTest
- .imageLimit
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
- FileController.java
- BM25
- Các bước (làm lần lượt)
- Status
- Api888Accounts
- org.springframework.web.bind.annotation.GetMapping
- org.junit.jupiter.api.Test
- JobContext
- refresh
- WebConfig.java
- Config
- BoyesirCard.vue
- .network
- ArkException
- reasoning_contract.py
- FlowCaptchaService
- ScriptImportService.java
- State
- ArchitectureMapTest
- ark.service.veo.VeoClipRunner.Hooks
- Stack Recipes
- Cách sửa
- StatusBadge.vue
- Status
- free-port.cjs
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- com.sun.net.httpserver.HttpExchange
- VeoFallbackTest
- ScriptBlockAnalyzer
- syncReferenceOrder
- VeoGaveUp
- Api888Service
- runPicked
- refState
- .picksGoogleCookiesOnlyWhenLoggedIn
- Status
- folderName
- limitParams
- MuseServiceTest
- ark:studio-tool-backend
- Colour Palettes
- .getPasswordAuthentication
- Status
- .from
- Totp
- .parseRelease
- push

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 159 edges
2. `Config` - 146 edges
3. `GeneratedFile` - 98 edges
4. `ScriptReference` - 93 edges
5. `ScriptClip` - 92 edges
6. `ScriptRunner` - 87 edges
7. `ScriptService` - 78 edges
8. `vue` - 64 edges
9. `Json` - 59 edges
10. `FileLibraryService` - 58 edges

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

## Communities (159 total, 41 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (90): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+82 more)

### Community 1 - "ScriptService"
Cohesion: 0.07
Nodes (8): ScriptClipUpdateRequest, ScriptProjectDto, ScriptRunClipsRequest, ScriptCodes, ScriptDtoParts, ScriptService, ScriptSelectedRunTest, FakeConfig

### Community 2 - "ArkClient"
Cohesion: 0.08
Nodes (11): Params, Media, ImageModel, VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT (+3 more)

### Community 4 - "Api888Exception"
Cohesion: 0.11
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.11
Nodes (11): ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip (+3 more)

### Community 6 - "lombok.Data"
Cohesion: 0.14
Nodes (9): CreateAssetGroupRequest, PushUrlRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest, SettingsUpdateRequest (+1 more)

### Community 7 - "MediaKind"
Cohesion: 0.08
Nodes (9): GeneratedFileDto, ScriptClipDto, MediaKind, AUDIO, IMAGE, VIDEO, GeneratedFileRepository, JobRecordRepository (+1 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.07
Nodes (18): formatTime(), emit, job, logBox, poll(), pollError, props, useAsync() (+10 more)

### Community 10 - "JobDto"
Cohesion: 0.09
Nodes (9): AssetController, JobController, VideoTaskController, ImageGenerationRequest, JobDto, PageResponse, PushFilesRequest, JobService (+1 more)

### Community 11 - "standardcharsets"
Cohesion: 0.11
Nodes (3): name, permissions, contents

### Community 14 - "AssetsView.vue"
Cohesion: 0.10
Nodes (15): refFromAsset(), activeSelection(), assets, createGroup(), groups, jobId, loadAll(), query (+7 more)

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.25
Nodes (4): Api888AccountController, BoyesirController, GenerationController, OneRouteController

### Community 16 - ".dispatch"
Cohesion: 0.06
Nodes (9): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED, RefCheck (+1 more)

### Community 19 - "Session"
Cohesion: 0.11
Nodes (6): MuseAccountPicker, MuseLoginSteps, MusePage, NotLoggedIn, Result, Session

### Community 20 - "ProjectFolderService"
Cohesion: 0.08
Nodes (12): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+4 more)

### Community 21 - "OneRouteCard.vue"
Cohesion: 0.07
Nodes (28): emit, error, families, family, form, keySet, loadingModels, model (+20 more)

### Community 22 - "VeoAccountService"
Cohesion: 0.10
Nodes (10): VeoAccountDto, VeoAccountRequest, Type, FREE, PRO, ULTRA, VeoAccountService, VeoCookieStore (+2 more)

### Community 23 - "api"
Cohesion: 0.05
Nodes (51): api, fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full (+43 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.09
Nodes (24): veo, accountOptions, effectiveThreads, { list: IMAGE_MODELS }, model, perAccount, props, usableCount (+16 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.10
Nodes (7): MuseMailboxes, MuseAccounts, Account, Parsed, MuseAccountsSafeSaveTest, MuseHotmailTest, MuseTempMailPlusTest

### Community 26 - "VeoLoginService"
Cohesion: 0.20
Nodes (3): VeoLoginService, AutoFill, Job

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (27): build_design_tokens(), _css_font_family(), _detect_page_type(), _flatten_tokens(), format_markdown(), format_master_md(), format_page_override_md(), format_tokens_css() (+19 more)

### Community 28 - "Api888ImageHosts"
Cohesion: 0.18
Nodes (3): Api888ImageHosts, Multipart, Api888RelinkDemoteTest

### Community 30 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.12
Nodes (30): autoLogin, { busy, importText, assignProxies, loginAll }, doImport(), doProxies(), proxyOnlyEmpty, proxyText, text, form (+22 more)

### Community 32 - "Api888Pool"
Cohesion: 0.14
Nodes (5): Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.08
Nodes (25): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+17 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (32): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _get_bm25() (+24 more)

### Community 36 - "BoyesirClient"
Cohesion: 0.11
Nodes (3): BoyesirClient, BoyesirException, BoyesirClientTest

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 38 - "act"
Cohesion: 0.08
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 41 - "vue"
Cohesion: 0.05
Nodes (34): notReady, { status, busy, setupLog, setupRun, accounts, addOne, loginAll, connectAll, openAll, cleanProfiles }, template, ctx, ctx, ctx, ctx, families (+26 more)

### Community 42 - "vue"
Cohesion: 0.07
Nodes (31): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+23 more)

### Community 43 - "AssetLibraryService"
Cohesion: 0.10
Nodes (9): GeneratedFile, AssetLibraryService, ProjectLibraryScopeTest, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý (+1 more)

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 45 - ".str"
Cohesion: 0.09
Nodes (3): TempMailInbox, ChromeReader, ReferencesJson

### Community 46 - ".parse"
Cohesion: 0.26
Nodes (3): MuseProxyRelay, Relay, Spec

### Community 47 - "FlowRpcGate"
Cohesion: 0.14
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "App.vue"
Cohesion: 0.10
Nodes (19): BULBS, groups, lights, route, settings, ui, canvas, draw() (+11 more)

### Community 49 - "ScriptFileMatcher"
Cohesion: 0.23
Nodes (8): Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn, Ref

### Community 50 - "qc-clips.py"
Cohesion: 0.21
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "UpdateService"
Cohesion: 0.34
Nodes (3): UpdateService, Release, Status

### Community 53 - "BoyesirService"
Cohesion: 0.12
Nodes (6): BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest

### Community 54 - "OneRouteService"
Cohesion: 0.06
Nodes (10): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteImageResumeTest (+2 more)

### Community 55 - "VeoAccountPool"
Cohesion: 0.12
Nodes (8): VeoAccountPool, Bench, Kind, IMAGE, VIDEO, VeoImageMaker, VeoSettings, FlowBusySwitchTest

### Community 56 - "FileGrid.vue"
Cohesion: 0.08
Nodes (28): formatSize(), emit, imageUrls, props, push(), refs, remove(), router (+20 more)

### Community 57 - "with"
Cohesion: 0.08
Nodes (24): arch, runner, jobs, mac, runs-on, steps, strategy, include (+16 more)

### Community 60 - "SettingsView.vue"
Cohesion: 0.11
Nodes (17): checking, clear(), emit, form, props, save(), saving, status (+9 more)

### Community 62 - "FileLibraryService"
Cohesion: 0.19
Nodes (3): FileLibraryService, Deleted, MoveOverStaleRowTest

### Community 63 - "FlowException"
Cohesion: 0.09
Nodes (18): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+10 more)

### Community 65 - "instant"
Cohesion: 0.26
Nodes (3): JobRecord, VeoAccount, VeoUpload

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 67 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.11
Nodes (3): AppController, SystemController, VeoAccountController

### Community 69 - "ScriptProjectController"
Cohesion: 0.08
Nodes (3): ScriptProjectController, ScriptFileMatchDto, ScriptReferenceDto

### Community 71 - ".generate"
Cohesion: 0.07
Nodes (11): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _matches_phrase(), _pattern_is_landing(), _query_wants_app_shell() (+3 more)

### Community 72 - ".findByProjectIdOrderBySeq"
Cohesion: 0.20
Nodes (3): Limits, HeroNameFolderImportTest, FakeConfig

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 74 - "DesktopLauncher"
Cohesion: 0.13
Nodes (3): AppVersion, DesktopLauncher, DesktopLauncherRedirectTest

### Community 75 - "ScriptRunner"
Cohesion: 0.05
Nodes (17): ScriptClip, ClipErrorPolicy, ClipRunnerApi888, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo (+9 more)

### Community 78 - "FlowImageRequests"
Cohesion: 0.15
Nodes (4): FlowImageRequests, ImageModel, ModelCatalogService, ModelCatalogTest

### Community 79 - "ScriptReferenceRepository"
Cohesion: 0.19
Nodes (10): ScriptProjectUpdateRequest, ScriptRedoRequest, ArkClient, ImageGenerator, Models, SavedOutput, VideoGenerator, ScriptClipRepository (+2 more)

### Community 81 - "ScriptReference"
Cohesion: 0.07
Nodes (10): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, ImageErrorPolicy, PamBoardMaker, ReferenceFiles, ScriptImageRunner, ImageJobMemo, PamSeedanceInputsTest (+2 more)

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (21): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+13 more)

### Community 85 - ".otpAttempt"
Cohesion: 0.20
Nodes (7): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), OtpMailbox

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 88 - ".imageLimit"
Cohesion: 0.18
Nodes (4): ImageDecode, Decoded, ImageDecodeTest, ImageParallelLimitTest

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
Cohesion: 0.16
Nodes (6): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox

### Community 102 - "FlowVideoService"
Cohesion: 0.10
Nodes (9): FlowClient, Credits, RpcFrame, FlowException, FlowSession, FlowSessionService, FlowVideoService, Request (+1 more)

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
Cohesion: 0.14
Nodes (5): MuseService, Exhausted, QuotaReached, RegionBlocked, SessionExpired

### Community 107 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 108 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 114 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 115 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 116 - "Api888Accounts"
Cohesion: 0.11
Nodes (8): Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK, Api888PoolTest

### Community 117 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.10
Nodes (4): SettingsController, VeoController, ConnectionTestDto, SettingsDto

### Community 118 - "org.junit.jupiter.api.Test"
Cohesion: 0.05
Nodes (11): InstalledCopyRedirectTest, FlowErrorsFriendlyTest, Api888HostTest, Api888ImageSizeTest, Api888PromptLimitTest, Api888RelinkRotationTest, Api888TaskRefTest, MuseProxyRelayTest (+3 more)

### Community 120 - "refresh"
Cohesion: 0.22
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 122 - "Config"
Cohesion: 0.06
Nodes (6): Config, BotsdService, BotsdModel, Call, SettingsService, Kiến trúc

### Community 123 - "BoyesirCard.vue"
Cohesion: 0.22
Nodes (9): checkError, checking, clear(), emit, form, props, save(), saving (+1 more)

### Community 124 - ".network"
Cohesion: 0.24
Nodes (5): Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 127 - "FlowCaptchaService"
Cohesion: 0.19
Nodes (3): ChromeLauncher, Worker, ChromeKillProfileTest

### Community 129 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 130 - "ArchitectureMapTest"
Cohesion: 0.32
Nodes (4): ArchitectureMapTest, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 133 - "Cách sửa"
Cohesion: 0.40
Nodes (4): Chưa làm (để sau nếu cần), Cách sửa, Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026), Vấn đề

### Community 134 - "StatusBadge.vue"
Cohesion: 0.07
Nodes (21): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table (+13 more)

### Community 135 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 137 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 138 - "com.sun.net.httpserver.HttpExchange"
Cohesion: 0.11
Nodes (3): Api888ClientTest, Api888ImageTest, BotsdClientTest

### Community 139 - "VeoFallbackTest"
Cohesion: 0.12
Nodes (6): FlowGenerationService, AccountTask, VeoModels, VeoModel, VeoPromptBuilder, VeoFallbackTest

### Community 140 - "ScriptBlockAnalyzer"
Cohesion: 0.24
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

### Community 141 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 143 - "Api888Service"
Cohesion: 0.10
Nodes (7): Api888ModelSpecs, Api888Service, Fallback, HostedUrl, Model, Unreadable, Upload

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

### Community 153 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 155 - "Status"
Cohesion: 0.33
Nodes (6): Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED

### Community 156 - ".from"
Cohesion: 0.17
Nodes (3): GenerationService, FakeConfig, FakeConfig

### Community 161 - "push"
Cohesion: 0.33
Nodes (6): on, push, workflow_dispatch, branches, paths, tags

## Knowledge Gaps
- **72 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+67 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1034 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **41 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Config` connect `Config` to `ScriptImportService.java`, `ScriptService`, `JobDto`, `standardcharsets`, `ioexception`, `ScriptBlockAnalyzer`, `VeoFallbackTest`, `Api888Service`, `lombok.RequiredArgsConstructor`, `list`, `.from`, `Api888Pool`, `assertequals`, `org.springframework.stereotype.Component`, `AssetLibraryService`, `BoyesirService`, `OneRouteService`, `VeoAccountPool`, `TosClient`, `DesktopShell`, `FileLibraryService`, `ScriptRunner`, `.status`, `ScriptReferenceRepository`, `ScriptReference`, `.setup`, `DesktopShell.java`, `Api888Accounts`?**
  _High betweenness centrality (0.058) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _72 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.018515429524603836 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `ScriptService`, `ScriptBlockAnalyzer`, `ioexception`, `Api888Service`, `.dispatch`, `lombok.RequiredArgsConstructor`, `ProjectFolderService`, `ScriptProject`, `Api888Pool`, `org.springframework.stereotype.Component`, `VeoAccountKeeper`, `AssetLibraryService`, `BoyesirService`, `OneRouteService`, `FileLibraryService`, `FlowException`, `.findByProjectIdOrderBySeq`, `ScriptReferenceRepository`, `.pathOf`, `ScriptReference`, `SchemaFixes`, `Studio Tool 2.0`, `.setup`, `Các bước (làm lần lượt)`, `Config`?**
  _High betweenness centrality (0.045) - this node is a cross-community bridge._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.06773211567732115 - nodes in this community are weakly interconnected._
- **Why does `ScriptProject` connect `ScriptProject` to `ScriptImportService.java`, `ScriptService`, `.readSegments`, `VeoFallbackTest`, `ioexception`, `ScriptBlockAnalyzer`, `.dispatch`, `list`, `Status`, `ProjectFolderService`, `assertequals`, `VeoAccountKeeper`, `AssetLibraryService`, `VeoAccountPool`, `FlowException`, `instant`, `ScriptProjectController`, `ScriptRunner`, `ScriptReferenceRepository`, `.pathOf`, `ScriptReference`, `.imageLimit`, `DesktopShell.java`, `org.junit.jupiter.api.Test`?**
  _High betweenness centrality (0.035) - this node is a cross-community bridge._