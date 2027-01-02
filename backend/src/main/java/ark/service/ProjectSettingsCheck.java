package ark.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.BeanWrapperImpl;

import ark.dto.ScriptProjectUpdateRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

/**
 * Kiểm cài đặt dự án theo ràng buộc ghi ở {@link ScriptProjectUpdateRequest} cho MỌI đường vào, không chỉ request HTTP:
 * thư mục dự án nhận từ người khác cũng mang theo cài đặt (.ark/project.json).
 */
final class ProjectSettingsCheck {
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private ProjectSettingsCheck() {}

    static void check(ScriptProjectUpdateRequest r) {
        var bad = VALIDATOR.validate(r);
        if (!bad.isEmpty()) {
            throw new IllegalArgumentException(bad.stream().map(ConstraintViolation::getMessage).distinct().collect(Collectors.joining("; ")));
        }
        for (String f : new String[] {r.getRefFolder(), r.getVideoFolder()}) {
            if (f != null && !f.isBlank() && !isChildName(f.trim())) throw new IllegalArgumentException("Tên thư mục không hợp lệ");
        }
    }

    /** Cài đặt đọc từ file: bỏ từng giá trị sai (để mặc định), giữ giá trị đúng. @return tên các trường đã bỏ */
    static List<String> dropInvalid(ScriptProjectUpdateRequest r, Path root) {
        List<String> dropped = new ArrayList<>();
        BeanWrapperImpl bean = new BeanWrapperImpl(r);
        for (var v : VALIDATOR.validate(r)) {
            String field = v.getPropertyPath().toString();
            if (bean.getPropertyValue(field) == null) continue;
            bean.setPropertyValue(field, null);
            dropped.add(field);
        }
        for (String field : new String[] {"refFolder", "videoFolder"}) {
            String f = (String) bean.getPropertyValue(field);
            if (f == null || f.isBlank() || isChildName(f.trim()) && Files.isDirectory(root.resolve(f.trim()))) continue;
            bean.setPropertyValue(field, null);
            dropped.add(field);
        }
        return dropped;
    }

    /** Tên một thư mục nằm ngay trong thư mục dự án (không phải đường dẫn, không phải "." / ".."). */
    static boolean isChildName(String name) {
        return name != null && !name.isBlank() && !name.matches(".*[\\\\/:*?\"<>|].*") && !name.matches("[.\\s]+");
    }
}
