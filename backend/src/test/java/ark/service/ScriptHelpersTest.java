package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Các hàm thuần (không cần Spring / mạng) của bộ chạy kịch bản. */
class ScriptHelpersTest {

    @Test
    void outputModerationIsRetriable() {
        assertTrue(ClipErrorPolicy.isOutputModeration("OutputVideoSensitiveContentDetected"));
        assertTrue(ClipErrorPolicy.isOutputModeration("OutputAudioSensitiveContentDetected"));
        // bản quyền / giả mạo lặp lại y hệt → không thử lại
        assertFalse(ClipErrorPolicy.isOutputModeration("OutputVideoSensitiveContentDetected.PolicyViolation"));
        assertFalse(ClipErrorPolicy.isOutputModeration("InputImageSensitiveContentDetected.PrivacyInformation"));
        assertFalse(ClipErrorPolicy.isOutputModeration("InputTextSensitiveContentDetected"));
        assertFalse(ClipErrorPolicy.isOutputModeration(null));
    }

    @Test
    void moderationHintDependsOnAudioOrVideo() {
        assertTrue(ClipErrorPolicy.outputModerationHint("OutputAudioSensitiveContentDetected").contains("âm thanh"));
        assertTrue(ClipErrorPolicy.outputModerationHint("OutputVideoSensitiveContentDetected").contains("prompt"));
    }

    @Test
    void blockAnalyzerFindsCodeAndSkipsImageProblems() {
        assertEquals("OutputVideoSensitiveContentDetected", ScriptBlockAnalyzer.codeIn(
                "Bị kiểm duyệt chặn cả 3 lần: Task failed: OutputVideoSensitiveContentDetected – The request failed"));
        assertEquals("InputTextSensitiveContentDetected.PolicyViolation",
                ScriptBlockAnalyzer.codeIn("Bị từ chối: InputTextSensitiveContentDetected.PolicyViolation: copyright"));
        assertEquals(null, ScriptBlockAnalyzer.codeIn("Hết 3 lần thử: timeout"));
        assertTrue(ScriptBlockAnalyzer.isContentBlock("OutputAudioSensitiveContentDetected"));
        assertTrue(ScriptBlockAnalyzer.isContentBlock("InputTextSensitiveContentDetected"));
        // ảnh có mặt người thật: lỗi do ảnh, không do chữ → không phân tích prompt
        assertFalse(ScriptBlockAnalyzer.isContentBlock("InputImageSensitiveContentDetected.PrivacyInformation"));
        assertFalse(ScriptBlockAnalyzer.isContentBlock("RateLimitExceeded"));
    }

    @Test
    void missingAssetsParsesIdsOnce() {
        String msg = "The specified asset asset-20261111-ab12-mh7gc is not found; "
                + "the specified asset asset-20261111-cd34-xx9 is not found; asset asset-20261111-ab12-mh7gc is not found";
        assertEquals(List.of("asset-20261111-ab12-mh7gc", "asset-20261111-cd34-xx9"), ClipErrorPolicy.missingAssets(msg));
        assertTrue(ClipErrorPolicy.missingAssets(null).isEmpty());
        assertTrue(ClipErrorPolicy.missingAssets("InvalidParameter").isEmpty());
    }

    @Test
    void promptCleanStripsThinkingMarkdownAndQuotes() {
        assertEquals("A woman in a red coat", ScriptPromptWriter.clean("<think>hmm</think>\n```text\nPrompt: \"A woman in a red coat\"\n```"));
        assertEquals("Plain prompt", ScriptPromptWriter.clean("Final Seedream prompt: Plain prompt"));
        assertEquals("", ScriptPromptWriter.clean(null));
    }

    @Test
    void fileNameMatchesCode() {
        String code = "CHAR_YVO_NAVYTEE_01";
        assertTrue(AssetLibraryService.nameMatchesCode("CHAR_YVO_NAVYTEE_01.png", code));
        assertTrue(AssetLibraryService.nameMatchesCode("char_yvo_navytee_01_v2.jpg", code));
        assertTrue(AssetLibraryService.nameMatchesCode("CHAR_YVO_NAVYTEE_01 final.jpg", code));
        assertFalse(AssetLibraryService.nameMatchesCode("CHAR_YVO_NAVYTEE_012.png", code));
        assertFalse(AssetLibraryService.nameMatchesCode("CHAR_YVO_NAVYTEE_01_back.png", code));
        assertFalse(AssetLibraryService.nameMatchesCode(null, code));
    }

    @Test
    void ketQuaFormatHelpers() {
        assertEquals("001", ScriptImportService.segmentCode("1"));
        assertEquals("029", ScriptImportService.segmentCode("29.0"));
        assertEquals("207", ScriptImportService.segmentCode("207"));
        assertEquals("Bitsy Hollister – society cocktail dress", ScriptImportService.annotationName(
                "Bitsy Hollister · trang phục: society cocktail dress · màu: dress: fuchsia silk · mã cũ: CHAR-BITSY"));
        assertEquals(ark.entity.ScriptReference.Kind.CHARACTER, ark.entity.ScriptReference.kindOf("CHAR-DANIEL-2"));
        assertEquals(ark.entity.ScriptReference.Kind.LOCATION, ark.entity.ScriptReference.kindOf("LOC-8"));
        assertEquals(ark.entity.ScriptReference.Kind.PROP, ark.entity.ScriptReference.kindOf("PROP-2"));
    }

    @Test
    void voiceOnlyCharacterNeedsNoImage() {
        assertTrue(ScriptImportService.onlyVoice("CHAR_ELI's voice over the phone says: {Coming.}", "CHAR_ELI"));
        assertTrue(ScriptImportService.onlyVoice("The voice of CHAR_LOR continues.", "CHAR_LOR"));
        assertFalse(ScriptImportService.onlyVoice("CHAR_LOR's voice says hi. CHAR_LOR walks in.", "CHAR_LOR"));
        assertFalse(ScriptImportService.onlyVoice("Walk down the CHAR_STR at night", "CHAR_STR"));
        // Kịch bản S12_10: giọng ngoài khung ghi "An off-screen voice (CHAR_X) says:"
        assertTrue(ScriptImportService.onlyVoice("An off-screen voice (CHAR_WAL) says: {Merry Christmas.}", "CHAR_WAL"));
        assertTrue(ScriptImportService.onlyVoice("An off-screen voice (CHAR_DR) says: {A.} Then an off-screen voice ( CHAR_DR ) says: {B.}",
                "CHAR_DR"));
        assertFalse(ScriptImportService.onlyVoice("An off-screen voice (CHAR_DR) says: {A.} CHAR_ISA turns toward CHAR_DR.", "CHAR_DR"));
    }

    @Test
    void dayLocationEditsNightImage() {
        assertEquals("LOC_05_DINER_NIGHT", ScriptImportService.editedFrom(
                "ẢNH MỚI: tạo bằng cách SỬA CHÍNH ẢNH LOC_05_DINER_NIGHT — giữ nguyên góc máy, bố cục"));
        assertEquals(null, ScriptImportService.editedFrom("Hành lang chung cư cũ hẹp tầng ba"));
        assertEquals(null, ScriptImportService.editedFrom(null));
        ark.entity.ScriptReference loc = new ark.entity.ScriptReference();
        loc.setKind(ark.entity.ScriptReference.Kind.LOCATION);
        assertEquals(ScriptImageRunner.SAME_SET_NOTE, ScriptImageRunner.baseNote(loc));
        loc.setKind(ark.entity.ScriptReference.Kind.CHARACTER);
        assertEquals(ScriptImageRunner.OUTFIT_NOTE, ScriptImageRunner.baseNote(loc));
    }

    @Test
    void longClipsPickSeedance25() {
        assertEquals(ScriptImportService.DEFAULT_MODEL, ScriptImportService.defaultModel(15));
        assertEquals(ScriptImportService.LONG_MODEL, ScriptImportService.defaultModel(16));
        assertEquals(ScriptImportService.LONG_MODEL, ScriptImportService.defaultModel(20));
    }

    @Test
    void botsdImageTypeFromContent() {
        assertEquals("image/png", ScriptRunner.imageMime(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, "a.jpg"));
        assertEquals("image/jpeg", ScriptRunner.imageMime(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}, "a.png"));
        assertEquals("image/webp", ScriptRunner.imageMime("RIFF0000WEBPVP8 ".getBytes(), "a.bin"));
        assertEquals(null, ScriptRunner.imageMime(new byte[] {1, 2, 3}, "a.bmp"));
    }
}
