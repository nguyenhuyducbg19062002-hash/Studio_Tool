package ark;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ARCHITECTURE.md phải khớp cây thư mục (luật đồng bộ ở đầu ARCHITECTURE.md):
 * (1) mọi đường dẫn trong bảng "Codebase Map" còn tồn tại; (2) mọi thư mục module nguồn đều được bản đồ nhắc tới
 * (là một dòng của bảng, hoặc là thư mục cha của một dòng). Thêm / đổi tên / xóa module mà quên sửa bản đồ thì `mvnw test` hỏng.
 */
class ArchitectureMapTest {
    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
    private static final Pattern ROW = Pattern.compile("^\\|\\s*`([^`]+)`\\s*\\|");
    /** thư mục không phải mã nguồn (dữ liệu, đầu ra, bản build — đều ngoài git) */
    private static final Set<String> IGNORED = Set.of("data", "dist", "output", "build-desktop", "build-mac", "node_modules", "target");

    static List<String> mapPaths(Path archMd) throws Exception {
        List<String> out = new ArrayList<>();
        boolean in = false;
        for (String line : Files.readAllLines(archMd, StandardCharsets.UTF_8)) {
            if (line.startsWith("## ")) in = line.contains("Codebase Map");
            else if (in) {
                Matcher m = ROW.matcher(line);
                if (m.find()) out.add(m.group(1).replaceAll("/+$", ""));
            }
        }
        return out;
    }

    /** thư mục con (recursive = mọi tầng) của {@code base}, bỏ thư mục ẩn và IGNORED */
    private static List<String> dirs(String base, boolean recursive) throws Exception {
        Path b = ROOT.resolve(base);
        if (!Files.isDirectory(b)) return List.of();
        List<String> out = new ArrayList<>();
        try (Stream<Path> s = recursive ? Files.walk(b) : Files.list(b)) {
            for (Path p : s.filter(Files::isDirectory).filter(p -> !p.equals(b)).toList()) {
                String rel = ROOT.relativize(p).toString().replace('\\', '/');
                boolean skip = false;
                for (Path part : b.relativize(p)) {
                    String n = part.toString();
                    if (n.startsWith(".") || n.startsWith("output_saoluu") || IGNORED.contains(n)) skip = true;
                }
                if (!skip) out.add(rel);
            }
        }
        return out;
    }

    @Test
    void codebaseMapMatchesTree() throws Exception {
        Path arch = ROOT.resolve("ARCHITECTURE.md");
        assertTrue(Files.isRegularFile(arch), "Thiếu ARCHITECTURE.md ở " + ROOT);
        List<String> map = mapPaths(arch);
        assertTrue(map.size() >= 10, "Bảng 'Codebase Map' trong ARCHITECTURE.md trống hoặc sai định dạng");

        Set<String> problems = new TreeSet<>();
        for (String p : map)
            if (!Files.exists(ROOT.resolve(p))) problems.add("đường dẫn trong bản đồ không còn: " + p);

        List<String> modules = new ArrayList<>(dirs("", false));
        modules.addAll(dirs("backend/src/main/java", true));
        modules.addAll(dirs("backend/src/main/resources", true));
        modules.addAll(dirs("frontend/src", true));
        for (String d : modules) {
            boolean mentioned = map.stream().anyMatch(p -> p.equals(d) || p.startsWith(d + "/"));
            if (!mentioned) problems.add("thư mục module chưa có trong bản đồ: " + d);
        }

        assertTrue(problems.isEmpty(), "ARCHITECTURE.md lệch cây thư mục — sửa bảng 'Codebase Map' trong cùng thay đổi:\n  "
                + String.join("\n  ", problems));
    }
}
