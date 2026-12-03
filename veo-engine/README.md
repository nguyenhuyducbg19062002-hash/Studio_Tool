# Vidora Studio

Ứng dụng Electron độc lập, rút gọn từ `C:\Users\admin\Desktop\test api\veo electron` theo yêu cầu. Mã nguồn và các thư viện đã được sao chép vào thư mục này. Chạy **CHAY_APP.bat**; nếu chuyển sang máy khác, cài Node.js 20+ và Google Chrome rồi chạy **CAI_DAT.bat** trước.

## Chức năng

- Tạo ảnh Banana 2 Lite, Banana Pro, Banana 2.1 (thinking low / medium / high), ảnh tham chiếu và file ảnh gốc từ Banana, không upscale.
- Chỉ lấy video 720p gốc; ảnh giữ nguyên file gốc Banana (metadata nguồn là 1080p). Không upscale ảnh/video hoặc chuyển đổi kích thước đầu ra.
- Ô thêm ảnh có dấu **+**, chọn nhiều ảnh mỗi lần và thêm tiếp qua nhiều lần chọn; có kéo thả, thumbnail và nút × để xóa từng ảnh. Banana dùng các ảnh làm tham chiếu; video dạng thành phần dùng tối đa 3 ảnh (Veo) hoặc 7 ảnh (Omi 1.2) mỗi tác vụ.
- Text-to-video: nhập prompt trực tiếp hoặc nhập Excel / Google Sheets, không cần ảnh. Veo Lite 8s; Veo Ultra 0 credit 4/6/8s; Omi 1.2 4/6/8/10/15s. Dùng chung chọn tài khoản, tối đa 10 luồng video, file gốc 720p và chế độ lưu tự động / thủ công. Ảnh đã chọn ở chế độ khác không được gửi khi tạo Text to Video.
- Image-to-video: Veo Lite, Veo 0 credit dành cho Ultra, Omi 1.2; chỉ dùng ảnh thành phần (Veo tối đa 3 ảnh, Omi 1.2 tối đa 7 ảnh), không dùng Start/End. Có thể chọn thư mục ảnh tham chiếu: mỗi segment trong Excel lấy ảnh theo cột “Reference IDs” (tên file = ID), segment thiếu ảnh không được gửi. Veo thành phần 8s; Omi 4/6/8/10/15s.
- Nhiều profile Pro / Ultra, chọn tài khoản bằng dropdown hoặc tab profile. **Chạy nhiều tài khoản**: tick các tài khoản trong mục “Chạy nhiều tài khoản”; tài khoản nào rảnh nhận cảnh kế tiếp (ảnh tham chiếu được upload riêng cho tài khoản nhận cảnh). Tài khoản lỗi đăng nhập / 403 / hết quota ngày / hết credit / khóa credit bị loại tạm thời và các cảnh chưa chạy chuyển sang tài khoản còn lại; nút “Dùng lại ngay” đưa tài khoản trở lại. Lỗi nội dung (vi phạm chính sách, ảnh bị từ chối) không chuyển tài khoản mà báo theo cảnh kèm mã Google, lý do và gợi ý sửa; có nút “Sửa prompt & tạo lại” và “Xuất cảnh lỗi (Excel)”. Chạy một tài khoản thì giữ nguyên tài khoản đó.
- Đăng nhập Chrome, đồng bộ cookie từng tài khoản / tất cả, dán cookie, check credit từng tài khoản / tất cả, tạo project mới và khóa chi tiêu credit cho Ultra.
- Giữ cơ chế proxy, proxy riêng, SP07, xoay IP, gán proxy cho từng Chrome worker, browser pool, captcha action và tự khôi phục của nguồn gốc. Có nút lấy captcha thử.
- Nhập prompt từ Excel (.xlsx / .xls), CSV / TSV hoặc link Google Sheets đúng gid. Tự nhận cột “Nội dung prompt của segment”, “Nội dung prompt…” hoặc “Prompt”; mỗi ô không trống là một tác vụ, giữ nguyên xuống dòng. Nếu có nhiều cột prompt thì lấy từng ô theo hàng; file có nhiều tab cho phép chọn tab. Link cần cho phép xem bằng link; sheet riêng tư có thể tải Excel để nhập.
- Chọn số luồng **mỗi tài khoản** cho ảnh (1–20) và video (1–10), mặc định 20 / 10; tổng luồng của app = luồng mỗi tài khoản × số tài khoản Pro / Ultra. Giới hạn cũng được chặn ở backend, áp dụng khi bấm Áp dụng hoặc bắt đầu tạo.
- Chọn kết quả để xóa, xóa toàn bộ kết quả đã hoàn tất hoặc làm mới phiên tạo (dừng tác vụ và xóa danh sách / prompt / ảnh đầu vào). Các file đã lưu trong thư mục đầu ra vẫn được giữ.
- Tác vụ lỗi, thử lại, chẩn đoán và debug log có lọc thành công / thất bại / cảnh báo, tìm nội dung hoặc mã lỗi, xuất lịch sử và log.
- Kết quả có hai chế độ **Lưới** nhỏ gọn và **Siêu tốc** dạng danh sách nhẹ; siêu tốc không tự tải preview. Bấm kết quả hoặc nút Xem để xem ảnh lớn (zoom bằng +/−, cuộn chuột, kéo ảnh) hoặc phát video và xem toàn màn hình. Bấm ra ngoài cửa sổ xem hoặc Escape để đóng.
- Chọn **Lưu thủ công** để bấm nút lưu từng file, hoặc **Tự động lưu vào thư mục đã chọn** để backend tải file khi tạo xong, kể cả khi giao diện đang ở tab khác. Ảnh lưu trong `Images`, video trong `Videos`; lỗi lưu được hiển thị riêng và có nút thử lưu lại, không cần tạo lại media. Chế độ hiển thị và cách lưu được ghi nhớ.

## Kịch bản hàng loạt (làm việc theo dự án)

Menu **Kịch bản hàng loạt** làm việc với **một thư mục dự án** (ví dụ `KET QUA - IDE 21`):

- **Mở dự án** (hộp thoại, dán đường dẫn hoặc "Dự án gần đây"):
  - App tự nhận danh sách cảnh (Excel có cột prompt + “Reference IDs”), prompt ảnh tham chiếu (cột “Reference ID”), các file txt / kịch bản / thoại, và thư mục `Ảnh tham chiếu`, `Ảnh chờ duyệt`, `Videos`.
  - Mục bắt buộc mà thiếu thì được tô đỏ và nút Chạy bị khóa. Có nhiều file cùng loại thì app hỏi bạn chọn.
  - Đường dẫn chọn tay và cài đặt được lưu trong `<dự án>/.vidora/`.
- **Ảnh tham chiếu**: lưới thẻ theo Reference ID.
  - Thẻ chưa có ảnh có viền đỏ.
  - “Tạo bằng AI các ảnh còn thiếu” chỉ tạo cho ID chưa có ảnh, không ghi đè. Ảnh mới vào `Ảnh chờ duyệt/`; bấm **Duyệt** để dùng, bấm **Bỏ** để cất vào `_bo/`.
  - **Tạo lại AI** một ID đã có ảnh: ảnh mới vào `Ảnh chờ duyệt/`, thẻ chuyển sang “Ảnh mới chờ duyệt” (ảnh mới to, ảnh đang dùng thu nhỏ). **Duyệt** = thay ngay: ảnh cũ vào `_cu/` (hoặc `_loi/` nếu nghi lỗi), các bản chờ khác của ID đó vào `_bo/`, mỗi ID chỉ còn 1 ảnh. Trong lúc chờ, các cảnh dùng ảnh đó ở trạng thái **Chờ duyệt ảnh** và không chạy.
- **Clip**:
  - Mỗi cảnh có một trong các trạng thái: Xong (đã có `Videos/NNN.mp4`), Thiếu ảnh (ID thiếu có nhãn ⚠ trắng-đỏ), Sẵn sàng, Đang chạy, Lỗi (kèm mã Google và gợi ý).
  - **Chạy** chỉ gửi cảnh sẵn sàng. Tạm dừng hoặc tắt app rồi mở lại thì chạy tiếp, không làm lại cảnh đã xong. Làm lại chỉ khi bấm (“Làm lại lỗi”, “Làm lại cảnh đã chọn”); bản làm lại lưu thành `NNN_(n).mp4`.
  - Prompt sửa được lưu trong `.vidora/`, chỉ ghi vào Excel khi bấm “Ghi vào Excel” (file gốc được sao lưu trước).
- **Lỗi**:
  - Mỗi lần gửi được ghi lại trong `.vidora/requests/`.
  - Ảnh chưa từng qua cảnh thành công mà nằm trong cảnh bị chặn vì người nổi tiếng / ảnh đầu vào thì được **đánh dấu nghi lỗi** trên thẻ; ảnh không bị chuyển đi.
  - **🔍 Phân tích bằng Claude** dùng Claude Code đã đăng nhập trên máy, hoặc API key dán ở nút **Claude** (model mặc định `claude-opus-5-5`). Claude chỉ ra nguyên nhân, mức chắc chắn, prompt sửa sẵn (bấm “Dùng gợi ý” để điền) và cho biết có phải **lỗi app** không (nếu có thì có nút xuất báo cáo).
  - Tab **Phân tích lỗi** lưu mọi lần phân tích (`.vidora/analysis/`). Mỗi gợi ý là một việc: Chưa làm → Đã sửa prompt → Ảnh mới chờ duyệt → Xong, tự cập nhật theo dự án; bấm “Dùng gợi ý” sửa prompt xong thì quay lại đúng phân tích. Có thể đánh dấu Đã xong / Bỏ qua, hoặc Cất phân tích (vào `_bo/`).
  - **🧪 Thử riêng ảnh** (tốn credit) chạy 1 video Omi 4 giây chỉ với ảnh đó để xác nhận.
  - Sửa prompt → Tạo lại AI → Duyệt: lúc đó ảnh cũ mới chuyển vào `Ảnh tham chiếu/_loi/` và các cảnh lỗi trở về Sẵn sàng.
- App không xóa file nào trong dự án. Các thư mục `_loi/`, `_cu/`, `_bo/`, `.vidora/` không bao giờ được quét làm ảnh tham chiếu.

## Sử dụng

1. Mở `CHAY_APP.bat`, vào **Profile & tài khoản → Thêm tài khoản**, chọn đúng Pro / Ultra. Lưu rồi đăng nhập Chrome hoặc dán cookie và check credit.
2. Vào **Proxy & captcha**, nhập proxy nếu có, lưu và mở Chrome captcha. Để số Chrome là 0 để dùng chế độ tự động gốc. Muốn chỉ dùng proxy cho captcha thì bỏ chọn “Gửi request tạo ảnh / video qua proxy”.
3. Chọn tài khoản trên header hoặc tab profile, chọn model và nhập prompt. Image-to-video cần ít nhất một ảnh. Các ảnh được dùng làm thành phần / tham chiếu, không gán khung hình đầu hoặc cuối.
4. Bấm tạo. Theo dõi kết quả hoặc tra cứu **Tác vụ lỗi / Debug log**. Nút dừng tác động tới tất cả tác vụ trong phiên backend này.

Ứng dụng dùng cổng **3366** (Electron thử cổng kế tiếp khi bận), tách khỏi cổng của bản gốc. Cookie extension trong `cookie_extension` đã đổi sang dải 3366–3372: vào `chrome://extensions`, bật Developer mode, chọn Load unpacked rồi chọn thư mục đó. Dùng bản extension này để đồng bộ vào bản mới.

Tài khoản, cookie và profile Chrome được lưu riêng trong `data/`. Bản sao khởi đầu trống; không sao chép cookie, mật khẩu, API key, lịch sử hoặc profile đang dùng từ bản gốc. Mã nguồn gốc không bị sửa. Các module nội bộ dùng chung cho media vẫn được giữ để bảo toàn vận hành captcha / cookie; giao diện và API tạo tác vụ chỉ mở Banana, image-to-video và text-to-video, không có Gemini prompt, Vids, nối video hoặc ghép video.

## Cài trên MacBook

File `.dmg` cho Mac phải được tạo **trên chính máy Mac** (Windows không tạo được bản Mac):

1. Cài [Node.js](https://nodejs.org) bản LTS và Google Chrome trên Mac.
2. Lấy mã nguồn về Mac (`git clone` repo này).
3. Bấm đúp `DONG_GOI_MAC.command` (hoặc chạy `npm install` rồi `npm run dist:mac` trong Terminal).
4. Mở `dist/VidoraStudio-<phiên bản>-mac-arm64.dmg` (máy chip Intel là `-mac-x64`), kéo **Vidora Studio** vào **Applications**.

- App chưa có chứng chỉ Apple trả phí nên được ký tạm. Trên máy Mac đã đóng gói thì mở bình thường. Nếu chép sang máy Mac khác mà macOS báo "không thể xác minh nhà phát triển": vào **Cài đặt hệ thống → Quyền riêng tư & Bảo mật → Vẫn mở**.
- Dữ liệu (tài khoản, cookie, log) trên Mac nằm ở `~/Library/Application Support/Vidora Studio`. Cài bản mới đè lên bản cũ thì dữ liệu vẫn còn.
- Claude: app tự tìm `claude` ở `~/.local/bin`, `/opt/homebrew/bin`, `/usr/local/bin`. App không tự cài Claude.

## Kiểm tra / phát triển

`npm test` chạy kiểm tra model, chọn tài khoản, queue, proxy / captcha và API của bản rút gọn. `npm run server` chạy web trên `http://127.0.0.1:3366` (hộp thoại chọn thư mục Windows cần Electron).

Lịch sử tối đa 400 tác vụ đã hoàn thành được giữ trong bộ nhớ trình duyệt của giao diện, cộng các tác vụ còn chạy; chi tiết chẩn đoán backend chỉ có trong phiên backend hiện tại. Tải lại giao diện sẽ tiếp tục polling tác vụ đang chạy; nếu backend đã khởi động lại thì tác vụ được báo lỗi rõ ràng và có thể thử lại. Xuất lịch sử / log để lưu lâu dài. Không đưa cookie / mật khẩu / captcha token vào lịch sử tác vụ.

Kiểm tra không sử dụng tài khoản Google thật và không tiêu credit; tạo ảnh/video thực tế cần tài khoản, phiên Flow và kết nối/proxy hoạt động. Tên/model/payload theo mã nguồn tham khảo, không suy đoán thêm model chưa có trong nguồn.
