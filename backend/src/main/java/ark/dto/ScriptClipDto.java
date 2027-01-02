package ark.dto;

import java.time.Instant;
import java.util.List;

import ark.entity.ScriptClip;
import lombok.Builder;

/** Một clip trong bảng kịch bản. missingRefs khác rỗng → clip đang chờ ảnh tham chiếu, chưa gửi được. */
@Builder
public record ScriptClipDto(Long id, String code, int seq, String sceneTitle, String timecode, int duration,
                            List<String> refCodes, List<String> missingRefs, String prompt, String promptVi,
                            String dialogue, String note, List<String> warnings, ScriptClip.Status status,
                            int attempt, String taskId,
                            /** Gửi mà không biết bên kia đã nhận chưa: chỉ nút Tạo lại mới gửi mới. */
                            boolean maybeSent, String error, String errorTitle, String errorHint, String errorCode, GeneratedFileDto file,
                            Instant startedAt, Instant finishedAt,
                            /** Phân tích vì sao bị chặn (category, summary, issues, fixedPrompt) – null nếu chưa có. */
                            Object blockAnalysis, boolean analyzing,
                            /** Clip nằm trong lượt chạy "chỉ clip đã chọn". */
                            boolean runSelected,
                            /** Nền tảng đang dùng cho clip (VEO / SEEDANCE) và lý do đã chuyển từ Veo sang Seedance. */
                            String engine, String fallbackReason,
                            /** Nguồn + model đã gửi clip lần gần nhất, vd "888API · seedance2.0-933" (null = chưa gửi). */
                            String sentVia,
                            /** Danh sách ảnh tham chiếu đã sửa tay (quét lại Excel không ghi đè). */
                            boolean refsEdited,
                            /** Prompt sửa tay; excelPrompt = bản Excel khác bản sửa tay (null = giống / chưa nhập lại). */
                            boolean promptEdited, String excelPrompt,
                            /** Ảnh / thời lượng mới trong Excel chưa áp (null = không khác). */
                            String excelRefCodes, Integer excelDuration,
                            /** Giống hệt clip đã trả tiền vừa biến mất khỏi Excel. */
                            String twinOf,
                            /** Lần nhập lại gần nhất Excel không còn clip này – không chạy nữa. */
                            boolean removedFromSource,
                            /** Nâng 4K (null = chưa đưa đi nâng). */
                            ClipUpscaleDto upscale) {}
