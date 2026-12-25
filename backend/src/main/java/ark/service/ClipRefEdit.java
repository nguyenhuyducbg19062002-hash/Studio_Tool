package ark.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import ark.entity.ScriptClip;
import ark.entity.ScriptReference;
import ark.repository.ScriptReferenceRepository;

/**
 * Sửa tay danh sách ảnh tham chiếu của một clip (25/12/2026): prompt sai / thiếu ảnh thì người dùng thêm, bỏ, đổi thứ tự
 * ngay ở ô Chi tiết clip. Thứ tự danh sách = Ảnh 1, Ảnh 2… gửi kèm video. Mã chưa có trong dự án được tạo dòng mới ở tab
 * Ảnh tham chiếu (chưa có ảnh → clip chờ đến khi gán / tạo ảnh, như mã nhập từ Excel).
 */
final class ClipRefEdit {
    /** Cùng quy tắc mã với lúc nhập Excel (ScriptImportService.CODE). */
    static final Pattern CODE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_@.-]{0,99}$");

    private ClipRefEdit() {}

    static void apply(ScriptClip c, List<String> codes, ScriptReferenceRepository references) {
        List<String> clean = new ArrayList<>();
        for (String raw : codes) {
            String code = raw == null ? "" : raw.trim();
            if (code.isEmpty() || clean.contains(code)) continue;
            if (!CODE.matcher(code).matches()) throw new IllegalArgumentException("Mã ảnh tham chiếu không hợp lệ: " + code);
            clean.add(code);
        }
        String joined = String.join(",", clean);
        if (joined.length() > 1000) throw new IllegalArgumentException("Danh sách ảnh tham chiếu quá dài");
        if (joined.equals(c.getRefCodes() == null ? "" : c.getRefCodes())) return;
        c.setRefCodes(joined.isEmpty() ? null : joined);
        c.setRefsEdited(true);
        for (String code : clean) {
            if (references.findByProjectIdAndCode(c.getProjectId(), code).isPresent()) continue;
            ScriptReference r = new ScriptReference();
            r.setProjectId(c.getProjectId());
            r.setCode(code);
            r.setKind(ScriptReference.kindOf(code));
            references.save(r);
        }
    }
}
