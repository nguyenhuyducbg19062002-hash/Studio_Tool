package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.dto.JobDto;
import ark.entity.GeneratedFile;
import ark.integration.byteplus.ArkClient;
import ark.integration.byteplus.LinkExpired;
import ark.integration.byteplus.SavedOutput;
import ark.service.veo.FlowVideoService;
import lombok.RequiredArgsConstructor;

/** Trang Tạo ảnh: tải ảnh đã tạo xong về thư viện. Tách khỏi lúc gửi, nên tải hỏng bao nhiêu lần cũng không trả tiền lần hai. */
@Service
@RequiredArgsConstructor
public class ImageFetcher {
    private static final long[] WAIT_MS = {1000, 3000, 6000};
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final Pattern EXT = Pattern.compile("\\.(png|jpe?g|webp)(?:\\?|$)", Pattern.CASE_INSENSITIVE);
    /** Link của Google Flow ghi kèm tài khoản đã tạo: "flow:&lt;id&gt;:&lt;link&gt;" (có ảnh phải dùng cookie tài khoản đó mới tải được). */
    private static final Pattern FLOW = Pattern.compile("flow:(\\d+):(.+)");

    private final Config config;
    private final FileLibraryService fileLibrary;
    private final FlowVideoService flow;
    private final JobService jobs;

    public static String flowLink(Long account, String url) {
        return "flow:" + account + ":" + url;
    }

    /** Tải mọi ảnh đang chờ của job. Ảnh nào hỏng thì vẫn tải nốt các ảnh còn lại rồi mới báo lỗi. */
    public void fetch(JobContext ctx, String model, String prompt) throws Exception {
        Path dir = config.outputDir().resolve("images");
        Files.createDirectories(dir);
        Exception failed = null;
        int i = 0;
        for (String link : List.copyOf(ctx.getLinks())) {
            if (ctx.isCancelled()) throw new InterruptedException("cancel");
            Matcher own = FLOW.matcher(link), ext = EXT.matcher(link);
            boolean isFlow = own.matches();
            String name = (isFlow ? "flow_" : "IMG_") + LocalDateTime.now().format(STAMP) + "_" + ctx.getId() + "_";
            String dot = "." + (ext.find() ? ext.group(1).toLowerCase() : isFlow ? "jpg" : "jpeg");
            Path target;
            do target = dir.resolve(name + ++i + dot); while (Files.exists(target)); // nhiều ảnh trong một giây: không đè nhau
            try {
                download(ctx, isFlow ? own.group(2) : link, isFlow ? Long.valueOf(own.group(1)) : null, target);
            } catch (IOException | RuntimeException e) {
                ctx.log("Chưa tải được ảnh: " + e);
                failed = e;
                continue;
            }
            GeneratedFile f = fileLibrary.record(new SavedOutput(target, isFlow ? null : link), model, prompt, null, ctx.getId());
            ctx.fetched(link, f);
            ctx.log("Đã lưu " + target.getFileName());
        }
        if (failed != null) throw failed;
    }

    public JobDto fetchAgain(String jobId) {
        return jobs.fetchAgain(jobId, r -> ctx -> {
            ctx.log("Tải lại ảnh đã tạo (không gửi mới)…");
            fetch(ctx, r.getModel(), r.getPrompt());
        });
    }

    private void download(JobContext ctx, String url, Long account, Path target) throws IOException, InterruptedException {
        for (int n = 0; ; n++) {
            try {
                if (account != null) flow.download(url, target, account);
                else ArkClient.from(config).download(url, target);
                return;
            } catch (LinkExpired e) {
                throw e;
            } catch (IOException e) {
                if (n >= WAIT_MS.length || ctx.isCancelled()) throw e;
                ctx.log("Tải ảnh lỗi, thử lại sau " + WAIT_MS[n] / 1000 + " giây…");
                Thread.sleep(WAIT_MS[n]);
            }
        }
    }
}
