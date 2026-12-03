package ark.service.veo;

import java.util.List;

/**
 * Model Veo dùng được cho kịch bản hàng loạt và luật thời lượng / số ảnh của từng model.
 * Theo engine Vidora: studioScope.VIDEO_MODELS và public/videoDurations.js – sửa ở đây khi Google Flow đổi luật.
 */
public final class VeoModels {
    private VeoModels() {}

    /**
     * @param maxImages số ảnh tham chiếu tối đa mỗi clip
     * @param ultraOnly chỉ chạy bằng tài khoản Ultra
     */
    public record VeoModel(String id, String name, int maxImages, boolean ultraOnly, String note) {}

    public static final List<VeoModel> MODELS = List.of(
            new VeoModel("veo_3_lite", "Veo 3 Lite", 3, false, "8 giây, tối đa 3 ảnh tham chiếu, Pro / Ultra"),
            new VeoModel("veo_3_1_t2v_lite_low_priority", "Veo 0 credit (Ultra)", 3, true,
                    "Chỉ tài khoản Ultra; có ảnh 8 giây, không ảnh 4/6/8 giây"),
            new VeoModel("omi-1.2", "Omni 1.2", 10, false, "4/6/8/10/15 giây, tối đa 10 ảnh tham chiếu"));

    public static final String DEFAULT_MODEL = "veo_3_lite";

    /** Model theo mã; mã lạ → model mặc định. */
    public static VeoModel model(String id) {
        return MODELS.stream().filter(m -> m.id().equals(id)).findFirst().orElse(MODELS.get(0));
    }

    /** Thời lượng gốc model nhận (giống videoDurations.allowed của engine). */
    public static List<Integer> allowedSeconds(String modelId, boolean textVideo) {
        if (modelId.startsWith("omi")) return List.of(4, 6, 8, 10, 15);
        boolean zeroCredit = modelId.contains("low_priority");
        return zeroCredit && textVideo ? List.of(4, 6, 8) : List.of(8);
    }

    /** Thời lượng kịch bản → thời lượng gốc gần nhất không ngắn hơn (dài quá thì lấy tối đa). */
    public static int seconds(String modelId, int wanted, boolean textVideo) {
        List<Integer> list = allowedSeconds(modelId, textVideo);
        if (wanted <= 0) return list.contains(8) ? 8 : list.get(list.size() - 1);
        for (int s : list) if (s >= wanted) return s;
        return list.get(list.size() - 1);
    }
}
