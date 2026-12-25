package ark.service.muse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ark.service.MuseAccounts;

/** 25/12/2026: đọc muse-accounts.json lỗi thì không được ghi đè mất tài khoản. */
class MuseAccountsSafeSaveTest {
    @TempDir Path dir;

    @Test
    void corruptFileFallsBackToBackup() throws Exception {
        Path f = dir.resolve("m.json");
        MuseAccounts a = new MuseAccounts(f);
        a.add("Tài khoản A");
        a.add("Tài khoản B"); // lần lưu thứ 2 → bản trước thành .bak
        Files.writeString(f, "{hong", StandardCharsets.UTF_8);
        MuseAccounts again = new MuseAccounts(f);
        assertTrue(again.all().size() >= 2, "đọc lại từ bản sao lưu: " + again.all().size());
    }

    @Test
    void unreadableWithoutBackupNeverOverwrites() throws Exception {
        Path f = dir.resolve("only.json");
        Files.writeString(f, "{\"khong\":\"phai mang\"}", StandardCharsets.UTF_8);
        MuseAccounts a = new MuseAccounts(f);
        assertEquals(0, a.all().size());
        a.add("Mới");
        assertEquals("{\"khong\":\"phai mang\"}", Files.readString(f, StandardCharsets.UTF_8), "file gốc giữ nguyên");
    }
}
