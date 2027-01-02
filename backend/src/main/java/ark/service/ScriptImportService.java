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
 * Đọc file Excel kịch bản Seedance (định dạng "KICH BAN SEEDANCE …xlsx"):
 * <ul>
 * <li>sheet "KỊCH BẢN": mỗi dòng có cột MÃ là một clip (prompt tiếng Anh, thứ tự ảnh tham chiếu, thời lượng…);</li>
 * <li>sheet "NHÂN VẬT" / "BỐI CẢNH" / "ĐẠO CỤ": danh sách mã ảnh tham chiếu (CHAR_…, LOC_…, PROP_…).</li>
 * </ul>
 * Cột được nhận theo tên tiêu đề, không theo vị trí. Nhập lại cùng file vào dự án cũ thì cập nhật theo mã clip:
 * clip có prompt / tham chiếu thay đổi được đưa về PENDING, ảnh đã gán cho mã tham chiếu được giữ nguyên.
 */
@Service
@RequiredArgsConstructor
public class ScriptImportService {
    static final Pattern REF_LINE = Pattern.compile("Ảnh\\s*(\\d+)\\s*=\\s*(?:bối cảnh\\s+|đạo cụ\\s+|nhân vật\\s+)?([A-Za-z0-9_]+)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    static final Pattern REF_ORDER = Pattern.compile("REFERENCE ORDER:([^\\n]*)");
    static final Pattern REF_ORDER_ITEM = Pattern.compile("Image\\s*(\\d+)\\s*:\\s*([A-Za-z0-9_]+)");
    static final Pattern PROMPT_DURATION = Pattern.compile("DURATION:\\s*(\\d+(?:\\.\\d+)?)\\s*SECONDS");
    /** Mã nhân vật trần (không có hậu tố trang phục) xuất hiện trong prompt, vd "CHAR_STR". */
    static final Pattern BARE_CHAR = Pattern.compile("\\bCHAR_[A-Z]{2,}\\b(?!_)");
    /** Mã ảnh; dấu chấm cho bước của PAM Seedance (LOC-X.space, LOC-X.primary, LOC-X.cam-1a2b3c), 18/12/2026. */
    static final Pattern CODE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_@.-]{0,99}$");
    /** Mã clip: như mã tham chiếu, thêm dấu + cho clip ghép 2 đoạn ("EP07-S1-B+EP07-S2-A"; IDEA 40, 10/12/2026: 11/148 clip bị bỏ). */
    static final Pattern CLIP_CODE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_@+-]{0,99}$");
    /** Mã nhân vật dạng gạch ngang có số bộ trang phục: CHAR-DANIEL-2 → nhân vật CHAR-DANIEL, bộ 2. */
    private static final Pattern HYPHEN_CHAR = Pattern.compile("^(CHAR-[A-Za-z0-9-]+?)-(\\d+)$");
    /** "1. GENERATION GOAL …" → bỏ số thứ tự đầu prompt. */
    static final Pattern LEADING_NUM = Pattern.compile("^\\s*\\d+\\.\\s+");
    static final Pattern REQUESTED_DURATION = Pattern.compile("Requested duration:\\s*(\\d+(?:\\.\\d+)?)\\s*seconds",
            Pattern.CASE_INSENSITIVE);
    /** "@LOC-8 = the Crown Room ballroom." trong mục REFERENCE BINDING của prompt video. */
    static final Pattern BINDING = Pattern.compile("@([A-Za-z]+-[A-Za-z0-9-]+)\\s*=\\s*([^.\\n]{1,200})\\.");
    /** Dòng chú thích "CHAR-BITSY-1 = Bitsy Hollister · trang phục: … · màu: …". */
    static final Pattern ANNOTATION = Pattern.compile("^\\s*([A-Za-z0-9][A-Za-z0-9_-]*)\\s*=\\s*(.+?)\\s*$", Pattern.MULTILINE);
    static final Pattern TRAILING_NUM = Pattern.compile("(\\d+)\\s*$");
    private static final String VOICE_TAG = "Thoại tạo ngoài (lồng tiếng sau): ";

    private final ScriptProjectRepository projects;
    private final ScriptClipRepository clips;
    private final ScriptReferenceRepository references;
    private final ScriptService scriptService;

    // các phần tách riêng (25/12/2026)
    private final ScriptExcelReaders readers = new ScriptExcelReaders(this);

    /** prefix/display/role/look/outfit chỉ có ở nhân vật; sheetPrompt = cột "PROMPT ẢNH" nếu sheet có. */
    record ParsedRef(String code, String name, String description, String prefix, String display,
                             String role, String look, String outfit, String sheetPrompt) {
        ParsedRef(String code, String name, String description, String sheetPrompt) {
            this(code, name, description, null, null, null, null, null, sheetPrompt);
        }
    }

    static final Pattern QUOTED = Pattern.compile("[“\"]([^”\"]+)[”\"]");

    record ParsedClip(String code, String scene, String timecode, int duration, List<String> refs,
                              String prompt, String promptVi, String dialogue, String note, List<String> warnings) {}

    /** Một file Excel tải lên. */
    public record Source(InputStream in, String fileName) {}

    /** Loại nội dung trong một file Excel (một file kịch bản kiểu cũ có cả cảnh lẫn mã ảnh). */
    public enum FileKind { SCENES, REFERENCES, VOICE }

    /** Đọc tiêu đề các sheet để biết file chứa gì (không nhập gì). Rỗng = không nhận ra. */
    public static java.util.EnumSet<FileKind> classify(InputStream in) throws IOException {
        java.util.EnumSet<FileKind> kinds = java.util.EnumSet.noneOf(FileKind.class);
        try (Workbook wb = WorkbookFactory.create(in)) {
            FormulaEvaluator eval = wb.getCreationHelper().createFormulaEvaluator();
            DataFormatter fmt = new DataFormatter();
            for (Sheet s : wb) {
                if (ScriptExcelReaders.headerWith(s, fmt, eval, ScriptExcelReaders::isSegmentHeader) >= 0) {
                    kinds.add(FileKind.SCENES);
                    continue;
                }
                if (ScriptExcelReaders.headerWith(s, fmt, eval, h -> h.containsKey("REFERENCE ID")) >= 0) {
                    kinds.add(FileKind.REFERENCES);
                    continue;
                }
                if (ScriptExcelReaders.headerWith(s, fmt, eval, h -> h.containsKey("ID SEGMENT")
                        && h.keySet().stream().anyMatch(k -> k.contains("THOẠI"))) >= 0) {
                    kinds.add(FileKind.VOICE);
                    continue;
                }
                String n = ScriptExcelReaders.upper(s.getSheetName());
                if (n.contains("KỊCH BẢN") || n.contains("KICH BAN") || n.contains("SCRIPT")) kinds.add(FileKind.SCENES);
                else if (n.contains("NHÂN VẬT") || n.contains("NHAN VAT") || n.contains("CHARACTER") || n.contains("BỐI CẢNH")
                        || n.contains("BOI CANH") || n.contains("ĐẠO CỤ") || n.contains("DAO CU")) kinds.add(FileKind.REFERENCES);
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Không đọc được file Excel: " + e.getMessage(), e);
        }
        return kinds;
    }

    @Transactional
    public ScriptImportResult importExcel(InputStream in, String fileName, Long projectId, String name) throws IOException {
        return importFiles(List.of(new Source(in, fileName)), projectId, name);
    }

    /**
     * Nhập một hoặc nhiều file Excel cùng lúc. Ngoài định dạng kịch bản cũ, nhận bộ file "KET QUA" của tool viết kịch bản:
     * <ul>
     * <li>{@code all-video-prompts.xlsx}: STT segment | Nội dung prompt | Reference IDs | Thời lượng | Tóm tắt (tiếng Việt) | Chú thích ID;</li>
     * <li>{@code reference-prompts.xlsx}: STT | Reference ID | Prompt tạo reference | Chú thích ID – prompt tạo ảnh cho từng mã;</li>
     * <li>{@code voice-overlay.xlsx}: ID segment (E01-29) | Nội dung thoại tạo ngoài – ghi vào ghi chú của clip.</li>
     * </ul>
     * File không nhận ra định dạng được bỏ qua kèm cảnh báo.
     */
    @Transactional
    public ScriptImportResult importFiles(List<Source> sources, Long projectId, String name) throws IOException {
        return importFiles(sources, projectId, name, null);
    }

    /**
     * Như trên, kèm {@code references.json} (bộ hero-name, nằm trong thư mục ảnh tham chiếu): lấy tên + mô tả cho từng mã
     * mà clip dùng (kể cả mã biến thể CHAR-X@look / LOC-X@state) để hiển thị và làm prompt tạo lại ảnh bằng AI.
     */
    @Transactional
    public ScriptImportResult importFiles(List<Source> sources, Long projectId, String name, java.nio.file.Path referencesJson)
            throws IOException {
        List<ParsedRef> refs = new ArrayList<>();
        List<ParsedClip> parsed = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Map<String, String> voice = new LinkedHashMap<>();
        Map<String, List<String>> inputsOf = new LinkedHashMap<>(); // cột "ID reference" của reference-prompts.xlsx
        String fileName = null;
        boolean oldScriptMissing = false;

        for (Source src : sources) {
            boolean used = false;
            int clipsBefore = parsed.size();
            try (Workbook wb = WorkbookFactory.create(src.in())) {
                FormulaEvaluator eval = wb.getCreationHelper().createFormulaEvaluator();
                DataFormatter fmt = new DataFormatter();
                Sheet script = null;
                boolean oldFormat = false;
                for (Sheet s : wb) {
                    // Bộ file "KET QUA": nhận theo tiêu đề cột
                    if (ScriptExcelReaders.headerWith(s, fmt, eval, ScriptExcelReaders::isSegmentHeader) >= 0) {
                        readers.readSegments(s, fmt, eval, parsed, refs, warnings);
                        used = true;
                        continue;
                    }
                    if (ScriptExcelReaders.headerWith(s, fmt, eval, h -> h.containsKey("REFERENCE ID")) >= 0) {
                        readers.readReferencePrompts(s, fmt, eval, refs, inputsOf);
                        used = true;
                        continue;
                    }
                    if (ScriptExcelReaders.headerWith(s, fmt, eval, h -> h.containsKey("ID SEGMENT")
                            && h.keySet().stream().anyMatch(k -> k.contains("THOẠI"))) >= 0) {
                        readers.readVoice(s, fmt, eval, voice);
                        used = true;
                        continue;
                    }
                    String n = ScriptExcelReaders.upper(s.getSheetName());
                    if (n.contains("KỊCH BẢN") || n.contains("KICH BAN") || n.contains("SCRIPT")) {
                        script = s;
                        oldFormat = true;
                    } else if (n.contains("NHÂN VẬT") || n.contains("NHAN VAT") || n.contains("CHARACTER")) {
                        readers.readCharacters(s, fmt, eval, refs);
                        oldFormat = true;
                    } else if (n.contains("BỐI CẢNH") || n.contains("BOI CANH") || n.contains("ĐẠO CỤ") || n.contains("DAO CU")
                            || n.contains("LOCATION") || n.contains("PROP")) {
                        readers.readCodeList(s, fmt, eval, refs);
                        oldFormat = true;
                    }
                }
                if (script != null) {
                    readers.readClips(script, fmt, eval, parsed, warnings);
                    used = true;
                } else if (oldFormat) {
                    oldScriptMissing = true;
                    used = true;
                }
            } catch (IllegalArgumentException | IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalArgumentException("Không đọc được file Excel " + src.fileName() + ": " + e.getMessage(), e);
            }
            if (!used) warnings.add(src.fileName() + ": không nhận ra định dạng – bỏ qua");
            if (fileName == null && parsed.size() > clipsBefore) fileName = src.fileName();
        }
        if (parsed.isEmpty()) {
            if (oldScriptMissing) throw new IllegalArgumentException("Không thấy sheet KỊCH BẢN trong file đã chọn");
            if (refs.isEmpty() && voice.isEmpty()) {
                throw new IllegalArgumentException("Không có clip nào: cần sheet KỊCH BẢN (có cột MÃ) hoặc file all-video-prompts.xlsx");
            }
            if (projectId == null) {
                throw new IllegalArgumentException("File chỉ có prompt ảnh tham chiếu / thoại – chọn kèm all-video-prompts.xlsx, "
                        + "hoặc dùng “Nhập lại vào dự án này”");
            }
        }
        if (fileName == null) fileName = sources.isEmpty() ? "kich-ban.xlsx" : sources.get(0).fileName();

        // Mã tham chiếu: định nghĩa trong sheet nhân vật / bối cảnh / đạo cụ + mọi mã được clip dùng
        Map<String, ParsedRef> refMap = new LinkedHashMap<>();
        for (ParsedRef r : refs) {
            ParsedRef old = refMap.get(r.code());
            if (old == null) refMap.put(r.code(), r);
            else if ((old.name() == null && r.name() != null) || (old.description() == null && r.description() != null)) {
                // cùng mã ở nhiều file (vd reference-prompts.xlsx có prompt, all-video-prompts.xlsx có tên): ghép lại
                refMap.put(r.code(), new ParsedRef(old.code(), old.name() != null ? old.name() : r.name(),
                        old.description() != null ? old.description() : r.description(), old.prefix(), old.display(),
                        old.role(), old.look(), old.outfit(), old.sheetPrompt() != null ? old.sheetPrompt() : r.sheetPrompt()));
            }
        }
        for (ParsedClip c : parsed) {
            for (String code : c.refs()) {
                if (!refMap.containsKey(code)) {
                    refMap.put(code, new ParsedRef(code, null, null, null));
                    if (!refs.isEmpty()) c.warnings().add("Mã " + code + " không có trong sheet nhân vật / bối cảnh / đạo cụ");
                }
            }
        }
        if (referencesJson != null && java.nio.file.Files.isRegularFile(referencesJson)) {
            Map<String, String[]> info;
            try {
                info = ReferencesJson.read(java.nio.file.Files.readString(referencesJson, java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception e) {
                info = Map.of();
                warnings.add(referencesJson.getFileName() + ": không đọc được (" + e.getMessage() + ") – bỏ qua tên / mô tả mã");
            }
            for (Map.Entry<String, ParsedRef> en : refMap.entrySet()) {
                String[] nd = info.get(en.getKey());
                ParsedRef old = en.getValue();
                if (nd == null || (old.name() != null && old.description() != null)) continue;
                en.setValue(new ParsedRef(old.code(), old.name() != null ? old.name() : nd[0],
                        old.description() != null ? old.description() : nd[1], old.prefix(), old.display(),
                        old.role(), old.look(), old.outfit(), old.sheetPrompt()));
            }
        }

        ScriptProject project = projectId != null ? projects.findById(projectId)
                .orElseThrow(() -> new java.util.NoSuchElementException("Không có dự án " + projectId)) : newProject(name, fileName);
        if (projectId == null) {
            int longest = parsed.stream().mapToInt(ParsedClip::duration).max().orElse(0);
            project.setModel(defaultModel(longest));
        }
        if (project.getStatus() == ScriptProject.Status.RUNNING) {
            throw new IllegalStateException("Dự án đang chạy – bấm Tạm dừng trước khi nhập lại");
        }
        if (!parsed.isEmpty()) project.setSourceFile(cut(fileName, 300));
        project = projects.save(project);
        // Giới hạn số ảnh / thời lượng của model không lưu thành cảnh báo: màn hình tính theo model đang chọn

        // Tên nhân vật để thay mã trong mô tả, và ảnh gốc (bộ đầu) của mỗi nhân vật để giữ khuôn mặt
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, String> baseOf = new LinkedHashMap<>();
        for (ParsedRef r : refMap.values()) {
            if (r.prefix() == null) continue;
            if (r.display() != null) names.putIfAbsent(r.prefix(), r.display());
            baseOf.putIfAbsent(r.prefix(), r.code());
        }
        // Mã dạng CHAR-DANIEL-2: bộ gốc là CHAR-DANIEL-1 (số nhỏ nhất của nhân vật), dù thứ tự xuất hiện thế nào
        Map<String, Integer> lowest = new LinkedHashMap<>();
        for (String code : refMap.keySet()) {
            Matcher hm = HYPHEN_CHAR.matcher(code);
            if (!hm.matches()) continue;
            int n = Integer.parseInt(hm.group(2));
            if (n < lowest.getOrDefault(hm.group(1), Integer.MAX_VALUE)) {
                lowest.put(hm.group(1), n);
                baseOf.put(hm.group(1), code);
            }
        }

        // Upsert mã tham chiếu (giữ ảnh đã gán và prompt người dùng đã sửa)
        for (ParsedRef r : refMap.values()) {
            ScriptReference e = references.findByProjectIdAndCode(project.getId(), r.code()).orElseGet(ScriptReference::new);
            e.setProjectId(project.getId());
            e.setCode(r.code());
            e.setKind(ScriptReference.kindOf(r.code()));
            if (r.name() != null || e.getName() == null) e.setName(cut(r.name(), 300));
            if (r.description() != null || e.getDescription() == null) e.setDescription(cut(r.description(), 2000));
            Matcher hm = HYPHEN_CHAR.matcher(r.code());
            String prefix = r.prefix() != null ? r.prefix() : hm.matches() ? hm.group(1) : null;
            String base = prefix == null ? null : baseOf.get(prefix);
            // Nhân vật biến thể CHAR-SAMUEL@hat: ảnh gốc khuôn mặt là CHAR-SAMUEL (nếu dự án có mã đó)
            int at = r.code().indexOf('@');
            if (base == null && at > 0 && ScriptReference.kindOf(r.code()) == ScriptReference.Kind.CHARACTER
                    && refMap.containsKey(r.code().substring(0, at))) {
                base = r.code().substring(0, at);
            }
            // Bối cảnh "ban ngày" tạo bằng cách SỬA CHÍNH ẢNH LOC_…_NIGHT: ảnh gốc là bối cảnh đó (giữ nguyên căn phòng)
            String editOf = editedFrom(r.description());
            if (base == null && editOf != null && !editOf.equals(r.code()) && refMap.containsKey(editOf)
                    && ScriptReference.kindOf(r.code()) == ScriptReference.Kind.LOCATION) {
                base = editOf;
            }
            e.setIdentityCode(base != null && !base.equals(r.code()) ? base : null);
            if (inputsOf.containsKey(r.code())) e.setInputCodes(inputsOf.get(r.code()).isEmpty() ? null : cut(String.join(",", inputsOf.get(r.code())), 2000));
            // Mã chỉ được clip nhắc tới (không mô tả / prompt) thì giữ prompt ảnh đã có, vd từ reference-prompts.xlsx nhập trước
            // (mã CHAR-X-1 / LOC-8 của bộ file KET QUA chỉ lấy prompt ảnh từ reference-prompts.xlsx)
            boolean bare = r.sheetPrompt() == null && r.description() == null && r.look() == null && r.outfit() == null;
            boolean ketQua = r.code().indexOf('-') > 0 && r.code().indexOf('_') < 0;
            boolean keep = r.sheetPrompt() == null && e.getImagePrompt() != null && (bare || ketQua);
            if (!e.isPromptEdited() && !keep) {
                e.setImagePrompt(imagePrompt(r, e.getIdentityCode() != null, names));
            }
            references.save(e);
        }

        carryRenamed(project.getId(), parsed, warnings);
        // Upsert clip theo mã
        int created = 0, updated = 0, unchanged = 0, seq = 0;
        Set<String> seen = new java.util.HashSet<>();
        for (ParsedClip c : parsed) {
            seq++;
            ScriptClip e = clips.findByProjectIdAndCode(project.getId(), c.code()).orElse(null);
            String refCodes = String.join(",", c.refs());
            // Ảnh tham chiếu đã sửa tay trong app: quét lại Excel giữ nguyên danh sách người dùng chọn
            if (e != null && e.isRefsEdited()) refCodes = e.getRefCodes();
            // Clip đang tạo: không đổi prompt / ảnh / thời lượng giữa chừng (video đang tạo theo bản cũ)
            if (e != null && e.getStatus() == ScriptClip.Status.GENERATING) {
                seen.add(c.code());
                if (!Objects.equals(e.getPrompt(), c.prompt()) || !Objects.equals(e.getRefCodes(), refCodes) || e.getDuration() != c.duration()) {
                    warnings.add(c.code() + ": đang tạo video – giữ bản cũ, nhập lại sau khi clip xong để lấy bản mới");
                }
                unchanged++;
                continue;
            }
            // Prompt đã sửa tay trong app: giữ bản sửa tay, nhớ bản Excel khác để người dùng chọn lấy lại
            String prompt = c.prompt();
            if (e != null && e.isPromptEdited()) {
                prompt = e.getPrompt();
                e.setExcelPrompt(Objects.equals(prompt, c.prompt()) ? null : c.prompt());
                if (e.getExcelPrompt() != null) warnings.add(c.code() + ": prompt đã sửa tay trong app – giữ bản sửa tay (Excel có bản khác, xem ở Chi tiết clip)");
            }
            seen.add(c.code());
            // Đã trả tiền mà chưa có video: giữ mã việc, dấu "chưa chắc" và bản đã gửi; bản Excel mới chờ người dùng chọn tạo lại
            boolean other = e != null && (!Objects.equals(e.getPrompt(), prompt) || !Objects.equals(e.getRefCodes(), refCodes) || e.getDuration() != c.duration());
            boolean done = e != null && e.getStatus() == ScriptClip.Status.SUCCEEDED;
            if (e != null && (e.maybeSent() || e.sentAndUnfinished() || done && other)) {
                if (!e.isPromptEdited()) e.setExcelPrompt(Objects.equals(e.getPrompt(), c.prompt()) ? null : c.prompt());
                e.setExcelRefCodes(Objects.equals(e.getRefCodes(), refCodes) ? null : refCodes);
                e.setExcelDuration(e.getDuration() == c.duration() ? null : c.duration());
                e.setSeq(seq);
                e.setRemovedFromSource(null);
                clips.save(e);
                if (other) {
                    warnings.add(c.code() + (done ? ": clip này đã có video" : ": clip này đã gửi (có thể đã tính tiền)") + " nên giữ nguyên bản đã gửi. Muốn dùng bản mới trong Excel thì bấm “Tạo lại”.");
                }
                unchanged++;
                continue;
            }
            boolean back = e != null && e.isRemovedFromSource(); // clip từng bị bỏ khỏi Excel nay có lại
            String warn = cut(String.join("\n", c.warnings()), 4000);
            if (e == null) {
                e = new ScriptClip();
                e.setProjectId(project.getId());
                e.setCode(c.code());
                created++;
            } else if (Objects.equals(e.getPrompt(), prompt) && Objects.equals(e.getRefCodes(), refCodes)
                    && e.getDuration() == c.duration()) {
                unchanged++;
            } else {
                updated++;
                e.setTwinOf(null);
                if (e.getStatus() != ScriptClip.Status.GENERATING) {
                    e.setStatus(ScriptClip.Status.PENDING);
                    e.setAttempt(0);
                    e.setTaskId(null);
                    e.setSendingAt(null);
                    e.setError(null);
                }
            }
            e.setSeq(seq);
            e.setSceneTitle(cut(c.scene(), 300));
            e.setTimecode(cut(c.timecode(), 40));
            e.setDuration(c.duration());
            e.setRefCodes(refCodes);
            e.setPrompt(prompt);
            if (!e.isPromptEdited()) e.setExcelPrompt(null);
            e.setExcelRefCodes(null);
            e.setExcelDuration(null);
            e.setRemovedFromSource(null);
            if (back && e.getStatus() == ScriptClip.Status.CANCELLED) { // bị huỷ vì bỏ khỏi Excel, nay có lại → chạy được
                e.setStatus(ScriptClip.Status.PENDING);
                e.setError(null);
            }
            e.setPromptVi(c.promptVi());
            e.setDialogue(c.dialogue());
            e.setNote(cut(c.note(), 2000));
            e.setWarnings(warn.isEmpty() ? null : warn);
            clips.save(e);
            for (String w : c.warnings()) warnings.add(c.code() + ": " + w);
        }

        // Clip không còn trong Excel: không chạy nữa (giữ video đã có), xếp cuối danh sách để STT không trùng
        if (!parsed.isEmpty()) {
            int removed = 0;
            List<ScriptClip> paidGone = new ArrayList<>();
            for (ScriptClip e : clips.findByProjectIdOrderBySeq(project.getId())) {
                if (seen.contains(e.getCode()) || e.getStatus() == ScriptClip.Status.GENERATING) continue;
                e.setSeq(++seq);
                if (!e.isRemovedFromSource()) {
                    e.setRemovedFromSource(true);
                    e.setRunPriority(0);
                    if (e.paid()) paidGone.add(e);
                    else if (e.getStatus() == ScriptClip.Status.PENDING || e.getStatus() == ScriptClip.Status.FAILED) {
                        e.setStatus(ScriptClip.Status.CANCELLED);
                        e.setError("Đã bỏ khỏi Excel – không chạy nữa (nhập lại file có clip này để chạy)");
                    }
                    removed++;
                }
                clips.save(e);
            }
            if (removed > 0) warnings.add(removed + " clip không còn trong Excel – đánh dấu đã bỏ khỏi Excel, không chạy nữa (video đã có vẫn giữ)"
                    + (paidGone.isEmpty() ? "" : ". Trong đó đã trả tiền (video / mã việc vẫn giữ ở cuối danh sách): " + PayAgain.codes(paidGone)));
        }

        // Thoại tạo ngoài (voice-overlay.xlsx): ghi vào ghi chú clip theo số segment
        for (Map.Entry<String, String> v : voice.entrySet()) {
            ScriptClip e = clips.findByProjectIdAndCode(project.getId(), v.getKey()).orElse(null);
            if (e == null) {
                warnings.add("Thoại tạo ngoài cho segment " + v.getKey() + ": không có clip này trong dự án");
                continue;
            }
            String old = e.getNote() == null ? "" : e.getNote();
            int at = old.indexOf(VOICE_TAG);
            if (at >= 0) old = old.substring(0, at);
            e.setNote(cut((old.isBlank() ? "" : old.trim() + "\n") + VOICE_TAG + v.getValue(), 2000));
            clips.save(e);
        }

        int matched = scriptService.autoMatchReferences(project.getId());
        return new ScriptImportResult(scriptService.toDto(project), created, updated, unchanged, refMap.size(), matched, warnings);
    }

    /**
     * Đổi mã clip trong Excel: clip đã trả tiền biến mất mà có đúng một clip mới giống hệt (và ngược lại) thì chính là nó, đổi mã để giữ video /
     * mã việc. Nhiều clip giống nhau thì không đoán: đánh dấu clip mới để hỏi trước khi gửi.
     */
    private void carryRenamed(Long projectId, List<ParsedClip> parsed, List<String> warnings) {
        Map<String, ScriptClip> old = new LinkedHashMap<>();
        clips.findByProjectIdOrderBySeq(projectId).forEach(c -> old.put(c.getCode(), c));
        Set<String> now = parsed.stream().map(ParsedClip::code).collect(java.util.stream.Collectors.toSet());
        List<ScriptClip> gone = old.values().stream().filter(c -> !now.contains(c.getCode()) && c.paid()).toList();
        if (gone.isEmpty()) return;
        List<ParsedClip> fresh = parsed.stream().filter(c -> !old.containsKey(c.code())).toList();
        for (ParsedClip n : fresh) {
            List<ScriptClip> same = gone.stream().filter(c -> sameWork(c, n)).toList();
            if (same.isEmpty()) continue;
            if (same.size() == 1 && fresh.stream().filter(x -> sameWork(same.get(0), x)).count() == 1) {
                ScriptClip c = same.get(0);
                warnings.add(n.code() + ": là clip " + c.getCode() + " đổi mã – giữ video / mã việc đã trả tiền");
                c.setCode(n.code());
                c.setRemovedFromSource(null);
                clips.saveAndFlush(c);
            } else {
                ScriptClip c = new ScriptClip();
                c.setProjectId(projectId);
                c.setCode(n.code());
                c.setPrompt(n.prompt());
                c.setRefCodes(String.join(",", n.refs()));
                c.setDuration(n.duration());
                c.setTwinOf(cut(PayAgain.codes(same), 300));
                clips.saveAndFlush(c);
                warnings.add(n.code() + ": giống hệt clip đã trả tiền " + PayAgain.codes(same) + " – app sẽ hỏi trước khi gửi");
            }
        }
    }

    /** Cùng prompt, ảnh, thời lượng với bản đã gửi hoặc với bản Excel gần nhất của clip. Ảnh sửa tay trong app thì không so ảnh. */
    private static boolean sameWork(ScriptClip c, ParsedClip n) {
        String refs = String.join(",", n.refs());
        return (n.prompt().equals(c.getPrompt()) || n.prompt().equals(c.getExcelPrompt()))
                && (c.isRefsEdited() || refs.equals(Objects.toString(c.getRefCodes(), "")) || refs.equals(c.getExcelRefCodes()))
                && (n.duration() == c.getDuration() || Objects.equals(c.getExcelDuration(), n.duration()));
    }

    private static String imagePrompt(ParsedRef r, boolean variant, Map<String, String> names) {
        if (r.sheetPrompt() != null && !r.sheetPrompt().isBlank()) return r.sheetPrompt().trim();
        return switch (ScriptReference.kindOf(r.code())) {
            case CHARACTER -> r.look() == null && r.outfit() == null
                    ? ScriptPromptBuilder.generic(r.code(), r.name(), r.description(), names)
                    : variant ? ScriptPromptBuilder.characterVariant(r.display(), r.look(), r.outfit(), names)
                    : ScriptPromptBuilder.character(r.display(), r.role(), r.look(), r.outfit(), names);
            case LOCATION -> ScriptPromptBuilder.location(r.name() == null ? r.code() : r.name(), r.description(), names);
            case PROP -> ScriptPromptBuilder.prop(r.name() == null ? r.code() : r.name(), r.description(), names);
            default -> ScriptPromptBuilder.generic(r.code(), r.name(), r.description(), names);
        };
    }

    private static final Pattern EDIT_OF = Pattern.compile("(?iu)(?:SỬA CHÍNH ẢNH|SUA CHINH ANH|EDIT(?:ING)? THE IMAGE)\\s+([A-Za-z0-9_@-]+)");

    /** "ẢNH MỚI: tạo bằng cách SỬA CHÍNH ẢNH LOC_05_DINER_NIGHT — …" → "LOC_05_DINER_NIGHT"; không có → null. */
    static String editedFrom(String description) {
        if (description == null) return null;
        Matcher m = EDIT_OF.matcher(description);
        return m.find() ? m.group(1) : null;
    }

    static final String DEFAULT_MODEL ="dreamina-seedance-2-0-mini-260615";
    static final String LONG_MODEL = "dreamina-seedance-2-5-260628";

    /**
     * Model cho dự án mới: 2.0 mini (tài khoản đã bật), trừ khi kịch bản có clip dài hơn 15s – 2.0 sẽ cắt clip về 15s
     * (mất thoại cuối clip), nên chọn Seedance 2.5 (4–30s). Vd S12_10 v11: 12 clip 16–20s.
     */
    static String defaultModel(int longestClip) {
        int max20 = Models.VIDEO.stream().filter(m -> m.id().equals(DEFAULT_MODEL)).mapToInt(Models.VideoModel::maxDuration)
                .findFirst().orElse(15);
        return longestClip > max20 ? LONG_MODEL : DEFAULT_MODEL;
    }

    private ScriptProject newProject(String name, String fileName) {
        ScriptProject p = new ScriptProject();
        String base = name != null && !name.isBlank() ? name.trim()
                : fileName.replaceFirst("(?i)\\.xlsx?$", "").trim();
        p.setName(cut(base, 200));
        String slug = base.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        p.setFolder((slug.isEmpty() ? "script" : cut(slug, 60)) + "_" + Long.toString(System.currentTimeMillis(), 36));
        p.setModel(DEFAULT_MODEL); // model tài khoản đã bật; đổi được trong Cấu hình chạy (clip > 15s → defaultModel)
        p.setResolution("720p");
        p.setRatio("16:9");
        p.setImageModel(ScriptImageRunner.DEFAULT_IMAGE_MODEL);
        p.setImageSize("2K");
        return p;
    }

    // ---------- sheet KỊCH BẢN ----------


    // ---------- sheet NHÂN VẬT: mỗi dòng có MÃ TRANG PHỤC là một ảnh tham chiếu ----------


    // ---------- sheet BỐI CẢNH / ĐẠO CỤ: MÃ | TÊN | MÔ TẢ ----------


    // ---------- bộ file "KET QUA": all-video-prompts.xlsx ----------


    // ---------- bộ file "KET QUA": reference-prompts.xlsx ----------


    // ---------- bộ file "KET QUA": voice-overlay.xlsx ----------



    static final Pattern EPISODE_SCENE = Pattern.compile("(?i)^EP0*(\\d+)-S0*(\\d+)(?:-.*)?$");




    // ---------- helpers ----------











    private static String cut(String s, int max) {
        return s == null ? null : s.length() > max ? s.substring(0, max) : s;
    }
}
