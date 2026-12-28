package ark.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Dịch vụ tạo video phía 888API trục trặc ("生成服务暂时不稳定"; 28/12/2026: từ 23:20 mọi clip QP-D-Seedance2.5 hỏng sau 25–80 giây,
 * app gửi lại sau vài giây nên hết 3 lần thử trong ~3 phút). Thay vì trừ lần thử: cả dự án nghỉ 2 → 5 → 10 → 15 phút rồi gửi lại;
 * vẫn hỏng sau {@link #WAITS} đợt thì tạm dừng dự án. Nhiều clip hỏng trong cùng một đợt nghỉ chỉ tính một lần.
 */
final class Api888Outage {
    static final Duration[] WAITS = {Duration.ofMinutes(2), Duration.ofMinutes(5), Duration.ofMinutes(10),
            Duration.ofMinutes(15), Duration.ofMinutes(15), Duration.ofMinutes(15)};
    /** Một clip gặp lỗi này quá chừng này lần (kể cả khi clip khác vẫn xong) → tính lần thử như lỗi thường, không gửi lại mãi. */
    static final int CLIP_MAX = 8;
    /** Hết đợt nghỉ quá lâu mà không gặp lại lỗi → coi là đợt trục trặc mới. */
    static final Duration FORGET = Duration.ofMinutes(30);

    /** until = nghỉ tới lúc nào; null = đã thử đủ, tạm dừng dự án. */
    record Decision(Instant until, int round) {}

    private record State(int round, Instant until) {}

    private final Map<String, State> states = new HashMap<>();
    private final Map<Long, Integer> clipHits = new HashMap<>();

    /** Lỗi do dịch vụ 888API không ổn định (khác lỗi của riêng clip). */
    static boolean unstable(String why) {
        return why != null && why.contains("暂时不稳定");
    }

    synchronized boolean clipExhausted(Long clipId) {
        if (clipHits.merge(clipId, 1, Integer::sum) <= CLIP_MAX) return false;
        clipHits.remove(clipId);
        return true;
    }

    synchronized Decision failed(Long projectId, String model, Instant now) {
        String key = key(projectId, model);
        State s = states.get(key);
        if (s != null && now.isBefore(s.until())) return new Decision(s.until(), s.round());
        int round = s == null || s.until().plus(FORGET).isBefore(now) ? 1 : s.round() + 1;
        if (round > WAITS.length) {
            states.remove(key);
            return new Decision(null, round);
        }
        Instant until = now.plus(WAITS[round - 1]);
        states.put(key, new State(round, until));
        return new Decision(until, round);
    }

    /** Có clip xong → dịch vụ đã chạy lại. */
    synchronized void succeeded(Long projectId, String model, Long clipId) {
        states.remove(key(projectId, model));
        clipHits.remove(clipId);
    }

    private static String key(Long projectId, String model) {
        return projectId + "|" + model;
    }
}
