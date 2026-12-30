package ark.service.upscale;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import ark.service.upscale.UpscaleEngine.Probe;
import ark.service.upscale.UpscaleSettings.Engine;

class UpscaleEngineTest {
    @Test
    void targetKeepsAspectWithShortSide2160() {
        assertArrayEquals(new int[] {3840, 2160}, UpscaleEngine.target(new Probe(1280, 720, true), 2160)); // ngang 16:9
        assertArrayEquals(new int[] {3840, 2160}, UpscaleEngine.target(new Probe(1920, 1080, true), 2160));
        assertArrayEquals(new int[] {2160, 3840}, UpscaleEngine.target(new Probe(720, 1280, false), 2160)); // dọc 9:16
        assertArrayEquals(new int[] {5040, 2160}, UpscaleEngine.target(new Probe(1680, 720, true), 2160)); // 21:9
        assertArrayEquals(new int[] {2160, 2160}, UpscaleEngine.target(new Probe(1024, 1024, true), 2160));
    }

    @Test
    void factorPicksSmallestEnoughScale() {
        assertEquals(3, UpscaleEngine.factor(Engine.FAST, 720, 2160)); // 720 × 3 = 2160 đúng 4K, không cần thu nhỏ
        assertEquals(2, UpscaleEngine.factor(Engine.FAST, 1080, 2160));
        assertEquals(4, UpscaleEngine.factor(Engine.FAST, 480, 2160)); // tối đa ×4, phần còn lại ffmpeg phóng tiếp
        assertEquals(2, UpscaleEngine.factor(Engine.FAST, 1440, 2160));
        assertEquals(4, UpscaleEngine.factor(Engine.QUALITY, 1080, 2160)); // realesrgan-plus chỉ có ×4
    }

    @Test
    void unknownEngineFallsBackToFast() {
        assertEquals(Engine.FAST, UpscaleSettings.engineOf("abc"));
        assertEquals(Engine.SEEDVR2, UpscaleSettings.engineOf("seedvr2"));
    }
}
