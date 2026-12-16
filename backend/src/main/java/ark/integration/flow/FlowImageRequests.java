package ark.integration.flow;

import java.time.LocalDate;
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

    /**
     * Model ảnh: mã trong app → tên, mã Flow.
     *
     * @param thinking   gửi kèm mức suy nghĩ (vị trí 14 của item, như BELUGA)
     * @param until      ngày Google bỏ model (yyyy-MM-dd, null = không); từ ngày đó dự án đang chọn tự chuyển sang replacedBy
     * @param replacedBy model thay thế khi bị bỏ (null = model mặc định)
     */
    public record ImageModel(String id, String name, String key, String note, boolean thinking, String until, String replacedBy) {
        public ImageModel(String id, String name, String key, String note) {
            this(id, name, key, note, "BELUGA".equals(key), null, null);
        }

        /** Google đã bỏ model (qua ngày until). */
        public boolean retired(LocalDate today) {
            try {
                return until != null && !until.isBlank() && !today.isBefore(LocalDate.parse(until.trim()));
            } catch (Exception e) {
                return false;
            }
        }
    }

    /** Danh sách có sẵn trong app (dùng khi chưa tải được danh sách mới trên GitHub – xem ModelCatalogService). */
    public static final List<ImageModel> BUILT_IN = List.of(
            new ImageModel("banana-2.1", "Banana 2.1", "BELUGA", "Mới nhất, có mức suy nghĩ (mặc định: vừa)"),
            new ImageModel("banana-pro", "Banana Pro", "GEM_PIX_2", "Chất lượng cao – Google bỏ khỏi Flow ngày 22/12/2026", false,
                    "2026-12-22", "banana-2.1"),
            new ImageModel("banana-2-lite", "Banana 2 Lite", "HARBOR_SEAL", "Nhanh, nhẹ"));

    public static final String BUILT_IN_DEFAULT = "banana-2.1";

    private static volatile List<ImageModel> models = BUILT_IN;
    private static volatile String defaultModel = BUILT_IN_DEFAULT;

    /** Mức suy nghĩ của Banana 2.1: thấp 2, vừa 3, cao 4. */
    static final Map<String, Integer> THINKING = Map.of("low", 2, "medium", 3, "high", 4);

    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_.-]{2,64}");

    /** Toàn bộ model đang biết (kể cả model Google đã bỏ). */
    public static List<ImageModel> all() {
        return models;
    }

    /** Model cho ô chọn: bỏ model Google đã gỡ. */
    public static List<ImageModel> models() {
        LocalDate today = LocalDate.now();
        return models.stream().filter(m -> !m.retired(today)).toList();
    }

    public static String defaultModel() {
        return defaultModel;
    }

    /**
     * Thay danh sách model (bản tải từ GitHub). Bỏ dòng thiếu mã / mã Flow lạ; không còn dòng nào thì giữ danh sách cũ.
     *
     * @return true = đã thay
     */
    public static synchronized boolean apply(List<ImageModel> list, String def) {
        if (list == null) return false;
        List<ImageModel> ok = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (ImageModel m : list) {
            if (m == null || m.id() == null || m.id().isBlank() || m.key() == null || !KEY.matcher(m.key()).matches() || !ids.add(m.id())) continue;
            ok.add(m);
        }
        LocalDate today = LocalDate.now();
        if (ok.stream().allMatch(m -> m.retired(today))) return false;
        models = List.copyOf(ok);
        defaultModel = def != null && ok.stream().anyMatch(m -> m.id().equals(def) && !m.retired(today)) ? def
                : ok.stream().filter(m -> !m.retired(today)).findFirst().orElseThrow().id();
        return true;
    }

    /** Model theo mã; mã lạ → mặc định; model Google đã bỏ → model thay thế (hoặc mặc định). */
    public static ImageModel model(String id) {
        return model(id, LocalDate.now());
    }

    static ImageModel model(String id, LocalDate today) {
        List<ImageModel> list = models;
        String want = id == null || id.isBlank() ? defaultModel : id;
        for (int hop = 0; hop < 5; hop++) {
            String w = want;
            ImageModel m = list.stream().filter(x -> x.id().equals(w)).findFirst().orElse(null);
            if (m == null) break;
            if (!m.retired(today)) return m;
            want = m.replacedBy() == null || m.replacedBy().isBlank() ? defaultModel : m.replacedBy();
        }
        String d = defaultModel;
        return list.stream().filter(x -> x.id().equals(d) && !x.retired(today)).findFirst()
                .orElseGet(() -> list.stream().filter(x -> !x.retired(today)).findFirst().orElse(list.get(0)));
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
     * requestId, workflowId(, mức suy nghĩ – vị trí 14, model có thinking như BELUGA)].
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
        if (model.thinking()) {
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
