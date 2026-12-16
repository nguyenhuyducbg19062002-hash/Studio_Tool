package ark.integration.flow;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;

/**
 * Dựng payload RPC tạo video / tải ảnh của Google Flow (theo logic.js + flowMediaRequests.js của Vidora, đối chiếu
 * flowModelFixtures.json). Hàm thuần – không gọi mạng – để test được.
 */
public final class FlowVideoRequests {
    private FlowVideoRequests() {}

    /** RPC tạo video có ảnh tham chiếu (thành phần). */
    public static final String RPC_IMAGE_TO_VIDEO = "MZZa6b";
    /** RPC tạo video chỉ từ prompt. */
    public static final String RPC_TEXT_TO_VIDEO = "YhhmEf";
    /** RPC tải ảnh lên project. */
    public static final String RPC_UPLOAD_IMAGE = "maseQ";
    /** RPC đọc media (link video khi xong). */
    public static final String RPC_MEDIA = "as29s";
    /** RPC đọc trạng thái video (báo lỗi chính sách sớm). */
    public static final String RPC_VIDEO_STATUS = "jwpduf";

    /** 1 = dọc (9:16), 2 = ngang (16:9). */
    public static int aspect(String ratio) {
        return ratio != null && (ratio.contains("9:16") || ratio.toUpperCase().contains("PORTRAIT")) ? 1 : 2;
    }

    public static boolean isOmni(String model) {
        return model != null && model.toLowerCase().matches("(omi|omni)(-1\\.2)?|abra");
    }

    public static boolean isZeroCredit(String model) {
        String m = model == null ? "" : model.toLowerCase();
        return m.contains("low_priority") || m.contains("0credit") || m.contains("relax");
    }

    /**
     * Mã model Flow thật theo model chọn + có ảnh hay không + thời lượng.
     * Omni: macaron_cookie_{r2v|t2v}_{n}s; Veo 0 credit: veo_3_1_r2v_lite_low_priority / veo_3_1_t2v_lite_[{n}s_]low_priority;
     * Veo Lite: veo_3_1_r2v_lite / veo_3_1_t2v_lite.
     */
    public static String modelKey(String model, boolean withImages, int seconds) {
        if (isOmni(model)) return (withImages ? "macaron_cookie_r2v_" : "macaron_cookie_t2v_") + seconds + "s";
        if (isZeroCredit(model)) {
            return withImages ? "veo_3_1_r2v_lite_low_priority" : "veo_3_1_t2v_lite_" + (seconds == 8 ? "" : seconds + "s_") + "low_priority";
        }
        return withImages ? "veo_3_1_r2v_lite" : "veo_3_1_t2v_lite";
    }

    /** Khối ngữ cảnh chung: [null, 22, …, projectId, …, [captchaToken, 1]]. */
    static List<Object> context(String projectId, String captchaToken) {
        return Arrays.asList(null, 22, null, null, null, projectId, null, null, null, null, List.of(captchaToken, 1));
    }

    /**
     * Payload tạo video: [[item], context, [batchId, 2]].
     * item có ảnh: [[null,null,[[[prompt]]]], [[null,id]…], model, aspect, null, [null,null,null,null,requestId,workflowId]];
     * không ảnh: [[null,null,[[[prompt]]]], model, aspect, null, [..ids]].
     */
    public static List<Object> video(String prompt, String modelKey, int aspect, List<String> imageIds, String requestId,
                                     String workflowId, String projectId, String captchaToken, String batchId) {
        List<Object> spec = Arrays.asList(null, null, List.of(List.of(List.of(prompt))));
        List<Object> ids = Arrays.asList(null, null, null, null, requestId, workflowId);
        List<Object> item = new ArrayList<>();
        item.add(spec);
        if (imageIds != null && !imageIds.isEmpty()) {
            List<Object> refs = new ArrayList<>();
            for (String id : imageIds) refs.add(Arrays.asList(null, id));
            item.add(refs);
        }
        item.add(modelKey);
        item.add(aspect);
        item.add(null);
        item.add(ids);
        return List.of(List.of(item), context(projectId, captchaToken), List.of(batchId, 2));
    }

    /** Payload tải ảnh JPEG (base64) lên project: [context, base64, "image/jpeg", 1, null×4, tên, null, uuid1, uuid2]. */
    public static List<Object> uploadImage(String projectId, String captchaToken, String base64Jpeg, String fileName, String uuid1, String uuid2) {
        return Arrays.asList(context(projectId, captchaToken), base64Jpeg, "image/jpeg", 1, null, null, null, null, fileName, null, uuid1, uuid2);
    }

    /** mediaId trong phản hồi tải ảnh: res[0][0], không có thì UUID đầu tiên. */
    public static String uploadedId(Object res) {
        if (res instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof List<?> f && !f.isEmpty() && f.get(0) instanceof String s) {
            return sanitizeMediaId(s);
        }
        Matcher m = FlowClient.UUID.matcher(String.valueOf(res));
        return m.find() ? m.group() : null;
    }

    /** Video ID trong phản hồi tạo video: res[3][0][0] hoặc res[2][0][0], không có thì UUID lạ đầu tiên. */
    public static String videoId(Object res, List<String> known) {
        if (res instanceof List<?> l) {
            for (int idx : new int[] {3, 2}) {
                if (l.size() > idx && l.get(idx) instanceof List<?> a && !a.isEmpty() && a.get(0) instanceof List<?> b && !b.isEmpty()
                        && b.get(0) instanceof String s) {
                    return s;
                }
            }
        }
        Matcher m = FlowClient.UUID.matcher(String.valueOf(res).toLowerCase());
        while (m.find()) {
            String u = m.group();
            if (known.stream().noneMatch(k -> k != null && k.equalsIgnoreCase(u))) return u;
        }
        return null;
    }

    /**
     * Link video khi xong: https://flow-content.google/video/… trong phản hồi as29s. Ảnh Flow đã chuyển sang link
     * lh3.googleusercontent.com/asb/… (16/12/2026) – phòng video cũng đổi: nhận link asb nằm cùng mục có kiểu "video/…"
     * (không lấy nhầm ảnh thu nhỏ của video).
     */
    public static String videoUrl(Object res) {
        String u = findUrl(res, "https://flow-content.google/video/");
        return u != null ? u : asbVideoUrl(res);
    }

    private static String asbVideoUrl(Object o) {
        if (o instanceof String s) {
            if (s.startsWith("[") || s.startsWith("{")) {
                try {
                    return asbVideoUrl(ark.integration.byteplus.Json.parse(s));
                } catch (RuntimeException ignored) {
                    return null;
                }
            }
            return null;
        }
        if (o instanceof List<?> l) {
            boolean video = l.stream().anyMatch(x -> x instanceof String s && s.startsWith("video/"));
            if (video) {
                for (Object x : l) {
                    if (x instanceof String s && s.matches("https://(lh3\\.googleusercontent\\.com|flow\\.google\\.com)/asb/.+")) return s;
                }
            }
            for (Object x : l) {
                String u = asbVideoUrl(x);
                if (u != null) return u;
            }
        }
        return null;
    }

    /**
     * Chuỗi đầu tiên trong dữ liệu JSON đã parse bắt đầu bằng prefix (đi qua mọi list / map). Đọc từ dữ liệu thay vì
     * toString() để không dính dấu phẩy / ngoặc vào cuối link (làm hỏng chữ ký → Google trả 403).
     */
    public static String findUrl(Object o, String prefix) {
        if (o instanceof String s) {
            if (s.startsWith(prefix)) return s.replace("\\u003d", "=").replace("\\u0026", "&");
            if (s.startsWith("[") || s.startsWith("{")) { // JSON lồng trong chuỗi
                try {
                    return findUrl(ark.integration.byteplus.Json.parse(s), prefix);
                } catch (RuntimeException ignored) {
                    return null;
                }
            }
            return null;
        }
        if (o instanceof List<?> l) {
            for (Object x : l) {
                String u = findUrl(x, prefix);
                if (u != null) return u;
            }
        }
        if (o instanceof java.util.Map<?, ?> m) {
            for (Object x : m.values()) {
                String u = findUrl(x, prefix);
                if (u != null) return u;
            }
        }
        return null;
    }

    /**
     * Trạng thái video trong phản hồi jwpduf: hàng có [0] = videoId, [5][8][0] = 4 là lỗi → ném lỗi (chính sách / ảnh / khác).
     */
    public static void checkVideoFailure(Object res, String videoId) {
        if (!(res instanceof List<?> l) || l.size() < 3 || !(l.get(2) instanceof List<?> rows)) return;
        for (Object r : rows) {
            if (!(r instanceof List<?> row) || row.isEmpty() || !videoId.equals(row.get(0))) continue;
            Object status = at(row, 5, 8);
            if (!(status instanceof List<?> st) || st.isEmpty() || !(st.get(0) instanceof Number n) || n.intValue() != 4) return;
            Object code = at(st, 1, 1);
            Object reason = at(st, 2, 0);
            String publicCode = code instanceof String s ? s : "FLOW_VIDEO_FAILED";
            String msg = "PUBLIC_ERROR_IP_INPUT_IMAGE".equals(publicCode)
                    ? "Google Flow từ chối ảnh đầu vào theo kiểm tra sở hữu trí tuệ (IP). Hãy chọn ảnh khác rồi tạo lại."
                    : "PUBLIC_ERROR_UNSAFE_GENERATION".equals(publicCode)
                            ? "Google Flow báo video có thể vi phạm chính sách. Hãy đổi prompt hoặc ảnh rồi thử lại."
                            : "Google Flow báo tạo video thất bại. Kiểm tra nội dung đầu vào rồi thử lại.";
            throw new FlowException(publicCode, 0, msg + " [" + publicCode + (reason != null ? "; " + reason : "") + "]");
        }
    }

    private static Object at(Object o, int... path) {
        Object cur = o;
        for (int i : path) {
            if (!(cur instanceof List<?> l) || l.size() <= i) return null;
            cur = l.get(i);
        }
        return cur;
    }

    /** ID media dạng chuỗi base64 dài (opaque) → UUID cuối cùng bên trong; còn lại → UUID cuối trong chuỗi, hoặc giữ nguyên. */
    public static String sanitizeMediaId(String id) {
        if (id == null) return null;
        if (id.length() > 100 && !id.substring(0, 50).contains("-")) {
            try {
                String b = id.replace('-', '+').replace('_', '/');
                while (b.length() % 4 != 0) b += "=";
                String dec = new String(java.util.Base64.getDecoder().decode(b), java.nio.charset.StandardCharsets.ISO_8859_1).toLowerCase();
                String last = null;
                Matcher m = FlowClient.UUID.matcher(dec);
                while (m.find()) last = m.group();
                if (last != null) return last;
            } catch (IllegalArgumentException ignored) {
                // không phải base64
            }
        }
        String last = null;
        Matcher m = FlowClient.UUID.matcher(id.toLowerCase());
        while (m.find()) last = m.group();
        return last != null ? last : id;
    }
}
