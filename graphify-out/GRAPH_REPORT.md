# Graph Report - Studio_tool  (2026-12-23)

## Corpus Check
- 253 files · ~194,878 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 13 file(s) not represented in the graph (top: (none) 4, .properties 3, .bat 3)

## Summary
- 3261 nodes · 10401 edges · 153 communities (94 shown, 59 thin omitted)
- Extraction: 87% EXTRACTED · 13% INFERRED · 0% AMBIGUOUS · INFERRED: 1363 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `e2ed9e9c`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- ScriptView.vue
- ScriptService
- ArkClient
- Api888Client
- Config
- ScriptImportService
- ProjectFolderService
- GeneratedFile
- TasksView.vue
- org.springframework.http.ResponseEntity
- JobDto
- AssetApi
- ioexception
- BoyesirClient
- ScriptRunner
- org.springframework.web.bind.annotation.GetMapping
- org.springframework.transaction.annotation.Transactional
- list
- MuseService
- org.springframework.web.bind.annotation.PostMapping
- VeoAccountPool
- VeoAccountService
- VideoView.vue
- VeoRunConfig.vue
- MuseAccounts
- assertequals
- BoyesirService
- .str
- ScriptProject
- VeoException
- .pathOf
- VeoAccountsPanel.vue
- lombok.extern.slf4j.Slf4j
- lombok.Data
- ScriptService.java
- org.junit.jupiter.api.Test
- act
- Api888Service
- VeoFallbackTest.java
- AssetLibraryService
- vue
- StatusBadge.vue
- RefFolderImport.vue
- GeneratedFile.java
- MuseProxyRelayTest.java
- FlowRpcGate
- App.vue
- MuseCard.vue
- qc-clips.py
- DesktopLauncher
- ScriptReference
- Api888Exception
- api.js
- FlowCaptchaService
- RefPicker.vue
- with
- TosClient
- FlowVideoRequests
- AssetsView.vue
- DesktopShell
- FlowClient
- FlowException
- ChromeCdp
- ScriptImageRunner
- .dispatch
- VeoAccountDto
- .parse
- FlowVideoService
- FlowImageRequests
- ScriptClipDto
- ScriptSelectedRunTest
- ScriptClip
- VeoLoginService
- ScriptFileMatcher
- .generate
- Các bước (làm lần lượt)
- BoyesirVideoForm.vue
- UpdateService
- .check
- VeoFallbackTest
- ArchitectureMapTest
- DesktopShell.java
- BotsdService
- ScriptBlockAnalyzer
- VeoSettings
- NoCacheIndexFilter.java
- VeoAccountKeeper
- Worker
- FileGrid.vue
- VeoCaptchaPanel.vue
- Studio Tool 2.0
- B. Tính năng theo từng nguồn video
- ProjectFolderDialog.vue
- draftSpec
- SchemaFixes.java
- .from
- BotsdClientTest
- Kind
- shots.js
- 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)
- BotsdCard.vue
- Parser
- Api888RelinkDemoteTest.java
- FlowGenerationService
- UpdateServiceTest.java
- .run
- ImageStatus
- .imageLimit
- ModelCatalogService
- ProjectArkDir
- Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)
- ChristmasSnow.vue
- refresh
- WebConfig.java
- .openWindow
- FlowImages
- Api888ImageTest
- Totp
- 3. Thiết kế
- api888Filtered
- SystemController
- .shortBody
- .read
- State
- .connect
- HeroNameFolderImportTest
- ClipEngineTag.vue
- push
- free-port.cjs
- Status
- Status
- .getPasswordAuthentication
- ProjectFolderNamesTest
- Network
- VeoGaveUp
- VeoModels
- runPicked
- refState
- PamLocationBoardTest
- .picksGoogleCookiesOnlyWhenLoggedIn
- folderName
- limitParams
- checkImageHost
- clipSummary
- ark:studio-tool-backend

## God Nodes (most connected - your core abstractions)
1. `ScriptProject` - 136 edges
2. `Config` - 112 edges
3. `ScriptRunner` - 100 edges
4. `ScriptService` - 86 edges
5. `GeneratedFile` - 82 edges
6. `MuseService` - 81 edges
7. `ScriptReference` - 76 edges
8. `Api888Service` - 68 edges
9. `ScriptImageRunner` - 67 edges
10. `ScriptClip` - 66 edges

## Surprising Connections (you probably didn't know these)
- `3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`)` --references--> `SchemaFixes`  [INFERRED]
  docs/KE-HOACH-1.05-thu-vien-theo-du-an.md → backend/src/main/java/ark/config/SchemaFixes.java
- `Bước 2 – Trang tài khoản Muse` --references--> `SettingsController`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/controller/SettingsController.java
- `3. Bản đồ code (Codebase Map)` --references--> `ApiError`  [INFERRED]
  ARCHITECTURE.md → backend/src/main/java/ark/dto/ApiError.java
- `Bước 3 – Nhiều tài khoản 888API chạy song song` --references--> `Api888Service`  [INFERRED]
  docs/KE-HOACH-2.2-nang-cap-tai-khoan-va-cau-hinh.md → backend/src/main/java/ark/service/Api888Service.java
- `Kịch bản hàng loạt (Excel → video tự động)` --references--> `ScriptRunner`  [INFERRED]
  README.md → backend/src/main/java/ark/service/ScriptRunner.java

## Import Cycles
- None detected.

## Communities (153 total, 59 thin omitted)

### Community 0 - "ScriptView.vue"
Cohesion: 0.02
Nodes (95): aiProgress, aiTargets, ALL_RATIOS, API888_FAMILIES, API888_RES, api888Family, api888HostNote, api888LiveCount (+87 more)

### Community 1 - "ScriptService"
Cohesion: 0.07
Nodes (4): ScriptProjectController, ScriptProjectDto, ScriptReferenceDto, ScriptService

### Community 2 - "ArkClient"
Cohesion: 0.06
Nodes (13): ArkClient, ImageGenerator, Params, Media, ImageModel, VideoMode, FIRST_FRAME, FIRST_LAST (+5 more)

### Community 3 - "Api888Client"
Cohesion: 0.08
Nodes (5): Api888Client, Multipart, Api888SubmitRejected, Api888Uncertain, Api888ImageTaskTest

### Community 4 - "Config"
Cohesion: 0.06
Nodes (3): Config, Call, SettingsService

### Community 5 - "ScriptImportService"
Cohesion: 0.12
Nodes (10): ScriptImportResult, ScriptImportService, FileKind, REFERENCES, SCENES, VOICE, ParsedClip, ParsedRef (+2 more)

### Community 6 - "ProjectFolderService"
Cohesion: 0.09
Nodes (9): ProjectFolderService, Disk, ExcelFile, OpenResult, ScanReport, Selection, SubFolder, SyncResult (+1 more)

### Community 7 - "GeneratedFile"
Cohesion: 0.10
Nodes (9): GeneratedFileDto, GeneratedFile, MediaKind, AUDIO, IMAGE, VIDEO, GeneratedFileRepository, FileLibraryService (+1 more)

### Community 8 - "TasksView.vue"
Cohesion: 0.05
Nodes (23): formatTime(), confirm(), emit, files, props, selected, showAll, useAsync() (+15 more)

### Community 9 - "org.springframework.http.ResponseEntity"
Cohesion: 0.09
Nodes (4): UpdateController, ApiError, GlobalExceptionHandler, ArkException

### Community 10 - "JobDto"
Cohesion: 0.10
Nodes (12): JobController, ImageGenerationRequest, JobDto, PushFilesRequest, PushUrlRequest, VideoGenerationRequest, GenerationService, JobContext (+4 more)

### Community 11 - "AssetApi"
Cohesion: 0.09
Nodes (4): ConnectionTestDto, CreateAssetGroupRequest, AssetApi, OpenApiClient

### Community 12 - "ioexception"
Cohesion: 0.13
Nodes (3): name, permissions, contents

### Community 13 - "BoyesirClient"
Cohesion: 0.09
Nodes (4): BoyesirClient, BoyesirException, BoyesirUncertain, BoyesirClientTest

### Community 14 - "ScriptRunner"
Cohesion: 0.13
Nodes (4): SavedOutput, ScriptRunner, ark.service.veo.VeoClipRunner.Hooks, TaskFailed

### Community 15 - "org.springframework.web.bind.annotation.GetMapping"
Cohesion: 0.15
Nodes (5): AssetController, BoyesirController, FileController, GenerationController, PageResponse

### Community 16 - "org.springframework.transaction.annotation.Transactional"
Cohesion: 0.14
Nodes (4): JobRecordRepository, ScriptClipRepository, ScriptReferenceRepository, VeoUploadRepository

### Community 19 - "MuseService"
Cohesion: 0.14
Nodes (6): MuseService, QuotaReached, RegionBlocked, Result, SessionExpired, Session

### Community 20 - "org.springframework.web.bind.annotation.PostMapping"
Cohesion: 0.11
Nodes (3): AppController, SettingsController, SettingsDto

### Community 21 - "VeoAccountPool"
Cohesion: 0.12
Nodes (7): VeoController, VeoAccountPool, Kind, IMAGE, VIDEO, VeoModel, FlowBusySwitchTest

### Community 22 - "VeoAccountService"
Cohesion: 0.15
Nodes (5): VeoAccountRequest, FlowSessionService, VeoAccountService, VeoCookieStore, VeoAccountServiceTest

### Community 23 - "VideoView.vue"
Cohesion: 0.07
Nodes (27): api, emit, job, logBox, poll(), pollError, props, useModelsStore (+19 more)

### Community 24 - "VeoRunConfig.vue"
Cohesion: 0.07
Nodes (30): emit, error, form, { list: MODELS, defaultModel }, submit(), submitting, veo, accountOptions (+22 more)

### Community 25 - "MuseAccounts"
Cohesion: 0.14
Nodes (4): MuseAccounts, Account, Parsed, MuseAccountsTest

### Community 26 - "assertequals"
Cohesion: 0.15
Nodes (7): ScriptProjectRepository, FolderDeletedFilesTest, FakeConfig, MoveOverStaleRowTest, FakeConfig, VariantWaitsForBaseTest, FakeConfig

### Community 27 - "BoyesirService"
Cohesion: 0.11
Nodes (6): BoyesirService, BoyesirTaskFailed, Model, Outcome, Uploaded, VideoRequest

### Community 28 - ".str"
Cohesion: 0.12
Nodes (3): Model, Api888ClientTest, Api888ImageSizeTest

### Community 30 - "VeoException"
Cohesion: 0.11
Nodes (10): VeoException, VeoErrorPolicy, Action, FAIL, FALLBACK, PAUSE, RETRY, Decision (+2 more)

### Community 33 - "VeoAccountsPanel.vue"
Cohesion: 0.08
Nodes (25): autoMinutes, busy, check(), checking, dialog, doImport(), editing, error (+17 more)

### Community 34 - "lombok.extern.slf4j.Slf4j"
Cohesion: 0.14
Nodes (3): FlowErrors, AppChromeCleaner, VeoImageMaker

### Community 35 - "lombok.Data"
Cohesion: 0.15
Nodes (9): ScriptClipUpdateRequest, ScriptFileMatchRequest, FileItem, ScriptGenerateRefsRequest, ScriptProjectUpdateRequest, ScriptRedoRequest, ScriptReferencePromptRequest, ScriptReferenceUpdateRequest (+1 more)

### Community 37 - "org.junit.jupiter.api.Test"
Cohesion: 0.10
Nodes (5): FlowErrorsFriendlyTest, Api888PromptLimitTest, ImageNetworkErrorTest, MuseServiceTest, ScriptHelpersTest

### Community 38 - "act"
Cohesion: 0.07
Nodes (30): act(), analyzeBlock(), approveAll(), approveRef(), autoMatch(), cancelClip(), clearFace(), generateRefs() (+22 more)

### Community 39 - "Api888Service"
Cohesion: 0.14
Nodes (6): Api888Service, Fallback, HostedUrl, Multipart, Unreadable, Upload

### Community 40 - "VeoFallbackTest.java"
Cohesion: 0.10
Nodes (6): VeoAccount, Status, ACTIVE, EXPIRED, UNKNOWN, VeoAccountRepository

### Community 41 - "AssetLibraryService"
Cohesion: 0.13
Nodes (8): AssetLibraryService, ProjectLibraryScopeTest, 1. Mục tiêu, 2. Hiện trạng (đã kiểm tra trong code 1.04), 4. Các bước làm, 5. Kiểm thử, 6. Rủi ro / lưu ý, Kế hoạch nâng cấp 1.05 – Thư viện ảnh tham chiếu riêng cho từng dự án

### Community 42 - "vue"
Cohesion: 0.10
Nodes (26): dependencies, axios@^1.9.0, element-plus@^2.9.11, @element-plus/icons-vue@^2.3.1, vue@^3.5.16, devDependencies, tailwindcss@^4.3.5, @tailwindcss/vite@^4.3.5 (+18 more)

### Community 43 - "StatusBadge.vue"
Cohesion: 0.08
Nodes (23): checking, clear(), emit, form, props, save(), saving, status (+15 more)

### Community 44 - "RefFolderImport.vue"
Cohesion: 0.09
Nodes (25): addFiles(), close(), dragging, dupCodes, emit, filesInput, folderInput, importing (+17 more)

### Community 46 - "MuseProxyRelayTest.java"
Cohesion: 0.13
Nodes (4): MuseProxyRelay, Relay, Spec, MuseProxyRelayTest

### Community 47 - "FlowRpcGate"
Cohesion: 0.14
Nodes (7): FlowRpcGate, Lane, IMAGE, VIDEO, Sleeper, State, FlowRpcGateTest

### Community 48 - "App.vue"
Cohesion: 0.11
Nodes (17): pinia@^3.0.4, vue-router@^4.5.1, BULBS, groups, lights, route, settings, ui (+9 more)

### Community 49 - "MuseCard.vue"
Cohesion: 0.08
Nodes (15): autoSetup, busy, canLogin(), form, importAccounts(), importText, loading, loginAll() (+7 more)

### Community 50 - "qc-clips.py"
Cohesion: 0.14
Nodes (13): check_dialogue(), cuts(), frames(), letterbox(), main(), need_seconds(), parse_prompts(), parse_range() (+5 more)

### Community 51 - "DesktopLauncher"
Cohesion: 0.14
Nodes (3): DesktopLauncher, DesktopLauncherRedirectTest, InstalledCopyRedirectTest

### Community 53 - "Api888Exception"
Cohesion: 0.15
Nodes (4): Api888Exception, Api888FetchFailTest, Api888GuardrailTest, Api888RefUnreadableTest

### Community 54 - "api.js"
Cohesion: 0.11
Nodes (21): formatSize(), checkError, checking, clear(), emit, form, props, save() (+13 more)

### Community 56 - "RefPicker.vue"
Cohesion: 0.11
Nodes (22): fileToDataUrl(), ACCEPT, add(), addUrl(), emit, fileInput, full, ICONS (+14 more)

### Community 57 - "with"
Cohesion: 0.08
Nodes (24): arch, runner, jobs, mac, runs-on, steps, strategy, include (+16 more)

### Community 60 - "AssetsView.vue"
Cohesion: 0.10
Nodes (15): refFromAsset(), activeSelection(), assets, createGroup(), groups, jobId, loadAll(), query (+7 more)

### Community 62 - "FlowClient"
Cohesion: 0.17
Nodes (4): FlowClient, Credits, RpcFrame, FlowSession

### Community 63 - "FlowException"
Cohesion: 0.21
Nodes (4): Explanation, Friendly, FlowException, FlowClientTest

### Community 67 - "VeoAccountDto"
Cohesion: 0.13
Nodes (6): VeoAccountController, VeoAccountDto, Type, FREE, PRO, ULTRA

### Community 69 - "FlowVideoService"
Cohesion: 0.21
Nodes (3): FlowVideoService, Request, Result

### Community 70 - "FlowImageRequests"
Cohesion: 0.19
Nodes (3): FlowImageRequests, ImageModel, ModelCatalogTest

### Community 73 - "ScriptSelectedRunTest"
Cohesion: 0.23
Nodes (3): ScriptRunClipsRequest, ScriptSelectedRunTest, FakeConfig

### Community 74 - "ScriptClip"
Cohesion: 0.12
Nodes (8): ScriptClip, Status, CANCELLED, FAILED, GENERATING, PENDING, SUCCEEDED, ScriptClipWarningsTest

### Community 75 - "VeoLoginService"
Cohesion: 0.21
Nodes (3): VeoLoginService, AutoFill, Job

### Community 76 - "ScriptFileMatcher"
Cohesion: 0.18
Nodes (9): ScriptFileMatchDto, Kind, CHARACTER, LOCATION, OTHER, PROP, ScriptFileMatcher, FileIn (+1 more)

### Community 79 - "Các bước (làm lần lượt)"
Cohesion: 0.12
Nodes (16): Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026), Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora), Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026), Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật, Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026), Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật), Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026), Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026) (+8 more)

### Community 80 - "BoyesirVideoForm.vue"
Cohesion: 0.12
Nodes (15): emit, error, families, family, form, keySet, loadingModels, model (+7 more)

### Community 81 - "UpdateService"
Cohesion: 0.34
Nodes (3): UpdateService, Release, Status

### Community 84 - "ArchitectureMapTest"
Cohesion: 0.15
Nodes (10): 1. Kiến trúc, 2. Luồng dữ liệu (kịch bản hàng loạt), 3. Bản đồ code (Codebase Map), Kiến trúc Studio Tool, PAM Seedance: ảnh tạo theo đợt (18/12/2026), ArchitectureMapTest, Backend (Spring Boot 3 + Java 17), Frontend (Vue 3 + Tailwind CSS / Element Plus) (+2 more)

### Community 88 - "ScriptBlockAnalyzer"
Cohesion: 0.24
Nodes (3): TextModel, ScriptBlockAnalyzer, ScriptPromptWriter

### Community 90 - "NoCacheIndexFilter.java"
Cohesion: 0.21
Nodes (3): NoCacheIndexFilter, ZipExport, Item

### Community 91 - "VeoAccountKeeper"
Cohesion: 0.26
Nodes (3): VeoAccountKeeper, Bench, VeoAccountKeeperCreditsTest

### Community 93 - "FileGrid.vue"
Cohesion: 0.22
Nodes (12): emit, imageUrls, props, push(), refs, remove(), router, toggle() (+4 more)

### Community 94 - "VeoCaptchaPanel.vue"
Cohesion: 0.22
Nodes (12): browsers, busy, close(), fieldError, form, hide(), loadStatus(), restart() (+4 more)

### Community 95 - "Studio Tool 2.0"
Cohesion: 0.14
Nodes (13): App desktop (dùng hằng ngày), Chạy bản dev, Code Veo nằm ở đâu, Các trang, Ghi chú API BytePlus (chi tiết ở `docs/api/`), Gửi app cho người khác, Kịch bản hàng loạt (Excel → video tự động), Kịch bản hàng loạt: Veo hoặc Seedance (+5 more)

### Community 96 - "B. Tính năng theo từng nguồn video"
Cohesion: 0.15
Nodes (11): A. Thư viện ảnh riêng cho từng dự án, B0. Bảng so sánh (theo tài liệu từng API), B1. Cấu hình chạy: hiện / ẩn theo nguồn, B2. Tab Ảnh tham chiếu: hiện / ẩn theo nguồn, B3. Danh sách clip / chạy clip, B4. Video / âm thanh tham chiếu, B5. Trang Cài đặt, B. Tính năng theo từng nguồn video (+3 more)

### Community 97 - "ProjectFolderDialog.vue"
Cohesion: 0.18
Nodes (12): blocked, busy, emit, KIND, openProject(), path, pick(), props (+4 more)

### Community 98 - "draftSpec"
Cohesion: 0.17
Nodes (13): botsdModelName(), draftFit, draftSpec, durationRule, fitLabel(), fitOf(), modelIdOf(), rowWarnings() (+5 more)

### Community 102 - "Kind"
Cohesion: 0.17
Nodes (12): Kind, AUTHENTICATION, BUSY, CAPTCHA, CONTENT, CREDIT, DAILY_QUOTA, FORBIDDEN (+4 more)

### Community 103 - "shots.js"
Cohesion: 0.17
Nodes (6): [app, html, out], path, [base, projDir, out, pw], path, [base, out, pw], path

### Community 104 - "3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau)"
Cohesion: 0.17
Nodes (11): 1. Mình hiểu yêu cầu như sau, 2. App đọc / ghi gì trong thư mục dự án, 3. Các bước (mỗi bước một bản, bạn thử xong mới sang bước sau), 4. Cần bạn chốt (không ý kiến thì mình làm theo cột bên phải), 5. Kiểm thử mỗi bước, Bước 1 – Chọn thư mục dự án và quét (bản 1.06), Bước 2 – Ảnh tham chiếu: đọc cái đã có, tạo cái còn thiếu (bản 1.07), Bước 3 – Video: đọc cái đã có, tạo cái còn thiếu (bản 1.08) (+3 more)

### Community 105 - "BotsdCard.vue"
Cohesion: 0.20
Nodes (9): checking, emit, form, loading, login(), logout(), MODELS, props (+1 more)

### Community 111 - ".run"
Cohesion: 0.47
Nodes (3): VeoClipRunner, Hooks, Result

### Community 113 - "ImageStatus"
Cohesion: 0.20
Nodes (7): ImageStatus, FAILED, GENERATING, NONE, PENDING, REVIEW, SUCCEEDED

### Community 118 - "Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)"
Cohesion: 0.25
Nodes (7): Bước 0 – Nền móng, Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web), Bước 2 – Trang tài khoản Muse, Bước 3 – Nhiều tài khoản 888API chạy song song, Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt), Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026), Thứ tự & phát hành

### Community 119 - "ChristmasSnow.vue"
Cohesion: 0.39
Nodes (7): canvas, draw(), flake(), flakes, onVisibility(), resize(), step()

### Community 120 - "refresh"
Cohesion: 0.25
Nodes (8): importExcel(), onExcelPicked(), onFolderOpened(), onResultFolderPicked(), refresh(), rescan(), runAll(), tick()

### Community 126 - "3. Thiết kế"
Cohesion: 0.29
Nodes (7): 3.1 Dữ liệu, 3.2 Chuyển dữ liệu cũ (tự chạy 1 lần khi khởi động – `SchemaFixes`), 3.3 Quy tắc chọn ảnh (chung cho cả 3 nguồn), 3.4 Theo từng nguồn video, 3.5 Giao diện, 3.6 Xoá dự án, 3. Thiết kế

### Community 127 - "api888Filtered"
Cohesion: 0.33
Nodes (7): api888FamilyButtons, api888Filtered, api888InFamily(), api888InRes(), api888Match(), api888ResButtons, api888Text()

### Community 131 - "State"
Cohesion: 0.33
Nodes (6): State, DOWNLOADING, ERROR, IDLE, INSTALLING, READY

### Community 134 - "ClipEngineTag.vue"
Cohesion: 0.33
Nodes (5): props, SOURCE, tag, TONE, VEO_MODEL

### Community 135 - "push"
Cohesion: 0.33
Nodes (6): on, push, workflow_dispatch, branches, paths, tags

### Community 136 - "free-port.cjs"
Cohesion: 0.33
Nodes (4): allowed, { execSync }, lines, pids

### Community 137 - "Status"
Cohesion: 0.40
Nodes (5): Status, CANCELLED, FAILED, RUNNING, SUCCEEDED

### Community 138 - "Status"
Cohesion: 0.40
Nodes (5): Status, DONE, DRAFT, PAUSED, RUNNING

### Community 141 - "Network"
Cohesion: 0.50
Nodes (4): Network, MAYBE_SENT, NONE, NOT_SENT

### Community 144 - "runPicked"
Cohesion: 0.50
Nodes (4): clearSelection(), runPicked(), runScenes(), runSelectedClips()

### Community 145 - "refState"
Cohesion: 0.50
Nodes (4): refGroups, refState(), refSummary, sortedRefs

### Community 148 - "folderName"
Cohesion: 0.67
Nodes (3): autoRefFolder, autoVideoFolder, folderName()

### Community 149 - "limitParams"
Cohesion: 0.67
Nodes (3): clips, limitParams(), maxSeconds()

## Knowledge Gaps
- **67 isolated node(s):** `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` (+62 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 726 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **59 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Api888Service` connect `Api888Service` to `.shortBody`, `ScriptService`, `Api888Client`, `Config`, `GeneratedFile`, `ScriptRunner`, `org.springframework.web.bind.annotation.GetMapping`, `list`, `lombok.RequiredArgsConstructor`, `org.springframework.web.bind.annotation.PostMapping`, `.str`, `.pathOf`, `lombok.extern.slf4j.Slf4j`, `AssetLibraryService`, `ScriptImageRunner`, `Api888RelinkDemoteTest.java`, `.imageLimit`, `ModelCatalogService`, `Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)`, `Api888ImageTest`?**
  _High betweenness centrality (0.043) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `ScriptProject` (e.g. with `.benchedAccountIsUsedAgainWhenCreditsComeBack()` and `4. Các bước làm`) actually correct?**
  _`ScriptProject` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `ark:studio-tool-backend`, `RUNNING`, `SUCCEEDED` to the rest of the system?**
  _67 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ScriptView.vue` be split into smaller, more focused modules?**
  _Cohesion score 0.017094017094017096 - nodes in this community are weakly interconnected._
- **Why does `Config` connect `Config` to `ScriptService`, `GeneratedFile`, `JobDto`, `AssetApi`, `ioexception`, `ScriptRunner`, `list`, `lombok.RequiredArgsConstructor`, `MuseService`, `org.springframework.web.bind.annotation.PostMapping`, `assertequals`, `BoyesirService`, `map`, `lombok.extern.slf4j.Slf4j`, `ScriptService.java`, `Api888Service`, `AssetLibraryService`, `TosClient`, `DesktopShell`, `ScriptImageRunner`, `.setup`, `.get`, `.generate`, `DesktopShell.java`, `BotsdService`, `ScriptBlockAnalyzer`, `VeoSettings`, `.from`, `FlowGenerationService`?**
  _High betweenness centrality (0.043) - this node is a cross-community bridge._
- **Are the 5 inferred relationships involving `ScriptRunner` (e.g. with `How this project applies the rules` and `3.1 Dữ liệu`) actually correct?**
  _`ScriptRunner` has 5 INFERRED edges - model-reasoned connections that need verification._
- **Should `ScriptService` be split into smaller, more focused modules?**
  _Cohesion score 0.07433489827856025 - nodes in this community are weakly interconnected._