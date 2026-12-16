# Google Flow – ghi lại request / response thật (16/12/2026)

Ghi bằng Chrome 159 thật (hồ sơ tài khoản Ultra), qua CDP Network, khi tạo ảnh trên https://flow.google.com.
Cookie, token captcha, `at`, `SAPISIDHASH` đã được che. Bản build Flow: `boq_labs-ai-sandbox-frontend_20261214.08_p0`.

## 1. Giao diện mới
- Ô nhập ở giữa giờ là **agent chat** ("Cuộc trò chuyện", chạy trên Gemini Hydrogen). Tin nhắn được gửi qua webchannel
  `https://aisandbox-pa-webchannel.clients6.google.com/v1/flowCreationAgent/streamCreationAgentChat/channel`
  (Authorization `SAPISIDHASH`). Token captcha `IMAGE_GENERATION` được gửi kèm tin nhắn, còn ảnh được tạo ở phía server.
- Thanh tạo trực tiếp có nút chọn model (vd "Nano Banana 3 · 16:9 · x1") vẫn gọi `batchexecute` như trước.
  Model ảnh trên Ultra tốn **0 credit**.

## 2. Tạo ảnh – batchexecute
`POST https://flow.google.com/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=<RPC>&source-path=/project/<id>&bl=…&f.sid=…&hl=vi&_reqid=…&rt=c`
Body: `f.req=[[["<RPC>","<params>",null,"generic"]]]&at=<SNlM0e>&`

| RPC | Kiểu | Ghi chú |
|-----|------|---------|
| `Z9cAtf` | bất đồng bộ | Giao diện hiện dùng RPC này. Trả về mediaId với trạng thái `[6]`; sau đó hỏi `iFxMud` tới khi trạng thái là `[3]` và có link |
| `ogiZ0b` | đồng bộ | Vẫn có trong mã JS và **vẫn chạy**: trả link ngay. App đang dùng RPC này |
| `iFxMud` | hỏi trạng thái | params `[[mediaId],null,null,[1]]`. Trạng thái: 6 = vừa nhận, 2 = đang tạo, 3 = xong |

params (`Z9cAtf` và `ogiZ0b` có cùng dạng):
```
[[item], null|1, context, [batchId]]
item    = [null, null, refs|null, seed, aspect(1 vuông/2 dọc/3 ngang), MODEL_KEY, null, context, [[[prompt]]],
           null, null, null, requestId, workflowId, thinking(2/3/4), null, null, resolution(1=1K, 2=2K)]
context = [null, 22, null, null, null, projectId, null, null, null, null, [<captcha token>, 1]]
```

Model key (chọn trên giao diện rồi ghi lại):
| Giao diện | key | item[14] | item[17] |
|-----------|-----|----------|----------|
| Nano Banana 3 (suy nghĩ vừa, 2K) | `BELUGA_THINKING_MED` (LOW / HIGH tương ứng) | 3 | 2 |
| Nano Banana 2.1 (suy nghĩ cao) | `BELUGA` | 4 | – |
| Nano Banana Pro (Google bỏ ngày 22/12) | `GEM_PIX_2` | – | – |
| Nano Banana 2 Lite | `HARBOR_SEAL` | – | – |

## 3. Phản hồi – link ảnh đã đổi
- **Trước đây:** `https://flow-content.google/image/<uuid>?…` (link có chữ ký, tải không cần cookie).
- **Bây giờ:** `https://lh3.googleusercontent.com/asb/<id>`
  - Tải không kèm cookie: 302 sang `lh3.google.com/rd-asb/…` rồi bị 403 (yêu cầu đăng nhập).
  - Trang Flow tải bằng `https://flow.google.com/asb/<id>` kèm cookie Flow. Không có hậu tố thì Google trả **ảnh thu nhỏ 512px**;
    thêm `=s0` (hoặc `=d`) để lấy ảnh gốc (ví dụ 2720×1530 với 2K).
- Ảnh trên Flow có thể được đọc lại bằng `bOKtO` (`[null,[workflowId],[1]]`) hoặc `as29s` (`[mediaId,null,[1]]`).

## 4. reCAPTCHA
- reCAPTCHA Enterprise, site key `6LdsFiUsAAAAAIjVDZcuLhaHiDn5nnHVXVRQGeMV`, action `IMAGE_GENERATION` (video: `VIDEO_GENERATION`). Không đổi.
- Trước mỗi lệnh tạo, trang gọi `grecaptcha.enterprise.execute`. Việc này gửi `POST https://www.google.com/recaptcha/enterprise/reload?k=…`
  (protobuf, trả `["rresp","0cAIVhk…", …, 120, …]`, tức token sống 120 giây), sau đó là `…/clr?k=…`.
- Token được đặt vào `context[10] = [token, 1]`, xuất hiện 2 lần trong params (trong item và ở cấp ngoài).
- JS còn có `getContext()` (binding / nonce) đi kèm token. Lần ghi này nó trống: context chỉ có token captcha.

## 5. Header của Chrome thật gửi kèm batchexecute
`x-same-domain: 1`, `x-goog-ext-353267353-jspb: [null,null,null,<số>]`, `x-browser-validation`, `x-client-data`,
`sec-ch-ua: "Google Chrome";v="159", "Not/A)Brand";v="8", "Chromium";v="159"`, `sec-ch-ua-platform-version: "19.0.0"`,
`user-agent: … Chrome/159.0.0.0 …`. `x-browser-validation` và `x-client-data` do Chrome tự sinh nên Java không có.

## 6. Video (kiểm tra cùng ngày, không tốn credit)
- RPC video vẫn như cũ: `YhhmEf` (từ prompt), `MZZa6b` (có ảnh tham chiếu), `jwpduf` / `as29s` (hỏi trạng thái).
  Cấu trúc item trong JS khớp với payload app gửi: 1 = prompt, 2 = model, 3 = tỉ lệ (1 = dọc, 2 = ngang), 5 = [.., requestId, workflowId].
- Các model key app dùng (`veo_3_1_t2v_lite[_4s|_6s]_low_priority`, `veo_3_1_r2v_lite[_low_priority]`, `macaron_cookie_{t2v|r2v}_{n}s`)
  vẫn có trong danh sách model của Flow (RPC `cPZSdc`).
- Gửi `veo_3_1_t2v_lite_low_priority` từ trong trang (tài khoản Ultra còn 2 credit): Google trả
  `[7,null,[["type.googleapis.com/google.rpc.ErrorInfo",["PUBLIC_ERROR_MODEL_ACCESS_DENIED"]]]]`, tức tài khoản không được dùng model 0 credit.
- Gửi đúng lệnh đó từ app (Java + token từ Chrome captcha không đăng nhập): Google trả `PUBLIC_ERROR_UNUSUAL_ACTIVITY`.
- Tạo thật qua app (tài khoản Ultra khác, `veo_3_1_t2v_lite`, 16:9, 8 giây): gửi lệnh mất khoảng 30 giây, Flow tạo xong sau khoảng 45 giây, app tải về được MP4 2,4 MB.
  `as29s` vẫn trả link video **`https://flow-content.google/video/<id>`** (link có chữ ký, tải không cần cookie), kèm ảnh bìa
  `storage.googleapis.com/ai-sandbox-videofx/image/<id>`. Video chưa chuyển sang `asb` như ảnh.
  App vẫn nhận thêm link `asb` của video (nếu link nằm cùng mục có kiểu `video/…`), để phòng Google đổi sau này.
