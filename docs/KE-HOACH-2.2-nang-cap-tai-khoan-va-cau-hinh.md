# Kế hoạch nâng cấp 2.2 – tài khoản 888API, Muse, likemmo, Cấu hình chạy (23/12/2026)

Nguyên tắc chung cho cả đợt:
- Trước khi sửa: đọc sơ đồ graphify (Studio_tool **chưa có** `graphify-out/` → tạo ở bước 0).
- Sau mỗi bước: cập nhật graphify + `ARCHITECTURE.md` (ArchitectureMapTest kiểm), bump bản 2.1.x.
- Mỗi file một việc; file > 800 dòng được chạm vào thì tách nhỏ luôn.

## Bước 0 – Nền móng
1. Tạo graphify cho Studio_tool (backend + frontend, bỏ node_modules/build-desktop/desktop-legacy).
2. Tìm trên GitHub các skill thiết kế giao diện (UI/UX) cho Claude, chọn 1–2 cái hợp Vue 3 + Tailwind + Element Plus,
   cài vào `.claude/skills/` của dự án, dùng cho mọi màn làm mới ở bước 2–4.

## Bước 1 – Muse: lấy mã qua API likemmo (bỏ mở web)
Hiện tại: `MuseService.loginWithOtp` → `inboxApi(otpUrl)` đọc temp-mail của người bán (tuan89.site), dự phòng mở trang bằng Chrome.

likemmo (https://likemmo.tech/docs): `POST https://likemmo.tech/api/v1/read-mail`, không cần key,
60 lần/phút/IP, mỗi lần tối đa 500 tài khoản; dòng tài khoản `email|pass|refresh_token|client_id`
(Hotmail/Outlook), `mode` = `graph` (khuyên dùng) → lỗi thì `oauth`. Trả `results[]` cùng thứ tự: `status` ok/empty/error, `code` mới nhất.

Làm:
- Tách lấy mã ra khỏi MuseService thành gói `ark.service.muse.otp`:
  - `OtpSource` (interface), `TempMailOtpSource` (cách cũ, giữ nguyên), `LikemmoOtpSource` (mới), `LikemmoClient` (HTTP + giới hạn 60/phút).
- Tài khoản Muse thêm trường `mailRefreshToken`, `mailClientId`, `mailPassword`; ô Nhập tài khoản nhận thêm dạng
  `email|pass|refresh_token|client_id[|proxy]`. Có refresh token → dùng likemmo; có otpUrl → cách cũ.
- Chống lấy nhầm mã cũ: chụp `code` trước khi bấm gửi mã trên muse.ai, chờ tới khi ra mã khác.
- Đăng nhập nhiều tài khoản: gom các tài khoản đang chờ mã vào **một** lần gọi batch (tiết kiệm lượt 60/phút).
- Lưu ý: likemmo nhận mật khẩu + refresh token của hộp thư (bên thứ ba). Chỉ gửi khi người dùng chọn cách này.

## Bước 2 – Trang tài khoản Muse
- Tách `MuseCard.vue` (443) → `views/MuseView.vue` + `components/muse/` (bảng, thanh công cụ, hộp nhập, hộp proxy).
- Tách endpoint Muse khỏi `SettingsController` → `MuseController` (`/api/v1/muse/...`).
- Thêm `createdAt` cho tài khoản (tài khoản cũ: suy từ thời gian tạo thư mục hồ sơ, không có thì theo id).
- Bảng: ô tích chọn, phân trang, 1 nút đảo **Mới nhất / Cũ nhất**, nút **Xoá đã chọn**.
- Hồ sơ Chrome sống chết cùng tài khoản:
  - Thêm tài khoản → tạo ngay `muse-chrome-<id>` (sao từ hồ sơ mẫu đã có Urban VPN).
  - Xoá tài khoản → đóng Chrome, xoá thư mục hồ sơ (thử lại vài lần vì Windows khoá file), báo nếu còn sót.
- **Đăng nhập tất cả**: làm xong 1 tài khoản (VPN Mỹ + extension) → dùng làm mẫu, sao hồ sơ sang các tài khoản
  còn lại rồi chạy `setup` lần lượt (cookie → likemmo → temp-mail), có nút Dừng.

## Bước 3 – Nhiều tài khoản 888API chạy song song
Hiện tại: 1 key `api888_key`; ảnh bị chặn cứng `IMAGE_INFLIGHT = 6` toàn app.

Làm:
- `Api888Accounts` lưu `~/.studio-tool/api888-accounts.json` (tên, key, bật/tắt, số ảnh song song/tk – mặc định 2,
  số dư, lỗi gần nhất). Key cũ tự chuyển thành tài khoản số 1.
- `Api888KeyPool`: mỗi tài khoản một hàng chờ riêng; tổng song song = tổng các tài khoản đang bật (không còn 6 cứng).
  Chọn tài khoản rảnh nhất; tài khoản 429/hết tiền thì nghỉ tạm, chuyển việc sang tài khoản khác.
- **Tổng số luồng do người dùng đặt** (ví dụ 20 luồng) → tự chia đều cho các tài khoản đang bật
  (10 tk → mỗi tk 2 luồng; 3 tk → 7/7/6). Có thể ghim số luồng riêng cho 1 tk, phần còn lại chia cho tk khác.
- **Tự phân bổ lại** mỗi khi danh sách tài khoản thay đổi:
  - Tk hết tiền / key lỗi / tắt → đánh dấu nghỉ, luồng của nó chia lại cho các tk còn lại; việc **đang chờ** của tk đó
    chuyển sang tk khác. Việc đã gửi đi thì vẫn hỏi trạng thái bằng đúng key cũ (không gửi lại → không mất tiền 2 lần).
  - Thêm tk mới / nạp tiền xong → tk vào lại vòng, luồng chia lại ngay, không cần dừng dự án.
  - Kiểm tra số dư định kỳ (và ngay khi gặp lỗi hết tiền) để tự bật lại tk đã được nạp.
- Bảng tài khoản hiện trực tiếp: số luồng đang được chia / đang chạy, số dư, trạng thái (Đang chạy / Hết tiền / Lỗi key / Tắt).
- Video 888API: gửi xoay vòng qua các tài khoản; **taskId ghi kèm tài khoản** (`888:<tk>:<task>`) để hỏi trạng thái
  và tải về đúng key (taskId cũ không có tk → dùng tài khoản số 1). Giữ nguyên luật không gửi lại khi chưa chắc.
- Tách `Api888Service` (1017): models / tài khoản+pool / hàng ảnh / chỗ để ảnh thành các file riêng.
- Giao diện: trang **Tài khoản Seedance** mới (tab 888API trước; BytePlus/BOTSD/boyesir giữ thẻ cũ),
  bảng tài khoản + nhập nhiều key một lần + nút kiểm tra số dư tất cả.

## Bước 4 – Tách "Cấu hình chạy" (Kịch bản hàng loạt)
Hiện tại: nằm trong `ScriptView.vue` (1987 dòng), dòng ~1280–1542, mọi nhà cung cấp chen chúc một khối.

Làm: `components/script/run-config/` với các thẻ (tab) riêng, đọc từ trên xuống:
1. **Nền tảng video** – Veo hay Seedance (`VeoRunConfig` giữ nguyên).
2. **Seedance** – chọn loại tài khoản, mỗi loại 1 file: `BytePlusConfig`, `Api888VideoConfig`, `BotsdConfig`,
   `BoyesirConfig`, `MuseConfig`; chỉ hiện đúng loại đang chọn; "Seedance dự phòng" của Veo nằm ở đây.
3. **Ảnh tham chiếu** – Seedream/888API, kích thước, viết prompt bằng AI.
4. **Thư mục & lưu** – thư mục ảnh/video, lưu ảnh đã duyệt, thư mục riêng NHAN VAT/BOI CANH/DAO CU.
5. **Chung cho Veo và Seedance** (cuối cùng) – Tỉ lệ, Chạy song song, Số lần thử.
- Mỗi thẻ có dòng tóm tắt + chấm báo thiếu cấu hình; nút Lưu cấu hình cố định dưới cùng.
- Dữ liệu/API lưu (`PUT /script-projects/{id}`) không đổi → không ảnh hưởng dự án cũ.

## Thứ tự & phát hành
0 → 1 → 2 → 3 → 4, mỗi bước một bản (2.1.38 …), build + test, cập nhật graphify/ARCHITECTURE.md rồi mới sang bước sau.
Chưa push GitHub khi chưa được bảo (main đang đi trước 9 commit).
