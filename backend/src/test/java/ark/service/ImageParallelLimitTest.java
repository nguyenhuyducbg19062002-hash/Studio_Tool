package ark.service;

import ark.entity.ScriptProject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Số ảnh tham chiếu gửi cùng lúc (10/12/2026, IDEA 40: Chạy song song 20 trên 1 tài khoản Google → Flow báo UNUSUAL_ACTIVITY,
 * dự án nghỉ 5 phút, 1 ảnh tạo được là nhảy lại 20 ảnh → bị chặn tiếp).
 */
class ImageParallelLimitTest {

    private static ScriptProject project(int maxParallel) {
        ScriptProject p = new ScriptProject();
        p.setMaxParallel(maxParallel);
        return p;
    }

    @Test
    void flowCapsPerGoogleAccount() {
        assertEquals(30, ScriptImageRunner.imageLimit(project(100), 0, null, 1, 30), "1 tài khoản: tối đa 30 ảnh");
        assertEquals(8, ScriptImageRunner.imageLimit(project(20), 0, null, 2, 4), "2 tài khoản × 4 ảnh");
        assertEquals(50, ScriptImageRunner.imageLimit(project(100), 0, null, 3, 30), "nhiều tài khoản: cả app tối đa 50");
        assertEquals(3, ScriptImageRunner.imageLimit(project(3), 0, null, 2, 30), "Chạy song song nhỏ hơn thì giữ");
        assertEquals(20, ScriptImageRunner.imageLimit(project(20), 0, null, 0, 30), "không phải Flow (Seedream): không giới hạn theo tài khoản");
    }

    @Test
    void throttledThenRampsUp() {
        assertEquals(2, ScriptImageRunner.imageLimit(project(20), 3, 2, 0, 30), "đang bị chặn: 2 ảnh");
        assertEquals(2, ScriptImageRunner.imageLimit(project(20), 0, 2, 0, 30), "vừa hết chặn: bắt đầu lại từ 2");
        assertEquals(5, ScriptImageRunner.imageLimit(project(20), 0, 5, 0, 30), "mỗi ảnh tạo được +1");
        assertEquals(4, ScriptImageRunner.imageLimit(project(20), 0, 9, 1, 4), "không vượt trần theo tài khoản");
    }

    @Test
    void api888ImagesFollowTheProjectSetting() {
        assertEquals(30, ScriptImageRunner.imageLimit(project(30), 0, null, 0, 30), "ảnh 888API: đúng Chạy song song của dự án");
        assertEquals(3, ScriptImageRunner.imageLimit(project(3), 0, null, 0, 30));
    }

    @Test
    void bigReferencesAreSentAsSmallJpeg() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ark888test");
        java.nio.file.Path big = dir.resolve("LOC-X.primary.png");
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(3000, 1688, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.util.Random rnd = new java.util.Random(1);
        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) img.setRGB(x, y, rnd.nextInt(0xFFFFFF));
        javax.imageio.ImageIO.write(img, "png", big.toFile());
        java.nio.file.Path out = Api888Service.uploadCopy(big);
        org.junit.jupiter.api.Assertions.assertNotEquals(big, out);
        java.awt.image.BufferedImage r = javax.imageio.ImageIO.read(out.toFile());
        assertEquals(2048, r.getWidth());
        org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.size(out) < java.nio.file.Files.size(big));
        java.nio.file.Path small = dir.resolve("plan.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(200, 100, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", small.toFile());
        assertEquals(small, Api888Service.uploadCopy(small), "ảnh nhỏ gửi nguyên");
        java.nio.file.Files.deleteIfExists(out);
    }

    @org.junit.jupiter.api.Test
    void imageThreadsSeparateFromVideoThreads() {
        ScriptProject p = project(3); // luồng video 3
        assertEquals(3, ScriptImageRunner.imageLimit(p, 0, null, 0, 30), "dự án cũ chưa đặt luồng ảnh: dùng chung luồng video");
        p.setImageParallel(12);
        assertEquals(12, ScriptImageRunner.imageLimit(p, 0, null, 0, 30), "đặt riêng 12 luồng ảnh, video vẫn 3");
        assertEquals(3, p.getMaxParallel());
    }
}
