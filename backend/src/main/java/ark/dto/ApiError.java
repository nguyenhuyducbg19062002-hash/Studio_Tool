package ark.dto;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Uniform error body. fields = validation errors per field. title, ids: hộp hỏi trả tiền lần nữa (PayAgainException). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(String error, String code, Integer upstreamStatus, String requestId, Map<String, String> fields,
                       String title, List<String> ids) {
    public ApiError(String error, String code, Integer upstreamStatus, String requestId, Map<String, String> fields) {
        this(error, code, upstreamStatus, requestId, fields, null, null);
    }

    public static ApiError of(String message) {
        return new ApiError(message, null, null, null, null);
    }
}
