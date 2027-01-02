package ark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 02/01/2027: cơ sở dữ liệu chỉ mở trong tiến trình app, không kèm cổng mạng; dữ liệu do bản cũ tạo vẫn mở được. */
class DatabaseUrlTest {
    @TempDir
    Path tmp;

    private String url(Path dir) throws Exception {
        Properties p = new Properties();
        try (var in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) { p.load(in); }
        return p.getProperty("spring.datasource.url").replaceAll("\\$\\{app\\.data-dir:[^}]*}", dir.toString().replace('\\', '/').replace("$", "\\$"));
    }

    @Test
    void openDatabaseHasNoNetworkPort() throws Exception {
        try (Connection c = DriverManager.getConnection(url(tmp), "sa", "")) {
            c.createStatement().execute("create table t(x int)");
            Path lock = tmp.resolve("ark-studio.lock.db");
            assertFalse(Files.exists(lock), "không được mở cổng cơ sở dữ liệu");
        }
    }

    /** Bản cũ bị tắt ngang (không kịp đóng cơ sở dữ liệu) rồi cập nhật lên bản này. */
    @Test
    void databaseLeftByTheOldVersionStillOpens() throws Exception {
        Process old = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dh2.bindAddress=127.0.0.1", "-cp", System.getProperty("java.class.path"), OldApp.class.getName(),
                "jdbc:h2:file:" + tmp.toString().replace('\\', '/') + "/ark-studio;AUTO_SERVER=TRUE;CACHE_SIZE=262144")
                .redirectErrorStream(true).start();
        try (var r = old.inputReader()) {
            assertEquals("san sang", r.readLine());
            assertTrue(Files.exists(tmp.resolve("ark-studio.lock.db")));
            old.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
        }
        try (Connection c = DriverManager.getConnection(url(tmp), "sa", "");
                var rs = c.createStatement().executeQuery("select x from t")) {
            assertTrue(rs.next());
            assertEquals(7, rs.getInt(1));
        }
    }

    static class OldApp {
        public static void main(String[] a) throws Exception {
            Connection c = DriverManager.getConnection(a[0], "sa", "");
            c.createStatement().execute("create table t(x int)");
            c.createStatement().execute("insert into t values(7)");
            c.createStatement().execute("checkpoint sync");
            System.out.println("san sang");
            Thread.sleep(60_000);
        }
    }
}
