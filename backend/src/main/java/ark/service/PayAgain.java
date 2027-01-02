package ark.service;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import ark.entity.ScriptClip;
import ark.entity.ScriptReference;
import ark.exception.PayAgainException;

/** Chặn gửi mới việc có thể đã tính tiền khi người dùng chưa xác nhận. Mọi đường "tạo lại" phải qua đây. */
final class PayAgain {
    private PayAgain() {}

    static void check(Collection<ScriptClip> clips, boolean confirmed) {
        if (confirmed) return;
        List<ScriptClip> maybe = clips.stream().filter(ScriptClip::maybeSent).toList();
        List<ScriptClip> sent = clips.stream().filter(ScriptClip::sentAndUnfinished).toList();
        List<ScriptClip> done = clips.stream().filter(c -> c.getStatus() == ScriptClip.Status.SUCCEEDED).toList();
        int n = maybe.size() + sent.size();
        if (n == 0 && done.isEmpty()) return;
        if (n == 0) throw new PayAgainException(finished(done) + " Video cũ vẫn giữ.");
        throw new PayAgainException(n + " clip có thể đã tính tiền. Gửi mới là có thể trả tiền lần nữa cho " + n + " clip này."
                + (maybe.isEmpty() ? "" : "\nChưa chắc đã gửi: " + codes(maybe)
                        + " – xem lịch sử bên nhà cung cấp trước (BytePlus: trang Task video, thấy rồi thì gắn lại vào clip).")
                + (sent.isEmpty() ? "" : "\nĐã gửi, còn mã việc: " + codes(sent) + " – bấm “Lấy tiếp” để nhận đúng video đó, không tốn thêm.")
                + (done.isEmpty() ? "" : "\n" + finished(done)));
    }

    private static String finished(List<ScriptClip> done) {
        return done.size() + " clip đã có video: " + codes(done) + ". Tạo lại là trả tiền thêm một lượt.";
    }

    /** Xóa dự án là mất luôn mã việc của các clip này. */
    static void checkDelete(List<ScriptClip> clips, Collection<ScriptReference> refs, boolean confirmed) {
        if (confirmed) return;
        List<ScriptClip> sent = clips.stream().filter(ScriptClip::sentAndUnfinished).toList();
        List<ScriptClip> maybe = clips.stream().filter(ScriptClip::maybeSent).toList();
        List<ScriptReference> images = refs.stream().filter(r -> r.maybeSent() || r.getRemoteJob() != null).toList();
        if (sent.isEmpty() && maybe.isEmpty() && images.isEmpty()) return;
        throw new PayAgainException("Xoá dự án là mất mã việc của " + (sent.size() + maybe.size()) + " clip" + (images.isEmpty() ? "" : ", " + images.size() + " ảnh") + " đã / có thể đã trả tiền:"
                + (sent.isEmpty() ? "" : "\n" + sent.size() + " clip đã gửi, chưa lấy video về: " + codes(sent) + " – bấm “Lấy tiếp” trước khi xoá.")
                + (maybe.isEmpty() ? "" : "\n" + maybe.size() + " clip chưa chắc đã gửi: " + codes(maybe) + " – xem lịch sử bên nhà cung cấp trước.")
                + (images.isEmpty() ? "" : "\n" + images.size() + " ảnh chưa lấy về / chưa chắc đã gửi: "
                        + images.stream().limit(15).map(ScriptReference::getCode).collect(Collectors.joining(", "))));
    }

    static void checkImages(Collection<ScriptReference> refs, boolean confirmed) {
        List<ScriptReference> maybe = refs.stream().filter(ScriptReference::maybeSent).toList();
        if (confirmed || maybe.isEmpty()) return;
        throw new PayAgainException(maybe.size() + " ảnh có thể đã tính tiền: " + maybe.stream().map(ScriptReference::getCode).collect(Collectors.joining(", "))
                + ". Xem lịch sử bên nhà cung cấp trước; tạo lại là có thể trả tiền lần nữa.");
    }

    private static String codes(List<ScriptClip> list) {
        return list.stream().limit(15).map(ScriptClip::getCode).collect(Collectors.joining(", ")) + (list.size() > 15 ? "…" : "");
    }
}
