package ark.service.access;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import ark.service.LicenseService;

/**
 * Dò mạng bằng cách mở kết nối TCP tới vài nơi của các hãng khác nhau (có nơi gọi thẳng IP để hỏng DNS không bị coi là mất mạng) và
 * máy chủ quản lý; một nơi tới được là có mạng. Không gửi dữ liệu gì.
 */
@Component
public class SocketNetworkProbe implements NetworkProbe {
    static final List<String> INDEPENDENT = List.of("1.1.1.1:443", "8.8.8.8:443", "www.msftconnecttest.com:80", "www.google.com:443");
    private static final int CONNECT_MS = 3_000;
    private static final int TOTAL_MS = 5_000;

    private final List<String> points;
    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "net-probe");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    public SocketNetworkProbe(LicenseService license) {
        this(withServer(license.server()));
    }

    SocketNetworkProbe(List<String> points) {
        this.points = points;
    }

    private static List<String> withServer(String url) {
        URI u = URI.create(url);
        List<String> all = new ArrayList<>(INDEPENDENT);
        all.add(u.getHost() + ":" + (u.getPort() > 0 ? u.getPort() : "http".equals(u.getScheme()) ? 80 : 443));
        return all;
    }

    @Override
    public boolean online() {
        List<Callable<Boolean>> tries = new ArrayList<>();
        for (String p : points) tries.add(() -> connect(p));
        try {
            return pool.invokeAny(tries, TOTAL_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return true;
        } catch (Exception e) { // mọi nơi đều lỗi / hết giờ
            return false;
        }
    }

    private static boolean connect(String point) throws Exception {
        int i = point.lastIndexOf(':');
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(point.substring(0, i), Integer.parseInt(point.substring(i + 1))), CONNECT_MS);
            return true;
        }
    }
}
