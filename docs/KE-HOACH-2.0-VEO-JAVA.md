# Kế hoạch 2.0 – Viết lại Veo trong backend Java + frontend Vue, bỏ engine Node

**Mục tiêu:** Studio Tool chỉ còn hai phần, `backend\` (Spring Boot) và `frontend\` (Vue 3), như Ark Studio.
Bỏ thư mục `veo-engine\` (mã Vidora / Node.js). Máy dùng app không cần cài Node.js.
Tính năng kịch bản hàng loạt giữ nguyên: mỗi dự án chọn Veo hoặc Seedance; Veo lỗi thì chuyển sang Seedance.

**Cách làm:** viết lại từng phần của Vidora bằng Java, theo đúng request Vidora đang gửi lên Google Flow.
Trong lúc làm, `veo-engine\` vẫn để nguyên làm **bản mẫu để so sánh**. Chỉ xoá khi bản Java tạo được video thật ổn định (bước 11).
Mỗi bước xong đều chạy được, có test, có commit riêng.

---

## Vidora đang làm gì (phần phải viết lại)

| Phần | File Vidora | Khối lượng | Ghi chú |
|---|---|---|---|
| Tài khoản Google (tên, Pro / Ultra, cookie, trạng thái) | `server.js`, `accountStore.js`, `profileIdentity.js` | nhỏ | |
| Phiên Flow: từ cookie lấy `at`, `bl`, `f.sid`, `userPrefix`; tạo project; xem credit | `utils.js` (getFlowSession, createFlowProject, getCreditStatusLogic) | vừa | |
| Gọi RPC `batchexecute` của Flow + đọc phản hồi | `utils.js` (executeFlowRpc), `flowRpcResponse.js` | vừa | các RPC: `fZytfe`, `as29s`, `jwpduf`, `rqZuUc`, `nzlxg`, upload ảnh… |
| Captcha reCAPTCHA Enterprise (bắt buộc khi gửi tạo video) | `seleniumTokenFetcher.js`, `camoufoxTokenFetcher.js`, `captchaBrowserPool.js`, `browserService.js` | **lớn, khó nhất** | cần Chrome thật; Java dùng Selenium |
| Tải ảnh tham chiếu lên Flow theo tài khoản | `logic.js` (uploadImageBananaProLogic) | nhỏ | |
| Tạo video Veo Lite / Veo 0 credit / Omni 1.2, theo dõi, lấy link, tải về | `logic.js` (generateVideoLogic, pollFlowVideo), `flowMediaRequests.js`, `flowVideoStatus.js` | vừa | |
| Hàng đợi, số luồng mỗi tài khoản, loại tài khoản lỗi tạm thời | `generationQueue.js`, `accountPool.js`, `accountRpcGate.js`, `ipConcurrency.js` | vừa | |
| Phân loại lỗi Google + giải thích tiếng Việt | `flowError.js`, `contentErrors.js`, `googleErrorDetails.js`, `jobErrorExplanation.js` | vừa | |
| Đăng nhập Chrome để lấy cookie, đồng bộ cookie | `profileManager.js` | lớn | |
| Proxy, SP07, xoay IP | `proxyManager.js`, `sp07Proxy.js`, `proxyRotation.js`, `dynamicProxyRelay.js` | lớn | chỉ làm nếu cần |

Không chuyển: tạo ảnh Banana (Ark đã có Seedream tạo ảnh tham chiếu), giao diện Vidora, Start-End, upscale, phân tích lỗi bằng Claude của Vidora.
Có test mẫu sẵn của Vidora để dùng lại cho Java: `flowMediaFixtures.json`, `flowModelFixtures.json`, `flowVideoStatusFixtures.json`, `omiFrameFixtures.json`.

---

## Các bước (làm lần lượt)

### Bước 1 – Tài khoản Google trong Studio Tool ✅ (xong 03/12/2026)
- Backend: bảng `veo_account` (tên, Pro / Ultra, trạng thái, projectId, userPrefix, lần kiểm tra cuối). Cookie lưu file riêng
  trong `%USERPROFILE%\.studio-tool\veo\cookies\` (không vào DB, API không trả cookie ra). API thêm / sửa / xoá / dán cookie.
- Nhập tài khoản có sẵn từ Vidora (`data\default_user\accounts.json`).
- Frontend: trang Veo có tab **Tài khoản** (bảng, thêm, dán cookie, xoá).
- Xong khi: thêm / dán cookie / xoá được trên giao diện, có test.

### Bước 2 – Phiên Flow + kiểm tra tài khoản ✅ code + test (03/12/2026) – còn chờ thử bằng tài khoản thật
- Từ cookie: lấy session (`at`, `bl`, `f.sid`, `userPrefix`), tạo / nhớ project Flow, xem credit và loại tài khoản.
- Nút **Kiểm tra** từng tài khoản / tất cả: báo còn đăng nhập, credit, Pro / Ultra.
- Xong khi: **thử bằng tài khoản Google thật của bạn** thấy đúng credit như trên Flow.

### Bước 3 – Lớp gọi RPC Flow + phân loại lỗi ✅ (03/12/2026)
- `FlowRpcClient`: dựng request `batchexecute`, đọc phản hồi nhiều khung, lấy mã lỗi Google.
- Phân loại lỗi (tài khoản / nội dung / tạm thời / captcha) + câu giải thích tiếng Việt như Vidora.
- Xong khi: test bằng các file mẫu của Vidora cho kết quả giống Vidora.

### Bước 4 – Captcha bằng Chrome (khó nhất) ✅ (03/12/2026 – đã lấy được token reCAPTCHA thật)
- Selenium Java mở Chrome (hồ sơ riêng trong `.studio-tool\veo\chrome\`), vào Flow, gọi `grecaptcha.enterprise.execute` lấy token.
- Nhóm nhiều Chrome, token rỗng thì xoá dữ liệu và mở lại Chrome, nút **Lấy captcha thử**.
- Rủi ro: Google có thể chấm điểm captcha thấp hơn Vidora (Vidora có thêm trình duyệt Camoufox chống phát hiện, Java không có).
  Nếu điểm thấp thì thử Playwright Java hoặc dùng Chrome hồ sơ thật của tài khoản.
- Xong khi: lấy được token và **gửi thử được một video thật** ở bước 6.

### Bước 5 – Tải ảnh tham chiếu lên Flow ✅ code + test (03/12/2026)
- Upload ảnh theo tài khoản nhận clip, nhớ mediaId theo tài khoản + nội dung ảnh (không tải lại ảnh đã có).
- Xong khi: test với file mẫu; thử thật cùng bước 6.

### Bước 6 – Tạo video Veo ✅ code + test, payload khớp request Flow thật Vidora ghi lại (03/12/2026)
- Dựng payload Veo Lite / Veo 0 credit (Ultra) / Omni 1.2, có ảnh và không ảnh, đúng thời lượng từng model.
- Gửi → theo dõi trạng thái → lấy link → tải video về thư mục dự án.
- Xong khi: **tạo được video thật** cho cả 3 model, so với Vidora cùng prompt cùng ảnh.

### Bước 7 – Hàng đợi + nhiều tài khoản, nối vào Kịch bản hàng loạt ✅ (03/12/2026)
- Số luồng mỗi tài khoản, chia clip cho tài khoản rảnh, tài khoản lỗi đăng nhập / hết credit bị loại tạm thời.
- `ScriptRunner` gọi thẳng code Java thay cho engine Node (giữ nguyên `VeoErrorPolicy`, `VeoPromptBuilder`, chuyển Seedance).
- Xong khi: chạy một kịch bản thật vài chục clip trên nhiều tài khoản, clip lỗi chuyển Seedance đúng.

### Bước 8 – Đăng nhập Chrome lấy cookie ✅ (03/12/2026)
- Nút **Đăng nhập** mở Chrome hồ sơ riêng của tài khoản; đăng nhập xong app tự đọc cookie, tự làm mới cookie khi hết hạn.
- Xong khi: thêm tài khoản mới hoàn toàn trên Studio Tool, không cần Vidora.

### Bước 9 – Proxy ✅ một proxy chung (03/12/2026; SP07 / xoay IP chưa làm)
- Danh sách proxy, gán proxy cho tài khoản / Chrome, thử proxy. SP07 / xoay IP chỉ làm nếu bạn đang dùng.

### Bước 10 – Giao diện hoàn chỉnh ✅ (03/12/2026)
- Trang Veo: các tab Tài khoản · Captcha / Chrome · Proxy · Nhật ký. Bỏ khung nhúng giao diện Vidora.

### Bước 11 – Bỏ engine Node ✅ (03/12/2026 – theo yêu cầu làm luôn, chưa chạy song song với Vidora)
- Chạy song song Java và Vidora trên cùng kịch bản thật vài ngày; ổn thì xoá `veo-engine\`, `VeoClient` HTTP, `VeoEngineService`
  (phần bật Node), bỏ yêu cầu Node.js. Đóng gói lại bản desktop (cần Chrome trên máy).

---

## Cần bạn giúp ở các bước

- Bước 2, 4, 6, 7, 8: tài khoản Google Flow thật (Pro / Ultra) để thử – mình không đăng nhập thay được.
- Bước 9: cho biết có đang dùng proxy / SP07 không.
- Trước bước 11: xác nhận bản Java chạy ổn để xoá engine Node.

## Kết quả

Đã làm hết 11 bước trong ngày 03/12/2026 (người dùng yêu cầu làm liền, không chờ). Không có công tắc Java / Node:
engine Node đã xoá ở bước 11; muốn xem lại mã cũ thì xem lịch sử git (commit trước "Bước 11").
Chưa thử bằng tài khoản Google thật: kiểm tra tài khoản, tải ảnh, tạo video thật cần bạn đăng nhập tài khoản ở trang Veo.
