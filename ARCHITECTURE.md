# Kiến trúc Studio Tool

> **Luật đồng bộ:** mọi thay đổi code / luồng / schema / prompt / test / cấu trúc thư mục phải cập nhật file này **trong cùng thay đổi**.
> `ArchitectureMapTest` (chạy trong `mvnw test` của `backend/`) hỏng khi một đường dẫn trong **Bản đồ code** không còn,
> hoặc có thư mục module mới mà bản đồ chưa nhắc tới.

Quy ước code: `CLAUDE.md`. Chi tiết Veo / Seedance: `README.md`. `backend/...` dưới đây = `backend/src/main/java/ark`.

## 1. Kiến trúc

```mermaid
flowchart LR
  UI["frontend (Vue 3, Pinia, Element Plus)<br/>api.js"] -->|"/api/v1 :8090 (desktop :18090)"| C["controller/*"]
  C --> S["service/* (ScriptService, ProjectFolderService…)"]
  S --> R["repository/* + entity/* (JPA, H2)"]
  S --> RUN["ScriptRunner<br/>(@Scheduled hàng đợi clip)"]
  RUN --> VEO["service/veo (VeoClipRunner…)"]
  VEO --> FC["integration/flow (FlowClient) → Google Flow"]
  VEO --> CH["Chrome: captcha, đăng nhập lấy cookie"]
  RUN --> SD["Seedance: integration/byteplus · botsd · api888 · boyesir · oneroute · vipprompt"]
  S --> CFG["config/Config<br/>%USERPROFILE%\.studio-tool (key, cookie — ngoài repo)"]
  D["desktop/DesktopLauncher<br/>(bản cài jpackage)"] --> C
```

Veo được viết lại bằng Java từ Vidora Studio (giữ logic RPC, chia tài khoản, xử lý lỗi). Model tự cập nhật từ `models/catalog.json` trên GitHub.

## 2. Luồng dữ liệu (kịch bản hàng loạt)

```mermaid
flowchart TD
  A["Thư mục giao của PAM Studio<br/>all-video-prompts.xlsx · reference-prompts.xlsx · voice-overlay.xlsx<br/>+ Ảnh tham chiếu/ (tên file = ID)"] --> B["ProjectFolderService<br/>chọn thư mục dự án, nhận Excel theo tiêu đề cột"]
  X["Excel kịch bản Seedance"] --> I["ScriptImportService<br/>sheet KỊCH BẢN → ScriptClip; NHÂN VẬT/BỐI CẢNH/ĐẠO CỤ → ScriptReference"]
  B --> I
  I --> M["Gán ảnh cho mã tham chiếu<br/>ProjectFolderService (tên file = mã) · ScriptFileMatcher (chấm điểm)<br/>ScriptClip.refCodes = thứ tự Image 1, 2…"]
  M --> G{"Thiếu ảnh?"}
  G -->|có| IM["ScriptImageRunner (Seedream) / VeoImageMaker (Banana trên Flow) / 888API<br/>PAM Seedance: theo đợt, ảnh đầu vào = cột ID reference"]
  IM --> M
  G -->|đủ| Q["ScriptRunner: clip PENDING đủ ảnh → chạy song song"]
  Q -->|Veo| V["VeoClipRunner: chọn tài khoản rảnh (VeoAccountPool)"]
  V --> U["FlowVideoService: tải ảnh lên Flow (VeoUpload nhớ, không tải lại)<br/>→ captcha → RPC tạo video (FlowVideoRequests)"]
  U --> P["Poll trạng thái tới khi có link"]
  P --> DL["Tải video → Videos/ của dự án"]
  Q -->|"Seedance / Veo lỗi (VeoErrorPolicy)"| SE["BytePlus / BOTSD / 888API: tạo task → poll → tải video"]
  SE --> DL
  DL --> F["FileLibraryService: thư viện file, xem / tải zip"]
```

### Mất quyền / mất mạng (02/01/2027)

`AccessGuard` (luồng nền riêng, không cần giao diện mở) đếm giờ; `WorkGate` là cổng mọi hàng chờ phải hỏi; `AppStopper` dừng gọn.

| Tình huống | API + giao diện | Việc nền |
|---|---|---|
| Chưa từng có quyền trong lần chạy này | màn đăng nhập, không đếm | không chạy |
| Bị thu quyền / giấy phép hết hạn | khóa ngay, báo lý do + đếm ngược | chạy tiếp tối đa 5 phút, không tự thêm việc → dừng, tắt app |
| Mất mạng (máy chủ quản lý VÀ mọi điểm dò khác không tới được) | vẫn dùng, hiện đếm ngược | 5 phút liên tục → dừng, tắt app |
| Chỉ máy chủ quản lý hỏng | bình thường (giấy phép offline 3 ngày) | bình thường |
| Tự đăng xuất | màn đăng nhập | thêm tối đa 5 phút rồi dừng, app ở lại |

- "5 phút" chỉ có ở `AccessGuard.GRACE`. Giờ máy ngủ không tính.
- Nguồn tạo video / ảnh mới: gửi việc qua `ScriptRunner.send` / `JobContext.send` (hoặc `WorkGate.send`) để mã việc được lưu ngay; vòng chờ kiểm `halted(clipId)`, thoát ra mà không phải người dùng bấm Dừng thì `throwIfStopped`. Hàng chờ mới: kiểm `gate.running()`, cài `BackgroundWork`.
- Chết đúng lúc đang gửi (cột `sendingAt` còn giá trị): lần mở sau báo người dùng kiểm tra, không tự gửi lại.
- Không `shutdownNow()` luồng có ghi DB: ngắt luồng đang ghi có thể đóng file H2.

### Muse: đăng nhập bằng mã email (23/12/2026)

Tài khoản Muse đăng nhập bằng cookie `hatch_sess`, hoặc email + mã. Mã đọc từ `OtpMailbox` do `MuseMailboxes` chọn:
Hotmail/Outlook (`email|pass|refresh_token|client_id`) → `LikemmoInbox` qua API likemmo (không mở web); link hộp thư tạm bên bán
→ `TempMailInbox` (đọc thẳng → DNS công cộng → nhờ Chrome của tài khoản). Chụp thư đang có trước khi bấm gửi mã để không nhập mã cũ.

### 888API: nhiều tài khoản, chia luồng (23/12/2026)

`Api888Pool` chia TỔNG số luồng (người dùng đặt; 0 = 6/tài khoản) đều cho các tài khoản đang chạy được (ghim thì giữ số ghim).
Mỗi ảnh (`Api888Service.makeImage`) / video (`ScriptRunner.runApi888`) lấy một lượt ở tài khoản còn trống nhiều nhất, giữ tới khi xong.
Lỗi hết tiền / 401 lúc GỬI (chưa tạo task) → tài khoản nghỉ, gửi lại bằng tài khoản khác; không còn tài khoản → lỗi 402 (dự án tạm dừng).
taskId video `888:a<tk>:<task>` để hỏi tiến độ / tải về bằng đúng key; clip bản cũ `888:<task>` dùng tài khoản đầu.

### PAM Seedance: ảnh tạo theo đợt (18/12/2026)

`reference-prompts.xlsx` của PAM có cột **ID reference** = ảnh đầu vào của prompt theo thứ tự (ảnh 1 trước).
`ScriptImportService` lưu vào `ScriptReference.inputCodes`; `ScriptImageRunner` chỉ tạo mã khi mọi ảnh đầu vào đã có và đã duyệt
(`waitingInput`), rồi gửi đúng các file đó theo thứ tự (Seedream / Flow / 888API), không thêm câu dặn mặt / trang phục.
Thứ tự đợt: nhân vật, đạo cụ → ảnh 3D không gian `LOC-X.space` → góc chính `LOC-X.primary` → góc phụ `LOC-X.secondary`
→ ảnh góc quay `LOC-X.cam-<mã>`. Mã có dấu chấm là bước trung gian: tự duyệt (`ScriptReference.isPipelineStep`) để đợt sau chạy tiếp.
Ảnh duyệt nằm ở `Ảnh tham chiếu/<MÃ>.<đuôi>`; PAM Studio đồng bộ về phim (bước `.space/.primary/.secondary` vào `board-work/`, tự ghép bảng địa điểm).

## 3. Bản đồ code (Codebase Map)

| Đường dẫn | Vai trò |
|---|---|
| `README.md` | Tổng quan, bảng "Code Veo nằm ở đâu" |
| `CLAUDE.md` | Quy ước kiến trúc + luật đồng bộ cho agent |
| `start-all.bat` | Chạy backend + frontend khi dev |
| `backend/pom.xml` | Maven, Spring Boot 3 / Java 17 |
| `backend/src/main/resources/application.properties` | Cổng, H2, cấu hình Spring |
| `backend/src/main/resources/desktop/icon.png` | Biểu tượng khay / cửa sổ bản desktop |
| `backend/src/main/java/ark/ArkStudioApplication.java` | Điểm vào Spring Boot |
| `backend/src/main/java/ark/desktop/DesktopLauncher.java` | Điểm vào bản desktop (cửa sổ, cổng 18090) |
| `backend/src/main/java/ark/config/Config.java` | Đọc/ghi `config.properties` ngoài repo |
| `backend/src/main/java/ark/config/SafeFiles.java` | Ghi file cấu hình / tài khoản an toàn khi máy tắt ngang (file tạm → ép xuống ổ → đổi tên) + bản chụp mỗi ngày `.ngay-YYYY-MM-DD` (giữ 7) |
| `backend/src/main/java/ark/config/ListCacheResetFilter.java` | Mọi lệnh sửa (/api/ không phải GET) → quên số đếm dự án đã nhớ 15 s của `ScriptService.list()` |
| `backend/src/main/java/ark/config/RequestPaths.java` | Đường dẫn đã chuẩn hóa dùng chung cho 4 bộ lọc; viết không chuẩn = đóng |
| `backend/src/main/java/ark/config/LocalOriginFilter.java` | Mọi yêu cầu: Host phải là 127.0.0.1 / localhost / [::1]; lệnh sửa: Origin (nếu có) cũng vậy, cổng nào cũng được (Vite dev) |
| `backend/src/main/java/ark/config/LicenseGateFilter.java` | Cổng đăng nhập App Manager: chặn nghiệp vụ `/api/**` khi máy chưa có quyền (`LicenseService.allowedCached()`, trả 403 `NEED_LICENSE`); luôn mở `/api/v1/license/*` + `/api/v1/app/*` (ping / heartbeat / closing / quit / update) |
| `backend/src/main/java/ark/controller/LicenseController.java` | REST đăng nhập App Manager (`/api/v1/license`): trạng thái / đăng nhập / đổi mật khẩu / đăng xuất (luôn mở, không bị cổng chặn) |
| `backend/src/main/java/ark/controller/ScriptProjectController.java` | REST kịch bản hàng loạt: nhập, gán ảnh, chạy, làm lại |
| `backend/src/main/java/ark/controller/VeoController.java` | REST Veo cho màn kịch bản |
| `backend/src/main/java/ark/controller/VeoAccountController.java` | REST tài khoản Google Flow |
| `backend/src/main/java/ark/controller/GenerationController.java` | REST tạo ảnh/video lẻ (job 202) |
| `backend/src/main/java/ark/controller/MuseController.java` | REST tài khoản Muse (`/api/v1/settings/muse`): nhập, xoá nhiều (kèm hồ sơ), VPN, đăng nhập |
| `backend/src/main/java/ark/controller/Api888AccountController.java` | REST tài khoản 888API (`/api/v1/api888/accounts`): nhập key, ghim luồng, tổng luồng, số dư |
| `backend/src/main/java/ark/controller/OneRouteController.java` | REST key 1Route (`/api/v1/settings/oneroute`) |
| `backend/src/main/java/ark/controller/VippromptController.java` | REST key Vipprompt 狼帧 (`/api/v1/settings/vipprompt`) + danh mục model |
| `backend/src/main/java/ark/controller/UpscaleController.java` | REST nâng 4K (`/api/v1/upscale`): cài đặt, hàng đợi, xếp hàng clip / cả dự án, huỷ, phát file 4K |
| `backend/src/main/java/ark/controller/MusicController.java` | Nhạc nền giao diện (`/api/v1/music`): bài nằm ở `~/.studio-tool/music/` từng máy (không đóng gói – repo công khai), đổi bài / phát / xoá |
| `backend/src/main/java/ark/dto/` | DTO request/response |
| `backend/src/main/java/ark/entity/ScriptClip.java` | Một clip: prompt, `refCodes` theo thứ tự ảnh, trạng thái |
| `backend/src/main/java/ark/entity/ClipUpscale.java` | Trạng thái nâng 4K của clip (bảng riêng `clip_upscale`, khoá = id clip, `sourceFileId` = video đã nâng) |
| `backend/src/main/java/ark/entity/ScriptReference.java` | Một mã ảnh tham chiếu (CHAR/LOC/PROP) + ảnh gán |
| `backend/src/main/java/ark/entity/ScriptProject.java` | Dự án kịch bản + cấu hình chạy |
| `backend/src/main/java/ark/entity/VeoUpload.java` | Ảnh đã tải lên Flow (chống tải lại) |
| `backend/src/main/java/ark/repository/ScriptClipRepository.java` | JPA clip, cập nhật trạng thái có điều kiện (`moveIf`) |
| `backend/src/main/java/ark/exception/GlobalExceptionHandler.java` | Lỗi → `ApiError` JSON |
| `backend/src/main/java/ark/service/LicenseService.java` | Cổng đăng nhập App Manager (app `studio`): giữ trạng thái quyền (`allowedCached`), đăng nhập / đổi mật khẩu / kiểm lại máy chủ; nhúng SERVER + khóa công khai |
| `backend/src/main/java/ark/service/LicenseClient.java` | Client App Manager (bản chép chung với PAM): khóa máy (`machineId`), đăng nhập 1 lần, giấy phép Ed25519 (3 ngày dùng offline), đổi mật khẩu tạm; lưu `%APPDATA%\AppManager\studio.json` |
| `backend/src/main/java/ark/service/ProjectFolderService.java` | Dự án theo thư mục: đọc Excel PAM, đồng bộ `Ảnh tham chiếu/`, `Videos/` |
| `backend/src/main/java/ark/service/ScriptImportService.java` | Excel → ScriptClip / ScriptReference |
| `backend/src/main/java/ark/service/ScriptExcelReaders.java` | Đọc từng loại sheet Excel (KỊCH BẢN, NHÂN VẬT, BỐI CẢNH / ĐẠO CỤ, bộ KET QUA); `ScriptImportService` chỉ ghi DB |
| `backend/src/main/java/ark/service/ClipRefEdit.java` | Sửa tay ảnh tham chiếu của clip (thứ tự Ảnh 1, 2…, tạo mã mới, `ScriptClip.refsEdited` → quét lại Excel không ghi đè) |
| `backend/src/main/java/ark/service/ScriptFileMatcher.java` | Ghép file ảnh với mã tham chiếu (chấm điểm) |
| `backend/src/main/java/ark/service/ReferencesJson.java` | Đọc `references.json` (bộ hero-name) |
| `backend/src/main/java/ark/service/ScriptService.java` | Nghiệp vụ dự án: cấu hình, ảnh, chạy / dừng, làm lại |
| `backend/src/main/java/ark/service/ScriptRunChecks.java` | Kiểm tra key / tài khoản / model trước khi chạy dự án |
| `backend/src/main/java/ark/service/ScriptCodes.java` | Chọn clip theo mã / STT / khoảng, tên cảnh, so tên file với mã ảnh |
| `backend/src/main/java/ark/service/ScriptDtoParts.java` | Phần phụ đổi clip sang dữ liệu giao diện (nguồn đã gửi, phân tích kiểm duyệt) |
| `backend/src/main/java/ark/service/ClipSender.java` | Gửi clip và lưu mã việc; không rõ bên kia nhận chưa thì đánh dấu "chưa chắc đã gửi", không tự gửi lại |
| `backend/src/main/java/ark/service/PayAgain.java` | Chặn gửi mới clip / ảnh có thể đã tính tiền hoặc đã xong, xóa dự án còn clip đã trả tiền khi chưa có `payAgain` (409 `MAYBE_PAID`); mọi đường "tạo lại" đi qua đây |
| `backend/src/main/java/ark/service/TaskClips.java` | Trang Task video: task nào của clip nào, gắn task cho clip chưa chắc đã gửi, gỡ task gắn nhầm |
| `backend/src/main/java/ark/exception/PlainError.java` | Đổi lỗi kỹ thuật thành lời: đã gửi chưa, mất tiền không, làm gì tiếp |
| `backend/src/main/java/ark/service/PaidAsk.java` | Trang tạo lẻ: hỏi về lượt cũ cùng loại, cùng nhà cung cấp có thể đã tính tiền; đồng ý chỉ tính cho đúng lượt đã nêu (`paidSeen`) |
| `backend/src/main/java/ark/service/ImageFetcher.java` | Trang Tạo ảnh: tải ảnh đã tạo xong về máy, tách khỏi lúc gửi; `POST /jobs/{id}/fetch-images` tải lại không gửi mới |
| `backend/src/test/java/ark/testing/KeepOffRealData.java` | Tự áp cho mọi lớp test: không cho ghi vào thư mục dữ liệu thật của người dùng |
| `backend/src/main/java/ark/service/ScriptRunner.java` | Hàng đợi clip, gửi Veo / Seedance, thử lại, tải video |
| `backend/src/main/java/ark/service/ClipRunnerVeo.java` | Clip chạy Veo + chuyển dự phòng sang Seedance |
| `backend/src/main/java/ark/service/ClipRunnerBotsd.java` | Clip chạy BOTSD |
| `backend/src/main/java/ark/service/ClipRunnerMuse.java` | Clip chạy Muse |
| `backend/src/main/java/ark/service/ClipRunnerOneRoute.java` | Clip chạy video 1Route |
| `backend/src/main/java/ark/service/ClipRunnerVipprompt.java` | Clip chạy video Vipprompt (mã X-LF-Task-ID lưu trước khi gửi, ảnh tải lên /v1/reference-media) |
| `backend/src/main/java/ark/service/ClipRunnerBoyesir.java` | Clip chạy boyesir |
| `backend/src/main/java/ark/service/ClipRunnerApi888.java` | Clip chạy 888API (gửi, đổi link ảnh, theo dõi, lỗi riêng); tải video xong lỗi → giữ taskId, không gửi task mới |
| `backend/src/main/java/ark/service/Api888DownloadRescue.java` | Mở app: clip 888API lỗi TẢI VỀ (task đã xong, vd "URI with undefined scheme" 25/12/2026) → lấy taskId từ log, tải lại video, không tốn tiền |
| `backend/src/main/java/ark/service/ClipErrorPolicy.java` | Phân loại lỗi clip: thử lại / chờ / tạm dừng dự án / kiểm duyệt |
| `backend/src/main/java/ark/service/Api888Outage.java` | 888API trục trặc: dự án nghỉ tăng dần rồi gửi lại, không trừ lần thử; quá lâu thì tạm dừng |
| `backend/src/main/java/ark/service/ScriptImageRunner.java` | Hàng đợi tạo ảnh tham chiếu Seedream |
| `backend/src/main/java/ark/service/ImageErrorPolicy.java` | Phân loại lỗi tạo ảnh (mạng, kiểm duyệt, thử lại) |
| `backend/src/main/java/ark/service/PamBoardMaker.java` | Bảng bối cảnh PAM ghép bằng máy |
| `backend/src/main/java/ark/service/ReferenceFiles.java` | File ảnh tham chiếu trên máy: chép, cất bản cũ, đặt tên |
| `backend/src/main/java/ark/service/ImageJobMemo.java` | Nhớ job ảnh đã gửi (1Route / 888API) để thử lại theo dõi tiếp, không tính tiền 2 lần |
| `backend/src/main/java/ark/service/ScriptPromptBuilder.java` | Prompt Seedream từ mô tả Excel |
| `backend/src/main/java/ark/service/ModelCatalogService.java` | Tải `models/catalog.json` tự cập nhật |
| `backend/src/main/java/ark/service/FileLibraryService.java` | Thư viện file đầu ra; xoá lẻ / hàng loạt theo dự án (`POST /api/v1/files/delete`, file trong thư mục dự án chỉ bỏ khỏi thư viện) |
| `backend/src/main/java/ark/service/UpdateService.java` | Tự cập nhật qua GitHub Releases |
| `backend/src/main/java/ark/service/ReleasePageReader.java` | Đọc bản mới nhất từ trang web GitHub Releases khi API hết lượt (403 / 429) |
| `backend/src/main/java/ark/service/Api888Service.java` | 888API: model, tạo ảnh (lấy luồng qua `Api888Pool`), tải ảnh lên link công khai |
| `backend/src/main/java/ark/service/Api888ImageHosts.java` | Link ảnh công khai cho 888API (Litterbox, tmpfile.link, pomf, TOS), thứ tự thử |
| `backend/src/main/java/ark/service/Api888ImageTasks.java` | Task ảnh bất đồng bộ 888API: gửi, tìm theo khoá, theo dõi tiếp |
| `backend/src/main/java/ark/service/Api888ModelSpecs.java` | Đọc bảng giá / thông số model 888API |
| `backend/src/main/java/ark/service/api888/` | Nhiều tài khoản 888API: `Api888Accounts` (`~/.studio-tool/api888-accounts.json`, tổng luồng), `Api888Pool` (chia luồng, hết tiền / lỗi key thì chia lại, kiểm số dư 5 phút) |
| `backend/src/main/java/ark/service/MuseService.java` | Muse (muse.ai): Chrome theo tài khoản, VPN / proxy, đăng nhập, tạo video |
| `backend/src/main/java/ark/service/MusePage.java` | Các bước trên trang muse.ai (gắn ảnh, gửi prompt, chờ, tải video) |
| `backend/src/main/java/ark/service/MuseLoginSteps.java` | Đăng nhập Muse: OTP, cookie, gõ / bấm trên trang |
| `backend/src/main/java/ark/service/MuseRotation.java` | Hàng chờ tài khoản Muse: giữ 10–20 hồ sơ Chrome đang dùng, tự đăng nhập tài khoản kế tiếp, hết lượt / lỗi thì xoá hồ sơ |
| `backend/src/main/java/ark/service/MuseAccountPicker.java` | Chọn tài khoản Muse cho clip, ghi IP, kiểm nước IP |
| `backend/src/main/java/ark/service/MuseAccounts.java` | Danh sách tài khoản Muse (`~/.studio-tool/muse-accounts.json`), nhập dòng tài khoản |
| `backend/src/main/java/ark/service/muse/` | Muse tách nhỏ: hộp thư nhận mã (`OtpMailbox`, `TempMailInbox` tuan89, `TempMailPlusInbox` tempmail.plus, `LikemmoInbox`, `MuseMailboxes`), hồ sơ Chrome (`MuseProfiles`: tạo / xoá / chép VPN / dọn hồ sơ thừa) |
| `backend/src/main/java/ark/integration/likemmo/LikemmoClient.java` | API likemmo đọc mã Hotmail/Outlook (gom lô, giữ dưới 60 lần/phút, graph → oauth) |
| `backend/src/main/java/ark/service/oneroute/` | `OneRouteService`: model video Seedance 1Route, gửi / chờ / tải video, tạo ảnh tham chiếu (model `1r:…`), key video + key ảnh |
| `backend/src/main/java/ark/service/vipprompt/` | `VippromptCatalog` (danh mục model video / ảnh đọc từ `/api/relay/groups`, nhớ 10 phút), `VippromptService` (key, tải ảnh tham chiếu, body video, chờ / tải video, ảnh model `vp:…`) |
| `backend/src/main/java/ark/service/upscale/` | Nâng 4K: `Upscale4kService` (hàng đợi 1 clip/lần, tự nhặt clip SUCCEEDED sau lúc bật, file ra `Videos/4K/`; Quét lại dự án → `recheckProject` bỏ dấu 4K của clip mất file 4K rồi xếp nâng lại), `UpscaleEngine` (Video2X / SeedVR2 + ffmpeg), `UpscaleSettings` (khoá `upscale_*`, mặc định bật), `UpscaleInstaller` (tự tải Video2X + ffmpeg, RTX VSR = uv + Python 3.12 + nvidia-vfx về `.studio-tool/tools`), `GpuInfo` (có card NVIDIA RTX không → chế độ mặc định RTX) |
| `backend/src/main/resources/upscale/` | `rtxvsr_lite.py`: nâng video bằng NVIDIA RTX Video Super Resolution (nvidia-vfx: làm nét DEBLUR 1:1 rồi phóng ULTRA ngay trên card, chép khung qua cudart vào vòng bộ đệm pinned, không PyTorch), ffmpeg giải mã / NVENC H.264 nén (HEVC trình xem trong app không phát) |
| `backend/src/main/java/ark/service/access/` | Luật mất quyền / mất mạng: `AccessGuard` (đếm giờ), `WorkGate` (cổng việc nền), `SocketNetworkProbe` (dò mạng), `AppStopper` + `BackgroundWork` (dừng gọn), `AppExit` (tắt app + tiến trình con) |
| `backend/src/main/java/ark/service/JobResumer.java` | Trang Tạo video: lấy tiếp kết quả của job đã gửi khi app dừng giữa chừng |
| `backend/src/main/java/ark/service/veo/VeoClipRunner.java` | Chạy một clip Veo, đổi tài khoản khi lỗi |
| `backend/src/main/java/ark/service/veo/VeoAccountPool.java` | Chia clip cho tài khoản, giới hạn luồng Flow |
| `backend/src/main/java/ark/service/veo/VeoPromptBuilder.java` | Prompt / ảnh / thời lượng gửi Veo |
| `backend/src/main/java/ark/service/veo/FlowVideoService.java` | Tải ảnh → tạo video → poll → tải video |
| `backend/src/main/java/ark/service/veo/FlowSessionService.java` | Phiên Flow theo tài khoản từ cookie |
| `backend/src/main/java/ark/service/veo/FlowCaptchaService.java` | Lấy reCAPTCHA bằng Chrome |
| `backend/src/main/java/ark/service/veo/VeoErrorPolicy.java` | Thử lại / chuyển Seedance / tạm dừng |
| `backend/src/main/java/ark/service/veo/VeoImageMaker.java` | Ảnh tham chiếu bằng Banana trên Flow |
| `backend/src/main/java/ark/service/veo/VeoAccountService.java` | Tài khoản Flow, nhập từ Vidora |
| `backend/src/main/java/ark/integration/flow/FlowClient.java` | Gọi Google Flow như trình duyệt |
| `backend/src/main/java/ark/integration/flow/FlowVideoRequests.java` | Payload RPC tạo video / tải ảnh, đọc trạng thái |
| `backend/src/main/java/ark/integration/flow/FlowImages.java` | Chuẩn hóa ảnh trước khi tải lên Flow |
| `backend/src/main/java/ark/integration/flow/FlowErrors.java` | Phân loại lỗi Flow, giải thích tiếng Việt |
| `backend/src/main/java/ark/integration/ProviderError.java` | Lỗi do nhà cung cấp trả lời: 4xx (trừ 408) là từ chối rõ = chưa gửi, còn lại là chưa chắc |
| `backend/src/main/java/ark/integration/SubmitRefused.java` | Trả lời 2xx mà JSON nêu rõ lý do từ chối: báo lỗi, không thử lại |
| `backend/src/main/java/ark/integration/byteplus/TaskFailedException.java` | BytePlus báo việc đã hỏng (khác lỗi đường truyền) |
| `backend/src/main/java/ark/integration/byteplus/VideoGenerator.java` | Seedance BytePlus: tạo task → poll → tải |
| `backend/src/main/java/ark/integration/botsd/BotsdClient.java` | Client BOTSD |
| `backend/src/main/java/ark/integration/api888/Api888Client.java` | Client 888API |
| `backend/src/main/java/ark/integration/boyesir/BoyesirClient.java` | Client boyesir.com |
| `backend/src/main/java/ark/integration/oneroute/` | Client 1Route: video `video.1route.dev` (/v1/videos), ảnh job Studio `api.1route.dev` (/api/v1/images/…/jobs), `OneRouteException` |
| `backend/src/main/java/ark/integration/vipprompt/` | Client Vipprompt 狼帧 `vipprompt.cn`: /v1/videos, /v1/videos/tasks/{id}, /v1/images/…, /v1/reference-media, `VippromptException` |
| `backend/src/main/java/ark/integration/veo/VeoException.java` | Lỗi Veo có phân loại |
| `backend/src/test/java/ark/ArchitectureMapTest.java` | Kiểm bản đồ này còn khớp cây thư mục |
| `backend/src/test/java/ark/integration/flow/FlowClientTest.java` | Test client Flow |
| `backend/src/test/java/ark/service/veo/VeoErrorPolicyTest.java` | Test chính sách lỗi Veo |
| `backend/src/test/java/ark/entity/PamSeedanceInputsTest.java` | Test ảnh đầu vào theo đợt / mã bước PAM Seedance |
| `backend/src/test/resources/flow/flowVideoStatusFixtures.json` | Mẫu phản hồi trạng thái video Flow |
| `frontend/vite.config.js` | Dev server :5183, proxy `/api` |
| `frontend/src/Root.vue` | Bọc cổng đăng nhập App Manager quanh App: hiện `LoginGate` khi chưa có quyền, App khi có; áp chủ đề (Tết/sáng/tối) ngay trong setup trước khi màn đăng nhập hiện; nghe `need-license` + hỏi `/license/status` mỗi 5 giây (không ép gọi máy chủ), hiện `AccessCountdown` khi mất mạng. Bị thu quyền GIỮA PHIÊN → chỉ lật về `LoginGate` (cờ `sessionEnded`, KHÔNG thoát app, việc nền ở backend chạy nốt), không dùng khi mở app lần đầu |
| `frontend/src/components/LoginGate.vue` | Màn đăng nhập Tết 2027: ba trạng thái (kiểm tra / đăng nhập / đổi mật khẩu tạm), link "Quên mật khẩu?" tới `server`, "Thử lại"; gọi `/license/*` với `{ silent: true }`; pháo giấy khi đăng nhập thành công rồi mở app; prop `sessionEnded` → "Phiên đã kết thúc", luôn kèm lý do máy chủ báo (`reason`) và đếm ngược (`AccessCountdown.vue`) |
| `frontend/src/components/AccountBar.vue` | Tài khoản đang dùng + Đăng xuất (hỏi lại kèm số việc đang chạy, chữ chưa lưu) |
| `frontend/src/composables/drafts.js` | Nháp chữ đang gõ và chỗ đang làm trong localStorage; không dùng cho khóa, mật khẩu |
| `frontend/src/composables/useScriptDrafts.js` | Nháp của trang Kịch bản; bản đã lưu đổi từ nơi khác thì không đè, mời người dùng chọn |
| `frontend/src/composables/payAgain.js` | Gặp `MAYBE_PAID` thì hỏi rồi gọi lại với `payAgain` / `paidSeen` |
| `frontend/src/composables/holdRows.js` | Đang gõ trong chi tiết clip thì danh sách đứng yên để không mất ô đang gõ |
| `frontend/src/components/festive/` | Hiệu ứng Tết của màn đăng nhập (dùng biến `--gate-*/--accent-*` ở `style.css`): `TetPetals` (canvas hoa mai/đào rơi), `TetLanterns` (lồng đèn đung đưa SVG/CSS), `TetConfetti` (pháo giấy một lần); tôn trọng `prefers-reduced-motion`, tạm dừng khi ẩn tab, dọn sạch khi rời màn |
| `frontend/src/api.js` | Cổng gọi backend (403 `NEED_LICENSE` → phát sự kiện `need-license`, không toast) |
| `frontend/src/router.js` | Định tuyến các trang |
| `frontend/src/views/ScriptView.vue` | Màn kịch bản hàng loạt |
| `frontend/src/components/BackgroundMusic.vue` | Nhạc nền ở sidebar: phát lặp, bật / tắt + âm lượng nhớ theo máy, bị chặn tự phát thì chờ cú bấm đầu tiên, Đổi bài |
| `frontend/src/components/script/tabs/ClipsTab.vue` | Tab Clip của màn kịch bản: bảng clip, Chi tiết clip (prompt, ảnh tham chiếu, lỗi, phân tích chặn); dữ liệu qua `provide('scriptView')` của ScriptView |
| `frontend/src/components/script/tabs/RefsTab.vue` | Tab Ảnh tham chiếu: tổng quan mã, lưới ảnh, duyệt / tạo lại / tải lên |
| `frontend/src/composables/usePolling.js` | Hỏi server định kỳ chỉ khi trang đang mở và cửa sổ đang hiện |
| `frontend/src/components/script/ClipRefEditor.vue` | Ô Chi tiết clip: thêm / bỏ / đổi thứ tự ảnh tham chiếu, gợi ý mã prompt nhắc tới; `composables/referenceOrder.js` viết lại dòng REFERENCE ORDER |
| `frontend/src/views/VeoView.vue` | Tài khoản / captcha Google Flow |
| `frontend/src/components/script/run-config/` | Cấu hình chạy chia thẻ: `RunConfigPanel` (1 Nền tảng video · 2 Seedance · 3 Ảnh tham chiếu · 4 Thư mục & lưu · 5 Chung), `SeedanceTab`, `FitSummary`, `RefImageTab`, `FoldersTab`, `CommonTab`; dữ liệu qua `provide('runConfig')` của ScriptView |
| `frontend/src/components/script/run-config/providers/` | Mỗi loại tài khoản Seedance một file: BytePlus / 888API / BOTSD / boyesir / 1Route / Vipprompt / Muse |
| `frontend/src/composables/useApi888Models.js` | Model video 888API + lọc dòng / độ phân giải / tìm chữ (dùng chung) |
| `frontend/src/composables/useBoyesirModels.js` | Model + giá boyesir (dùng chung) |
| `frontend/src/components/veo/VeoRunConfig.vue` | Cấu hình chạy Veo của dự án |
| `frontend/src/components/RefFolderImport.vue` | Nhập ảnh tham chiếu từ thư mục |
| `frontend/src/composables/useVeo.js` | Trạng thái Veo dùng chung |
| `frontend/src/views/MuseView.vue` | Trang Muse: bảng tài khoản + thẻ Đăng nhập tất cả / Nhập tài khoản / Cài đặt |
| `frontend/src/components/muse/` | Phần của trang Muse: `MuseAccountsTable` (tích chọn, Mới nhất/Cũ nhất, phân trang, xoá nhiều), `MuseLoginAllPanel`, `MuseImportPanel`, `MuseSettingsForm` |
| `frontend/src/composables/useMuse.js` | Trạng thái + thao tác tài khoản Muse dùng chung |
| `frontend/src/views/SeedanceAccountsView.vue` | Trang Tài khoản Seedance (888API nhiều tài khoản) |
| `frontend/src/components/api888/` | `Api888AccountsTable` (luồng được chia / đang chạy, số dư), `Api888ThreadsPanel` (tổng luồng, thêm key) |
| `frontend/src/composables/useApi888Accounts.js` | Trạng thái + thao tác tài khoản 888API |
| `frontend/src/components/oneroute/` | `OneRouteCard`: key video / ảnh 1Route + bảng model (trang Tài khoản Seedance) |
| `frontend/src/composables/useOneRoute.js` | Trạng thái key + model video 1Route (dùng chung) |
| `frontend/src/components/vipprompt/` | `VippromptCard`: key Vipprompt + bảng model video lọc được (trang Tài khoản Seedance) |
| `frontend/src/composables/useVipprompt.js` | Trạng thái key + danh mục model video Vipprompt (dùng chung) |
| `frontend/src/components/upscale/` | `Upscale4kBar` (bật tự nâng 4K, chế độ, hàng đợi – trên bảng clip), `ClipUpscaleCell` (nhãn / nút 4K từng dòng) |
| `frontend/src/composables/useUpscale4k.js` | Trạng thái + lệnh hàng đợi nâng 4K (dùng chung) |
| `frontend/src/stores/references.js` | Store Pinia ảnh tham chiếu |
| `models/catalog.json` | Danh mục model tự cập nhật |
| `packaging/build-desktop.ps1` | Đóng gói bản cài Windows (bỏ qua test) |
| `.github/workflows/windows.yml` | Đẩy `main` → test, tự tăng số, đóng gói Setup, đăng GitHub Release (app tự thấy bản mới) |
| `.github/workflows/mac.yml` | Đóng gói .dmg, chỉ chạy khi bấm tay |
| `packaging/bump-version.ps1` | Tăng phiên bản phát hành |
| `scripts/` | Script phụ (giải phóng cổng, QC clip) |
| `docs/` | Kế hoạch, tài liệu API, hướng dẫn |
| `docs/SO-LOI.md` | Sổ lỗi đã sửa: nguyên nhân, cách sửa, test giữ |
| `docs/api/google-flow-2026-12-16.md` | Ghi chép API Google Flow |
| `graphify-out/GRAPH_REPORT.md` | Sơ đồ graphify của code (đọc trước khi nâng cấp, `graphify update .` sau khi sửa) |
| `desktop-legacy/` | Bản desktop cũ byteplus-ark (tách riêng, không build cùng) |
