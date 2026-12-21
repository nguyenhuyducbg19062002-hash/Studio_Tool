package ark.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ark.service.AssetLibraryService;

/** PAM Seedance (18/12/2026): ảnh tạo theo đợt từ cột "ID reference"; mã bước có dấu chấm. */
class PamSeedanceInputsTest {

    @Test
    void inputListKeepsOrder() {
        ScriptReference r = new ScriptReference();
        r.setInputCodes("LOC-K.primary, LOC-K.secondary;LOC-K.space");
        assertEquals(List.of("LOC-K.primary", "LOC-K.secondary", "LOC-K.space"), r.inputList());
        r.setInputCodes(null);
        assertTrue(r.inputList().isEmpty());
    }

    @Test
    void pipelineStepsAreCodesWithADot() {
        ScriptReference r = new ScriptReference();
        r.setCode("LOC-K.space");
        assertTrue(r.isPipelineStep());
        r.setCode("LOC-K.cam-1a2b3c");
        assertTrue(r.isPipelineStep());
        r.setCode("CHAR-ANNA@coat");
        assertFalse(r.isPipelineStep());
        assertEquals(ScriptReference.Kind.LOCATION, ScriptReference.kindOf("LOC-K.space"));
    }

    @Test
    void cameraViewsAreKnownByCode() {
        ScriptReference r = new ScriptReference();
        r.setCode("LOC-NORTHWIND-STALL.view-f4c9b1");
        assertTrue(r.isPamCameraView());
        r.setCode("LOC-K.cam-1a2b3c");
        assertTrue(r.isPamCameraView());
        r.setCode("LOC-K.view-1a2b3c.plan");
        assertFalse(r.isPamCameraView());
        r.setCode("LOC-K.primary");
        assertFalse(r.isPamCameraView());
        r.setCode("LOC-K.space");
        assertFalse(r.isPamCameraView());
    }

    @Test
    void cameraPlansAreDrawnByPamNeverByAi() {
        ScriptReference r = new ScriptReference();
        r.setCode("LOC-K.cam-1a2b3c.plan");
        assertTrue(r.isPamPlan());
        assertTrue(r.isPipelineStep());
        r.setCode("LOC-K.cam-1a2b3c");
        assertFalse(r.isPamPlan());
        // file sơ đồ không bị nhận nhầm là ảnh góc quay cùng tiền tố, và ngược lại
        assertTrue(AssetLibraryService.nameMatchesCode("LOC-K.cam-1a2b3c.plan.png", "LOC-K.cam-1a2b3c.plan"));
        assertFalse(AssetLibraryService.nameMatchesCode("LOC-K.cam-1a2b3c.plan.png", "LOC-K.cam-1a2b3c"));
        assertFalse(AssetLibraryService.nameMatchesCode("LOC-K.cam-1a2b3c.png", "LOC-K.cam-1a2b3c.plan"));
        assertTrue(AssetLibraryService.nameMatchesCode("LOC-K.look-w.png", "LOC-K.look-w"));
    }

    @Test
    void fileNamesMatchStepCodesExactly() {
        assertTrue(AssetLibraryService.nameMatchesCode("LOC-K.space.png", "LOC-K.space"));
        assertTrue(AssetLibraryService.nameMatchesCode("LOC-K.cam-1a2b3c.jpg", "LOC-K.cam-1a2b3c"));
        assertFalse(AssetLibraryService.nameMatchesCode("LOC-K.space.png", "LOC-K"));
        assertFalse(AssetLibraryService.nameMatchesCode("LOC-K.primary.png", "LOC-K"));
    }
}
