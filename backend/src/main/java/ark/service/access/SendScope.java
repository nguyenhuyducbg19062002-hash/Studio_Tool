package ark.service.access;

import java.util.concurrent.Callable;

/** Bọc đoạn từ lúc gửi tới lúc lưu xong mã việc ({@link WorkGate#send}); nơi gọi quyết định lưu mã ở đâu. */
@FunctionalInterface
public interface SendScope {
    /** @param submit gửi việc, trả mã việc */
    String send(Callable<String> submit) throws Exception;
}
