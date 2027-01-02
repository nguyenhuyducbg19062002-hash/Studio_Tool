# Sổ lỗi đã sửa

Mỗi lỗi một dòng: ngày · triệu chứng · nguyên nhân · cách sửa · test giữ. Kho công khai: không ghi cách khai thác.

- 02/01/2027 · Bộ lọc yêu cầu bỏ sót một số cách viết đường dẫn · so đường dẫn thô thay vì đường dẫn máy chủ thật sự dùng · `RequestPaths`, viết không chuẩn thì coi là đóng · `RequestGateTest`
- 02/01/2027 · Chỉ kiểm Origin của lệnh sửa, không kiểm Host · thiếu lớp chống tên miền lạ trỏ về máy này · `LocalOriginFilter` kiểm Host cho mọi yêu cầu · `RequestGateTest`
- 02/01/2027 · Trang lỗi HTML của mạng / máy chủ làm mất phiên đăng nhập, mất 3 ngày offline · tin mã HTTP mà không kiểm nội dung · chỉ nhận giấy phép đúng chữ ký, chỉ xóa phiên khi 401/403 là JSON có `code` · `LicenseClientTest`
- 02/01/2027 · Giấy phép hết hạn mà app vẫn dùng được tới khi giao diện hỏi lại · quyền nhớ trong bộ nhớ không xem hạn, không ai tự kiểm lại · `LicenseService.allowedCached` xem hạn, `recheck()` cho luồng nền · `LicenseServiceTest`
- 02/01/2027 · BytePlus lỗi 5xx lúc gửi clip thì app tự gửi lại · xếp lỗi máy chủ lúc gửi chung với lỗi lúc hỏi tiến độ · lúc gửi: coi là không chắc, tạm dừng dự án; lúc hỏi: vẫn theo dõi tiếp · `BytePlusSubmitTest`
- 02/01/2027 · Chạy test đọc và ghi cài đặt thật của người dùng máy · test dùng `user.home` / `APPDATA` thật · `pom.xml` trỏ cả hai vào `target/test-data/home`
