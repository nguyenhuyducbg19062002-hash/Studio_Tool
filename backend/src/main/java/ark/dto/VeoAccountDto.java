package ark.dto;

import java.time.Instant;

import ark.entity.VeoAccount;
import lombok.Builder;

/** Tài khoản Google Flow cho giao diện. Không có cookie – chỉ cookieSet cho biết đã có hay chưa. */
@Builder
public record VeoAccountDto(Long id, String name, VeoAccount.Type type, VeoAccount.Status status, boolean disabled,
                            boolean cookieSet, String email, boolean passwordSet, boolean totpSet, String projectId, Integer credits, String note, String lastError,
                            Instant lastCheckedAt, Instant createdAt, Instant cookieUpdatedAt, Instant creditsResetAt) {}
