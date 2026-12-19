package ark.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import ark.config.Config;

class MuseServiceTest {

    @Test
    void wrapTellsMuseLengthRatioAndImageOrder() {
        String w = MuseService.wrap("BRIEF TEXT", 3, 26, "16:9");
        assertTrue(w.contains("26 seconds"));
        assertTrue(w.contains("16:9"));
        assertTrue(w.contains("@Image 1 to @Image 3"));
        assertTrue(w.endsWith("BRIEF TEXT"));
        assertTrue(!MuseService.wrap("x", 0, 10, null).contains("@Image"));
    }

    /**
     * Chạy thật trên muse.ai (tốn token Muse): mvnw test -Dtest=MuseServiceTest -Dmuse.manual=true
     * -Dmuse.prompt=<file prompt> -Dmuse.images=<file liệt kê đường dẫn ảnh, mỗi dòng một ảnh> -Dmuse.out=<file mp4> -Dmuse.seconds=26
     */
    @Test
    @EnabledIfSystemProperty(named = "muse.manual", matches = "true")
    void manualGenerate() throws Exception {
        MuseService muse = new MuseService(new Config());
        String prompt = Files.readString(Path.of(System.getProperty("muse.prompt")));
        List<Path> images = new ArrayList<>();
        for (String l : Files.readAllLines(Path.of(System.getProperty("muse.images")))) if (!l.isBlank()) images.add(Path.of(l.trim()));
        Path out = Path.of(System.getProperty("muse.out"));
        int seconds = Integer.parseInt(System.getProperty("muse.seconds", "10"));
        muse.browser();
        System.out.println("[muse] Chrome Muse mở – chờ đăng nhập…");
        long end = System.currentTimeMillis() + 15 * 60_000L;
        while (!Boolean.TRUE.equals(muse.status().get("loggedIn"))) {
            if (System.currentTimeMillis() > end) throw new IllegalStateException("Chưa đăng nhập Muse sau 15 phút");
            System.out.println("[muse] chưa đăng nhập, chờ…");
            Thread.sleep(15_000);
        }
        String thread = System.getProperty("muse.thread"); // theo dõi tiếp đoạn chat đã gửi
        MuseService.Result r = muse.generate(prompt, images, seconds, "16:9", thread == null || thread.isBlank() ? null : thread, out,
                m -> System.out.println("[muse] " + m), u -> System.out.println("[muse] thread " + u), () -> false);
        System.out.println("[muse] DONE " + r + " → " + out + " " + Files.size(out));
    }
}
