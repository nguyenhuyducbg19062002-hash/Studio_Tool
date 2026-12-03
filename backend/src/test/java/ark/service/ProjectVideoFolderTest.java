package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import ark.entity.ScriptProject;

/** Thư mục lưu video của dự án theo thư mục: ưu tiên "phim", rồi "Video…"; người dùng chọn thì theo lựa chọn. */
class ProjectVideoFolderTest {
    @Test
    void phimFirstThenVideosThenChoice() throws Exception {
        Path root = Files.createTempDirectory("du-an");
        ScriptProject p = new ScriptProject();
        p.setRootDir(root.toString());
        assertEquals(root.resolve("Videos"), ProjectFolderService.videoDirOf(p)); // chưa có gì → mặc định Videos
        Files.createDirectories(root.resolve("Videos"));
        assertEquals(root.resolve("Videos"), ProjectFolderService.videoDirOf(p));
        Files.createDirectories(root.resolve("phim"));
        assertEquals(root.resolve("phim"), ProjectFolderService.videoDirOf(p)); // có "phim" → lưu vào phim
        Files.createDirectories(root.resolve("Xuất bản"));
        p.setVideoFolder("Xuất bản");
        assertEquals(root.resolve("Xuất bản"), ProjectFolderService.videoDirOf(p));
        Files.createDirectories(root.resolve("Ảnh tham chiếu"));
        Files.createDirectories(root.resolve("Ảnh nhân vật"));
        assertEquals(root.resolve("Ảnh tham chiếu"), ProjectFolderService.refDirOf(p));
        p.setRefFolder("Ảnh nhân vật");
        assertEquals(root.resolve("Ảnh nhân vật"), ProjectFolderService.refDirOf(p));
    }
}
