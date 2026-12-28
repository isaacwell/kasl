package dev.isaacwell.kasl.access;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * IP 접근 제어로 막힌 접속의 기록 한 건. 같은 IP(IPv6는 /64 대역)는 한 시간에 한 건만 남으므로, 한 건은 "그 시간대에 이 IP에서 막힌 접속이 있었다"는 뜻이다.
 *
 * @param occurredAt
 *            그 시간대에 처음 막힌 시각
 * @param ip
 *            방문자 IP
 * @param adminArea
 *            관리자 영역의 요청이었는지
 * @param verdict
 *            막힌 이유
 * @param ruleId
 *            막은 차단 규칙의 id. 차단 규칙에 걸린 것이 아니면 {@code null}
 */
@ModuleApi
public record BlockedAccess(Instant occurredAt, @Nullable String ip, boolean adminArea, IpAccessVerdict verdict,
        @Nullable Long ruleId) {
}
