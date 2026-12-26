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

    /** 26/12/2026: máy tắt ngang → file chính và .bak toàn byte 0: dùng bản chụp ngày nếu có, không thì danh sách mới ghi được. */
    @Test
    void zeroFilledUsesDailySnapshot() throws Exception {
        Path f = dir.resolve("z.json");
        MuseAccounts a = new MuseAccounts(f);
        a.add("A");
        a.add("B"); // lần lưu thứ 2 tạo .bak + bản chụp ngày (từ bản có 1 tài khoản A trở lên)
        Files.write(f, new byte[6416]);
        Files.write(f.resolveSibling("z.json.bak"), new byte[6416]);
        MuseAccounts again = new MuseAccounts(f);
        assertTrue(again.all().size() >= 1, "đọc từ bản chụp ngày: " + again.all().size());
    }

    @Test
    void zeroFilledWithoutAnyCopyStartsFreshAndWritable() throws Exception {
        Path f = dir.resolve("z2.json");
        Files.write(f, new byte[6416]);
        Files.write(f.resolveSibling("z2.json.bak"), new byte[6416]);
        MuseAccounts a = new MuseAccounts(f);
        assertEquals(0, a.all().size());
        a.add("Mới");
        assertTrue(Files.readString(f, StandardCharsets.UTF_8).contains("Mới"), "ghi được lại");
        assertTrue(Files.list(dir).anyMatch(p -> p.getFileName().toString().startsWith("z2.json.hong-")), "cất bản hỏng");
    }

    @Test
    void safeFilesWritesDurably() throws Exception {
        Path f = dir.resolve("s.txt");
        ark.config.SafeFiles.writeDurable(f, "xin chào");
        assertEquals("xin chào", Files.readString(f, StandardCharsets.UTF_8));
        ark.config.SafeFiles.writeDurable(f, "lần 2");
        assertEquals("lần 2", Files.readString(f, StandardCharsets.UTF_8));
        assertTrue(Files.list(dir).noneMatch(p -> p.toString().endsWith(".tmp")), "không sót file tạm");
        Files.write(dir.resolve("zero.bin"), new byte[100]);
        assertTrue(ark.config.SafeFiles.zeroFilled(dir.resolve("zero.bin")));
        assertTrue(!ark.config.SafeFiles.zeroFilled(f));
    }
}
