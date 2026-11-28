package ark.service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import ark.integration.byteplus.Json;

/**
 * Đọc {@code references.json} (schema "references/…" của bộ hero-name: characters / locations / props) → tên + mô tả
 * tiếng Anh cho từng mã, kể cả mã biến thể: nhân vật {@code CHAR-X@<look>} (mục looks) và bối cảnh {@code LOC-X@<state>}
 * (mục states). Mô tả dùng làm prompt tạo lại ảnh bằng AI; ảnh có sẵn trong thư mục vẫn được dùng trước.
 */
final class ReferencesJson {
    private ReferencesJson() {}

    /** mã → {tên, mô tả}. */
    static Map<String, String[]> read(String json) {
        Object root = Json.parse(json);
        Map<String, String[]> out = new LinkedHashMap<>();
        for (Object c : Json.list(root, "characters")) {
            String id = Json.str(c, "id");
            if (id == null) continue;
            String name = or(Json.str(c, "name"), title(id));
            String base = join(Json.str(c, "subject"),
                    Json.str(c, "design", "age"), Json.str(c, "design", "build"), Json.str(c, "design", "face"),
                    Json.str(c, "design", "hair"), Json.str(c, "design", "wardrobe"), Json.str(c, "design", "posture"));
            out.put(id, new String[] {name, base});
            for (Object look : Json.list(c, "looks")) {
                String key = Json.str(look, "key");
                if (key == null || key.equals("base")) continue;
                out.put(id + "@" + key, new String[] {name + " (" + key + ")",
                        join(base, "Look: " + or(Json.str(look, "look_note"), Json.str(look, "phrase")))});
            }
        }
        for (Object l : Json.list(root, "locations")) {
            String id = Json.str(l, "id");
            if (id == null) continue;
            String name = or(Json.str(l, "name"), title(id));
            String base = join(Json.str(l, "place"), Json.str(l, "light"));
            out.put(id, new String[] {name, base});
            for (Object st : Json.list(l, "states")) {
                String key = Json.str(st, "key");
                if (key == null || key.equals("base")) continue;
                out.put(id + "@" + key, new String[] {name + " (" + key + ")",
                        join(base, "State: " + or(Json.str(st, "delta"), Json.str(st, "phrase")))});
            }
        }
        for (Object p : Json.list(root, "props")) {
            String id = Json.str(p, "id");
            if (id == null) continue;
            Object colours = Json.path(p, "colours");
            String col = colours instanceof String s ? s : null;
            out.put(id, new String[] {or(Json.str(p, "name"), title(id)),
                    join(Json.str(p, "subject"), col == null ? null : "Colours: " + col)});
        }
        return out;
    }

    /** "PROP-BLUE-SCARF" → "Blue scarf". */
    static String title(String id) {
        int dash = id.indexOf('-');
        String t = (dash > 0 ? id.substring(dash + 1) : id).replace('-', ' ').toLowerCase(Locale.ROOT).trim();
        return t.isEmpty() ? id : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private static String or(String a, String b) {
        return a != null && !a.isBlank() ? a.trim() : b;
    }

    private static String join(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String s : parts) {
            if (s == null || s.isBlank() || s.endsWith(": null")) continue;
            String t = s.trim();
            if (sb.length() > 0) sb.append(sb.charAt(sb.length() - 1) == '.' ? " " : ". ");
            sb.append(t);
        }
        return sb.length() == 0 ? null : sb.toString();
    }
}
