package dev.isaacwell.kasl.mail.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 메일 장애 상태의 지금 값.
 *
 * @param available
 *            지금 메일을 보낼 수 있다고 보는지
 * @param consecutiveFailures
 *            마지막 성공 뒤의 연속 실패 횟수
 * @param lastSuccessAt
 *            마지막으로 보낸 시각
 * @param lastFailureAt
 *            마지막으로 실패한 시각
 */
public record MailHealthStatus(boolean available, int consecutiveFailures, @Nullable Instant lastSuccessAt,
        @Nullable Instant lastFailureAt) {
}
