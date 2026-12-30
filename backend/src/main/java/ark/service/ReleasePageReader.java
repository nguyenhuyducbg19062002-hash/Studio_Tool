package ark.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đọc bản phát hành mới nhất từ trang web GitHub Releases, dùng khi API GitHub hết lượt (HTTP 403 / 429: 60 lần / giờ / IP,
 * mạng công ty hoặc VPN / WARP dùng chung IP rất dễ hết). Trang web không tính vào giới hạn đó.
 */
class ReleasePageReader {
    private static final Pattern TAG = Pattern.compile("/releases/tag/([vV]?[0-9][0-9.]*)$");
    private static final Pattern LINK = Pattern.compile("href=\"([^\"]+/releases/download/[^\"]+)\"");
    private static final Pattern DIGEST = Pattern.compile("sha256:([0-9a-fA-F]{64})");

    private final HttpClient http;
    /** Vd https://github.com/owner/repo */
    private final String repoUrl;
    private final String downloadPrefix;

    ReleasePageReader(HttpClient http, String repoUrl, String downloadPrefix) {
        this.http = http;
        this.repoUrl = repoUrl;
        this.downloadPrefix = downloadPrefix;
    }

    /** Lỗi (không đọc được trang, thiếu file Setup hoặc thiếu mã SHA-256) → IOException, không đoán. */
    UpdateService.Release latest() throws IOException, InterruptedException {
        // /releases/latest chuyển hướng tới /releases/tag/v2.1.73
        HttpResponse<String> page = get(repoUrl + "/releases/latest");
        Matcher m = TAG.matcher(page.uri().getPath());
        if (!m.find()) throw new IOException("Trang GitHub không cho biết bản mới nhất");
        String tag = m.group(1);
        UpdateService.Release r = parseAssets(get(repoUrl + "/releases/expanded_assets/" + tag).body(), tag,
                URI.create(repoUrl), downloadPrefix);
        if (r == null) throw new IOException("Trang GitHub không có file Setup của bản " + tag);
        return new UpdateService.Release(r.version(), r.tag(), r.notes(), r.publishedAt(), page.uri().toString(),
                r.assetName(), r.downloadUrl(), size(r.downloadUrl()), r.sha256());
    }

    /** File Setup kèm SHA-256 trong danh sách file của bản phát hành (null nếu không có đủ cả hai). */
    static UpdateService.Release parseAssets(String html, String tag, URI base, String allowedPrefix) {
        for (String row : html.split("<li\\b")) {
            Matcher link = LINK.matcher(row);
            if (!link.find()) continue;
            String url = base.resolve(link.group(1)).toString();
            if (!url.startsWith(allowedPrefix + tag + "/")) continue;
            String name = url.substring(url.lastIndexOf('/') + 1);
            Matcher setup = UpdateService.SETUP_ASSET.matcher(name);
            Matcher sha = DIGEST.matcher(row);
            if (!setup.matches() || !sha.find()) continue;
            return new UpdateService.Release(setup.group(1), tag, "", null, null, name, url, 0, sha.group(1).toLowerCase());
        }
        return null;
    }

    private HttpResponse<String> get(String url) throws IOException, InterruptedException {
        HttpResponse<String> r = http.send(request(url).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException("Trang GitHub trả về HTTP " + r.statusCode());
        return r;
    }

    /** Dung lượng chỉ để hiện tiến độ tải (file đã có SHA-256 để kiểm) → không hỏi được thì để 0. */
    private long size(String url) throws InterruptedException {
        try {
            HttpResponse<Void> r = http.send(request(url).method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                    HttpResponse.BodyHandlers.discarding());
            return r.statusCode() == 200 ? r.headers().firstValueAsLong("Content-Length").orElse(0) : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    private static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                .header("User-Agent", "StudioTool-Updater");
    }
}
