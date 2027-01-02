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
        int n = maybe.size() + sent.size();
        if (n == 0) return;
        throw new PayAgainException(n + " clip có thể đã tính tiền. Gửi mới là có thể trả tiền lần nữa cho " + n + " clip này."
                + (maybe.isEmpty() ? "" : "\nChưa chắc đã gửi: " + codes(maybe)
                        + " – xem lịch sử bên nhà cung cấp trước (BytePlus: trang Task video, thấy rồi thì gắn lại vào clip).")
                + (sent.isEmpty() ? "" : "\nĐã gửi, còn mã việc: " + codes(sent) + " – bấm “Lấy tiếp” để nhận đúng video đó, không tốn thêm."));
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
