package ark.service.veo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import ark.dto.VeoAccountDto;
import ark.dto.VeoAccountRequest;
import ark.entity.VeoAccount;
import ark.repository.VeoAccountRepository;

/** Tài khoản Veo: cookie nằm ngoài DB và không lộ qua DTO; nhập từ accounts.json của Vidora. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:veo-accounts;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.veo-dir=${java.io.tmpdir}/studio-tool-test-veo"
})
class VeoAccountServiceTest {
    @Autowired VeoAccountService service;
    @Autowired VeoAccountRepository repo;
    @Autowired VeoCookieStore cookies;

    @BeforeEach
    void clean() throws Exception {
        for (VeoAccount a : repo.findAll()) cookies.delete(a.getId());
        repo.deleteAll();
    }

    private static VeoAccountRequest req(String name, String type, String cookie) {
        VeoAccountRequest r = new VeoAccountRequest();
        r.setName(name);
        r.setType(type);
        r.setCookie(cookie);
        return r;
    }

    @Test
    void cookieStaysOutOfDbAndDto() throws Exception {
        VeoAccountDto d = service.create(req("acc1", "ULTRA", "Cookie: SID=abc;\n HSID = x=y "));
        assertTrue(d.cookieSet());
        assertEquals(VeoAccount.Type.ULTRA, d.type());
        assertEquals("SID=abc; HSID=x=y", service.cookie(d.id()));
        assertFalse(d.toString().contains("abc"));
        assertTrue(Files.isRegularFile(cookies.dir().resolve(d.id() + ".txt")));

        // sửa không gửi cookie → giữ cookie cũ; gửi cookie mới → trạng thái về UNKNOWN
        VeoAccountRequest rename = new VeoAccountRequest();
        rename.setName("acc1-moi");
        assertEquals("acc1-moi", service.update(d.id(), rename).name());
        assertEquals("SID=abc; HSID=x=y", service.cookie(d.id()));

        service.delete(d.id());
        assertNull(service.cookie(d.id()));
    }

    @Test
    void rejectsDuplicateNameAndBadCookie() throws Exception {
        service.create(req("acc", "PRO", null));
        assertThrows(IllegalArgumentException.class, () -> service.create(req("ACC", "PRO", null)));
        assertThrows(IllegalArgumentException.class, () -> service.create(req("acc2", "PRO", "không có dấu bằng")));
    }

    @Test
    void importsVidoraAccounts() throws Exception {
        Path dir = Files.createTempDirectory("vidora");
        Path file = dir.resolve("data").resolve("default_user").resolve("accounts.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                {"Pro 1": {"type": "pro", "cookie": "SID=1; HSID=2"},
                 "Ultra A": {"type": "ultra", "cookie": "SID=3", "status": "expired"},
                 "Free": {"type": "normal"}}
                """, StandardCharsets.UTF_8);
        service.create(req("Pro 1", "FREE", null));

        Map<String, Object> r = service.importVidora(dir.toString()); // thư mục Vidora
        assertEquals(2, r.get("added"));
        assertEquals(1, r.get("updated"));
        VeoAccount pro = repo.findByNameIgnoreCase("pro 1").orElseThrow();
        assertEquals(VeoAccount.Type.PRO, pro.getType());
        assertEquals("SID=1; HSID=2", service.cookie(pro.getId()));
        VeoAccount ultra = repo.findByNameIgnoreCase("Ultra A").orElseThrow();
        assertEquals(VeoAccount.Status.EXPIRED, ultra.getStatus());
        assertEquals(VeoAccount.Type.FREE, repo.findByNameIgnoreCase("Free").orElseThrow().getType());
    }
}
