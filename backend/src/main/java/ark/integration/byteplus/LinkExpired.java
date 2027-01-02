package ark.integration.byteplus;

import java.io.IOException;

/** Link kết quả không dùng được nữa (4xx, thường vì quá 24 giờ): tải lại cũng vậy. */
public class LinkExpired extends IOException {
    public LinkExpired(int status) {
        super("Link tải không còn dùng được (HTTP " + status + ", có thể đã quá 24 giờ)");
    }
}
