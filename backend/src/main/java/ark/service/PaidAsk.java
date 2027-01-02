package ark.service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

import ark.entity.JobRecord;
import ark.exception.PayAgainException;

/**
 * Lượt tạo ảnh / video lẻ sắp gửi: gửi ở đâu, prompt gì, và các lượt cũ người dùng đã được hỏi và đồng ý ({@code seen}).
 * Chỉ xét lượt cũ cùng loại, cùng nhà cung cấp.
 */
public record PaidAsk(Via via, String model, String prompt, List<String> seen) {
    public enum Via {
        BYTEPLUS("BytePlus", "trang Task video", "phần sử dụng / hóa đơn trên trang quản lý BytePlus (trang Task video chỉ có video)"),
        FLOW("Google Flow", "dự án trong Google Flow của tài khoản đã gửi", "dự án trong Google Flow của tài khoản đã gửi"),
        BOYESIR("boyesir", "lịch sử trên trang boyesir", "lịch sử trên trang boyesir");

        private final String label, videos, images;

        Via(String label, String videos, String images) {
            this.label = label;
            this.videos = videos;
            this.images = images;
        }
    }

    private static final int SHOWN = 5;
    private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("HH:mm:ss dd/MM").withZone(ZoneId.systemDefault());

    @SuppressWarnings("unchecked")
    public static List<String> seen(Object ids) {
        return ids instanceof List<?> l ? ((List<Object>) l).stream().map(String::valueOf).toList() : List.of();
    }

    /** @param open các lượt cũ chưa rõ tiền, mới nhất trước; @return các lượt người dùng đã đồng ý bỏ qua */
    List<JobRecord> agreed(String type, List<JobRecord> open) {
        List<JobRecord> mine = open.stream().filter(r -> r.getProvider() == null || r.getProvider().equals(via.name())).toList();
        List<JobRecord> fresh = mine.stream().filter(r -> seen == null || !seen.contains(r.getId())).limit(SHOWN).toList();
        if (fresh.isEmpty()) return mine;
        boolean video = JobRecord.VIDEO.equals(type);
        throw new PayAgainException(null, "Lượt tạo " + (video ? "video" : "ảnh") + " trước ở " + via.label + " có thể đã tính tiền mà chưa có kết quả:\n"
                + fresh.stream().map(PaidAsk::line).collect(Collectors.joining("\n"))
                + (fresh.stream().allMatch(JobRecord::hasLinks) ? "" : "\nXem " + (video ? via.videos : via.images) + " trước.")
                + "\nGửi mới là có thể trả tiền lần nữa.", fresh.stream().map(JobRecord::getId).toList());
    }

    private static String line(JobRecord r) {
        return "• " + AT.format(r.getCreatedAt()) + " – " + r.getTitle() + (r.getTaskId() == null ? "" : ", mã " + r.getTaskId())
                + (r.getPrompt() == null ? "" : ": “" + PayAgain.cut(r.getPrompt(), 120) + "”")
                + (r.hasLinks() ? "\n  Ảnh này đã tạo xong, chỉ chưa tải về: mở trang Tiến trình, bấm “Lấy lại ảnh”, không tốn thêm." : "");
    }
}
