# Cập nhật 1.2: Tổng quan ảnh tham chiếu

Nhánh: `feature/reference-overview`. Trạng thái: **đã duyệt và hoàn thành 26/11/2026**.

## Mình hiểu yêu cầu như sau

Ngay ở phần trên của màn hình dự án, bạn muốn nhìn **một lần là thấy hết**: dự án cần những ảnh tham chiếu nào, ảnh nào **đã có**, ảnh nào **đang thiếu**. Không phải chuyển tab hay cuộn qua 70 thẻ to.

Hiện tại có 2 điểm gây khó:
- Muốn biết ảnh nào thiếu phải vào tab Ảnh tham chiếu và cuộn qua cả lưới thẻ lớn.
- Bộ lọc được nhớ từ lần trước (ví dụ "Nghi lỗi"), nên mở ra chỉ thấy "Không có ảnh nào khớp bộ lọc", trông như dự án không có ảnh.

## Sẽ làm

### 1. Dải "Tổng quan ảnh tham chiếu" luôn hiện ở phần trên (cả tab Clip lẫn tab Ảnh tham chiếu)
- **Dòng tóm tắt:** `Ảnh tham chiếu: 64/70 đã có · 6 thiếu · 2 chờ duyệt · 1 nghi lỗi`, kèm thanh tiến độ.
- **Chia theo nhóm, mỗi nhóm một hàng:** **Nhân vật** (CHAR) 28/30 · **Bối cảnh** (LOC) 35/35 · **Đạo cụ** (PROP) 4/5.
- **Mỗi ID là một ô nhỏ**, màu theo trạng thái:
  - ✓ xanh = đã có ảnh;
  - ⚠ trắng-đỏ = **thiếu**;
  - ⏳ vàng = chờ duyệt;
  - ⚑ đỏ = nghi lỗi.
- **Ảnh thiếu được xếp lên đầu** mỗi nhóm để thấy ngay.
- **Rê chuột vào ô:** hiện ảnh thu nhỏ (nếu có), tên / trang phục nhân vật và số cảnh dùng ảnh đó.
- **Bấm vào ô:** chuyển sang tab Ảnh tham chiếu và cuộn tới đúng thẻ đó, thẻ được nháy sáng.
- **Nút "Chỉ hiện ảnh thiếu"** để ẩn các ô đã có. **Nút thu gọn / mở rộng** cả dải; app nhớ lựa chọn này.
- **Khi đã đủ hết ảnh:** dải thu về một dòng xanh "✓ Đủ 70/70 ảnh tham chiếu".

### 2. Sửa chỗ gây nhầm
- Mở dự án hoặc đổi dự án thì bộ lọc ảnh và bộ lọc cảnh **về "Tất cả"**.
- Bộ lọc không còn kết quả thì hiện: "Không có ảnh *Nghi lỗi*. [Xem tất cả ảnh]".
- Nhãn trên tab đổi thành **"Ảnh tham chiếu 64/70"** (đã có / tổng), có thêm chấm đỏ nếu còn ảnh thiếu.

### 3. Kiểm tra
- Test giao diện: dải tổng quan đếm đúng theo nhóm, ảnh thiếu nằm đầu, bấm ô thì nhảy tới đúng thẻ, khi đủ ảnh thì dải thu gọn, bộ lọc reset khi mở dự án.
- Mở thử IDEA 21 thật (chỉ đọc).
- Chạy `npm test`, đóng gói **1.2.0** (chỉ giữ bản mới nhất trong `dist`), gộp vào `main`, push. Commit đứng tên nguyenhuyduc.
