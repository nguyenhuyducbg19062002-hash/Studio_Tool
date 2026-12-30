package ark.service.upscale;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Máy có card NVIDIA RTX (nhân Tensor, compute capability ≥ 7.5 = Turing / RTX 20 trở lên) không – điều kiện của
 * RTX Video Super Resolution. Hỏi nvidia-smi một lần rồi nhớ.
 */
final class GpuInfo {
    private static volatile Boolean rtx;
    private static volatile String name;

    private GpuInfo() {}

    static boolean rtx() {
        if (rtx == null) detect();
        return rtx;
    }

    static String name() {
        if (rtx == null) detect();
        return name;
    }

    private static synchronized void detect() {
        if (rtx != null) return;
        boolean ok = false;
        String n = null;
        try {
            Process p = new ProcessBuilder("nvidia-smi", "--query-gpu=name,compute_cap", "--format=csv,noheader")
                    .redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0) {
                for (String line : out.split("\\R")) {
                    String[] parts = line.split(",");
                    if (parts.length < 2) continue;
                    double cap = Double.parseDouble(parts[1].trim());
                    if (cap >= 7.5) {
                        ok = true;
                        n = parts[0].trim();
                        break;
                    }
                }
            }
        } catch (Exception e) {
            // không có card NVIDIA / chưa cài driver
        }
        name = n;
        rtx = ok;
    }
}
