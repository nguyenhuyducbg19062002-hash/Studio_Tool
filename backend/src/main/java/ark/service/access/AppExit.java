package ark.service.access;

import java.nio.file.Path;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import ark.desktop.DesktopLauncher;
import ark.desktop.DesktopShell;
import ark.service.veo.ChromeLauncher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Tắt hẳn app: đóng cửa sổ + tiến trình con do app mở, đóng DB gọn, rồi thoát. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppExit {
    /** Đóng app gọn mà treo quá mức này thì thoát thẳng (DB tự phục hồi khi mở lại). */
    private static final long FORCE_AFTER_MS = 60_000;

    private final ApplicationContext context;
    private final ObjectProvider<DesktopShell> shell;

    public void exit() {
        log.warn("Tắt app theo luật mất quyền / mất mạng");
        Thread force = new Thread(() -> {
            try {
                Thread.sleep(FORCE_AFTER_MS);
            } catch (InterruptedException e) {
                return;
            }
            Runtime.getRuntime().halt(1);
        }, "access-force-exit");
        force.setDaemon(true);
        force.start();
        shell.ifAvailable(DesktopShell::removeTray);
        // chụp danh sách trước khi đóng app; trình cài bản mới phải chạy tiếp được sau khi app tắt
        List<ProcessHandle> children = ProcessHandle.current().descendants().filter(AppExit::ours).toList();
        int code = SpringApplication.exit(context, () -> 0);
        children.forEach(ProcessHandle::destroyForcibly);
        Path window = DesktopLauncher.home().resolve("webview");
        if (Boolean.getBoolean("ark.desktop")) ChromeLauncher.killWindow(window);
        System.exit(code);
    }

    static boolean ours(ProcessHandle p) {
        String exe = p.info().command().map(c -> Path.of(c).getFileName().toString().toLowerCase(java.util.Locale.ROOT)).orElse("");
        return !exe.startsWith("studiotool-setup") && !exe.equals("explorer.exe");
    }
}
