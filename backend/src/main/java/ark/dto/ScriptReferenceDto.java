package ark.dto;

import ark.entity.ScriptReference;

/** Mã ảnh tham chiếu + ảnh đã gán (null = còn thiếu) + ảnh AI chờ duyệt + số clip dùng mã này. */
public record ScriptReferenceDto(Long id, String code, ScriptReference.Kind kind, String name, String description,
                                 GeneratedFileDto file, int usedBy, String imagePrompt, boolean promptEdited,
                                 String identityCode, ScriptReference.ImageStatus imageStatus, String imageError,
                                 String blockedReason, GeneratedFileDto pendingFile,
                                 /** Ảnh mặt tham chiếu của ảnh chính (null = chưa chọn). */
                                 GeneratedFileDto faceFile,
                                 /** Không rõ lần tạo trước bên kia đã tạo ảnh chưa: tạo lại phải xác nhận. */
                                 boolean maybeSent) {}
