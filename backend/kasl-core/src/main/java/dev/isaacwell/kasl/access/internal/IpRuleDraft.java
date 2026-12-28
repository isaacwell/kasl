package dev.isaacwell.kasl.access.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 새로 넣을 IP 규칙.
 *
 * @param kind
 *            종류
 * @param range
 *            주소나 대역(CIDR). IPv4와 IPv6 모두 받는다
 * @param scope
 *            적용 범위. 비우면 관리자 영역만이다. 사이트 전체는 차단 규칙만 된다
 * @param expiresAt
 *            만료 시각. 예외 허용은 꼭 있어야 한다
 */
public record IpRuleDraft(IpRuleKind kind, String range, @Nullable IpRuleScope scope, @Nullable Instant expiresAt) {
}
