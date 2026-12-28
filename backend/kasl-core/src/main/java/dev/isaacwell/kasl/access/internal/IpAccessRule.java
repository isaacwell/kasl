package dev.isaacwell.kasl.access.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * IP 규칙 하나 ({@code kasl.ip_access_rule}).
 *
 * @param id
 *            규칙 id
 * @param kind
 *            종류
 * @param range
 *            주소 하나({@code 203.0.113.7})나 대역({@code 203.0.113.0/24}, {@code 2001:db8::/32})의 표준 표기
 * @param scope
 *            적용 범위. 차단 규칙만 {@link IpRuleScope#SITE}일 수 있다
 * @param expiresAt
 *            이 시각부터 적용하지 않는다. 기한이 없으면 {@code null}
 * @param reason
 *            넣은 사유
 * @param createdBy
 *            넣은 관리자의 id. 서버 명령이나 다시 적용으로 넣었으면 {@code null}
 * @param createdAt
 *            넣은 시각
 */
public record IpAccessRule(long id, IpRuleKind kind, String range, IpRuleScope scope, @Nullable Instant expiresAt,
        String reason, @Nullable Long createdBy, Instant createdAt) {

    /**
     * 그 시각에 적용 중인지. 만료 시각이 됐으면 적용하지 않는다.
     *
     * @param now
     *            지금 시각
     */
    public boolean activeAt(Instant now) {
        return expiresAt == null || now.isBefore(expiresAt);
    }
}
