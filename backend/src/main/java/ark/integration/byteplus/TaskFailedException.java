package ark.integration.byteplus;

import java.io.IOException;

/** BytePlus báo việc đã hỏng: không có video để chờ, khác với lỗi đường truyền lúc hỏi. */
public class TaskFailedException extends IOException {
    public TaskFailedException(String message) {
        super(message);
    }
}
