package ark.testing;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import ark.service.access.NetworkProbe;

/** Mọi test chạy app: coi như có mạng, không mở kết nối nào ra ngoài (bản thật dò cả máy chủ quản lý). */
@Component
@Primary
public class NoNetworkProbe implements NetworkProbe {
    @Override
    public boolean online() {
        return true;
    }
}
