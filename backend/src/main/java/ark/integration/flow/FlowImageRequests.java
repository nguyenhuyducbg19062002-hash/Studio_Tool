package ark.integration.flow;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tạo ảnh Banana trên Google Flow (RPC ogiZ0b) – theo bananaModels.js + _generateProImageCore của Vidora,
 * đối chiếu flowModelFixtures.json (BELUGA / GEM_PIX_2 / HARBOR_SEAL). Hàm thuần, không gọi mạng.
 */
public final class FlowImageRequests {
    private FlowImageRequests() {}

    public static final String RPC_IMAGE = "ogiZ0b";

    /** Model ảnh: mã trong app → tên, mã Flow. */
    public record ImageModel(String id, String name, String key, String note) {}

    public static final List<ImageModel> MODELS = List.of(
            new ImageModel("banana-2.1", "Banana 2.1", "BELUGA", "Mới nhất, có mức suy nghĩ (mặc định: vừa)"),
            new ImageModel("banana-pro", "Banana Pro", "GEM_PIX_2", "Chất lượng cao"),
            new ImageModel("banana-2-lite", "Banana 2 Lite", "HARBOR_SEAL", "Nhanh, nhẹ"));

    public static final String DEFAULT_MODEL = "banana-2.1";

    /** Mức suy nghĩ của Banana 2.1: thấp 2, vừa 3, cao 4. */
    static final Map<String, Integer> THINKING = Map.of("low", 2, "medium", 3, "high", 4);

    public static ImageModel model(String id) {
        return MODELS.stream().filter(m -> m.id().equals(id)).findFirst().orElse(MODELS.get(0));
    }

    /** Tỉ lệ ảnh Flow: 1 = vuông, 2 = dọc (9:16), 3 = ngang (16:9). */
    public static int aspect(String ratio) {
        String r = ratio == null ? "" : ratio.toUpperCase();
        if (r.contains("9:16") || r.contains("3:4") || r.contains("PORTRAIT")) return 2;
        if (r.contains("1:1") || r.contains("SQUARE")) return 1;
        return 3;
    }

    /**
     * Payload ogiZ0b: [null, [item], 1, context, [batchId]];
     * item = [null, null, refs([id,null,null,null,1]…)|null, seed, aspect, modelKey, null, context, [[[prompt]]], null, null, null,
     * requestId, workflowId(, mức suy nghĩ – vị trí 14, chỉ BELUGA)].
     */
    public static List<Object> image(String prompt, ImageModel model, String thinking, int aspect, List<String> refIds, long seed,
                                     String requestId, String workflowId, String projectId, String captchaToken, String batchId) {
        List<Object> context = FlowVideoRequests.context(projectId, captchaToken);
        List<Object> refs = null;
        if (refIds != null && !refIds.isEmpty()) {
            refs = new ArrayList<>();
            for (String id : refIds) refs.add(Arrays.asList(id, null, null, null, 1));
        }
        List<Object> item = new ArrayList<>(Arrays.asList(null, null, refs, seed, aspect, model.key(), null, context,
                List.of(List.of(List.of(prompt))), null, null, null, requestId, workflowId));
        if ("BELUGA".equals(model.key())) {
            item.add(THINKING.getOrDefault(thinking == null ? "medium" : thinking, 3));
        }
        return Arrays.asList(null, List.of(item), 1, context, List.of(batchId));
    }

    private static final Pattern IMAGE_URL = Pattern.compile("https://flow-content\\.google/image/[a-f0-9-]+(?:\\?[^\"'\\s\\\\\\],]+)?");

    /** Link ảnh trong phản hồi ogiZ0b; null nếu không có (bị từ chối / phản hồi trống). */
    public static String imageUrl(Object res) {
        String u = FlowVideoRequests.findUrl(res, "https://flow-content.google/image/");
        if (u != null) return u;
        Matcher m = IMAGE_URL.matcher(String.valueOf(res)); // phòng khi link nằm giữa một chuỗi khác
        return m.find() ? m.group().replace("\\u003d", "=").replace("\\u0026", "&") : null;
    }
}
