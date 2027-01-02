package ark.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import ark.entity.ScriptClip;
import ark.entity.ScriptReference;
import ark.exception.PayAgainException;

/**
 * Chặn gửi mới khi người dùng chưa xác nhận: việc có thể đã tính tiền, clip đã có video, clip giống hệt clip đã trả tiền, hoặc bản sắp gửi
 * khác bản đang hiện trên màn hình. Mọi đường "tạo lại" phải qua đây.
 */
final class PayAgain {
    private static final int SHOWN = 15;
    private static final int DIFFS = 3;

    private PayAgain() {}

    /** @param useExcel lượt này sẽ dùng bản Excel mới đang chờ ({@link ScriptClip#applyExcel}) nên phải cho thấy sẽ đổi gì */
    static void check(Collection<ScriptClip> clips, boolean confirmed, boolean useExcel) {
        if (confirmed) return;
        List<ScriptClip> maybe = pick(clips, ScriptClip::maybeSent), sent = pick(clips, ScriptClip::sentAndUnfinished);
        List<ScriptClip> done = pick(clips, c -> c.getStatus() == ScriptClip.Status.SUCCEEDED), twins = pick(clips, ScriptClip::isTwin);
        List<ScriptClip> changed = useExcel ? pick(clips, c -> change(c) != null) : List.of();
        int risky = maybe.size() + sent.size();
        List<String> say = new ArrayList<>();
        if (risky > 0) say.add(risky + " clip có thể đã tính tiền. Gửi mới là có thể trả tiền lần nữa cho " + risky + " clip này.");
        if (!maybe.isEmpty()) say.add("Chưa chắc đã gửi: " + codes(maybe)
                + " – xem lịch sử bên nhà cung cấp trước (BytePlus: trang Task video, thấy rồi thì gắn lại vào clip).");
        if (!sent.isEmpty()) say.add("Đã gửi, còn mã việc: " + codes(sent) + " – bấm “Lấy tiếp” để nhận đúng video đó, không tốn thêm.");
        if (!done.isEmpty()) say.add(done.size() + " clip đã có video: " + codes(done) + ". Tạo lại là trả thêm tiền; video cũ vẫn giữ.");
        if (!twins.isEmpty()) say.add(twins(twins));
        if (!changed.isEmpty()) {
            say.add("Sẽ gửi theo bản mới trong Excel, khác bản đang hiện:");
            changed.stream().limit(DIFFS).forEach(c -> say.add("• " + c.getCode() + ": " + change(c)));
            if (changed.size() > DIFFS) say.add("• và " + codes(changed.subList(DIFFS, changed.size())));
            say.add("Muốn gửi bản đang hiện: mở Chi tiết clip, bấm “Lưu & tạo lại”.");
        }
        if (say.isEmpty()) return;
        throw new PayAgainException(risky > 0 ? null : !done.isEmpty() ? "Tạo lại là trả thêm tiền" : !twins.isEmpty() ? null : "Gửi bản mới trong Excel",
                String.join("\n", say), null);
    }

    /** Chạy hàng loạt: chỉ hỏi về clip giống hệt clip đã trả tiền. */
    static void checkTwins(Collection<ScriptClip> clips, boolean confirmed) {
        List<ScriptClip> twins = pick(clips, ScriptClip::isTwin);
        if (!confirmed && !twins.isEmpty()) throw new PayAgainException(twins(twins));
    }

    private static String twins(List<ScriptClip> twins) {
        return twins.size() + " clip giống hệt clip đã trả tiền vừa biến mất khỏi Excel, có thể chỉ là đổi mã:\n"
                + twins.stream().limit(SHOWN).map(c -> "• " + c.getCode() + " giống " + c.getTwinOf()).collect(Collectors.joining("\n"))
                + "\nChạy là trả thêm tiền. Video / mã việc cũ vẫn còn ở clip cũ, cuối danh sách.";
    }

    /** Bản Excel chờ sẽ đổi gì so với bản đang hiện; null = không đổi. */
    private static String change(ScriptClip c) {
        List<String> out = new ArrayList<>();
        if (c.getExcelPrompt() != null && !c.isPromptEdited() && !c.getExcelPrompt().equals(c.getPrompt())) {
            int at = firstDifference(c.getPrompt(), c.getExcelPrompt());
            out.add("prompt “" + around(c.getPrompt(), at) + "” → “" + around(c.getExcelPrompt(), at) + "”");
        }
        if (c.getExcelDuration() != null && c.getExcelDuration() != c.getDuration()) out.add("thời lượng " + c.getDuration() + "s → " + c.getExcelDuration() + "s");
        if (c.getExcelRefCodes() != null && !c.isRefsEdited() && !Objects.equals(c.getExcelRefCodes(), c.getRefCodes())) {
            out.add("ảnh " + images(c.getRefCodes()) + " → " + images(c.getExcelRefCodes()));
        }
        return out.isEmpty() ? null : String.join("; ", out);
    }

    private static String images(String codes) {
        return codes == null || codes.isBlank() ? "(không có)" : codes.replace(",", ", ");
    }

    private static int firstDifference(String a, String b) {
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        return i;
    }

    private static String around(String s, int at) {
        int from = Math.max(0, at - 40);
        return (from > 0 ? "…" : "") + cut(s.substring(Math.min(from, s.length())), 120);
    }

    static String cut(String s, int max) {
        String one = s.replaceAll("\\s+", " ").strip();
        return one.length() <= max ? one : one.substring(0, max) + "…";
    }

    /** Xóa dự án là mất luôn mã việc của các clip này. @return câu nói rõ sẽ mất gì; null = không mất gì đã trả tiền */
    static String lostByDeleting(List<ScriptClip> clips, Collection<ScriptReference> refs) {
        List<ScriptClip> sent = pick(clips, ScriptClip::sentAndUnfinished), maybe = pick(clips, ScriptClip::maybeSent);
        List<ScriptReference> images = refs.stream().filter(r -> r.maybeSent() || r.getRemoteJob() != null).toList();
        if (sent.isEmpty() && maybe.isEmpty() && images.isEmpty()) return null;
        return "Xoá dự án là mất mã việc của " + (sent.size() + maybe.size()) + " clip" + (images.isEmpty() ? "" : ", " + images.size() + " ảnh") + " đã / có thể đã trả tiền:"
                + (sent.isEmpty() ? "" : "\n" + sent.size() + " clip đã gửi, chưa lấy video về: " + codes(sent) + " – bấm “Lấy tiếp” trước khi xoá.")
                + (maybe.isEmpty() ? "" : "\n" + maybe.size() + " clip chưa chắc đã gửi: " + codes(maybe) + " – xem lịch sử bên nhà cung cấp trước.")
                + (images.isEmpty() ? "" : "\n" + images.size() + " ảnh chưa lấy về / chưa chắc đã gửi: "
                        + images.stream().limit(SHOWN).map(ScriptReference::getCode).collect(Collectors.joining(", ")));
    }

    static void checkImages(Collection<ScriptReference> refs, boolean confirmed) {
        List<ScriptReference> maybe = refs.stream().filter(ScriptReference::maybeSent).toList();
        if (confirmed || maybe.isEmpty()) return;
        throw new PayAgainException(maybe.size() + " ảnh có thể đã tính tiền: " + maybe.stream().map(ScriptReference::getCode).collect(Collectors.joining(", "))
                + ". Xem lịch sử bên nhà cung cấp trước; tạo lại là có thể trả tiền lần nữa.");
    }

    private static List<ScriptClip> pick(Collection<ScriptClip> clips, Predicate<ScriptClip> want) {
        return clips.stream().filter(want).toList();
    }

    static String codes(List<ScriptClip> list) {
        return list.stream().limit(SHOWN).map(ScriptClip::getCode).collect(Collectors.joining(", ")) + (list.size() > SHOWN ? "…" : "");
    }
}
