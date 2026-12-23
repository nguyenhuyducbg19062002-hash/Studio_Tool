package ark.service.muse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ark.service.MuseAccounts;

/** Hồ sơ Chrome sống chết cùng tài khoản: tạo khi thêm, xoá hẳn khi xoá; chép VPN từ hồ sơ mẫu; ngày thêm được lưu. */
class MuseProfilesTest {
    @TempDir
    Path home;
    private String oldHome;

    @BeforeEach
    void fakeHome() {
        oldHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
    }

    @AfterEach
    void restoreHome() {
        System.setProperty("user.home", oldHome);
    }

    @Test
    void createThenDeleteRemovesWholeProfile() throws Exception {
        MuseProfiles.create("7");
        Path d = MuseProfiles.dir("7");
        assertTrue(Files.isDirectory(d));
        Files.createDirectories(d.resolve("Default").resolve("Cache"));
        Files.writeString(d.resolve("Default").resolve("Cookies"), "x");
        assertTrue(MuseProfiles.used("7"));
        assertTrue(MuseProfiles.delete("7"));
        assertFalse(Files.exists(d));
    }

    @Test
    void copiesVpnFromTemplateProfile() throws Exception {
        Path tpl = MuseProfiles.dir("2");
        Files.createDirectories(tpl.resolve("Default").resolve("Extensions").resolve(MuseProfiles.VPN_EXT).resolve("1.0"));
        Files.writeString(tpl.resolve("Local State"), "{}");
        MuseAccounts accts = new MuseAccounts(home.resolve("a.json"));
        Path found = MuseProfiles.vpnTemplate(accts.all(), "9");
        assertEquals(tpl, found);
        MuseProfiles.copyVpn(found, "9");
        assertTrue(MuseProfiles.hasVpn("9"));
        assertTrue(Files.isRegularFile(MuseProfiles.dir("9").resolve("Local State")));
    }

    @Test
    void createdAtSavedAndReloaded() {
        Path f = home.resolve("muse.json");
        MuseAccounts a = new MuseAccounts(f);
        long t = a.add("Mới").createdAt;
        assertTrue(t > 0);
        assertEquals(t, new MuseAccounts(f).all().stream().filter(x -> "Mới".equals(x.name)).findFirst().orElseThrow().createdAt);
    }

    @Test
    void oldProfileIsStaleAndVpnKeptAsTemplate() throws Exception {
        Path d = MuseProfiles.dir("5");
        Files.createDirectories(d.resolve("Default").resolve("Extensions").resolve(MuseProfiles.VPN_EXT).resolve("1.0"));
        Files.setAttribute(d, "creationTime", java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() - 86_400_000L));
        assertTrue(MuseProfiles.stale("5", System.currentTimeMillis()), "hồ sơ có từ hôm qua, tài khoản thêm hôm nay → cũ");
        assertFalse(MuseProfiles.stale("5", System.currentTimeMillis() - 2 * 86_400_000L));
        MuseProfiles.keepVpn("5");
        assertTrue(MuseProfiles.deleteDirFully(d));
        MuseAccounts accts = new MuseAccounts(home.resolve("b.json"));
        assertEquals(MuseProfiles.vpnBackup(), MuseProfiles.vpnTemplate(accts.all(), "5"), "VPN vẫn còn để chép");
    }
}
