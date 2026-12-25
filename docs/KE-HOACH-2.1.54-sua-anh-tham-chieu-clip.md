# Kế hoạch 2.1.54 – Sửa ảnh tham chiếu khi sửa prompt clip (25/12/2026)

## Vấn đề
- Prompt clip sai / thiếu ảnh tham chiếu (vd prompt nhắc CHAR-MIA nhưng clip không gửi kèm ảnh CHAR-MIA).
- Ô "Chi tiết" clip chỉ sửa được prompt + thời lượng. Danh sách ảnh (Ảnh 1, 2…) chỉ lấy lúc nhập Excel
  (cột ẢNH THAM CHIẾU hoặc dòng REFERENCE ORDER) → muốn thêm ảnh phải sửa Excel rồi quét lại.

## Cách sửa
1. **Backend**
   - `ScriptClipUpdateRequest.refCodes` (null = giữ nguyên) → `ClipRefEdit.apply`: bỏ trùng, kiểm mã, lưu theo thứ tự.
   - Mã chưa có trong dự án → tạo dòng ở tab Ảnh tham chiếu (loại đoán theo tiền tố CHAR/LOC/PROP) → clip chờ ảnh như bình thường.
   - `ScriptClip.refsEdited`: đã sửa tay → `ScriptImportService` quét lại Excel **không ghi đè** danh sách ảnh.
   - `ScriptClipDto.refsEdited` cho giao diện.
2. **Giao diện** (`components/script/ClipRefEditor.vue`, gắn dưới ô prompt trong `ScriptView.vue`)
   - Ảnh nhỏ + mã theo thứ tự, ◀ ▶ đổi thứ tự, ✕ bỏ; ô chọn mã của dự án hoặc gõ mã mới.
   - Gợi ý "Prompt có nhắc tới nhưng chưa gắn ảnh" (+ từng mã / thêm hết).
   - Mã chưa có ảnh tô đỏ; đếm số ảnh / giới hạn ảnh của model.
   - Prompt có dòng `REFERENCE ORDER:` → tự viết lại theo thứ tự mới (`composables/referenceOrder.js`).
   - "Lưu" / "Lưu & tạo lại" gửi kèm danh sách ảnh nếu có đổi.
3. **Test**: `ScriptSelectedRunTest.editClipRefs`.

## Chưa làm (để sau nếu cần)
- Sửa ảnh hàng loạt cho nhiều clip cùng lúc.
- Nút "bỏ đánh dấu sửa tay" để quét lại Excel lấy lại danh sách gốc.
