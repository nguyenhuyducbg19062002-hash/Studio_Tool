package ark.service.muse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.Iterator;
import java.util.stream.Stream;

import ark.service.MuseAccounts;
import ark.service.veo.ChromeCdp;
import lombok.extern.slf4j.Slf4j;

/**
 * Hồ sơ Chrome của tài khoản Muse trên đĩa ({@code ~/.studio-tool/muse-chrome[-id]}): tạo cùng lúc thêm tài khoản, xoá cùng lúc
 * xoá tài khoản, chép Urban VPN từ hồ sơ mẫu. Chỉ làm việc với thư mục – phần điều khiển Chrome nằm ở MuseService.
 */
@Slf4j
public final class MuseProfiles {
    /** Mã extension Urban VPN trên Chrome Web Store. */
    public static final String VPN_EXT = "eppiocemhmnlbhjplcgkofciiegomcon";
    /** Các phần của hồ sơ cần chép để mang theo Urban VPN (+ cấu hình nước US). */
    private static final String[] VPN_PARTS = {"Local State", "Default/Extensions", "Default/Local Extension Settings",
            "Default/Secure Preferences", "Default/Preferences"};

    private MuseProfiles() {}

    public static Path dir(String acct) {
        return MuseAccounts.profileDir(acct);
    }

    /** Hồ sơ đã được Chrome dùng (có thư mục Default). */
    public static boolean used(String acct) {
        return Files.isDirectory(dir(acct).resolve("Default"));
    }

    /** Hồ sơ đã cài Urban VPN. */
    public static boolean hasVpn(String acct) {
        return hasVpn(dir(acct));
    }

    public static boolean hasVpn(Path profile) {
        return Files.isDirectory(profile.resolve("Default").resolve("Extensions").resolve(VPN_EXT));
    }

    /** Tạo thư mục hồ sơ cho tài khoản mới (Chrome điền nội dung lần mở đầu). */
    public static void create(String acct) {
        try {
            Files.createDirectories(dir(acct));
        } catch (IOException e) {
            log.warn("Không tạo được hồ sơ Muse {}: {}", acct, e.toString());
        }
    }

    /** Lúc tạo hồ sơ (để sắp xếp tài khoản cũ chưa ghi ngày tạo); 0 nếu chưa có hồ sơ. */
    public static long createdAt(String acct) {
        try {
            Path d = dir(acct);
            return Files.isDirectory(d) ? Files.readAttributes(d, BasicFileAttributes.class).creationTime().toMillis() : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    /** Hồ sơ đã cài Urban VPN để làm mẫu chép: ưu tiên tài khoản đã đăng ký, rồi mọi hồ sơ muse-chrome* trên đĩa. */
    public static Path vpnTemplate(Iterable<MuseAccounts.Account> accounts, String exceptAcct) {
        Path exceptDir = exceptAcct == null ? null : dir(exceptAcct);
        for (MuseAccounts.Account a : accounts) if (!a.id.equals(exceptAcct) && hasVpn(a.id)) return dir(a.id);
        if (hasVpn(vpnBackup())) return vpnBackup();
        Path base = Path.of(System.getProperty("user.home"), ".studio-tool");
        try (Stream<Path> s = Files.list(base)) {
            for (Iterator<Path> it = s.iterator(); it.hasNext();) {
                Path p = it.next();
                String n = p.getFileName().toString();
                if ((n.equals("muse-chrome") || n.startsWith("muse-chrome-")) && !p.equals(exceptDir) && hasVpn(p)) return p;
            }
        } catch (IOException ignored) {
            // không liệt kê được
        }
        return null;
    }

    /**
     * Hồ sơ Chrome Muse trên đĩa không thuộc tài khoản nào (tài khoản xoá ở bản cũ không xoá hồ sơ). Chỉ tính đúng tên
     * muse-chrome / muse-chrome-&lt;số&gt; – thư mục người dùng tự đổi tên (vd muse-chrome-4.cu-19-12) không đụng tới.
     */
    public static java.util.List<Path> orphans(Iterable<MuseAccounts.Account> accounts) {
        java.util.Set<Path> owned = new java.util.HashSet<>();
        for (MuseAccounts.Account a : accounts) owned.add(dir(a.id).toAbsolutePath().normalize());
        java.util.List<Path> out = new java.util.ArrayList<>();
        Path base = Path.of(System.getProperty("user.home"), ".studio-tool");
        try (Stream<Path> s = Files.list(base)) {
            for (Iterator<Path> it = s.iterator(); it.hasNext();) {
                Path p = it.next();
                String n = p.getFileName().toString();
                if (Files.isDirectory(p) && n.matches("muse-chrome(-[0-9]+)?") && !owned.contains(p.toAbsolutePath().normalize())) out.add(p);
            }
        } catch (IOException ignored) {
            // không liệt kê được
        }
        return out;
    }

    /** Xoá hẳn một thư mục hồ sơ (đóng Chrome của nó trước, thử lại khi Windows khoá file). */
    public static boolean deleteDirFully(Path d) {
        close(d);
        for (int i = 0; i < 6 && Files.exists(d); i++) {
            if (i > 0) sleep(1000);
            deleteDir(d);
        }
        return !Files.exists(d);
    }

    /** Bản lưu Urban VPN (giữ lại khi xoá hồ sơ cũ có VPN) để vẫn chép được sang hồ sơ mới. */
    public static Path vpnBackup() {
        return Path.of(System.getProperty("user.home"), ".studio-tool", "muse-vpn-template");
    }

    /** Hồ sơ có từ TRƯỚC khi thêm tài khoản (của tài khoản đã xoá ở bản cũ) → còn nhớ đăng nhập Muse của người khác. */
    public static boolean stale(String acct, long accountCreatedAt) {
        long made = createdAt(acct);
        return accountCreatedAt > 0 && made > 0 && made < accountCreatedAt - 120_000L;
    }

    /** Chép Urban VPN của hồ sơ sang bản lưu (nếu chưa có) trước khi xoá hồ sơ đó. */
    public static void keepVpn(String acct) {
        try {
            if (!hasVpn(acct) || hasVpn(vpnBackup())) return;
            Path src = dir(acct);
            for (String rel : VPN_PARTS) copyTree(src.resolve(rel.replace("/", java.io.File.separator)),
                    vpnBackup().resolve(rel.replace("/", java.io.File.separator)));
        } catch (IOException e) {
            log.warn("Không lưu được Urban VPN của hồ sơ {}: {}", acct, e.toString());
        }
    }

    /**
     * Chép Urban VPN của hồ sơ {@code src} (Chrome đã đóng) sang bản lưu muse-vpn-template nếu chưa có. Chép vào thư mục tạm
     * rồi đổi tên → bản lưu không bao giờ dở dang.
     */
    public static void saveBackup(Path src) {
        Path dst = vpnBackup();
        if (src.equals(dst) || hasVpn(dst) || !hasVpn(src)) return;
        Path tmp = dst.resolveSibling(dst.getFileName() + ".dang-chep");
        try {
            deleteDir(tmp);
            for (String rel : VPN_PARTS) copyTree(src.resolve(rel.replace("/", java.io.File.separator)),
                    tmp.resolve(rel.replace("/", java.io.File.separator)));
            deleteDir(dst);
            Files.move(tmp, dst);
            log.info("Đã lưu Urban VPN từ {} sang {}", src.getFileName(), dst.getFileName());
        } catch (IOException e) {
            log.warn("Không lưu được bản Urban VPN từ {}: {}", src, e.toString());
            deleteDir(tmp);
        }
    }

    /** Chrome đang mở hồ sơ này (cần đóng trước khi chép / xoá). */
    public static boolean running(Path profile) {
        return ChromeCdp.attach(profile) != null;
    }

    /** Đóng êm Chrome đang mở hồ sơ {@code profile} (để chép / xoá không bị khoá file). */
    public static void close(Path profile) {
        ChromeCdp c = ChromeCdp.attach(profile);
        if (c != null) c.close();
    }

    /** Chép Urban VPN từ hồ sơ mẫu {@code src} sang hồ sơ của tài khoản. */
    public static void copyVpn(Path src, String acct) throws IOException {
        Path dst = dir(acct);
        for (String rel : VPN_PARTS) copyTree(src.resolve(rel.replace("/", java.io.File.separator)), dst.resolve(rel.replace("/", java.io.File.separator)));
    }

    /**
     * Xoá hẳn hồ sơ (đóng Chrome của nó trước). Windows hay khoá file vài giây sau khi Chrome tắt → thử lại tối đa 6 lần.
     *
     * @return true nếu thư mục không còn
     */
    public static boolean delete(String acct) {
        Path d = dir(acct);
        if (!Files.exists(d)) return true;
        close(d);
        for (int i = 0; i < 6 && Files.exists(d); i++) {
            if (i > 0) sleep(1000);
            deleteDir(d);
        }
        boolean gone = !Files.exists(d);
        if (!gone) log.warn("Hồ sơ Muse {} chưa xoá hết ({}) – còn file bị khoá", acct, d);
        return gone;
    }

    /** Xoá cả thư mục, bỏ qua file đang bị khoá. */
    public static void deleteDir(Path dir) {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // file đang bị khoá, bỏ qua
                }
            });
        } catch (IOException e) {
            log.debug("deleteDir {}: {}", dir, e.toString());
        }
    }

    static void copyTree(Path src, Path dst) throws IOException {
        if (!Files.exists(src)) return;
        if (Files.isDirectory(src)) {
            try (Stream<Path> walk = Files.walk(src)) {
                for (Iterator<Path> it = walk.iterator(); it.hasNext();) {
                    Path p = it.next();
                    Path target = dst.resolve(src.relativize(p).toString());
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        } else {
            Files.createDirectories(dst.getParent());
            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
