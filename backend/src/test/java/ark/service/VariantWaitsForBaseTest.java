package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import ark.config.Config;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.entity.ScriptReference.ImageStatus;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;

/**
 * Ảnh biến thể (CHAR-X-2) không được tạo khi ảnh gốc (CHAR-X-1) chưa có ảnh đã duyệt — kể cả khi ảnh gốc không còn
 * "đang tạo" (vd bị Google Flow THROTTLED rồi rơi khỏi hàng). Trước đây biến thể chạy luôn, không kèm mặt → ra người khác
 * (IDEA _05_12_01, 06/12/2026).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:variant-wait;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class VariantWaitsForBaseTest {
    @TestConfiguration
    static class FakeConfig {
        @Bean
        @Primary
        Config testConfig() throws java.io.IOException {
            Config c = mock(Config.class);
            when(c.apiKey()).thenReturn("test-key");
            when(c.baseUrl()).thenReturn("http://127.0.0.1:9"); // cổng đóng – không gọi được BytePlus
            when(c.outputDir()).thenReturn(java.nio.file.Files.createTempDirectory("ark-test-out"));
            when(c.accessKey()).thenReturn("");
            when(c.secretKey()).thenReturn("");
            when(c.assetGroup()).thenReturn("");
            when(c.projectName()).thenReturn("");
            return c;
        }
    }

    @MockBean ScriptRunner videoRunner;

    @Autowired ScriptImageRunner imageRunner;
    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptReferenceRepository references;

    @org.junit.jupiter.api.BeforeEach
    void signedIn(@Autowired ark.service.access.WorkGate gate) {
        gate.open();
    }

    @Test
    void variantWaitsWhileBaseHasNoApprovedImage() {
        ScriptProject p = new ScriptProject();
        p.setName("Test");
        p.setFolder("test");
        p.setModel("dreamina-seedance-2-0-mini-260615");
        p.setResolution("720p");
        p.setRatio("16:9");
        Long pid = projects.save(p).getId();

        ScriptReference base = new ScriptReference();
        base.setProjectId(pid);
        base.setCode("CHAR-ZORA-1");
        base.setKind(ScriptReference.Kind.CHARACTER);
        base.setImagePrompt("base");
        base.setImageStatus(ImageStatus.NONE); // tạo lỗi (THROTTLED hết lượt thử), chưa có ảnh
        base.setImageError("Google Flow: THROTTLED");
        references.save(base);

        ScriptReference variant = new ScriptReference();
        variant.setProjectId(pid);
        variant.setCode("CHAR-ZORA-2");
        variant.setKind(ScriptReference.Kind.CHARACTER);
        variant.setIdentityCode("CHAR-ZORA-1");
        variant.setImagePrompt("variant");
        variant.setImageStatus(ImageStatus.PENDING);
        Long vid = references.save(variant).getId();

        imageRunner.dispatch();

        ScriptReference after = references.findById(vid).orElseThrow();
        assertEquals(ImageStatus.PENDING, after.getImageStatus());
        assertTrue(after.getImageError() != null && after.getImageError().startsWith("Chờ ảnh gốc CHAR-ZORA-1"), after.getImageError());
    }
    /** 07/12/2026: mã gốc không có trong dự án → biến thể không được tạo (trước đây tạo luôn, không kèm mặt). */
    @Test
    void variantWithoutBaseInProjectIsNotGenerated() {
        ScriptProject p = new ScriptProject();
        p.setName("Test2");
        p.setFolder("test2");
        p.setModel("dreamina-seedance-2-0-mini-260615");
        p.setResolution("720p");
        p.setRatio("16:9");
        Long pid = projects.save(p).getId();

        ScriptReference variant = new ScriptReference();
        variant.setProjectId(pid);
        variant.setCode("CHAR-CALEB-2");
        variant.setKind(ScriptReference.Kind.CHARACTER);
        variant.setIdentityCode("CHAR-CALEB-1");
        variant.setImagePrompt("variant");
        variant.setImageStatus(ImageStatus.PENDING);
        Long vid = references.save(variant).getId();

        imageRunner.dispatch();

        ScriptReference after = references.findById(vid).orElseThrow();
        assertEquals(ImageStatus.PENDING, after.getImageStatus());
        assertTrue(after.getImageError() != null && after.getImageError().startsWith("Không có ảnh gốc CHAR-CALEB-1"), after.getImageError());
    }
}
