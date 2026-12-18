package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ark.entity.ScriptReference;

/** PAM Seedance (18/12/2026): bảng bối cảnh LOC-X ghép bằng máy từ LOC-X.primary + LOC-X.secondary, giống pack_env_board.py. */
class PamLocationBoardTest {

    private static ScriptReference ref(String code) {
        ScriptReference r = new ScriptReference();
        r.setCode(code);
        r.setKind(ScriptReference.kindOf(code));
        return r;
    }

    @Test
    void boardOnlyWhenBothViewsExist() {
        Set<String> codes = Set.of("LOC-K", "LOC-K.space", "LOC-K.primary", "LOC-K.secondary", "LOC-Z", "LOC-Z.primary");
        assertTrue(ScriptImageRunner.isBoard(ref("LOC-K"), codes));
        assertEquals(List.of("LOC-K.primary", "LOC-K.secondary"), ScriptImageRunner.inputsOf(ref("LOC-K"), codes));
        assertFalse(ScriptImageRunner.isBoard(ref("LOC-Z"), codes)); // thiếu góc phụ: ảnh bối cảnh thường
        assertFalse(ScriptImageRunner.isBoard(ref("LOC-K.primary"), codes));
        assertTrue(ScriptImageRunner.inputsOf(ref("LOC-Z"), codes).isEmpty());
    }

    @Test
    void packsLikePam(@TempDir Path dir) throws Exception {
        Path a = dir.resolve("a.png"), b = dir.resolve("b.png"), out = dir.resolve("board.png");
        ImageIO.write(fill(3840, 2160, Color.RED), "png", a.toFile());
        ImageIO.write(fill(2000, 1200, Color.BLUE), "png", b.toFile()); // không đúng 16:9 → cắt giữa
        ScriptImageRunner.packBoard(a, b, out);
        BufferedImage im = ImageIO.read(out.toFile());
        assertEquals(1920, im.getWidth());
        assertEquals(2190, im.getHeight());
        assertEquals(Color.RED.getRGB(), im.getRGB(960, 540));
        assertEquals(Color.WHITE.getRGB(), im.getRGB(960, 1095));
        assertEquals(Color.BLUE.getRGB(), im.getRGB(960, 1650));
        assertTrue(Files.size(out) > 0);
    }

    private static BufferedImage fill(int w, int h, Color c) {
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        var g = im.createGraphics();
        g.setColor(c);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return im;
    }
}
