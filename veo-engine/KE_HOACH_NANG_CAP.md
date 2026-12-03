# Kế hoạch nâng cấp Vidora Studio: làm việc theo Dự án

Nhánh làm việc: `feature/project-workspace`. Làm xong và kiểm tra xong mới gộp vào `main`.
Trạng thái: **đã duyệt 26/11/2026**, **hoàn thành 26/11/2026** (6/6 bước).

## Tiến độ (xong hết mục của một bước mới sang bước sau)

### Bước 1. Quét và mở dự án ✅
- [x] Nhận diện file theo cột bên trong: danh sách cảnh, danh sách ảnh tham chiếu; nhận txt, docx, voice theo tên
- [x] Nhận diện thư mục: ảnh tham chiếu, ảnh chờ duyệt, video; bỏ qua `_loi/`, `_cu/`, `.vidora/`
- [x] Mục bắt buộc (danh sách cảnh, thư mục ảnh tham chiếu) thiếu thì dự án ở trạng thái "chưa sẵn sàng" và ghi rõ thiếu gì
- [x] Có nhiều file cùng loại thì báo "cần chọn" kèm danh sách ứng viên
- [x] Chọn tay đường dẫn (hộp thoại Windows hoặc dán), lưu tương đối trong `.vidora/project.json`; xóa chọn tay để quay về tự tìm
- [x] Mở dự án thì tạo thư mục chuẩn còn thiếu, không đụng file có sẵn
- [x] Nhớ cài đặt theo dự án (model, số luồng, tài khoản…), chỉ nhận trường hợp lệ
- [x] Danh sách dự án gần đây (`data/recent-projects.json`)
- [x] API `/api/project/*` + 9 test (`projectScanner.test.js`); quét thử dự án IDEA 21 thật nhận đúng cả 10 mục
- Giao diện chọn dự án sẽ làm ở Bước 4 (cùng đợt bố cục lại)

### Bước 2. Ảnh tham chiếu ✅
- [x] Quét ảnh đã có trong `Ảnh tham chiếu/` + `Ảnh chờ duyệt/`, mỗi ID dùng ảnh mới nhất (hoặc bản được ghim), đếm phiên bản
- [x] Trạng thái từng ID: có / chờ duyệt / thiếu / nghi lỗi, số cảnh dùng, chú thích, prompt (đọc từ `reference-prompts.xlsx`, `reference-id-list.txt` và cột Reference IDs của cảnh)
- [x] "Tạo các ảnh còn thiếu" chỉ nhận ID chưa có ảnh (ảnh chờ duyệt cũng tính là đã có); job dự án lưu `Ảnh chờ duyệt/<ID>.jpg` hoặc `_(n)`, không ghi đè; ID đã có ảnh thì chặn trừ khi bấm "Tạo lại AI"
- [x] Duyệt: chuyển sang `Ảnh tham chiếu/`; ảnh tốt cũ phải xác nhận rồi vào `_cu/`; Bỏ: vào `Ảnh chờ duyệt/_bo/`; Tải lên: duyệt thẳng ảnh của bạn
- [x] Sửa prompt tạo nhân vật: lưu `.vidora/references.json` kèm lịch sử, file Excel không bị sửa
- [x] Đánh dấu nghi lỗi (người nổi tiếng / ảnh đầu vào / lỗi khác) kèm cảnh lỗi; ảnh vẫn được dùng; chỉ khi ảnh mới được Duyệt mới chuyển ảnh cũ vào `_loi/<ID>__<ngày-giờ>__<mã lỗi>`
- [x] Thư mục `_loi/`, `_cu/`, `_bo/` không bao giờ được quét lại (cả ở chế độ thư mục tham chiếu cũ)
- [x] API `/api/project/references/*`, xem ảnh trong dự án `/api/project/file`; 7 test (`projectReferences.test.js`); toàn bộ 89/89 test qua
- Nút bấm trên giao diện làm ở Bước 4

### Bước 3. Video và chạy tiếp ✅
- [x] Trạng thái từng cảnh: Xong (có video `NNN*.mp4` không rỗng) / Thiếu ảnh (kèm ID) / Sẵn sàng / Đang chạy / Lỗi (kèm mã Google, lý do, gợi ý)
- [x] Video của dự án luôn lưu vào `Videos/NNN.mp4` (không theo thư mục lưu chung), không ghi đè, làm lại thì `NNN_(n).mp4`
- [x] Nhật ký `.vidora/runs.json` ghi mỗi lần chạy (đang chạy / xong / lỗi / bị ngắt); dừng, lỗi tài khoản, Google bận = "bị ngắt", không tính là lỗi cảnh
- [x] "Chạy" chỉ gửi cảnh Sẵn sàng; mở lại app lập kế hoạch lại thì không còn cảnh đã xong; backend từ chối job cũ của cảnh đã xong (`SCENE_DONE`) hoặc đang chạy
- [x] Lệnh làm lại rõ ràng: các cảnh lỗi / cảnh đã chọn (kể cả cảnh đã xong → bản `_(n)`)
- [x] Cảnh lỗi tự về Sẵn sàng khi đã sửa: có ảnh tham chiếu mới được duyệt hoặc prompt cảnh được sửa sau lần lỗi
- [x] Ảnh tham chiếu đọc lại lúc hàng đợi bắt đầu chạy cảnh (ảnh vừa duyệt được dùng ngay)
- [x] Thời lượng theo kịch bản làm tròn lên mức model hỗ trợ; cảnh nhiều ảnh hơn giới hạn model thì bỏ qua và báo rõ (không cắt ảnh)
- [x] Sửa prompt video lưu `.vidora/scenes.json` kèm lịch sử; "Ghi vào Excel" sao lưu file gốc vào `.vidora/backup/` rồi mới ghi
- [x] Theo dõi thay đổi thư mục (`/api/project/watch`) để giao diện tự làm mới
- [x] Ghi file trong `.vidora/` có thử lại khi Windows khóa file tạm thời (antivirus / Excel)
- [x] 6 test (`projectScenes.test.js`), có chạy thật qua backend với model giả; quét thử IDEA 21: 45 cảnh xong, 9 cảnh thiếu trong 001–054 đúng với thư mục Videos

### Bước 4. Giao diện mới ✅
- [x] Menu trái có thêm mục **Kịch bản hàng loạt** (đếm số cảnh xong / tổng); các màn hình cũ (Sáng tạo, Tài khoản, Proxy, Lỗi, Log) giữ nguyên
- [x] Mở dự án bằng hộp thoại Windows, dán đường dẫn, hoặc chọn trong "Dự án gần đây"; tự mở lại dự án lần trước
- [x] Nút "Đường dẫn" hiện từng mục: tự tìm / chọn tay / **thiếu (viền trắng nền đỏ)**; mục nhiều file thì có ô chọn; nút "Chọn…" và "Tự tìm"; tự mở khi thiếu mục bắt buộc
- [x] Khung cố định: tên dự án, các con số Xong / Sẵn sàng / Thiếu ảnh / Lỗi / Đang chạy / Ảnh thiếu / Chờ duyệt / Nghi lỗi (bấm vào để lọc), model video, tỉ lệ, model ảnh, Chạy / Tạm dừng / Dừng / Làm lại lỗi, tài khoản đang dùng
- [x] Tab **Clip (n)**: số cảnh, tóm tắt tiếng Việt, chip Reference ID (**⚠ trắng-đỏ = thiếu ảnh**, ⚑ = ảnh nghi lỗi), thời lượng, trạng thái, lỗi Google + gợi ý, Xem video (nhiều bản), Prompt, Chạy / Làm lại; lọc, tìm, chọn nhiều, "Ghi vào Excel"
- [x] Tab **Ảnh tham chiếu (số thiếu + nghi lỗi)**: lưới thẻ kiểu Ark Studio: loại (Nhân vật / Bối cảnh / Đạo cụ) · số clip, ảnh hoặc "Chưa có ảnh" (viền đỏ), chú thích, nhãn nghi lỗi, ảnh chờ duyệt kèm Duyệt / Bỏ, chọn phiên bản; nút Tải lên, Tạo AI / Tạo lại AI, Prompt (có lịch sử), Ảnh này lỗi / Bỏ đánh dấu; "Tạo bằng AI các ảnh còn thiếu (n)"
- [x] Chỉ danh sách cuộn; phần trên đứng yên; tiêu đề trang được ẩn ở màn hình này để có chỗ cho danh sách
- [x] Tự làm mới khi thư mục thay đổi hoặc khi có cảnh đang chạy; dùng chung hàng đợi, tạm dừng, dừng, tab Tác vụ lỗi của app
- [x] Test giao diện thật bằng Chrome (`projectUi.test.js`): mở dự án → đếm đúng → tạo đúng 1 ảnh thiếu → duyệt → đánh dấu lỗi → sửa prompt → chạy 3 cảnh (lưu `Videos/`, thời lượng 6/10/15s) → tải lại trang không còn gì để chạy → làm lại 1 cảnh ra `003_(1).mp4`; ảnh chụp ở `artifacts/project-*.png`; toàn bộ 96/96 test qua

### Bước 5. Lỗi ✅
- [x] **E1** Mỗi lần gửi cảnh ghi `.vidora/requests/<cảnh>__<giờ>.json`: prompt đúng như lúc gửi, file ảnh đã gửi (tên, dung lượng, thời gian), model / thời lượng / tỉ lệ / tài khoản, kết quả upload từng ảnh, bước bị lỗi (upload hay tạo video), phản hồi gốc của Google; không có cookie / token
- [x] Kiểm tra "lỗi app" ngay trong bản ghi: ảnh trong Reference IDs không được gửi, file không còn, gửi trùng ảnh, quá số ảnh, prompt gọi `@ID` mà ảnh không được gửi
- [x] **E2** Tự khoanh vùng sau mỗi cảnh (không tốn credit): ảnh đã qua cảnh thành công = sạch; ảnh chưa từng qua = nghi vấn (lỗi người nổi tiếng chỉ xét CHAR-*); Google từ chối đúng 1 ảnh khi upload = chắc chắn; ảnh đã thay sau lần lỗi không bị đổ lỗi nữa
- [x] Gắn cờ tự động (người nổi tiếng / ảnh đầu vào) lên thẻ ảnh, **không chuyển ảnh**; cờ tự động tự gỡ khi ảnh đó qua được ở cảnh khác; cờ bạn tự đánh dấu không bao giờ bị gỡ tự động
- [x] **E3** Phân tích bằng Claude: tự dò **Claude trên máy** (Claude Code, không cần đăng nhập thêm) hoặc **API key** (SDK chính thức `@anthropic-ai/sdk`, model mặc định `claude-opus-5-5`, có fallback khi bị từ chối); nút **Claude** trên thanh dự án để xem / đổi cách gọi, lưu / xóa key, kiểm tra kết nối
- [x] Claude được xem: cảnh lỗi (prompt đã gửi, ảnh đã gửi, lỗi gốc, bước lỗi, kiểm tra app), cảnh đã làm được có chung nhân vật (prompt + 2 khung hình trích từ video bằng ffmpeg), prompt tạo nhân vật, kết quả khoanh vùng; trả lời JSON cố định: nguyên nhân (ảnh / prompt video / tổ hợp / **app** / chưa rõ), mức chắc chắn, nghi vấn, prompt sửa sẵn, bằng chứng; lưu `.vidora/analysis/`
- [x] Nút 🔍 Phân tích trên cảnh lỗi, trên thẻ ảnh nghi lỗi và cho cả dự án; hộp kết quả có **Dùng gợi ý** (điền sẵn prompt, vẫn phải bấm Lưu / Tạo lại); kết luận "Lỗi app" có nút **Xuất báo cáo lỗi** (JSON, không cookie / token)
- [x] **E4** Sửa prompt → Tạo lại AI → Duyệt: ảnh cũ mới vào `_loi/`, cảnh lỗi tự về Sẵn sàng, bấm Chạy / Làm lại lỗi
- [x] **E5** 🧪 Thử riêng ảnh (tốn credit, phải xác nhận): 1 video Omi 1.2 dài 4s chỉ với ảnh đó, lưu `.vidora/probes/` (không vào Videos); bị chặn → cờ "đã xác nhận", qua được → gỡ cờ tự động
- [x] Thử thật Claude trên máy với dự án mẫu: 28 giây, đọc được ảnh, tách đúng 2 nguyên nhân (tên người thật trong prompt video + prompt ảnh cố ý giống diễn viên), đưa prompt sửa và kết luận không phải lỗi app
- [x] Test: `projectErrors.test.js` (6) + test giao diện luồng lỗi đầy đủ trong `projectUi.test.js`; toàn bộ 103/103 qua
- Ghi chú máy: Avast + 360 Total Security đôi khi giữ file .mp4/.xlsx mới tạo vài phút làm test chạy chậm / lỗi ngẫu nhiên (chạy lại là qua); không ảnh hưởng app

### Bước 6. Kiểm tra và gộp ✅
- [x] `npm test` toàn bộ: 103/103 qua (6 file test mới + toàn bộ test cũ)
- [x] Mở dự án IDEA 21 thật trên giao diện (không tài khoản, không tốn credit): 210 cảnh, 45 xong, 165 thiếu ảnh, 70 ảnh tham chiếu thiếu, đủ 10/10 đường dẫn, Claude trên máy được nhận; thư mục dự án **không bị thay đổi**
- [x] README thêm mục "Kịch bản hàng loạt"; phiên bản 1.1.0
- [x] Đóng gói: `dist/VidoraStudio-1.1.0-win-x64.zip` và `dist/VidoraStudio-Setup-1.1.0.exe`; kiểm tra trong Electron (Node 20): nạp đủ module mới, SDK Claude, quét IDEA 21 đúng số liệu
- [x] Gộp `feature/project-workspace` vào `main` (chưa push)

---

## 1. Mục tiêu (mình hiểu như sau)

Hiện tại mỗi lần chạy, bạn phải tự chọn file Excel, thư mục ảnh tham chiếu và thư mục lưu, và app không biết việc nào đã làm rồi.

Bản mới làm việc theo **dự án**: bạn chỉ cần chọn **một thư mục dự án** (ví dụ `...\IDEA 21\KET QUA - IDE 21`). Sau đó app tự lo những việc sau:

1. **Tự tìm mọi thứ trong dự án**: kịch bản, prompt video, prompt ảnh tham chiếu, danh sách nhân vật / bối cảnh / đạo cụ, ảnh tham chiếu, video đã làm.
   Thứ gì tìm thấy thì tự điền đường dẫn. Thứ gì bắt buộc mà không tìm thấy thì bạn phải chọn tay mới được chạy.
2. **Lưu ảnh và video ngay trong thư mục dự án**, đặt tên theo đúng quy ước đang dùng. **Không ghi đè** file nào đã có.
3. **Biết việc nào đã xong**:
   - cảnh đã có video thì không làm lại; ảnh tham chiếu đã có thì không tạo lại;
   - đang làm dở mà tạm dừng, hoặc tắt app rồi mở lại, thì chạy tiếp từ chỗ dở;
   - chỉ làm lại khi bạn bấm lệnh làm lại.
4. **Giao diện dễ nhìn**, kiểu Ark Studio:
   - nhìn là biết ảnh tham chiếu nào đang thiếu (thẻ viền đỏ "Chưa có ảnh");
   - cảnh nào xong, cảnh nào thiếu ảnh, cảnh nào lỗi;
   - khi cuộn thì chỉ danh sách video cuộn, phần nút điều khiển đứng yên.
5. **Khoanh vùng và phân tích lỗi**: khi Google chặn một cảnh (người nổi tiếng hoặc lỗi khác), app chỉ ra ảnh nhân vật nào nhiều khả năng gây lỗi.
   - Ảnh đó **chưa bị chuyển đi**, chỉ được gắn nhãn cảnh báo trên thẻ ở phần tạo ảnh để dễ quản lý.
   - App ghi lại toàn bộ từ lúc gửi prompt tới lúc Google trả lỗi.
   - Claude phân tích cảnh lỗi so với các video đã làm được, để biết lỗi do đâu và nên **sửa prompt** hay **sửa app**.
   - Bạn sửa prompt tạo nhân vật và tạo ảnh mới xong thì ảnh cũ mới bị chuyển vào thư mục lỗi `_loi/`.

---

## 2. Thư mục dự án (theo dự án mẫu IDEA 21 mình đã đọc)

| Trong thư mục dự án | Là gì | App dùng để |
|---|---|---|
| `all-video-prompts.xlsx` | 210 cảnh: số cảnh, prompt, Reference IDs, thời lượng, tóm tắt tiếng Việt, chú thích nhân vật | **Bắt buộc**: danh sách cảnh cần làm video |
| `reference-prompts.xlsx` | 70 ảnh tham chiếu: ID + prompt tạo ảnh + chú thích | Biết cần những ảnh nào, và tạo ảnh còn thiếu bằng AI |
| `reference-id-list.txt`, `reference-prompts.txt`, `FINAL_VIDEO_PROMPTS.txt` | Bản text của các file trên | Dự phòng khi thiếu file Excel |
| `Kịch bản.docx` | Kịch bản gốc | Chỉ để mở xem |
| `voice-overlay.xlsx` | Thoại và cue nhạc | Chỉ để mở xem (không tạo) |
| `Ảnh tham chiếu/` | Ảnh đã dùng được, tên file = ID (`CHAR-DANIEL-1.png`, `LOC-10.jpg`) | Ảnh gửi kèm khi tạo video. **Bắt buộc**, chưa có thì app tạo thư mục |
| `Ảnh chờ duyệt/` | Ảnh AI vừa tạo | Nơi lưu ảnh Banana mới tạo |
| `Ảnh tham chiếu/_loi/` *(mới)* | Ảnh tham chiếu bị lỗi | Cất ảnh lỗi, không dùng lại |
| `Videos/` | `001.mp4`, `001_(1).mp4`, … | Nơi lưu video, đồng thời là căn cứ để biết cảnh nào đã xong |
| `.vidora/` *(mới, ẩn)* | Cài đặt dự án và nhật ký chạy | Nhớ tiến độ, chạy tiếp khi mở lại |

Mỗi dự án có thể đặt tên file khác nhau, nên app nhận file **theo tên cột bên trong** chứ không cố định tên file.
Nếu có 2 file cùng kiểu thì app hỏi bạn chọn file nào.

---

## 3. Cách bạn dùng (luồng làm việc)

1. Bấm **Mở dự án**, chọn thư mục. App quét và hiện bảng gồm từng mục: đường dẫn, "tự tìm" hoặc "chọn tay", **đỏ nếu thiếu**.
2. Tab **Ảnh tham chiếu (số đang thiếu)**: lưới thẻ ảnh, thẻ thiếu có viền đỏ. Bấm **Tạo các ảnh còn thiếu** (chỉ tạo cho ID chưa có ảnh), hoặc tải ảnh lên cho từng thẻ.
3. Tab **Clip (số cảnh)**: danh sách cảnh kèm trạng thái. Bấm **Chạy**: app chỉ gửi những cảnh chưa có video và đã đủ ảnh.
4. Muốn nghỉ thì bấm **Tạm dừng**, hoặc tắt app. Lần sau mở lại dự án, bấm **Chạy** là tiếp từ chỗ dở.
5. Cảnh bị lỗi (người nổi tiếng hoặc lỗi khác) thì app đánh dấu ảnh nghi vấn bằng **nhãn cảnh báo trên thẻ ảnh** ở phần tạo ảnh.
   Ảnh **chưa bị chuyển đi**, vẫn nằm nguyên chỗ cũ.
6. Bấm **Phân tích bằng Claude**: Claude đọc các cảnh đã làm được và các cảnh lỗi (ảnh tham chiếu, prompt video, lỗi Google trả về) rồi cho biết lỗi do đâu.
   Claude cũng nói rõ nên **sửa prompt** (prompt tạo nhân vật hoặc prompt video) hay **sửa app** (app gửi sai).
7. Bạn **sửa prompt tạo nhân vật** (Claude có gợi ý sẵn), rồi tạo ảnh mới. Lúc đó app mới **chuyển ảnh cũ vào `_loi/`** và dùng ảnh mới.
8. Bấm **Làm lại các cảnh lỗi**.

---

## 4. Chi tiết từng phần

### A. Mở và quét dự án
- Nhận diện file theo nội dung:
  - Excel có cột prompt segment + "Reference IDs" là danh sách cảnh;
  - Excel có cột "Reference ID" + prompt là danh sách ảnh tham chiếu;
  - các file txt, docx, voice-overlay nhận theo tên.
- Nhận diện thư mục theo tên: "tham chiếu" / "reference", "chờ duyệt", "video".
- **Bắt buộc**: danh sách cảnh và thư mục ảnh tham chiếu. Thiếu thì nút Chạy bị khóa và chỉ rõ thiếu gì.
- Thư mục `Videos/`, `Ảnh chờ duyệt/` chưa có thì app tạo.
- Đường dẫn bạn chọn tay, model và số luồng được nhớ theo từng dự án. Có danh sách **dự án gần đây** để mở nhanh.

### B. Ảnh tham chiếu
- **Quét trước khi tạo**: app xem trong `Ảnh tham chiếu/` và `Ảnh chờ duyệt/` những ID nào đã có ảnh.
  "Tạo các ảnh còn thiếu" chỉ tạo cho ID **chưa có**. **Không bao giờ ghi đè** ảnh đang có.
- Ảnh AI mới lưu vào `Ảnh chờ duyệt/<ID>.png`. Nếu trùng tên thì lưu thành `<ID>_(1).png`, `<ID>_(2).png`…
- Bấm **Duyệt** để chuyển ảnh sang `Ảnh tham chiếu/`. Nếu ID đó đang có ảnh tốt thì app hỏi trước, và cất ảnh cũ vào `_cu/` (không xóa).
- **Ảnh nghi lỗi**: làm theo 3 bước, **không chuyển ảnh đi ngay**.
  1. **Đánh dấu**: ảnh vẫn nằm nguyên chỗ cũ. Thẻ ảnh hiện nhãn cảnh báo theo loại lỗi:
     - 🔴 **Người nổi tiếng**;
     - 🟠 **Ảnh đầu vào bị từ chối**;
     - 🟡 **Lỗi khác**.

     Bấm nhãn để xem danh sách cảnh lỗi và kết quả phân tích của Claude.
  2. **Sửa prompt tạo nhân vật**: bạn sửa prompt ngay trên thẻ (hoặc bấm "Dùng gợi ý của Claude"), rồi bấm **Tạo lại AI**.
     Ảnh mới vào `Ảnh chờ duyệt/`. Prompt mới được lưu lại kèm lịch sử, prompt cũ không mất.
  3. **Chuyển ảnh lỗi**: chỉ khi ảnh mới (tạo từ prompt đã sửa) được Duyệt thì ảnh cũ mới bị chuyển vào `Ảnh tham chiếu/_loi/<ID>__<ngày-giờ>__<mã lỗi>.png`.
     Ảnh mới nhất trở thành ảnh dùng. Không xóa gì. Ảnh trong `_loi/` không bao giờ được lấy lại.
- Bạn vẫn có thể bấm **"Ảnh này lỗi"** bằng tay. Ảnh đó cũng chỉ được đánh dấu, đi qua đúng 3 bước trên.
- Một ID có nhiều ảnh: mặc định dùng **ảnh mới nhất**. Thẻ ghi "có n phiên bản" để bạn đổi bản khác nếu muốn.
- Mỗi thẻ ảnh hiện: ảnh, ID, tên và trang phục nhân vật, **số cảnh dùng ảnh này**, trạng thái (có / chờ duyệt / thiếu / nghi lỗi).
  Các nút trên thẻ: Tải lên, Tạo AI, Duyệt, Ảnh này lỗi, Xem prompt.

### C. Video và chạy tiếp
- Video lưu vào `Videos/` theo số cảnh: cảnh 1 là `001.mp4`, kết quả thứ hai của cùng cảnh là `001_(1).mp4`, giống cách đặt tên hiện tại.
  **Không ghi đè**: làm lại một cảnh thì lưu thành số `_(n)` kế tiếp.
- Mỗi cảnh có trạng thái:
  - **Xong**: đã có video trong `Videos/`;
  - **Thiếu ảnh**: kèm danh sách ID chưa có ảnh;
  - **Sẵn sàng**: đủ ảnh, chưa có video;
  - **Đang chạy**;
  - **Lỗi**: kèm mã lỗi Google và gợi ý.
- **Chạy** chỉ gửi các cảnh *Sẵn sàng*. Cảnh *Xong* được bỏ qua, cảnh *Thiếu ảnh* không gửi.
- Sau mỗi cảnh, app ghi nhật ký vào `.vidora/` để tắt app hay mất điện vẫn biết chỗ dở.
- Làm lại chỉ bằng lệnh bạn bấm: "Làm lại cảnh này", "Làm lại các cảnh lỗi", "Làm lại các cảnh đã chọn". **Không bao giờ tự làm lại**.
- App tự quét lại thư mục: bạn bỏ thêm ảnh hay video vào thì trạng thái tự cập nhật. Có thêm nút **Quét lại**.
- Tạm dừng / Tiếp tục / Dừng giữ như hiện tại: cảnh đang chạy được chạy xong, các cảnh chưa gửi thì chờ.

### D. Giao diện mới
- **Menu bên trái**: Dự án · Tạo ảnh · Tạo video · Kịch bản hàng loạt (màn hình dự án) · Tài khoản · Proxy & captcha · Lỗi / Log · Cài đặt.
  Giữ theme Giáng sinh.
- **Thanh dự án cố định trên cùng**: tên dự án, đường dẫn các mục, và các con số Xong / Sẵn sàng / Thiếu ảnh / Lỗi.
- **Khung điều khiển cố định**: model, số luồng, tài khoản, nút Chạy / Tạm dừng / Dừng.
- **Tab Ảnh tham chiếu (n thiếu)**: lưới thẻ như ảnh Ark Studio bạn gửi.
- **Tab Clip (n cảnh)**: danh sách gồm số cảnh, tóm tắt tiếng Việt, các ID ảnh dạng chip (**chip đỏ = ảnh đang thiếu**), thời lượng, trạng thái, nút Xem video / Làm lại.
  Có lọc theo trạng thái.
- **Chỉ phần danh sách cuộn**; phần trên đứng yên.
- Màn hình Tạo ảnh / Tạo video lẻ như hiện nay vẫn giữ, không mất tính năng cũ.

### E. Khoanh vùng và phân tích lỗi

**E1. Ghi lại đầy đủ từ lúc gửi prompt**
- Mỗi lần gửi một cảnh, app lưu vào `.vidora/requests/<cảnh>__<lần>.json`:
  - prompt video **đúng như lúc gửi đi**;
  - danh sách ID ảnh và file ảnh thực tế đã gửi (tên file, kích thước, thời gian sửa);
  - model, thời lượng, tỉ lệ khung hình, tài khoản;
  - thông tin upload ảnh (thành công / thất bại, mã lỗi của từng ảnh);
  - phản hồi gốc của Google: mã HTTP, `PUBLIC_ERROR_…`, lý do, thông báo.
- Không lưu cookie, mật khẩu, token.
- Nhờ vậy có thể tách được lỗi xảy ra **ở bước upload ảnh** (do ảnh), **ở bước tạo video** (do nội dung) hay **do app gửi sai** (thiếu ảnh, sai thứ tự ID, quá số ảnh, payload sai).

**E2. Tự khoanh vùng (không tốn credit, chạy ngay khi có lỗi)**
- Gom các cảnh bị Google chặn vì "giống người nổi tiếng", "từ chối ảnh đầu vào" và các lỗi nội dung khác.
- Cách suy luận:
  - Ảnh nhân vật đã có mặt trong **ít nhất một cảnh chạy thành công** thì coi là **ảnh sạch**.
  - Trong cảnh lỗi, ảnh nhân vật **chưa từng thành công** là **ảnh nghi vấn**.
  - Ảnh nghi vấn nằm trong càng nhiều cảnh lỗi thì càng đáng nghi.
  - Ví dụ: cảnh 1–4 chạy được với A, B, C; cảnh 5 lỗi với A, B, D. Ảnh nghi vấn là **D**.
  - Nếu mọi ảnh trong cảnh lỗi đều sạch, app báo "có thể do tổ hợp nhân vật hoặc do prompt" và gợi ý xem prompt có tên người thật không.
- Thẻ ảnh nghi vấn có nhãn cảnh báo (mục B, bước 1), ví dụ **"Nghi người nổi tiếng: 3 cảnh lỗi"**, kèm danh sách cảnh.
  Ảnh **không bị chuyển đi** ở bước này.

**E3. Phân tích bằng Claude (bấm nút mới chạy)**
- Nút **Phân tích bằng Claude** có trên thẻ ảnh nghi vấn, trên một cảnh lỗi và cho cả dự án.
- **Có 2 cách gọi Claude, app tự chọn, không cần đăng nhập thêm trong app:**
  1. **Claude trên máy**: nếu máy đã cài và đăng nhập sẵn Claude Code (`claude -p`, giống Script-Studio-2), app dùng luôn.
  2. **API key của Claude**: nếu bạn dán API key Anthropic trong **Cài đặt → Claude**, app gọi thẳng API.
     Key được lưu ở `data/` (đã nằm trong `.gitignore`), không ghi vào log hay vào dự án.
  - Có cả hai thì mặc định dùng **Claude trên máy**, đổi được trong Cài đặt.
  - Không có cái nào thì nút "Phân tích bằng Claude" bị mờ, kèm hướng dẫn ngắn. Các phần khác của app vẫn chạy bình thường, khoanh vùng ở E2 không cần Claude.
  - Cài đặt có nút **Kiểm tra kết nối Claude**. Nút này báo cách nào đang dùng được.
- Dữ liệu gửi cho Claude:
  - **Cảnh lỗi**: prompt video đã gửi, ảnh tham chiếu đã gửi (file ảnh thật), phản hồi lỗi gốc của Google, kết quả khoanh vùng ở E2;
  - **Cảnh làm được để đối chiếu**: các cảnh thành công có dùng chung nhân vật hoặc bối cảnh, gồm prompt, ảnh, và vài khung hình trích từ video đã làm (`Videos/`);
  - **Prompt tạo nhân vật** của ảnh nghi vấn (trong `reference-prompts.xlsx`), kèm chú thích nhân vật.
- Claude trả lời theo mẫu cố định, app hiển thị gọn trên thẻ:
  - **Nguyên nhân chính**: ảnh tham chiếu (ID nào) / prompt video (đoạn nào) / tổ hợp nhân vật / **lỗi app** (gửi thiếu, gửi sai ảnh, quá số ảnh…);
  - **Mức chắc chắn**: cao / trung bình / thấp, kèm lý do;
  - **Hướng sửa**: *Sửa prompt tạo nhân vật* (kèm prompt đã sửa sẵn) / *Sửa prompt video* (kèm đoạn sửa) / *Sửa app* (mô tả lỗi để mình sửa code);
  - bằng chứng: các cảnh thành công / thất bại dùng để kết luận.
- Gợi ý của Claude chỉ là **đề xuất**. Bạn bấm "Dùng gợi ý" thì prompt mới được điền sẵn vào ô sửa, vẫn phải bấm Lưu / Tạo lại. App không tự sửa gì.
- Kết quả phân tích được lưu vào `.vidora/analysis/`, không phải phân tích lại khi mở app.

**E4. Sửa xong mới chuyển ảnh lỗi**
- Sửa prompt tạo nhân vật, tạo ảnh mới, Duyệt. Sau bước đó ảnh cũ mới bị chuyển vào `_loi/` (mục B, bước 3).
- Các cảnh lỗi liên quan trở về *Sẵn sàng* và chờ bạn bấm **Làm lại các cảnh lỗi**.
- Nếu Claude kết luận **lỗi do prompt video** thì bạn sửa prompt cảnh đó ngay trong tab Clip.
  Bản sửa được lưu vào `.vidora/`, không sửa file Excel gốc, trừ khi bạn bấm "Ghi vào Excel".
- Nếu Claude kết luận **lỗi do app** thì cảnh đó được gắn nhãn "Lỗi app", kèm nút "Xuất báo cáo lỗi" để gửi mình sửa code.

**E5. (Tuỳ chọn, tốn credit, chỉ chạy khi bấm) Thử riêng từng ảnh**
- Khi có từ 2 ảnh nghi vấn trở lên, app chạy thử từng ảnh một để biết chắc ảnh nào gây lỗi.

Lưu ý: Google không nói rõ ảnh nào gây lỗi, nên E2 và E3 là **suy đoán có căn cứ**, không phải chắc chắn 100%.

---

## 5. Quy tắc an toàn
- Không xóa file nào của bạn. Ảnh cũ chuyển vào `_cu/`, ảnh lỗi chuyển vào `_loi/`, video trùng tên thì đánh số `_(n)`.
- Không tự làm lại cảnh đã xong và không tự tiêu credit ngoài lệnh bạn bấm.
- Cảnh có nhiều ảnh hơn giới hạn của model thì báo rõ, không âm thầm bỏ bớt ảnh. Veo nhận tối đa 3 ảnh, Omi 1.2 tối đa 7; dự án mẫu có cảnh dùng 7 ảnh.

---

## 6. Thứ tự làm (mỗi bước có test riêng và một commit)
1. **Quét và mở dự án**: nhận file, đường dẫn bắt buộc, nhớ cài đặt, dự án gần đây.
2. **Ảnh tham chiếu**: quét ảnh đã có, chỉ tạo ảnh thiếu, không ghi đè, chờ duyệt, chuyển ảnh lỗi vào `_loi/`, dùng ảnh mới nhất.
3. **Video và chạy tiếp**: trạng thái từng cảnh, chỉ chạy cảnh sẵn sàng, nhật ký `.vidora/`, lệnh làm lại.
4. **Giao diện mới**: menu trái, thanh dự án, tab Ảnh tham chiếu và tab Clip, chỉ danh sách cuộn.
5. **Lỗi**:
   - ghi lại toàn bộ request và phản hồi;
   - khoanh vùng ảnh nghi vấn và gắn nhãn cảnh báo trên thẻ ảnh;
   - phân tích bằng Claude (Claude trên máy hoặc API key, tự dò);
   - sửa prompt xong mới chuyển ảnh lỗi vào `_loi/`.
6. **Kiểm tra toàn bộ**: chạy test, thử với dự án IDEA 21 (chỉ quét và hiển thị, không tốn credit), cập nhật README, đóng gói, rồi gộp vào `main`.

---

## 7. Cần bạn xác nhận (nếu không ý kiến, mình làm theo cách ghi bên phải)
| Câu hỏi | Mặc định mình sẽ làm |
|---|---|
| Ảnh AI tạo ra có cần bấm **Duyệt** mới dùng không, hay dùng luôn? | Phải bấm Duyệt (như Ark Studio) |
| Sửa prompt tạo nhân vật xong, app **tự tạo ảnh mới** hay chờ bạn bấm? | Chờ bạn bấm "Tạo lại AI" (vì tốn credit) |
| Phân tích Claude: **tự chạy** khi có lỗi hay **bấm mới chạy**? | Bấm mới chạy, vì mỗi lần phân tích tốn lượt dùng Claude |
| Gọi Claude bằng cách nào? | Tự dò: có Claude trên máy thì dùng; không có thì dùng API key nếu bạn đã dán. Có cả hai thì ưu tiên Claude trên máy |
| Model Claude dùng để phân tích | Claude trên máy: model mặc định của máy. API key: `claude-opus-5-5`. Đổi được trong Cài đặt |
| Sửa prompt video / prompt nhân vật có **ghi ngược vào file Excel** của dự án không? | Không. Lưu riêng trong `.vidora/`, chỉ ghi vào Excel khi bạn bấm "Ghi vào Excel" |
| Model mặc định khi chạy theo dự án | Omi 1.2, vì nhận được 7 ảnh |
| Ảnh chờ duyệt có được tính là "đã có" khi bấm "Tạo các ảnh còn thiếu" không? | Có, nên không tạo trùng |
