package ark.integration.flow;

import java.time.Instant;

/**
 * Phiên Google Flow của một tài khoản, đọc từ trang Flow khi có cookie:
 * at (SNlM0e – token chống CSRF), fsid (FdrFJe), bl (cfb2h – phiên bản frontend), userPrefix (/u/1…), projectId.
 * cookie có thể được Google làm mới qua Set-Cookie trong lúc dùng.
 */
public final class FlowSession {
    private volatile String cookie;
    private final String at;
    private final String fsid;
    private final String bl;
    private final String userPrefix;
    private volatile String projectId;
    private final Instant expires;

    public FlowSession(String cookie, String at, String fsid, String bl, String userPrefix, String projectId, Instant expires) {
        this.cookie = cookie;
        this.at = at;
        this.fsid = fsid == null ? "" : fsid;
        this.bl = bl;
        this.userPrefix = userPrefix == null ? "" : userPrefix;
        this.projectId = projectId;
        this.expires = expires;
    }

    public String cookie() {
        return cookie;
    }

    public void cookie(String c) {
        this.cookie = c;
    }

    public String at() {
        return at;
    }

    public String fsid() {
        return fsid;
    }

    public String bl() {
        return bl;
    }

    public String userPrefix() {
        return userPrefix;
    }

    public String projectId() {
        return projectId;
    }

    public void projectId(String p) {
        this.projectId = p;
    }

    public boolean expired() {
        return Instant.now().isAfter(expires);
    }

    @Override
    public String toString() { // không in cookie / token
        return "FlowSession[bl=" + bl + ", prefix=" + userPrefix + ", project=" + projectId + "]";
    }
}
