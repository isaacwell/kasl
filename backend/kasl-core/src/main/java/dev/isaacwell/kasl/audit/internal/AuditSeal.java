package dev.isaacwell.kasl.audit.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 감사 로그 봉인 하나({@code kasl_audit.audit_seal}의 한 행).
 *
 * @param seq
 *            봉인 순번
 * @param fromId
 *            묶은 범위의 첫 id
 * @param toId
 *            묶은 범위의 마지막 id
 * @param rowCount
 *            봉인할 때의 행 수
 * @param hash
 *            봉인 값(SHA-256, 16진수 소문자)
 * @param formatVersion
 *            봉인 값 계산 형식의 버전
 * @param sealedAt
 *            봉인 시각
 * @param purgedAt
 *            보관 기간이 지나 행을 파기한 시각. 파기 전이면 {@code null}
 */
public record AuditSeal(long seq, long fromId, long toId, long rowCount, String hash, int formatVersion,
        Instant sealedAt, @Nullable Instant purgedAt) {
}
