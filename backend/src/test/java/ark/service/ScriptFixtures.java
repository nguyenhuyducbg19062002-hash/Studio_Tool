package ark.service;

import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.springframework.context.ApplicationContext;

import ark.entity.GeneratedFile;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.integration.byteplus.SavedOutput;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;

/** Dự án BytePlus tối thiểu đang chạy: một ảnh bối cảnh, n clip chờ. */
public final class ScriptFixtures {
    private ScriptFixtures() {}

    public static ScriptProject runningProject(ApplicationContext ctx, int clipCount) throws Exception {
        ScriptProject p = new ScriptProject();
        p.setName("thử");
        p.setFolder("thu-" + System.nanoTime());
        p.setModel("dreamina-seedance-2-0-260128");
        p.setResolution("720p");
        p.setRatio("9:16");
        p.setMaxAttempts(3);
        p = ctx.getBean(ScriptProjectRepository.class).save(p);
        FileLibraryService library = ctx.getBean(FileLibraryService.class);
        Path img = library.root().resolve("assets").resolve(p.getFolder()).resolve("LOC-1.jpg");
        Files.createDirectories(img.getParent());
        ImageIO.write(new java.awt.image.BufferedImage(320, 320, java.awt.image.BufferedImage.TYPE_INT_RGB), "jpg", img.toFile());
        GeneratedFile f = library.recordFor(p.getId(), new SavedOutput(img, null), "test", "", null);
        ScriptReference r = new ScriptReference();
        r.setProjectId(p.getId());
        r.setCode("LOC-1");
        r.setKind(ScriptReference.Kind.LOCATION);
        r.setFileId(f.getId());
        ctx.getBean(ScriptReferenceRepository.class).save(r);
        for (int i = 1; i <= clipCount; i++) {
            ScriptClip c = new ScriptClip();
            c.setProjectId(p.getId());
            c.setCode(String.format("%03d", i));
            c.setSeq(i);
            c.setDuration(5);
            c.setPrompt("thử " + i);
            c.setRefCodes("LOC-1");
            ctx.getBean(ScriptClipRepository.class).save(c);
        }
        p.setStatus(ScriptProject.Status.RUNNING);
        return ctx.getBean(ScriptProjectRepository.class).save(p);
    }
}
