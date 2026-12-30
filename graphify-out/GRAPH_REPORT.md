# Graph Report - Studio_tool  (2026-12-30)

## Corpus Check
- 388 files · ~288,588 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 15 file(s) not represented in the graph (top: (none) 6, .properties 3, .bat 3)

## Summary
- 4783 nodes · 15370 edges · 175 communities (129 shown, 46 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1928 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `6d247d4f`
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
- FlowCaptchaService
- list
- lombok.RequiredArgsConstructor
- MuseService
- .findByProjectIdAndCode
- .parse
- Session
- ProjectFolderService
- OneRouteCard.vue
- VeoAccount
- api
- VeoRunConfig.vue
- MuseAccounts
- Api888Accounts
- design_system.py
- Api888ImageHosts
- ScriptProject
- VeoException
- useMuse.js
- Api888Pool
- VeoAccountsPanel.vue
- core.py
- BotsdService
- Upscale4kService
- useApi888Accounts.js
- act
- .parse
- RefPicker.vue
- vue
- vue
- org.springframework.http.ResponseEntity
- RefFolderImport.vue
- ScriptClipDto
- .parse
- FlowRpcGate
- LibraryView.vue
- ScriptFileMatcher
- qc-clips.py
- UpdateService
- AssetApi
- BoyesirService
- OneRouteService
- rtxvsr_lite.py
- api.js
- with
- TosClient
- DesktopShell
- .str
- .str
- FileLibraryService
- FlowErrors
- MuseProfiles
- VeoAccount
- validate_data.py
- Account
- SchemaFixes
- VeoLoginService
- UpscaleEngine
- .generate
- org.springframework.transaction.annotation.Transactional
- useApi888Models.js
- DesktopLauncher
- ScriptRunner
- .approve
- org.springframework.web.bind.annotation.GetMapping
- Status
- ScriptReferenceRepository
- ScriptClip
- .approve
- preview.py
- org.springframework.web.bind.annotation.PostMapping
- PamBoardMaker
- ScriptDtoParts
- No Slop UI
- UpscaleInstaller
- BoyesirVideoForm.vue
- UI/UX Pro Max - Design Intelligence
- NoCacheIndexFilter.java
- ClipRunnerApi888
- Config
- ChromeCdp
- org.junit.jupiter.api.Test
- Studio Tool 2.0
- Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án
- ProjectFolderDialog.vue
- draftSpec
- App.vue
- VeoCaptchaPanel.vue
- LikemmoClient
- AssetLibraryService
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- SettingsView.vue
- .status
- Upscale4kService
- Common Rules for Professional UI + Pre-Delivery Checklist
- ScriptProjectDto
- Quick Reference
- TempMailPlusInbox
- BM25
- Các bước (làm lần lượt)
- Status
- ScriptReference
- .makeImage
- VippromptCard.vue
- HeroNameFolderImportTest.java
- refresh
- WebConfig.java
- SettingsController
- FlowClient
- JobContext
- .run
- reasoning_contract.py
- VeoSettings
- State
- .network
- Api888Outage
- Stack Recipes
- VideoMode
- VippromptException
- Engine
- free-port.cjs
- MuseAccountsTable.vue
- Api888ImageTest
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- ScriptBlockAnalyzer
- syncReferenceOrder
- VeoGaveUp
- Api888Service
- runPicked
- refState
- 3. Bản đồ code (Codebase Map)
- ZipExport
- folderName
- limitParams
- ReleasePageReader
- VeoAccountPool
- ark:studio-tool-backend
- Colour Palettes
- Worker
- .save
- Status
- checkImageHost
- UpdateRateLimitTest
- ClipRunnerApi888DownloadTest
- clipSummary
- FlowVideoService
- Totp
- org.springframework.data.jpa.repository.JpaRepository
- .str
- ScriptClip
- ImageStatus
- Api888DownloadRescue
- search.py
- ArkStudioApplication.java
- .read
- ark.service.veo.VeoClipRunner.Hooks
- Status

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 170 edges
2. `Config` - 163 edges
3. `ScriptClip` - 108 edges
4. `GeneratedFile` - 103 edges
5. `ScriptReference` - 94 edges
6. `ScriptRunner` - 92 edges
7. `ScriptService` - 86 edges
8. `vue` - 70 edges
9. `MuseService` - 68 edges
10. `Json` - 64 edges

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

## Communities (175 total, 46 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (92): aiProgress, aiTargets, ALL_RATIOS, api888HostNote, api888Model, appSettings, balance, BOTSD_MAX_IMAGES (+84 more)

### Community 1 - "ScriptService"
Cohesion: 0.09
Nodes (4): ScriptProjectController, ScriptFileMatchDto, ScriptReferenceDto, ScriptService

### Community 3 - "Api888Client"
Cohesion: 0.11
Nodes (3): Api888Client, Multipart, Api888ClientTest

### Community 4 - "Api888Exception"
Cohesion: 0.11
Nodes (5): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888ImageTaskTest, Api888RefUnreadableTest

### Community 5 - ".readSegments"
Cohesion: 0.09
Nodes (12): ScriptImportResult, ScriptExcelReaders, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip (+4 more)

### Community 6 - "lombok.Data"
Cohesion: 0.15
Nodes (10): CreateAssetGroupRequest, PushFilesRequest, PushUrlRequest, ScriptClipUpdateRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptReferencePromptRequest (+2 more)

### Community 7 - "Upscale4kBar.vue"
Cohesion: 0.05
Nodes (44): byCode, emit, escapeRe(), list, options, picking, props, set() (+36 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.04
Nodes (40): formatTime(), emit, job, logBox, poll(), pollError, props, {
  IMAGE_STATUS, KIND, NEED_IMG_KEY, NEED_KEY, REF_STATE, aiProgress, aiTargets, aiWriteAll,
  api888HostNote, appSettings, approveAll, approveRef, autoMatch, busy, canMakeImages, clearFace,
  downloadZip, failedRefs, flashRef, folderImport, folderImportFiles, generateRefs, hasBytePlusKey, imageMaker,
  isBytePlus, isVeoProject, jumpToRef, matchVpAssets, openPrompt, pickerFor, project, promptWriterName,
  prov, pushCharactersToVp, refFilter, refGroups, refState, refSummary, refs, rejectRef,
  setRef, showVp, sortedRefs, stopRefs, syncOutfits, uploadFace, uploadRef, variantsOf,
  vpPending
} (+32 more)

### Community 9 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, GH_TOKEN, jobs, windows, name, on (+23 more)

### Community 10 - "JobDto"
Cohesion: 0.11
Nodes (11): AssetController, GenerationController, JobController, VideoTaskController, ImageGenerationRequest, JobDto, VideoGenerationRequest, GenerationService (+3 more)

### Community 15 - "lombok.RequiredArgsConstructor"
Cohesion: 0.20
Nodes (3): BoyesirController, OneRouteController, VippromptController

### Community 16 - "MuseService"
Cohesion: 0.11
Nodes (5): MuseService, Exhausted, QuotaReached, RegionBlocked, SessionExpired

### Community 17 - ".findByProjectIdAndCode"
Cohesion: 0.20
Nodes (4): Chưa làm (để sau nếu cần), Cách sửa, Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026), Vấn đề

### Community 18 - ".parse"
Cohesion: 0.06
Nodes (7): Parser, FlowImageRequests, ImageModel, FlowVideoRequests, ModelCatalogService, FlowVideoRequestsTest, ModelCatalogTest

### Community 19 - "Session"
Cohesion: 0.08
Nodes (8): OtpMailbox, MuseAccountPicker, MuseLoginSteps, MusePage, NotLoggedIn, Result, Session, MuseServiceTest

### Community 20 - "ProjectFolderService"
Cohesion: 0.07
Nodes (11): ProjectArkDir, ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder (+3 more)

### Community 21 - "OneRouteCard.vue"
Cohesion: 0.14
Nodes (13): appSettings, form, { status, busy, models, load, save, clear }, ctx, { models, load }, busy, clear(), load() (+5 more)

### Community 22 - "VeoAccount"
Cohesion: 0.06
Nodes (12): VeoAccountDto, VeoAccountRequest, Type, FREE, PRO, ULTRA, VeoAccountRepository, FlowSessionService (+4 more)

### Community 23 - "api"
Cohesion: 0.05
Nodes (38): emit, imageUrls, props, push(), refs, remove(), router, toggle() (+30 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.10
Nodes (22): veo, accountOptions, effectiveThreads, { list: IMAGE_MODELS }, model, perAccount, props, usableCount (+14 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.11
Nodes (3): MuseAccounts, MuseAccountsSafeSaveTest, MuseAccountsTest

### Community 26 - "Api888Accounts"
Cohesion: 0.12
Nodes (8): Api888Accounts, Account, Line, State, BAD_KEY, NO_MONEY, OK, Api888PoolTest

### Community 27 - "design_system.py"
Cohesion: 0.05
Nodes (35): ansi_ljust(), build_design_tokens(), _char_display_width(), _css_font_family(), _detect_page_type(), display_width(), _flatten_tokens(), format_ascii_box() (+27 more)

### Community 28 - "Api888ImageHosts"
Cohesion: 0.14
Nodes (4): Api888ImageHosts, Multipart, Api888RelinkDemoteTest, Api888RelinkRotationTest

### Community 30 - "VeoException"
Cohesion: 0.12
Nodes (9): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+1 more)

### Community 31 - "useMuse.js"
Cohesion: 0.09
Nodes (37): autoLogin, { busy, importText, assignProxies, loginAll }, doImport(), doProxies(), proxyOnlyEmpty, proxyText, text, notReady (+29 more)

### Community 32 - "Api888Pool"
Cohesion: 0.13
Nodes (5): Api888Pool, Kind, IMAGE, VIDEO, Lease

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.07
Nodes (27): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+19 more)

### Community 34 - "core.py"
Cohesion: 0.06
Nodes (31): _contains_phrase(), detect_domain(), _domain_keywords(), _exact_match_diagnostic(), _exact_row_identity(), _exact_stack_identifier(), _file_signature(), _legacy_successor_guidance() (+23 more)

### Community 35 - "BotsdService"
Cohesion: 0.06
Nodes (6): BotsdClient, BotsdException, BotsdService, BotsdModel, Call, BotsdClientTest

### Community 37 - "useApi888Accounts.js"
Cohesion: 0.13
Nodes (20): { data, busy, edit, rename, remove, checkOne, checkAll }, rows, active, { data, busy, setTotal, importKeys }, doImport(), preview, text, total (+12 more)

### Community 38 - "act"
Cohesion: 0.08
Nodes (32): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+24 more)

### Community 39 - ".parse"
Cohesion: 0.19
Nodes (3): MuseMailboxes, Parsed, MuseTempMailPlusTest

### Community 40 - "RefPicker.vue"
Cohesion: 0.08
Nodes (28): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+20 more)

### Community 41 - "vue"
Cohesion: 0.06
Nodes (33): ctx, ctx, ctx, ctx, families, { models, family, load }, shown, ctx (+25 more)

### Community 42 - "vue"
Cohesion: 0.07
Nodes (33): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, pinia@^3.0.4, vue@^3.5.16, vue-router@^4.5.1, devDependencies (+25 more)

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 45 - "ScriptClipDto"
Cohesion: 0.12
Nodes (3): ScriptClipDto, RefCheck, Limits

### Community 46 - ".parse"
Cohesion: 0.19
Nodes (4): MuseProxyRelay, Relay, Spec, MuseProxyRelayTest

### Community 47 - "FlowRpcGate"
Cohesion: 0.15
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "LibraryView.vue"
Cohesion: 0.18
Nodes (10): deleting, files, kindLabel(), projectLabel(), projectName(), projects, query, removeMany() (+2 more)

### Community 49 - "ScriptFileMatcher"
Cohesion: 0.23
Nodes (8): Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn, Ref

### Community 50 - "qc-clips.py"
Cohesion: 0.25
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "UpdateService"
Cohesion: 0.18
Nodes (4): UpdateService, Release, Status, UpdateServiceTest

### Community 53 - "BoyesirService"
Cohesion: 0.06
Nodes (9): BoyesirClient, BoyesirException, BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest (+1 more)

### Community 54 - "OneRouteService"
Cohesion: 0.06
Nodes (10): OneRouteClient, OneRouteException, OneRouteService, VideoDone, VideoFailed, VideoModel, OneRouteClientTest, OneRouteImageResumeTest (+2 more)

### Community 55 - "rtxvsr_lite.py"
Cohesion: 0.12
Nodes (9): ck(), CudaFrame, DLDataType, DLDevice, DLManagedTensor, DLTensor, download(), main() (+1 more)

### Community 56 - "api.js"
Cohesion: 0.09
Nodes (27): api, formatSize(), checkError, checking, clear(), emit, form, props (+19 more)

### Community 57 - "with"
Cohesion: 0.06
Nodes (31): GH_TOKEN, arch, runner, jobs, mac, runs-on, steps, strategy (+23 more)

### Community 60 - ".str"
Cohesion: 0.14
Nodes (4): VippromptCatalog, ImageModel, VideoModel, VippromptServiceTest

### Community 61 - ".str"
Cohesion: 0.12
Nodes (5): VippromptClient, VippromptService, Uploaded, VideoDone, VideoFailed

### Community 62 - "FileLibraryService"
Cohesion: 0.13
Nodes (3): FileLibraryService, Deleted, ThumbnailService

### Community 63 - "FlowErrors"
Cohesion: 0.11
Nodes (16): Explanation, Friendly, Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT (+8 more)

### Community 65 - "VeoAccount"
Cohesion: 0.28
Nodes (3): ClipUpscale, JobRecord, VeoUpload

### Community 66 - "validate_data.py"
Cohesion: 0.09
Nodes (38): _catalog_date(), _check_app_interface_contract(), _check_catalog_contract(), _check_catalog_summary(), _check_chart_contract(), _check_color_contract(), _check_core_data_contract(), _check_file() (+30 more)

### Community 68 - "SchemaFixes"
Cohesion: 0.15
Nodes (9): SchemaFixes, SchemaFixesTest, 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án (+1 more)

### Community 69 - "VeoLoginService"
Cohesion: 0.12
Nodes (5): VeoAccountController, VeoLoginService, AutoFill, Job, VeoLoginServiceTest

### Community 70 - "UpscaleEngine"
Cohesion: 0.18
Nodes (3): UpscaleEngine, Cancelled, Probe

### Community 71 - ".generate"
Cohesion: 0.08
Nodes (8): _chinese_script(), _collect_dial_conflicts(), DesignSystemGenerator, _filter_anti_patterns_for_mode(), _light_mode_search_query(), _pattern_is_landing(), _resolve_dial(), _style_is_blur_heavy()

### Community 72 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.09
Nodes (4): Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus), How this project applies the rules, Project Architecture Guidelines (Spring Boot + Vue 3)

### Community 73 - "useApi888Models.js"
Cohesion: 0.15
Nodes (18): ctx, { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }, api888Match(), FAMILIES, family, familyButtons, filtered, inFamily() (+10 more)

### Community 74 - "DesktopLauncher"
Cohesion: 0.11
Nodes (4): AppVersion, DesktopLauncher, DesktopLauncherRedirectTest, InstalledCopyRedirectTest

### Community 75 - "ScriptRunner"
Cohesion: 0.06
Nodes (15): ClipErrorPolicy, ClipRunnerBotsd, ClipRunnerBoyesir, ClipRunnerMuse, ClipRunnerOneRoute, ClipRunnerVeo, ClipRunnerVipprompt, ScriptRunner (+7 more)

### Community 77 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.14
Nodes (4): FileController, VeoController, GeneratedFileDto, PageResponse

### Community 78 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, FAILED, QUEUED, RUNNING

### Community 79 - "ScriptReferenceRepository"
Cohesion: 0.16
Nodes (11): Config, GlobalExceptionHandler, ArkClient, ArkException, ImageGenerator, Models, SavedOutput, VideoGenerator (+3 more)

### Community 80 - "ScriptClip"
Cohesion: 0.11
Nodes (10): ClipUpscaleDto, ScriptClip, Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED (+2 more)

### Community 82 - "preview.py"
Cohesion: 0.08
Nodes (22): _button_outline_text_color(), _contrast_ratio(), _derive_dark_palette(), _derive_light_palette(), _infer_chinese_lang(), _palette_is_dark(), _relative_luminance(), resolve_preview_locale() (+14 more)

### Community 83 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.12
Nodes (4): Api888AccountController, AppController, SystemController, UpscaleController

### Community 86 - "No Slop UI"
Cohesion: 0.05
Nodes (32): no-slop-ui Examples, DoubleMint mining dashboard, Recent Work, Reuse rule, WrenLore product proof, WrenLore website, Components, Copy (+24 more)

### Community 88 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 89 - "UI/UX Pro Max - Design Intelligence"
Cohesion: 0.11
Nodes (18): Before Delivering App UI, Example Workflow, If a search returns 0 results, Output Formats, Query Contract, Rule Categories by Priority, Running the search tool, Step 1: Analyze User Requirements (+10 more)

### Community 90 - "NoCacheIndexFilter.java"
Cohesion: 0.17
Nodes (4): ListCacheResetFilter, LocalOriginFilter, NoCacheIndexFilter, LocalOriginFilterTest

### Community 91 - "ClipRunnerApi888"
Cohesion: 0.17
Nodes (3): ClipRunnerApi888, Api888PromptLimitTest, Api888TaskRefTest

### Community 94 - "org.junit.jupiter.api.Test"
Cohesion: 0.06
Nodes (10): ImageDecode, Decoded, FlowErrorsFriendlyTest, Api888HostTest, Api888ImageHostsTest, ImageDecodeTest, ImageParallelLimitTest, ProjectFolderNamesTest (+2 more)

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

### Community 99 - "App.vue"
Cohesion: 0.13
Nodes (17): BULBS, groups, lights, route, settings, ui, canvas, draw() (+9 more)

### Community 100 - "VeoCaptchaPanel.vue"
Cohesion: 0.20
Nodes (13): browsers, busy, close(), fieldError, form, hide(), loadStatus(), props (+5 more)

### Community 101 - "LikemmoClient"
Cohesion: 0.15
Nodes (7): LikemmoClient, Mail, MailAccount, Pending, Result, LikemmoInbox, MuseHotmailTest

### Community 102 - "AssetLibraryService"
Cohesion: 0.10
Nodes (9): AssetLibraryService, RefBlocked, ProjectLibraryScopeTest, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý (+1 more)

### Community 103 - "shots.js"
Cohesion: 0.17
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 104 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 105 - "SettingsView.vue"
Cohesion: 0.07
Nodes (26): checking, clear(), emit, form, props, save(), saving, status (+18 more)

### Community 107 - "Upscale4kService"
Cohesion: 0.17
Nodes (3): GpuInfo, UpscaleSettings, Getter

### Community 108 - "Common Rules for Professional UI + Pre-Delivery Checklist"
Cohesion: 0.14
Nodes (13): Accessibility, Common Rules for Professional UI + Pre-Delivery Checklist, Contents, Icons & Visual Elements, Interaction, Interaction (App), Layout, Layout & Spacing (+5 more)

### Community 109 - "ScriptProjectDto"
Cohesion: 0.11
Nodes (4): ScriptProjectDto, ScriptCodes, CachedDto, ScriptSelectedRunTest

### Community 110 - "Quick Reference"
Cohesion: 0.14
Nodes (13): 10. Charts & Data (LOW), 1. Accessibility (CRITICAL), 2. Touch & Interaction (CRITICAL), 3. Performance (HIGH), 4. Style Selection (HIGH), 5. Layout & Responsive (HIGH), 6. Typography & Color (MEDIUM), 7. Animation (MEDIUM) (+5 more)

### Community 113 - "BM25"
Cohesion: 0.17
Nodes (3): BM25, _get_bm25(), _suggest_identities()

### Community 114 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 115 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 116 - "ScriptReference"
Cohesion: 0.16
Nodes (4): PAM Seedance: ảnh tạo theo đợt (18/12/2026), ScriptReference, PamSeedanceInputsTest, VariantWaitsForBaseTest

### Community 118 - "VippromptCard.vue"
Cohesion: 0.10
Nodes (20): ctx, current, { models, load, durText }, refOk, resolutions, allowed, appSettings, BILLING (+12 more)

### Community 119 - "HeroNameFolderImportTest.java"
Cohesion: 0.19
Nodes (7): ScriptRunClipsRequest, FakeConfig, FakeConfig, MoveOverStaleRowTest, FakeConfig, FakeConfig, FakeConfig

### Community 120 - "refresh"
Cohesion: 0.22
Nodes (9): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), onVisible(), refresh(), rescan(), runAll() (+1 more)

### Community 122 - "SettingsController"
Cohesion: 0.08
Nodes (4): SettingsController, ConnectionTestDto, SettingsDto, SettingsService

### Community 123 - "FlowClient"
Cohesion: 0.11
Nodes (5): FlowClient, Credits, java.net.Authenticator, RpcFrame, FlowSession

### Community 124 - "JobContext"
Cohesion: 0.17
Nodes (4): Params, ImageModel, JobContext, Work

### Community 125 - ".run"
Cohesion: 0.18
Nodes (7): Request, VeoClipRunner, Hooks, Result, VeoModels, VeoModel, VeoPromptBuilder

### Community 126 - "reasoning_contract.py"
Cohesion: 0.32
Nodes (4): apply_decision_rules(), _object_without_duplicates(), parse_decision_rules(), _validate_action()

### Community 129 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 130 - ".network"
Cohesion: 0.20
Nodes (6): ImageErrorPolicy, Network, MAYBE_SENT, NONE, NOT_SENT, ImageNetworkErrorTest

### Community 131 - "Api888Outage"
Cohesion: 0.29
Nodes (4): Api888Outage, Decision, State, Api888OutageTest

### Community 132 - "Stack Recipes"
Cohesion: 0.29
Nodes (6): Acceptance checks, Astro operational dashboard, Astro product site, Component choice order, Stack Recipes, Visual composition

### Community 133 - "VideoMode"
Cohesion: 0.18
Nodes (7): VideoMode, FIRST_FRAME, FIRST_LAST, OMNI, TEXT, VideoModel, Params

### Community 135 - "Engine"
Cohesion: 0.18
Nodes (6): Engine, FAST, QUALITY, RTX, SEEDVR2, UpscaleEngineTest

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 137 - "MuseAccountsTable.vue"
Cohesion: 0.15
Nodes (8): newestFirst, page, pageSize, rows, selected, sorted, { status, busy, accounts, canLogin, label, act, remove, loginAll }, table

### Community 139 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 140 - "ScriptBlockAnalyzer"
Cohesion: 0.24
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

### Community 141 - "syncReferenceOrder"
Cohesion: 0.50
Nodes (3): syncReferenceOrder(), setDraftRefs(), useFixedPrompt()

### Community 143 - "Api888Service"
Cohesion: 0.11
Nodes (6): Api888Service, Fallback, HostedUrl, Model, Unreadable, Upload

### Community 144 - "runPicked"
Cohesion: 0.50
Nodes (4): clearSelection(), runPicked(), runScenes(), runSelectedClips()

### Community 145 - "refState"
Cohesion: 0.50
Nodes (4): refGroups, refState(), refSummary, sortedRefs

### Community 146 - "3. Bản đồ code (Codebase Map)"
Cohesion: 0.22
Nodes (7): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), 888API: nhiều tài khoản, chia luồng (23/12/2026), Kiến trúc Studio Tool, Muse: đăng nhập bằng mã email (23/12/2026), ArchitectureMapTest

### Community 148 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 149 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

### Community 151 - "VeoAccountPool"
Cohesion: 0.11
Nodes (11): VeoAccount, AccountTask, VeoAccountKeeper, VeoAccountPool, Bench, Kind, IMAGE, VIDEO (+3 more)

### Community 153 - "Colour Palettes"
Cohesion: 0.40
Nodes (4): Colour Palettes, Dark Palettes, Light Palettes, Usage

### Community 154 - "Worker"
Cohesion: 0.11
Nodes (4): AppChromeCleaner, ChromeLauncher, Worker, ChromeKillProfileTest

### Community 156 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 161 - "FlowVideoService"
Cohesion: 0.14
Nodes (4): FlowImages, FlowGenerationService, FlowVideoService, Result

### Community 164 - ".str"
Cohesion: 0.07
Nodes (4): Api888ModelSpecs, TempMailInbox, ChromeReader, Api888ImageSizeTest

### Community 166 - "ScriptClip"
Cohesion: 0.11
Nodes (8): ScriptProjectUpdateRequest, ScriptRedoRequest, GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, GeneratedFileRepository

### Community 167 - "ImageStatus"
Cohesion: 0.20
Nodes (7): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED

### Community 169 - "search.py"
Cohesion: 0.25
Nodes (3): format_output(), _require_design_system(), validate_args()

### Community 174 - "Status"
Cohesion: 0.50
Nodes (4): Status, ACTIVE, EXPIRED, UNKNOWN

## Knowledge Gaps
- **80 isolated node(s):** `ark:studio-tool-backend`, `QUEUED`, `RUNNING`, `DONE`, `FAILED` (+75 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1135 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **46 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ScriptProject` connect `ScriptProject` to `ScriptService`, `.readSegments`, `ScriptBlockAnalyzer`, `assertequals`, `list`, `.findByProjectIdAndCode`, `ProjectFolderService`, `VeoAccount`, `VeoAccountPool`, `Status`, `ScriptClip`, `Api888DownloadRescue`, `jakarta.persistence.PrePersist`, `ScriptClipDto`, `AssetApi`, `DesktopShell`, `FileLibraryService`, `VeoAccount`, `org.springframework.transaction.annotation.Transactional`, `ScriptRunner`, `.approve`, `ScriptReferenceRepository`, `.approve`, `ClipRunnerApi888`, `Config`, `org.junit.jupiter.api.Test`, `AssetLibraryService`, `ScriptProjectDto`, `ScriptReference`, `HeroNameFolderImportTest.java`, `.run`?**
  _High betweenness centrality (0.060) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `QUEUED`, `RUNNING` to the rest of the system?**
  _80 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.017857142857142856 - nodes in this community are weakly interconnected._
- **Why does `MuseService` connect `MuseService` to `MuseProfiles`, `Account`, `.parse`, `.status`, `ScriptRunner`, `list`, `lombok.RequiredArgsConstructor`, `ScriptReferenceRepository`, `Session`, `MuseAccounts`, `Config`, `ChromeCdp`?**
  _High betweenness centrality (0.050) - this node is a cross-community bridge._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.09461152882205513 - nodes in this community are weakly interconnected._
- **Why does `ScriptRunner` connect `ScriptRunner` to `ScriptService`, `Api888Outage`, `.readSegments`, `ScriptBlockAnalyzer`, `list`, `Api888Service`, `MuseService`, `.findByProjectIdAndCode`, `lombok.RequiredArgsConstructor`, `ProjectFolderService`, `VeoAccountPool`, `ScriptProject`, `Api888Pool`, `BotsdService`, `Api888DownloadRescue`, `ScriptClipDto`, `BoyesirService`, `OneRouteService`, `.str`, `FileLibraryService`, `SchemaFixes`, `org.springframework.transaction.annotation.Transactional`, `.approve`, `ScriptReferenceRepository`, `ClipRunnerApi888`, `Config`, `org.junit.jupiter.api.Test`, `Studio Tool 2.0`, `AssetLibraryService`, `ScriptProjectDto`, `Các bước (làm lần lượt)`, `ScriptReference`, `HeroNameFolderImportTest.java`, `.run`?**
  _High betweenness centrality (0.049) - this node is a cross-community bridge._