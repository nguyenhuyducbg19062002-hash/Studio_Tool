package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import ark.integration.byteplus.Json;
import ark.integration.byteplus.Models;
import ark.integration.flow.FlowImageRequests;

/** Danh sách model tự cập nhật: catalog GitHub cho model ảnh Flow, bảng giá 888API cho model ảnh 888API. */
class ModelCatalogTest {
    private final ModelCatalogService catalog = new ModelCatalogService(null, "http://localhost:1/none", "target/none.json");

    @AfterEach
    void restore() {
        FlowImageRequests.apply(FlowImageRequests.BUILT_IN, FlowImageRequests.BUILT_IN_DEFAULT);
    }

    @Test
    void catalogInRepoIsValid() throws Exception {
        String json = Files.readString(Path.of("../models/catalog.json"));
        assertTrue(catalog.apply(json));
        assertEquals("banana-2.1", FlowImageRequests.defaultModel());
        assertEquals("BELUGA", FlowImageRequests.model("banana-2.1").key());
    }

    @Test
    void newFlowModelFromCatalogIsUsedWithoutAppUpdate() {
        assertTrue(catalog.apply("""
                {"updated":"2026-12-20","flowImage":{"default":"banana-3","models":[
                  {"id":"banana-3","name":"Nano Banana 3","key":"NEW_KEY_3","thinking":true},
                  {"id":"banana-2.1","name":"Banana 2.1","key":"BELUGA"}]}}"""));
        assertEquals("banana-3", FlowImageRequests.defaultModel());
        FlowImageRequests.ImageModel m = FlowImageRequests.model("banana-3");
        assertEquals("NEW_KEY_3", m.key());
        List<?> item = (List<?>) ((List<?>) FlowImageRequests.image("cat", m, "high", 3, List.of(), 1, "r", "w", "p", "t", "b").get(1)).get(0);
        assertEquals("NEW_KEY_3", item.get(5));
        assertEquals(4, item.get(14)); // mức suy nghĩ cao
        assertEquals("banana-3", FlowImageRequests.model("khong-co").id()); // mã lạ → mặc định mới
    }

    @Test
    void badCatalogKeepsCurrentList() {
        int before = FlowImageRequests.all().size();
        assertFalse(catalog.apply("{\"flowImage\":{\"models\":[{\"id\":\"x\",\"key\":\"bad key!\"}]}}"));
        assertEquals(before, FlowImageRequests.all().size());
    }

    @Test
    void retiredFlowModelSwitchesToReplacement() {
        FlowImageRequests.apply(List.of(
                new FlowImageRequests.ImageModel("banana-2.1", "Banana 2.1", "BELUGA", ""),
                new FlowImageRequests.ImageModel("banana-pro", "Banana Pro", "GEM_PIX_2", "", false, "2000-01-01", "banana-2.1")),
                "banana-pro");
        assertEquals("banana-2.1", FlowImageRequests.defaultModel());
        assertEquals("BELUGA", FlowImageRequests.model("banana-pro").key());
        assertTrue(FlowImageRequests.models().stream().noneMatch(m -> m.id().equals("banana-pro")));
    }

    @Test
    void builtInBananaProStillWorksBefore22December() {
        assertEquals("GEM_PIX_2", FlowImageRequests.model("banana-pro").key());
    }

    @Test
    @SuppressWarnings("unchecked")
    void api888ImageModelsComeFromPricing() {
        Map<String, Object> pricing = (Map<String, Object>) Json.parse("""
                {"data":[
                 {"model_name":"gpt-image-2.6-flare","tags":"image,gpt","model_price":0.03,
                  "specs":{"type":"image","resolutions":["1K"],"max_images":14}},
                 {"model_name":"gpt-image-2","specs":{"type":"image","resolutions":["2K","4K"]}},
                 {"model_name":"midjourney-v8.2","specs":{"type":"image","output_layout":"grid_2x2"}},
                 {"model_name":"seedance-x","specs":{"type":"video"}}]}""");
        List<Models.ImageModel> l = Api888ModelSpecs.mergeLiveImages(pricing);
        assertEquals("888API · GPT Image 2 (ChatGPT) – 0.05 元/ảnh", l.get(0).name()); // model đã biết: đứng đầu, giữ tên cũ
        Models.ImageModel flare = l.get(1);
        assertEquals("888:gpt-image-2.6-flare", flare.id()); // model mới trong bảng giá → tự có
        assertTrue(flare.name().contains("ChatGPT"));
        assertEquals(List.of("1K"), flare.sizes());
        assertEquals(14, flare.maxRefs());
        assertTrue(l.stream().noneMatch(m -> m.id().contains("midjourney") || m.id().contains("seedance")));
        assertTrue(l.stream().anyMatch(m -> m.id().equals("888:gpt-image-2.6") && m.name().contains("OFF")));
    }

    @Test
    void unknown888ModelIsNotSwappedForSeedream() {
        Models.ImageModel m = Api888Service.imageModel("888:gpt-image-9");
        assertNotNull(m);
        assertEquals("888:gpt-image-9", m.id());
    }
}
