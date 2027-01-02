package ark.service.veo;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

import org.springframework.stereotype.Service;

import ark.entity.VeoUpload;
import ark.integration.byteplus.Json;
import ark.integration.flow.FlowErrors;
import ark.integration.flow.FlowException;
import ark.integration.flow.FlowImages;
import ark.integration.flow.FlowSession;
import ark.integration.flow.FlowVideoRequests;
import ark.repository.VeoUploadRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tạo video Veo trên Google Flow bằng một tài khoản (bước 5–6 kế hoạch 2.0, theo generateVideoLogic / pollFlowVideo của Vidora):
 * tải ảnh tham chiếu (nhớ theo tài khoản + project + nội dung) → gửi RPC tạo video kèm captcha → hỏi as29s / jwpduf tới khi
 * có link → tải video.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowVideoService {
    private static final long POLL_MS = 2_000;
    private static final long NET_RETRY_MS = 3_000;

    private final FlowSessionService sessions;
    private final FlowCaptchaService captcha;
    private final VeoUploadRepository uploads;
    private final FlowRpcGate gate;
    /** Một lượt theo dõi; quá thì nhả tài khoản, lượt sau hỏi tiếp đúng video đó. */
    @org.springframework.beans.factory.annotation.Value("${app.flow-video-max-wait-ms:480000}")
    private long maxWaitMs = 480_000;

    /** Yêu cầu tạo một video. model: veo_3_lite / veo_3_1_t2v_lite_low_priority / omi-1.2. */
    public record Request(String prompt, String model, String ratio, int seconds, List<Path> images) {}

    /** Kết quả: link video + ID video trên Flow. */
    public record Result(String url, String videoId, String modelKey) {}

    public Result generate(Long accountId, Request r, BooleanSupplier cancelled, Consumer<String> say, ark.service.access.SendScope scope)
            throws Exception {
        FlowSession s = sessions.session(accountId);
        List<String> imageIds = new ArrayList<>();
        int i = 0;
        for (Path p : r.images()) {
            say.accept("Tải ảnh tham chiếu " + (++i) + "/" + r.images().size() + " lên Flow…");
            String id = uploadImage(accountId, p);
            if (!imageIds.contains(id)) imageIds.add(id);
        }
        boolean withImages = !imageIds.isEmpty();
        String modelKey = FlowVideoRequests.modelKey(r.model(), withImages, r.seconds());
        String rpc = withImages ? FlowVideoRequests.RPC_IMAGE_TO_VIDEO : FlowVideoRequests.RPC_TEXT_TO_VIDEO;
        String requestId = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        String workflowId = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        String batchId = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        String project = sessions.session(accountId).projectId();
        int aspect = FlowVideoRequests.aspect(r.ratio());

        if (cancelled.getAsBoolean()) throw new InterruptedException("cancel");
        say.accept("Gửi lệnh tạo video lên Flow (" + modelKey + ")…");
        List<String> known = new ArrayList<>(imageIds);
        known.addAll(List.of(project, requestId, workflowId, batchId));
        String videoId = submit(accountId, rpc, FlowCaptchaService.ACTION_VIDEO, token -> Json.write(
                FlowVideoRequests.video(r.prompt(), modelKey, aspect, imageIds, requestId, workflowId, project, token, batchId)),
                cancelled, say, call -> {
                    String[] id = new String[1];
                    scope.send(() -> {
                        Object res = call.call();
                        id[0] = FlowVideoRequests.videoId(res, known);
                        if (id[0] == null) throw new FlowException("NO_VIDEO_ID", 0, "Không lấy được Video ID từ Google Flow: " + abbreviate(res));
                        return id[0];
                    });
                    return id[0];
                });
        say.accept("Flow đang tạo video " + videoId + "…");
        String url = waitVideo(accountId, videoId, project, cancelled, say);
        return new Result(url, videoId, modelKey);
    }

    /** Theo dõi tiếp video đã gửi trước đó (backend vừa khởi động lại). */
    public String resume(Long accountId, String videoId, BooleanSupplier cancelled, Consumer<String> say) throws Exception {
        say.accept("Theo dõi tiếp video Veo " + videoId + "…");
        return waitVideo(accountId, videoId, sessions.session(accountId).projectId(), cancelled, say);
    }

    /** Hỏi as29s (link) mỗi 2 giây, jwpduf (lỗi chính sách) mỗi 4 giây; quá 8 phút thì báo lỗi tạm thời. */
    private String waitVideo(Long accountId, String videoId, String project, BooleanSupplier cancelled, Consumer<String> say) throws Exception {
        long t0 = System.currentTimeMillis();
        Thread.sleep(POLL_MS);
        for (int n = 1; System.currentTimeMillis() - t0 < maxWaitMs; n++) {
            if (cancelled.getAsBoolean()) throw new InterruptedException("cancel");
            try {
                String url = FlowVideoRequests.videoUrl(read(accountId, FlowVideoRequests.RPC_MEDIA, Json.write(List.of(videoId)), project));
                if (url != null) return url;
            } catch (FlowException e) {
                if (e.expired()) throw e;
                log.debug("as29s {}: {}", videoId, e.getMessage());
            } catch (IOException e) { // video vẫn đang tạo trên Flow: chờ mạng rồi hỏi lại đúng video này
                log.info("Flow: mất mạng khi hỏi video {}: {}", videoId, e.toString());
                say.accept("Mất mạng khi hỏi Google Flow – hỏi lại sau ít giây (không gửi lại)…");
                Thread.sleep(NET_RETRY_MS);
                continue;
            }
            if (n % 2 == 0) {
                try {
                    Object st = read(accountId, FlowVideoRequests.RPC_VIDEO_STATUS,
                            Json.write(java.util.Arrays.asList(null, null, List.of(List.of(videoId)))), project);
                    FlowVideoRequests.checkVideoFailure(st, videoId);
                } catch (FlowException e) {
                    if (e.expired() || e.code().startsWith("PUBLIC_ERROR") || e.code().startsWith("FLOW_VIDEO")) throw e;
                    log.debug("jwpduf {}: {}", videoId, e.getMessage());
                } catch (IOException e) {
                    log.info("Flow: mất mạng khi hỏi trạng thái {}: {}", videoId, e.toString());
                }
            }
            say.accept("Flow đang tạo video… " + (System.currentTimeMillis() - t0) / 1000 + "s");
            Thread.sleep(POLL_MS);
        }
        throw new FlowException("FLOW_BUSY_TIMEOUT", 0, "Quá " + maxWaitMs / 60_000 + " phút mà video chưa xong");
    }

    /**
     * Tạo một ảnh Banana trên Flow (ảnh tham chiếu cho dự án Veo). refs = ảnh tham chiếu trên máy (vd ảnh gốc khuôn mặt).
     *
     * @return link ảnh (lh3.googleusercontent.com/asb/… – từ 16/12/2026; trước đó flow-content.google/image/…)
     */
    public String generateImage(Long accountId, String prompt, String modelId, String ratio, List<Path> refs, Consumer<String> say,
                                ImageScope scope) throws Exception {
        List<String> ids = new ArrayList<>();
        for (Path p : refs) {
            say.accept("Tải ảnh tham chiếu lên Flow…");
            ids.add(uploadImage(accountId, p));
        }
        var model = ark.integration.flow.FlowImageRequests.model(modelId);
        String project = sessions.session(accountId).projectId();
        long seed = System.currentTimeMillis() % 1_000_000_000L;
        String u1 = UUID.randomUUID().toString().toUpperCase(Locale.ROOT), u2 = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        String batch = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        say.accept("Tạo ảnh bằng " + model.name() + " trên Google Flow…");
        Object res = submit(accountId, ark.integration.flow.FlowImageRequests.RPC_IMAGE, FlowCaptchaService.ACTION_IMAGE,
                token -> Json.write(ark.integration.flow.FlowImageRequests.image(prompt, model, "medium",
                        ark.integration.flow.FlowImageRequests.aspect(ratio), ids, seed, u1, u2, project, token, batch)), null, say,
                call -> scope.send(() -> {
                    try {
                        return call.call();
                    } catch (FlowException e) {
                        if (e.kind() == FlowErrors.Kind.NETWORK || e.code().equals("FLOW_RPC_EMPTY")) throw ark.service.access.SubmitUncertain.image("Google Flow", e);
                        throw e;
                    } catch (IOException e) {
                        if (ark.service.access.SubmitUncertain.notSent(e)) throw e;
                        throw ark.service.access.SubmitUncertain.image("Google Flow", e);
                    }
                }));
        String url = ark.integration.flow.FlowImageRequests.imageUrl(res);
        if (url == null) {
            String code = FlowErrors.publicCode(String.valueOf(res));
            // ghi phản hồi để biết Google trả gì (bị lọc nội dung / bị nghi ngờ / đổi định dạng) – trước đây không có log nào
            String preview = String.valueOf(res).replaceAll("\\s+", " ");
            log.warn("Ảnh Flow: tài khoản {} không có link ảnh trong phản hồi {} – {}", accountId,
                    ark.integration.flow.FlowImageRequests.RPC_IMAGE, preview.length() > 800 ? preview.substring(0, 800) + "…" : preview);
            throw new FlowException(code != null ? code : "NO_IMAGE", 0, "Google Flow không trả về ảnh (bị từ chối hoặc phản hồi trống)"
                    + (code != null ? ": " + code : ""));
        }
        return url;
    }

    /** Bọc đúng lượt gửi lệnh tạo ảnh (không gồm tải ảnh tham chiếu lên, captcha, chờ lượt). */
    public interface ImageScope {
        Object send(java.util.concurrent.Callable<Object> call) throws Exception;
    }

    /** Tải ảnh lên project Flow của tài khoản; cùng nội dung ảnh thì dùng lại mediaId cũ. */
    public String uploadImage(Long accountId, Path file) throws Exception {
        FlowSession s = sessions.session(accountId);
        String digest = FlowImages.digest(file);
        var saved = uploads.findFirstByAccountIdAndProjectIdAndDigest(accountId, s.projectId(), digest);
        if (saved.isPresent()) return saved.get().getMediaId();
        String b64 = FlowImages.jpegBase64(file);
        String name = "upload_" + System.currentTimeMillis() + ".jpg";
        String u1 = UUID.randomUUID().toString().toUpperCase(Locale.ROOT), u2 = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        Object res = submit(accountId, FlowVideoRequests.RPC_UPLOAD_IMAGE, FlowCaptchaService.ACTION_IMAGE,
                token -> Json.write(FlowVideoRequests.uploadImage(s.projectId(), token, b64, name, u1, u2)));
        String id = FlowVideoRequests.uploadedId(res);
        if (id == null) throw new FlowException("NO_IMAGE_ID", 0, "Không nhận được Image ID từ Google Flow: " + abbreviate(res));
        VeoUpload up = new VeoUpload();
        up.setAccountId(accountId);
        up.setProjectId(s.projectId());
        up.setDigest(digest);
        up.setMediaId(id);
        try {
            uploads.save(up);
        } catch (Exception dup) {
            // hai clip cùng tải một ảnh – giữ bản đã lưu
        }
        return id;
    }

    /**
     * RPC gửi (tạo video / tải ảnh): chờ tới lượt của tài khoản (giãn cách, nghỉ khi bị chặn tạm), lấy captcha mới rồi gửi.
     */
    private <T> T submit(Long accountId, String rpc, String action, Function<String, String> params, BooleanSupplier cancelled,
                         Consumer<String> say, Sender<T> sender) throws Exception {
        gate.beforeSend(accountId, FlowCaptchaService.ACTION_VIDEO.equals(action) ? FlowRpcGate.Lane.VIDEO : FlowRpcGate.Lane.IMAGE,
                cancelled, s -> say.accept("Google đang chặn tạm vì gửi dồn dập – chờ " + s + "s rồi gửi…"));
        String token;
        try {
            token = captcha.token(action);
        } catch (IOException e) { // Chrome captcha trên máy, không phải mất mạng tới Google
            throw new FlowException("CAPTCHA_ERROR", 0, "Chưa lấy được captcha từ Chrome: " + e.getMessage());
        }
        try {
            T res = sender.send(() -> call(accountId, rpc, params.apply(token), null));
            gate.succeeded(accountId);
            return res;
        } catch (FlowException e) {
            if (e.kind() == FlowErrors.Kind.BUSY) {
                long ms = gate.refused(accountId);
                log.warn("Google Flow từ chối tạm ({}) tài khoản {} – nghỉ {}s", e.code(), accountId, ms / 1000);
            }
            if (e.code().contains("UNUSUAL_ACTIVITY")) {
                // Google nghi gửi dồn dập: mở lại đúng Chrome captcha đã cấp token (dữ liệu trang mới) và tạm dùng Chrome khác
                captcha.refusedLast();
                if (gate.unusual(accountId)) {
                    // lặp lại dù đã nghỉ và gửi thưa → không phải do gửi nhanh: loại tạm tài khoản (lỗi tài khoản) thay vì thử lại mãi
                    log.warn("Google Flow báo UNUSUAL_ACTIVITY {} đợt liền với tài khoản {} – coi là tài khoản bị nghi ngờ, loại tạm",
                            FlowRpcGate.SUSPECT_STRIKES, accountId);
                    throw new FlowException(FlowErrors.SUSPECTED_CODE, 0, "Google báo UNUSUAL_ACTIVITY " + FlowRpcGate.SUSPECT_STRIKES
                            + " đợt liền dù đã nghỉ giữa các lần gửi – tài khoản / Chrome captcha bị Google nghi ngờ");
                }
            }
            throw e;
        }
    }

    private Object submit(Long accountId, String rpc, String action, Function<String, String> params) throws Exception {
        return submit(accountId, rpc, action, params, null, m -> {}, java.util.concurrent.Callable::call);
    }

    /** Thực hiện đúng lượt gọi mạng gửi lệnh (sau khi đã chờ tới lượt và có captcha). */
    private interface Sender<T> {
        T send(java.util.concurrent.Callable<Object> call) throws Exception;
    }

    /** Số ms tài khoản còn phải nghỉ vì Google chặn tạm. */
    public long cooldownLeft(Long accountId) {
        return gate.cooldownLeft(accountId);
    }

    /** RPC chỉ đọc. */
    private Object read(Long accountId, String rpc, String params, String project) throws Exception {
        return call(accountId, rpc, params, project);
    }

    private Object call(Long accountId, String rpc, String params, String project) throws Exception {
        FlowSession s = sessions.session(accountId);
        String before = s.cookie();
        try {
            return sessions.flow().rpc(s, rpc, params, project, null);
        } catch (FlowException e) {
            if (e.expired()) sessions.expired(accountId, e.getMessage());
            throw e;
        } finally {
            sessions.saveCookie(accountId, before, s);
        }
    }

    /** Tải video về file (ghi file tạm rồi đổi tên). Link flow-content đã ký sẵn, không cần cookie. */
    public void download(String url, Path target) throws IOException, InterruptedException {
        download(url, target, null);
    }

    /**
     * Tải ảnh / video Flow về file (ghi file tạm rồi đổi tên). Gửi header trình duyệt như Vidora; Google từ chối (401 / 403)
     * và có tài khoản thì thử lại kèm cookie của tài khoản đó.
     */
    public void download(String url, Path target, Long accountId) throws IOException, InterruptedException {
        if (ark.integration.flow.FlowImageRequests.needsCookie(url) && accountId != null) {
            // ảnh asb: không cookie thì Google chuyển sang trang đăng nhập (403) → tải {flow}/asb/… kèm cookie như trang Flow
            boolean video = target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp4");
            url = ark.integration.flow.FlowImageRequests.downloadUrl(url, sessions.flow().baseUrl(), !video);
            String cookie;
            try {
                cookie = sessions.session(accountId).cookie();
            } catch (Exception e) {
                cookie = null;
            }
            save(get(url, cookie), target);
            return;
        }
        HttpResponse<InputStream> res = get(url, null);
        if ((res.statusCode() == 401 || res.statusCode() == 403) && accountId != null) {
            drain(res);
            String cookie;
            try {
                cookie = sessions.session(accountId).cookie();
            } catch (Exception e) {
                cookie = null;
            }
            if (cookie != null) res = get(url, cookie);
        }
        save(res, target);
    }

    private static void save(HttpResponse<InputStream> res, Path target) throws IOException {
        if (res.statusCode() / 100 != 2) {
            drain(res);
            throw new IOException("Tải file từ Google Flow lỗi HTTP " + res.statusCode());
        }
        String type = res.headers().firstValue("content-type").orElse("");
        if (type.contains("text/html") || type.contains("application/json")) {
            drain(res);
            throw new IOException("Google Flow trả trang lỗi thay vì ảnh / video");
        }
        if (target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp4") && type.startsWith("image/")) {
            drain(res); // link asb của video trả ảnh thu nhỏ – không lưu nhầm thành file video
            throw new IOException("Google Flow trả ảnh (" + type + ") thay vì video");
        }
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".part");
        try (InputStream in = res.body()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        }
        if (Files.size(tmp) < 1024) {
            Files.deleteIfExists(tmp);
            throw new IOException("File tải về từ Google Flow rỗng");
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static HttpResponse<InputStream> get(String url, String cookie) throws IOException, InterruptedException {
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(30)).build();
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(10)).GET()
                .header("User-Agent", ark.integration.flow.FlowClient.BROWSER_HEADERS.get("User-Agent"))
                .header("Accept", "*/*")
                .header("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Referer", "https://flow.google.com/")
                .header("Sec-Ch-Ua", ark.integration.flow.FlowClient.BROWSER_HEADERS.get("Sec-Ch-Ua"))
                .header("Sec-Ch-Ua-Mobile", "?0")
                .header("Sec-Ch-Ua-Platform", "\"Windows\"");
        if (cookie != null) b.header("Cookie", cookie);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
    }

    private static void drain(HttpResponse<InputStream> res) {
        try (InputStream in = res.body()) {
            in.readAllBytes();
        } catch (IOException ignored) {
            // bỏ qua
        }
    }

    private static String abbreviate(Object o) {
        String s = String.valueOf(o);
        return s.length() > 200 ? s.substring(0, 200) + "…" : s;
    }
}
