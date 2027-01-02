# Sổ lỗi đã sửa

Mỗi lỗi một dòng: ngày · triệu chứng · nguyên nhân · cách sửa · test giữ. Kho công khai: không ghi cách khai thác.

- 02/01/2027 · Bộ lọc yêu cầu bỏ sót một số cách viết đường dẫn · so đường dẫn thô thay vì đường dẫn máy chủ thật sự dùng · `RequestPaths`, viết không chuẩn thì coi là đóng · `RequestGateTest`
- 02/01/2027 · Chỉ kiểm Origin của lệnh sửa, không kiểm Host · thiếu lớp chống tên miền lạ trỏ về máy này · `LocalOriginFilter` kiểm Host cho mọi yêu cầu · `RequestGateTest`
- 02/01/2027 · Trang lỗi HTML của mạng / máy chủ làm mất phiên đăng nhập, mất 3 ngày offline · tin mã HTTP mà không kiểm nội dung · chỉ nhận giấy phép đúng chữ ký, chỉ xóa phiên khi 401/403 là JSON có `code` · `LicenseClientTest`
- 02/01/2027 · Giấy phép hết hạn mà app vẫn dùng được tới khi giao diện hỏi lại · quyền nhớ trong bộ nhớ không xem hạn, không ai tự kiểm lại · `LicenseService.allowedCached` xem hạn, `recheck()` cho luồng nền · `LicenseServiceTest`
- 02/01/2027 · BytePlus lỗi 5xx lúc gửi clip thì app tự gửi lại · xếp lỗi máy chủ lúc gửi chung với lỗi lúc hỏi tiến độ · lúc gửi: coi là không chắc, tạm dừng dự án; lúc hỏi: vẫn theo dõi tiếp · `BytePlusSubmitTest`
- 02/01/2027 · Chạy test đọc và ghi cài đặt thật của người dùng máy · test dùng `user.home` / `APPDATA` thật · `pom.xml` trỏ cả hai vào `target/test-data/home`
- 02/01/2027 · Mất quyền / mất mạng mà hàng chờ vẫn chạy mãi, mở app chưa đăng nhập cũng tự tạo ảnh · các bộ chạy nền không biết gì về giấy phép · package `service/access`, mọi hàng chờ hỏi `WorkGate` · `AccessGuardTest`, `WorkGateTest`, `QueueStopTest`
- 02/01/2027 · App tắt đúng lúc đang gửi thì lần sau gửi lại · chỉ lưu mã việc sau khi gửi xong, ngắt ngang luồng khi tắt · chờ lượt gửi xong mới tắt, dấu `sendingAt` cho trường hợp chết hẳn · `QueueStopTest`
- 02/01/2027 · Bị đưa về màn đăng nhập mà không biết vì sao · giao diện bỏ qua lời báo khi trạng thái là NEED_LOGIN · `LoginGate` luôn hiện lý do + đếm ngược, `Root` hỏi trạng thái mỗi 5 giây · thử tay (chưa có bộ test giao diện)
- 02/01/2027 · Cập nhật bị ngắt giữa chừng có thể để lại jar chép dở, app không mở được · trình cài chép đè thẳng lên jar · chép ra file `.new` rồi đổi tên đè (`ReplaceJar`) · thử bằng trình cài nhỏ, cả lúc file đang bị giữ
- 02/01/2027 · Công cụ tải về không được kiểm · url trỏ bản "latest", không so mã · ghim phiên bản + SHA-256 nhà phát hành công bố (`UpscaleInstaller.Tool`) · `UpscaleInstallerTest`. Còn lại: Video2X 6.4.0 không có mã công bố
- 02/01/2027 · Cơ sở dữ liệu mở kèm cổng mạng, không mật khẩu · `AUTO_SERVER=TRUE` không ai dùng tới · bỏ; dữ liệu bản cũ (kể cả bị tắt ngang) vẫn mở được · `DatabaseUrlTest`
- 02/01/2027 · Cài đặt đi kèm thư mục dự án không được kiểm (tên thư mục, số luồng, số lần thử) · ràng buộc chỉ áp cho request HTTP · `ProjectSettingsCheck` trong `ScriptService.update` + lúc mở thư mục · `SavedProjectSettingsTest`
- 02/01/2027 · "Chạy lại clip lỗi" gửi mới cả clip đã trả tiền, chỉ hỏng lúc tải · đặt lại clip luôn bỏ mã việc · còn mã thì theo dõi / tải tiếp, không chắc đã gửi thì bỏ qua; chỉ "Tạo lại" gửi mới và có hỏi lại · `BytePlusSubmitTest`
- 02/01/2027 · Veo đứt mạng / lỗi tải / chờ lâu thì bỏ video đã trả tiền rồi tạo lại · mọi lỗi lúc theo dõi bị coi như lỗi lúc gửi · chỉ bỏ mã khi Google báo hỏng thật; đứt lúc gửi = chưa chắc, dừng hỏi người dùng (`SubmitUncertain`, `ClipSender`) · `VeoMoneyTest`
- 02/01/2027 · Lỗi 5xx / đứt mạng lúc gửi thì app gửi lại (BOTSD, boyesir, 888API, ảnh BytePlus, ảnh Google Flow) · mỗi nguồn tự phân loại lỗi, chỉ vài mã được coi là không chắc · mọi 5xx lúc gửi = chưa chắc trừ mã lỗi nói rõ chưa tạo; ảnh tải hỏng thì nhớ link, chỉ tải lại · `ProviderSubmitTest`
- 02/01/2027 · Gỡ app xóa cả thư mục cài, mất dự án người dùng đặt trong đó · [UninstallDelete] khai {app}, sổ gỡ cũ được ghi nối · chỉ xóa phần của app, UninstallLogMode=overwrite; đã thử bộ cài giả cũ → mới → gỡ. Bản đang cài chưa cập nhật mà gỡ thì vẫn xóa · thử tay
- 02/01/2027 · Lưu mã việc lỗi thì clip bị gửi lại · lỗi lưu đi chung đường "lỗi tạm thời" · thử lưu 5 lần, vẫn lỗi thì ghi mã vào log + lỗi clip và dừng, không gửi lại · `BytePlusSubmitTest`
- 02/01/2027 · Mất mạng vài giây làm cả hàng clip lỗi · chưa nối được cũng bị trừ lần thử · chắc chắn chưa gửi thì hàng chờ đứng đợi, có mạng tự chạy tiếp · `BytePlusSubmitTest`
- 02/01/2027 · Test từng ghi cài đặt thật và tải 2 GB công cụ 4K · thư mục người dùng lấy từ máy đang chạy · extension `KeepOffRealData` tự áp cho mọi lớp test · `KeepOffRealDataTest`
- 02/01/2027 · Video đã gửi bị ghi là hủy / lỗi khi cổng mở lại nhanh hoặc mất mạng; việc vừa xong bị lấy lại lần nữa · hỏi lại cổng thay vì nhớ, dùng danh sách cũ · nhớ lý do dừng, đọc lại bản ghi trước khi lấy tiếp · `JobStopTest`
- 02/01/2027 · Clip đang nâng 4K bị ghi lỗi khi app dừng rồi mở lại; tải công cụ không dừng · dùng chung một cờ cho hủy và app dừng · hai cờ riêng, tải dừng theo WorkGate · `UpscaleStopTest`, `UpscaleInstallerTest`
- 02/01/2027 · Thư mục con là lối nối có thể trỏ ra ngoài dự án · chỉ kiểm tên · so đường dẫn thật với gốc dự án · `SavedProjectSettingsTest`
- 02/01/2027 · Bấm chạy lại có thể trả tiền lần hai cho clip / ảnh chưa chắc đã gửi; nhãn lẫn với "Chờ chạy" · chỉ giao diện hỏi, backend cho qua · backend bắt xác nhận, nhãn và ô đếm riêng, gắn được task về clip · `PayAgainTest`
- 02/01/2027 · Dự án có clip lỗi vẫn hiện "Đã xong" màu xanh; mất mạng báo nhầm là giới hạn tốc độ · chỉ nhìn trạng thái dự án · xét cả số clip chưa được, báo riêng lúc chờ mạng · chạy app thật
- 02/01/2027 · Câu lỗi lộ tên lớp, mã HTTP, không nói mất tiền chưa · đưa thẳng lỗi gốc lên giao diện · `PlainError`, chi tiết ở log · `PlainErrorTest`, `LicenseClientTest`
- 02/01/2027 · Mất chữ đang gõ khi bị thu quyền, đăng xuất, app tự tắt · chữ chỉ nằm trong trang · nháp trên máy, mở lại đúng chỗ · chạy app thật
- 02/01/2027 · Đăng nhập được khi app đã bắt đầu tắt · không hỏi lại trạng thái tắt · từ chối kèm lời nhắn · `ClosingAppTest`
- 02/01/2027 · 403 "Permission denied" của nhà cung cấp bị coi là mất mạng nên gửi lại không trần; trả lời 200 hỏng / 408 bị coi là chưa gửi nên gửi lần hai · dò chữ trong lời của nhà cung cấp, chỉ nghi 5xx · xét loại ngoại lệ mạng của Java; chỉ 4xx (trừ 408) và lời từ chối rõ mới là chưa gửi · `SubmitAnswerTest`, `ProviderSubmitTest`, `PlainErrorTest`
- 02/01/2027 · Sửa Excel rồi quét lại làm mất mã việc và dấu "chưa chắc", bấm Chạy là trả tiền lần hai · clip đổi nội dung bị đặt lại từ đầu · giữ nguyên clip đã trả tiền, nhớ bản Excel mới và chỉ dùng khi bấm "Tạo lại" · `ExcelRescanTest`
- 02/01/2027 · Mở dự án mới mà màn hình nhảy về dự án cũ, bấm Chạy là chạy nhầm dự án · lượt tải bị thay thế vẫn trả danh sách cũ · lượt bị thay thế không trả gì, chỉ đổi dự án khi danh sách hỏi sau lúc chọn không còn nó; mọi lệnh gửi mã dự án lúc bấm · chạy app thật
- 02/01/2027 · Câu từ chối không phải thu quyền (giới hạn lượt gọi…) hoặc giấy phép hết hạn trong trả lời làm đổi phiên; máy chủ treo thì đăng xuất chưa xong · nhận mọi 401/403 có mã · chỉ 5 mã thu quyền, hạn so theo giờ máy chủ, xóa phiên trên máy trước · `LicenseClientTest`
- 02/01/2027 · Thư mục .ark là lối nối thì cài đặt ghi ra ngoài dự án; test chạy từ IDE có thể đụng phiên đăng nhập thật · không kiểm đường dẫn thật · bỏ qua .ark nối ra ngoài, test dùng thư mục phiên riêng · `SavedProjectSettingsTest`, `KeepOffRealDataTest`
- 02/01/2027 · Một clip có link tải hỏng làm cả hàng đứng chờ mãi · tưởng là mất mạng · hỏi bộ dò mạng: có mạng thì chỉ clip đó hết lần thử (giữ mã), hàng chạy tiếp · `PaidWorkTest`
- 02/01/2027 · Đổi nền tảng dự án thì không lấy được video đã trả tiền ở nơi cũ · kiểm nền tảng đang chọn và ảnh tham chiếu trước cả khi chỉ lấy về · clip còn mã đi theo nơi đã gửi, không cần nền tảng mới sẵn sàng · `PaidWorkTest`
