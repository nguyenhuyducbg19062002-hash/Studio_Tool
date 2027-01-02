package ark.dto;

import java.time.Instant;
import java.util.Map;

import ark.entity.ScriptProject;
import lombok.Builder;

/** Dự án kịch bản + thống kê clip theo trạng thái (để vẽ ô số liệu và bộ lọc). */
@Builder
public record ScriptProjectDto(Long id, String name, String sourceFile, String folder, String model, String resolution,
                               String ratio, boolean generateAudio, int maxParallel, int imageParallel, int maxAttempts,
                               String imageModel, String imageSize, String promptModel, int imagesPending, int imagesFailed,
                               int imagesReview, boolean autoApproveImages, String refSaveMode, String refSaveDir,
                               ScriptProject.Status status, String pausedReason, Instant cooldownUntil,
                               /** Đang chờ có mạng lại: clip chưa gửi, app tự chạy tiếp. */
                               boolean waitingNetwork, Instant createdAt,
                               Map<String, Long> counts, int refsTotal, int refsMissing, int blockedClips, int warningClips,
                               /** Đang chạy chỉ các clip đã chọn (không phải cả kịch bản). */
                               boolean onlySelected, int selectedPending,
                               /** Nguồn tạo video BYTEPLUS / BOTSD và cấu hình BOTSD. */
                               String provider, String botsdModel, String botsdResolution, String botsdRealPerson,
                               String api888Model, String boyesirModel, String boyesirResolution, String onerouteModel,
                               String vippromptModel, String vippromptResolution,
                               /** Nền tảng SEEDANCE / VEO, model + tài khoản Veo, tự chuyển sang Seedance khi Veo lỗi. */
                               String engine, String veoModel, String veoAccounts, boolean veoFallback, int fallbackClips, String veoImageModel,
                               /** Dự án theo thư mục: đường dẫn + file Excel đang dùng (null = dự án nhập Excel kiểu cũ). */
                               String rootDir, String sceneFile, String refFile, String voiceFile, java.time.Instant lastOpenedAt,
                               /** Dự án theo thư mục: thư mục ảnh tham chiếu / lưu video đã chọn (null = tự nhận) và đường dẫn đang dùng. */
                               String refFolder, String videoFolder, String refDirPath, String videoDirPath) {}
