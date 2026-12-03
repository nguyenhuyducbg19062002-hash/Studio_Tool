# Cập nhật 1.3: Sổ phân tích lỗi + ảnh làm lại phải qua "Chờ duyệt"

Nhánh: `feature/analysis-book`. Trạng thái: **đã duyệt và hoàn thành 26/11/2026**.

## Mình hiểu vấn đề như sau

**1. Phân tích lỗi bị "mất" sau khi dùng một gợi ý.**
Claude trả về một phân tích có nhiều gợi ý (ví dụ trong IDEA 21 lần phân tích lúc 14:09 gợi ý sửa cả `CHAR-DANIEL-1`, `CHAR-TROY-1` và prompt cảnh 020). Bấm "Dùng gợi ý cho CHAR-DANIEL-1" thì hộp phân tích đóng lại. Sau đó **không còn chỗ nào mở lại được** để làm tiếp TROY và cảnh 020, vì:
- phân tích cho cả dự án ("Phân tích lỗi" ở trên cùng) chỉ hiện một lần ngay khi chạy xong;
- link "Xem phân tích" chỉ có ở thẻ ảnh đang bị đánh dấu nghi lỗi hoặc cảnh đang lỗi, nên ảnh đã bỏ đánh dấu hoặc cảnh đã sửa thì link biến mất.

Thực ra các phân tích vẫn được lưu trong `.vidora/analysis/` (IDEA 21 đang có 3 bản), chỉ là giao diện không cho mở lại.

**2. Ảnh làm lại nằm lẫn với ảnh đang dùng.**
Bấm "Tạo lại AI" thì ảnh mới đã vào `Ảnh chờ duyệt/`, nhưng trên thẻ ảnh vẫn hiện **ảnh cũ to, ghi "Đã có"**, còn ảnh mới chỉ là ô nhỏ bên dưới, nên hai ảnh bị chồng lên nhau, khó nhìn. Thêm vào đó:
- Tạo lại 2 lần thì có 2 ảnh chờ (`CHAR-DANIEL-1.jpg`, `CHAR-DANIEL-1_(1).jpg`; IDEA 21 đang như vậy). Duyệt 1 ảnh thì ảnh kia vẫn nằm chờ.
- Ảnh không bị đánh dấu lỗi thì khi duyệt còn phải xác nhận thêm một bước.
- Trong lúc chờ duyệt, bấm "Chạy" vẫn dùng **ảnh cũ** cho các cảnh có ảnh đó.

Bạn muốn: ảnh làm lại **vào Chờ duyệt**, bấm **Duyệt** thì **thay hẳn ảnh cũ**, không để hai ảnh cùng nằm ở phần ảnh đã xong.

## Sẽ làm

### A. Sổ phân tích lỗi (tab thứ 3: "Phân tích lỗi")
- Thêm tab **Clip · Ảnh tham chiếu · Phân tích lỗi (N việc còn lại)** ở màn hình dự án.
- Tab này liệt kê **mọi phân tích đã lưu** của dự án, mới nhất trên cùng, kể cả 3 bản đang có trong IDEA 21. Mỗi phân tích ghi: thời gian, các cảnh được xem, kết luận (do ảnh / do prompt / do app), tóm tắt.
- **Mỗi gợi ý là một dòng việc cần làm**, có trạng thái tự cập nhật:
  - `Chưa làm`;
  - `Đã sửa prompt`: đã lưu prompt theo gợi ý;
  - `Ảnh mới chờ duyệt`;
  - `Xong`: đã duyệt ảnh mới, hoặc cảnh đã chạy lại thành công;
  - `Bỏ qua`: bạn tự bấm.
- Bấm "Dùng gợi ý" thì mở ô sửa prompt như hiện nay. **Lưu xong thì quay lại đúng phân tích đó** để làm gợi ý tiếp theo, không bị mất nữa.
- Phân tích nào đã xong hết thì thu gọn lại, nhưng vẫn mở xem được. Có nút **Xoá phân tích** (chuyển vào `.vidora/analysis/_bo`, không xoá hẳn).
- Link "Xem phân tích" trên thẻ ảnh / cảnh vẫn giữ. Chỉ khác là bấm vào sẽ mở tab này và cuộn tới đúng phân tích.
- Trạng thái các việc lưu trong `.vidora/analysis-progress.json`, nên đóng app mở lại vẫn còn.

### B. Ảnh làm lại phải qua "Chờ duyệt", duyệt là thay ảnh cũ
- Ảnh có bản mới đang chờ duyệt thì thẻ đổi sang trạng thái **"Chờ duyệt ảnh thay thế"**:
  - **ảnh mới hiện to** (có nhiều bản chờ thì hiện cạnh nhau để chọn), mỗi bản có nút **Duyệt** / **Bỏ**;
  - **ảnh đang dùng thu nhỏ** ở góc, ghi "đang dùng".
- **Duyệt = thay ngay, không hỏi thêm.** Ảnh cũ chuyển ra khỏi `Ảnh tham chiếu/`, vào `_loi/` nếu đang bị đánh dấu lỗi, còn không thì vào `_cu/`. Các bản chờ khác của cùng ID chuyển vào `Ảnh chờ duyệt/_bo/`. Chúng chỉ bị cất đi, không bị xoá. Như vậy trong `Ảnh tham chiếu/` mỗi ID **chỉ còn 1 ảnh**.
- Dải tổng quan và tab ảnh đếm những ảnh này vào ô **⏳ chờ duyệt**, không tính là "đã có".
- **Cảnh dùng ảnh đang chờ thay sẽ không chạy** cho tới khi bạn Duyệt hoặc Bỏ, để khỏi tốn credit làm video bằng ảnh cũ. Cảnh đó ghi "Chờ duyệt ảnh CHAR-…", bấm vào thì nhảy tới thẻ ảnh. Nếu bạn vẫn muốn chạy bằng ảnh cũ thì bấm **Bỏ** ảnh mới.
- Ảnh tạo lần đầu (ID chưa có ảnh nào) vẫn như hiện nay: vào Chờ duyệt, Duyệt thì thành ảnh dùng.

### C. Kiểm tra
- Test: phân tích có 3 gợi ý, dùng gợi ý 1 rồi quay lại làm gợi ý 2, trạng thái tự chuyển sang "Đã sửa prompt" rồi "Xong", và vẫn còn sau khi tải lại app.
- Test: tạo lại 2 lần rồi duyệt 1 bản. `Ảnh tham chiếu/` còn đúng 1 file, ảnh cũ nằm ở `_cu`/`_loi`, bản còn lại ở `_bo`. Cảnh dùng ảnh đó bị giữ lại khi đang chờ.
- Mở IDEA 21 thật (chỉ đọc) xem 3 phân tích cũ và 2 ảnh DANIEL đang chờ hiện đúng.
- `npm test`, đóng gói **1.3.0** (chỉ giữ bản mới nhất), gộp `main`, push, commit đứng tên nguyenhuyduc.
