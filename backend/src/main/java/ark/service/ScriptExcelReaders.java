package ark.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ark.dto.ScriptImportResult;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.integration.byteplus.Models;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import lombok.RequiredArgsConstructor;

/**
 * Đọc các sheet Excel kịch bản: KỊCH BẢN, NHÂN VẬT, BỐI CẢNH / ĐẠO CỤ (bản cũ) và bộ file KET QUA (all-video-prompts, reference-prompts, voice-overlay).
 * Tách từ ScriptImportService.java ngày 25/12/2026 (giữ nguyên logic).
 */
final class ScriptExcelReaders {
    private final ScriptImportService sr;

    ScriptExcelReaders(ScriptImportService sr) {
        this.sr = sr;
    }

    void readClips(Sheet s, DataFormatter fmt, FormulaEvaluator eval, List<ScriptImportService.ParsedClip> out, List<String> warnings) {
        int header = findHeader(s, fmt, eval, "MÃ");
        if (header < 0) throw new IllegalArgumentException("Sheet " + s.getSheetName() + ": không thấy dòng tiêu đề có cột MÃ");
        Map<String, Integer> col = headers(s.getRow(header), fmt, eval);
        Integer cCode = find(col, "MÃ"), cPrompt = findContains(col, "SEEDANCE PROMPT", "PROMPT (TIẾNG ANH", "PROMPT");
        if (cCode == null || cPrompt == null) throw new IllegalArgumentException("Sheet " + s.getSheetName() + " cần cột MÃ và SEEDANCE PROMPT");
        Integer cScene = findContains(col, "BỐI CẢNH"), cTime = findContains(col, "TIMECODE"), cDur = findContains(col, "DÀI", "DURATION");
        Integer cRefs = findContains(col, "ẢNH THAM CHIẾU", "REFERENCE"), cVi = findContains(col, "PROMPT TIẾNG VIỆT");
        Integer cDialog = findContains(col, "LỜI THOẠI"), cNote = findContains(col, "LƯU Ý");

        Set<String> seen = new LinkedHashSet<>();
        String scene = null;
        for (int r = header + 1; r <= s.getLastRowNum(); r++) {
            Row row = s.getRow(r);
            if (row == null) continue;
            String sceneCell = text(row, cScene, fmt, eval);
            if (!sceneCell.isEmpty()) scene = sceneCell.lines().findFirst().orElse(sceneCell).trim();
            String code = text(row, cCode, fmt, eval).trim();
            if (code.isEmpty()) continue;
            String prompt = text(row, cPrompt, fmt, eval).trim();
            List<String> w = new ArrayList<>();
            if (!ScriptImportService.CLIP_CODE.matcher(code).matches()) {
                warnings.add("Dòng " + (r + 1) + ": mã clip không hợp lệ \"" + code + "\" – bỏ qua");
                continue;
            }
            if (!seen.add(code)) {
                warnings.add("Dòng " + (r + 1) + ": trùng mã clip " + code + " – bỏ qua dòng sau");
                continue;
            }
            if (prompt.isEmpty()) {
                warnings.add(code + ": prompt trống – bỏ qua");
                continue;
            }

            // Thứ tự ảnh: cột ẢNH THAM CHIẾU, nếu trống thì lấy dòng REFERENCE ORDER trong prompt
            List<String> refsCol = new ArrayList<>();
            Matcher m = ScriptImportService.REF_LINE.matcher(text(row, cRefs, fmt, eval));
            while (m.find()) refsCol.add(m.group(2));
            List<String> refsPrompt = new ArrayList<>();
            Matcher om = ScriptImportService.REF_ORDER.matcher(prompt);
            if (om.find()) {
                Matcher im = ScriptImportService.REF_ORDER_ITEM.matcher(om.group(1));
                while (im.find()) refsPrompt.add(im.group(2));
            }
            List<String> refs = !refsCol.isEmpty() ? refsCol : refsPrompt;
            if (!refsCol.isEmpty() && !refsPrompt.isEmpty() && !refsCol.equals(refsPrompt)) {
                w.add("Thứ tự ảnh ở cột ẢNH THAM CHIẾU khác dòng REFERENCE ORDER trong prompt – dùng theo cột");
            }
            if (refs.isEmpty()) w.add("Clip không có ảnh tham chiếu");

            // Thời lượng: cột DÀI, nếu trống thì đọc DURATION trong prompt
            int duration = 0;
            String d = text(row, cDur, fmt, eval).replace(',', '.').trim();
            Matcher dm = ScriptImportService.PROMPT_DURATION.matcher(prompt);
            try {
                if (!d.isEmpty()) duration = (int) Math.round(Double.parseDouble(d));
            } catch (NumberFormatException ignored) {
                w.add("Cột DÀI không phải số: " + d);
            }
            if (dm.find()) {
                int pd = (int) Math.round(Double.parseDouble(dm.group(1)));
                if (duration == 0) duration = pd;
                else if (pd != duration) w.add("Cột DÀI = " + duration + "s nhưng prompt ghi DURATION " + pd + "s");
            }
            if (duration == 0) duration = 15;
            if (duration < 4) {
                w.add("Thời lượng " + duration + "s < 4s tối thiểu của Seedance – tăng lên 4s");
                duration = 4;
            }

            // Nghi lỗi thay chữ: mã nhân vật trần mà clip không có ảnh nhân vật đó (vd "the CHAR_STR" thay cho "street")
            Set<String> bare = new LinkedHashSet<>();
            Matcher bm = ScriptImportService.BARE_CHAR.matcher(prompt);
            while (bm.find()) {
                String b = bm.group();
                if (refs.stream().noneMatch(x -> x.equals(b) || x.startsWith(b + "_"))) bare.add(b);
            }
            // Nhân vật chỉ có giọng (qua điện thoại / bộ đàm, ngoài hình): "CHAR_ELI's voice …", "the voice of CHAR_ELI" → không cần ảnh
            bare.removeIf(b -> onlyVoice(prompt, b));
            for (String b : bare) {
                w.add("Prompt nhắc " + b + " nhưng clip không có ảnh của nhân vật này – kiểm tra có phải lỗi thay chữ "
                        + "(vd. \"street\" → CHAR_STR, \"police\" → CHAR_POL) không");
            }

            out.add(new ScriptImportService.ParsedClip(code, scene, text(row, cTime, fmt, eval).trim(), duration, refs, prompt,
                    blankToNull(text(row, cVi, fmt, eval)), blankToNull(text(row, cDialog, fmt, eval)),
                    blankToNull(text(row, cNote, fmt, eval)), w));
        }
    }
    void readCharacters(Sheet s, DataFormatter fmt, FormulaEvaluator eval, List<ScriptImportService.ParsedRef> out) {
        int header = findHeader(s, fmt, eval, "MÃ TRANG PHỤC");
        if (header < 0) {
            readCodeList(s, fmt, eval, out);
            return;
        }
        Map<String, Integer> col = headers(s.getRow(header), fmt, eval);
        Integer cChar = findContains(col, "MÃ NHÂN VẬT"), cOutfit = findContains(col, "MÃ TRANG PHỤC");
        Integer cLook = findContains(col, "NGOẠI HÌNH"), cDress = findContains(col, "BỘ TRANG PHỤC"), cRole = findContains(col, "VAI TRÒ");
        Integer cPrompt = findContains(col, "PROMPT");
        String charName = null, look = null, role = null;
        for (int r = header + 1; r <= s.getLastRowNum(); r++) {
            Row row = s.getRow(r);
            if (row == null) continue;
            String c = text(row, cChar, fmt, eval).trim();
            if (!c.isEmpty()) {
                charName = c;
                look = text(row, cLook, fmt, eval).trim();
                role = text(row, cRole, fmt, eval).trim();
            }
            String code = text(row, cOutfit, fmt, eval).trim();
            if (code.isEmpty() || !ScriptImportService.CODE.matcher(code).matches()) continue;
            String dress = text(row, cDress, fmt, eval).trim();
            String desc = String.join(" · ", List.of(role == null ? "" : role, look == null ? "" : look, dress).stream()
                    .filter(x -> !x.isBlank()).toList());
            String prefix = code.replaceFirst("^(CHAR_[A-Za-z0-9]+)_.*$", "$1");
            String display = prefix;
            if (charName != null) {
                Matcher q = ScriptImportService.QUOTED.matcher(charName);
                display = q.find() ? q.group(1).trim() : charName;
            }
            out.add(new ScriptImportService.ParsedRef(code, (charName == null ? "" : charName + " – ") + dress, desc, prefix, display,
                    role, look, dress, blankToNull(text(row, cPrompt, fmt, eval))));
        }
    }
    void readCodeList(Sheet s, DataFormatter fmt, FormulaEvaluator eval, List<ScriptImportService.ParsedRef> out) {
        int header = findHeader(s, fmt, eval, "MÃ");
        if (header < 0) return;
        Map<String, Integer> col = headers(s.getRow(header), fmt, eval);
        Integer cCode = find(col, "MÃ"), cName = findContains(col, "TÊN"), cDesc = findContains(col, "MÔ TẢ");
        Integer cPrompt = findContains(col, "PROMPT");
        for (int r = header + 1; r <= s.getLastRowNum(); r++) {
            Row row = s.getRow(r);
            if (row == null) continue;
            String code = text(row, cCode, fmt, eval).trim();
            if (code.isEmpty() || !ScriptImportService.CODE.matcher(code).matches()) continue;
            out.add(new ScriptImportService.ParsedRef(code, blankToNull(text(row, cName, fmt, eval)), blankToNull(text(row, cDesc, fmt, eval)),
                    blankToNull(text(row, cPrompt, fmt, eval))));
        }
    }
    void readSegments(Sheet s, DataFormatter fmt, FormulaEvaluator eval, List<ScriptImportService.ParsedClip> out, List<ScriptImportService.ParsedRef> refsOut,
                              List<String> warnings) {
        int header = headerWith(s, fmt, eval, ScriptExcelReaders::isSegmentHeader);
        Map<String, Integer> col = headers(s.getRow(header), fmt, eval);
        // Mã clip: cột "Segment ID" / "Clip ID" (EP01-S1-A, bộ hero-name) nếu có, không thì "STT segment" (1 → 001)
        Integer cCode = clipIdColumn(col) != null ? clipIdColumn(col) : findContains(col, "STT");
        Integer cPrompt = findContains(col, "PROMPT"), cRefs = findContains(col, "REFERENCE IDS", "ID REFERENCE");
        Integer cDur = findContains(col, "THỜI LƯỢNG", "DURATION"), cVi = findContains(col, "TÓM TẮT"), cNote = findContains(col, "CHÚ THÍCH");
        if (cCode == null || cPrompt == null) {
            throw new IllegalArgumentException("Sheet " + s.getSheetName() + " cần cột STT segment và Nội dung prompt");
        }
        Set<String> seen = new LinkedHashSet<>();
        Map<String, String> bindings = new LinkedHashMap<>();
        Map<String, String> notes = new LinkedHashMap<>();
        for (int r = header + 1; r <= s.getLastRowNum(); r++) {
            Row row = s.getRow(r);
            if (row == null) continue;
            String code = segmentCode(text(row, cCode, fmt, eval));
            if (code.isEmpty()) continue;
            String prompt = ScriptImportService.LEADING_NUM.matcher(text(row, cPrompt, fmt, eval).trim()).replaceFirst("");
            if (!ScriptImportService.CLIP_CODE.matcher(code).matches()) {
                warnings.add("Dòng " + (r + 1) + ": STT segment không hợp lệ \"" + code + "\" – bỏ qua");
                continue;
            }
            if (!seen.add(code)) {
                warnings.add("Dòng " + (r + 1) + ": trùng segment " + code + " – bỏ qua dòng sau");
                continue;
            }
            if (prompt.isEmpty()) {
                warnings.add(code + ": prompt trống – bỏ qua");
                continue;
            }
            List<String> w = new ArrayList<>();
            List<String> refs = new ArrayList<>();
            for (String x : text(row, cRefs, fmt, eval).split("[;,/\\n]+")) {
                // "CHAR-X", "@CHAR-X" hoặc "@Image 1 = CHAR-X" (thứ tự upload → @ImageN; ngăn bằng ; , / hoặc xuống dòng): lấy mã sau dấu =
                String c = x.trim();
                if (c.contains("=")) c = c.substring(c.lastIndexOf('=') + 1).trim();
                c = c.replaceFirst("^@", "").trim();
                if (c.isEmpty()) continue;
                if (!ScriptImportService.CODE.matcher(c).matches()) w.add("Mã tham chiếu không hợp lệ: " + c);
                else if (!refs.contains(c)) refs.add(c);
            }
            if (refs.isEmpty()) w.add("Clip không có ảnh tham chiếu");

            int duration = 0;
            String d = text(row, cDur, fmt, eval).replace(',', '.').trim();
            try {
                if (!d.isEmpty()) duration = (int) Math.round(Double.parseDouble(d));
            } catch (NumberFormatException ignored) {
                w.add("Cột Thời lượng không phải số: " + d);
            }
            Matcher dm = ScriptImportService.REQUESTED_DURATION.matcher(prompt);
            if (dm.find()) {
                int pd = (int) Math.round(Double.parseDouble(dm.group(1)));
                if (duration == 0) duration = pd;
                else if (pd != duration) w.add("Cột Thời lượng = " + duration + "s nhưng prompt ghi " + pd + "s");
            }
            if (duration == 0) duration = 15;
            if (duration < 4) {
                w.add("Thời lượng " + duration + "s < 4s tối thiểu của Seedance – tăng lên 4s");
                duration = 4;
            }

            Matcher bm = ScriptImportService.BINDING.matcher(prompt);
            while (bm.find()) bindings.putIfAbsent(bm.group(1), bm.group(2).trim());
            Matcher am = ScriptImportService.ANNOTATION.matcher(text(row, cNote, fmt, eval));
            while (am.find()) notes.putIfAbsent(am.group(1), am.group(2));

            out.add(new ScriptImportService.ParsedClip(code, sceneOf(code), null, duration, refs, prompt, blankToNull(text(row, cVi, fmt, eval)), null, null, w));
        }
        // Tên mã: lấy từ chú thích ID (nhân vật) hoặc dòng REFERENCE BINDING trong prompt (bối cảnh / đạo cụ)
        Set<String> codes = new LinkedHashSet<>(notes.keySet());
        codes.addAll(bindings.keySet());
        for (String code : codes) {
            if (!ScriptImportService.CODE.matcher(code).matches()) continue;
            String note = notes.get(code);
            refsOut.add(new ScriptImportService.ParsedRef(code, note != null ? annotationName(note) : bindings.get(code), note, null));
        }
    }
    void readReferencePrompts(Sheet s, DataFormatter fmt, FormulaEvaluator eval, List<ScriptImportService.ParsedRef> out, Map<String, List<String>> inputsOf) {
        int header = headerWith(s, fmt, eval, h -> h.containsKey("REFERENCE ID"));
        Map<String, Integer> col = headers(s.getRow(header), fmt, eval);
        Integer cCode = find(col, "REFERENCE ID"), cPrompt = findContains(col, "PROMPT"), cNote = findContains(col, "CHÚ THÍCH");
        Integer cInputs = find(col, "ID REFERENCE"); // PAM Seedance: ảnh đầu vào theo thứ tự (ảnh 1 trước), "; " ngăn cách
        List<ScriptImportService.ParsedRef> read = new ArrayList<>();
        for (int r = header + 1; r <= s.getLastRowNum(); r++) {
            Row row = s.getRow(r);
            if (row == null) continue;
            String code = text(row, cCode, fmt, eval).trim();
            if (code.isEmpty() || !ScriptImportService.CODE.matcher(code).matches()) continue;
            String prompt = ScriptImportService.LEADING_NUM.matcher(text(row, cPrompt, fmt, eval).trim()).replaceFirst("");
            String note = null;
            Matcher am = ScriptImportService.ANNOTATION.matcher(text(row, cNote, fmt, eval));
            while (am.find()) if (am.group(1).equals(code)) note = am.group(2);
            read.add(new ScriptImportService.ParsedRef(code, note == null ? null : annotationName(note), note, blankToNull(prompt)));
            if (cInputs != null) {
                List<String> in = new ArrayList<>();
                for (String x : text(row, cInputs, fmt, eval).split("[;,\\n]")) if (ScriptImportService.CODE.matcher(x.trim()).matches()) in.add(x.trim());
                inputsOf.put(code, in);
            }
        }
        out.addAll(0, read); // đứng trước mã chỉ có tên (từ all-video-prompts) để giữ prompt và thứ tự này
    }
    void readVoice(Sheet s, DataFormatter fmt, FormulaEvaluator eval, Map<String, String> out) {
        int header = headerWith(s, fmt, eval, h -> h.containsKey("ID SEGMENT"));
        Map<String, Integer> col = headers(s.getRow(header), fmt, eval);
        Integer cId = find(col, "ID SEGMENT"), cText = null;
        for (Map.Entry<String, Integer> e : col.entrySet()) if (cText == null && e.getKey().contains("THOẠI")) cText = e.getValue();
        for (int r = header + 1; r <= s.getLastRowNum(); r++) {
            Row row = s.getRow(r);
            if (row == null) continue;
            String id = text(row, cId, fmt, eval).trim();
            String line = text(row, cText, fmt, eval).trim();
            if (id.isEmpty() || line.isEmpty()) continue;
            Matcher m = ScriptImportService.TRAILING_NUM.matcher(id);
            String code = m.find() ? segmentCode(m.group(1)) : id;
            out.merge(code, line, (a, b) -> a + " / " + b);
        }
    }
    /** Mọi lần prompt nhắc mã nhân vật này đều là giọng nói (CHAR_X's voice / voice of CHAR_X), không phải người trên hình. */
    static boolean onlyVoice(String prompt, String code) {
        String q = Pattern.quote(code);
        int all = 0, voice = 0;
        Matcher m = Pattern.compile("\\b" + q + "\\b(?!_)").matcher(prompt);
        while (m.find()) all++;
        // + "An off-screen voice (CHAR_WAL) says:" (kịch bản S12_10, 18/12/2026)
        Matcher v = Pattern.compile("(?i)\\b" + q + "(?:'s|’s)\\s+(?:\\w+\\s+){0,2}voice\\b|\\bvoice\\s+of\\s+" + q + "\\b"
                + "|\\bvoice\\s*\\(\\s*" + q + "\\s*\\)").matcher(prompt);
        while (v.find()) voice++;
        return all > 0 && voice >= all;
    }
    /** Segment ID "EP01-S1-A" → tên cảnh "Tập 1 · Cảnh 1" (các đoạn A, B… cùng cảnh gom chung); mã khác → null. */
    static String sceneOf(String code) {
        Matcher m = ScriptImportService.EPISODE_SCENE.matcher(code == null ? "" : code.trim());
        return m.matches() ? "Tập " + m.group(1) + " · Cảnh " + m.group(2) : null;
    }
    /** STT segment "1" / "1.0" → mã clip "001" (sắp xếp đúng, làm lại theo "001-005" được). */
    static String segmentCode(String raw) {
        String t = raw == null ? "" : raw.trim().replaceFirst("\\.0+$", "");
        return t.matches("\\d{1,3}") ? String.format("%03d", Integer.parseInt(t)) : t;
    }
    /** "Bitsy Hollister · trang phục: society cocktail dress · màu: …" → "Bitsy Hollister – society cocktail dress". */
    static String annotationName(String note) {
        String[] parts = note.split("\\s*·\\s*");
        String name = parts[0].trim();
        for (String p : parts) {
            if (p.toLowerCase(Locale.ROOT).startsWith("trang phục:")) name += " – " + p.substring(p.indexOf(':') + 1).trim();
        }
        return name;
    }
    /** Dòng tiêu đề (trong 30 dòng đầu) thoả điều kiện trên tập tên cột viết hoa; -1 nếu không có. */
    static int headerWith(Sheet s, DataFormatter fmt, FormulaEvaluator eval,
                                  java.util.function.Predicate<Map<String, Integer>> test) {
        for (int r = s.getFirstRowNum(); r <= Math.min(s.getLastRowNum(), 30); r++) {
            Row row = s.getRow(r);
            if (row != null && r >= 0 && test.test(headers(row, fmt, eval))) return r;
        }
        return -1;
    }
    static int findHeader(Sheet s, DataFormatter fmt, FormulaEvaluator eval, String name) {
        for (int r = s.getFirstRowNum(); r <= Math.min(s.getLastRowNum(), 30); r++) {
            Row row = s.getRow(r);
            if (row == null) continue;
            for (Cell c : row) {
                String h = upper(fmt.formatCellValue(c, eval)).trim();
                if (h.equals(name) || h.startsWith(name + " ")) return r;
            }
        }
        return -1;
    }
    static Map<String, Integer> headers(Row row, DataFormatter fmt, FormulaEvaluator eval) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (Cell c : row) {
            String h = upper(fmt.formatCellValue(c, eval)).trim();
            if (!h.isEmpty()) m.putIfAbsent(h, c.getColumnIndex());
        }
        return m;
    }
    /**
     * Sheet danh sách cảnh: bộ "KET QUA" (STT segment | Reference IDs) hoặc bộ hero-name (sheet "seedance":
     * STT | Segment ID | Thời lượng | ID reference | Prompt Seedance). Cột mã có thể tên "Clip ID" (IDEA 40, 10/12/2026).
     */
    static boolean isSegmentHeader(Map<String, Integer> h) {
        return h.containsKey("REFERENCE IDS") || h.containsKey("STT SEGMENT")
                || (clipIdColumn(h) != null && h.keySet().stream().anyMatch(k -> k.contains("ID REFERENCE") || k.contains("REFERENCE ID")));
    }
    /** Cột mã clip của bộ hero-name: "Segment ID" hoặc "Clip ID" (cùng nghĩa); null nếu không có. */
    static Integer clipIdColumn(Map<String, Integer> h) {
        Integer c = h.get("SEGMENT ID");
        return c != null ? c : h.get("CLIP ID");
    }
    static Integer find(Map<String, Integer> col, String exact) {
        return col.get(exact);
    }
    static Integer findContains(Map<String, Integer> col, String... names) {
        for (String n : names) {
            for (Map.Entry<String, Integer> e : col.entrySet()) if (e.getKey().contains(n)) return e.getValue();
        }
        return null;
    }
    static String text(Row row, Integer col, DataFormatter fmt, FormulaEvaluator eval) {
        if (col == null) return "";
        Cell c = row.getCell(col);
        return c == null ? "" : fmt.formatCellValue(c, eval).replace("\r\n", "\n");
    }
    static String upper(String s) {
        return s == null ? "" : s.toUpperCase(Locale.forLanguageTag("vi"));
    }
    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
