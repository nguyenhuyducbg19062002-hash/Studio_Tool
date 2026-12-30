package ark.dto;

import ark.entity.ClipUpscale;
import ark.entity.ScriptClip;

/**
 * Trạng thái 4K của clip trên bảng kịch bản. {@code stale} = bản 4K làm từ video cũ (clip đã tạo lại sau đó).
 * {@code log} = dòng tiến độ mới nhất khi đang nâng.
 */
public record ClipUpscaleDto(String status, String engine, String error, String log, boolean hasFile, boolean stale) {
    public static ClipUpscaleDto of(ClipUpscale u, ScriptClip c, String log) {
        if (u == null || u.getStatus() == null) return null;
        boolean stale = u.getSourceFileId() != null && c.getFileId() != null && !u.getSourceFileId().equals(c.getFileId());
        return new ClipUpscaleDto(u.getStatus().name(), u.getEngine(), u.getError(), log,
                u.getStatus() == ClipUpscale.Status.DONE && u.getOutPath() != null, stale);
    }
}
