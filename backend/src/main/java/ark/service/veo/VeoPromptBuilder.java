package ark.service.veo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import ark.entity.GeneratedFile;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.repository.ScriptReferenceRepository;
import ark.service.FileLibraryService;
import lombok.RequiredArgsConstructor;

/**
 * Dựng nội dung gửi lên Veo cho một clip (phần "data" của POST /api/generation-jobs của engine Vidora):
 * prompt, tỉ lệ, model, thời lượng, ảnh tham chiếu. Muốn đổi cách gửi prompt cho Veo (thêm ghi chú, đổi tỉ lệ…) thì sửa ở đây.
 */
@Component
@RequiredArgsConstructor
public class VeoPromptBuilder {
    private final ScriptReferenceRepository references;
    private final FileLibraryService fileLibrary;

    /**
     * @throws VeoGaveUp clip không hợp với model Veo (quá số ảnh, ảnh không phải jpg / png / webp)
     * @throws IllegalArgumentException thiếu ảnh tham chiếu (Seedance cũng không làm được)
     */
    public Map<String, Object> build(ScriptClip clip, ScriptProject project, VeoModels.VeoModel model) throws VeoGaveUp {
        List<String> refImages = referencePaths(clip, project, model);
        boolean textVideo = refImages.isEmpty();
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("prompt", prompt(clip));
        d.put("aspectRatio", aspectRatio(project.getRatio()));
        d.put("videoModel", model.id());
        d.put("videoDuration", VeoModels.seconds(model.id(), clip.getDuration(), textVideo));
        d.put("mode", textVideo ? "text-to-video" : "image-to-video");
        d.put("saveMode", "manual"); // Studio Tool tự tải video về thư mục dự án
        d.put("segment", clip.getCode());
        if (model.ultraOnly()) d.put("relaxed", true); // Veo 0 credit
        if (!textVideo) d.put("referencePaths", refImages);
        return d;
    }

    /** Prompt gửi Veo: đúng prompt của clip trong kịch bản. */
    static String prompt(ScriptClip clip) {
        return clip.getPrompt();
    }

    /** Veo chỉ có khung ngang / dọc: tỉ lệ dọc (9:16, 3:4) → 9:16, còn lại → 16:9. */
    static String aspectRatio(String ratio) {
        return "9:16".equals(ratio) || "3:4".equals(ratio) ? "9:16" : "16:9";
    }

    /** Đường dẫn file ảnh tham chiếu theo đúng thứ tự Ảnh 1, 2… (engine tự tải lên tài khoản nhận clip). */
    private List<String> referencePaths(ScriptClip clip, ScriptProject project, VeoModels.VeoModel model) throws VeoGaveUp {
        List<String> codes = clip.refList();
        if (codes.size() > model.maxImages()) {
            throw new VeoGaveUp(model.name() + " chỉ nhận tối đa " + model.maxImages() + " ảnh, clip có " + codes.size() + " ảnh", false, null);
        }
        Map<String, ScriptReference> refs = references.findByProjectIdOrderByKindAscCodeAsc(project.getId()).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        List<String> paths = new ArrayList<>();
        for (String code : codes) {
            ScriptReference r = refs.get(code);
            if (r == null || r.getFileId() == null) throw new IllegalArgumentException("Chưa gán ảnh cho mã " + code);
            GeneratedFile f = fileLibrary.get(r.getFileId());
            Path path = fileLibrary.pathOf(f).toAbsolutePath();
            if (!Files.isRegularFile(path)) throw new IllegalArgumentException("Ảnh của mã " + code + " (" + f.getName() + ") không còn trên máy");
            if (!path.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(jpe?g|png|webp)$")) {
                throw new VeoGaveUp("Ảnh " + f.getName() + " của mã " + code + ": Veo chỉ nhận file .jpg / .png / .webp", false, null);
            }
            paths.add(path.toString());
        }
        return paths;
    }
}
