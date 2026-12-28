package dev.isaacwell.kasl.audit.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 봉인 검증의 조회: 봉인마다 감사 로그에 남은 마지막 검증 결과와, 전체 검증이 어느 앱에서든 돌고 있는지.
 *
 * <p>
 * 검증 결과를 따로 저장하는 테이블은 없다. 검증할 때마다 남기는 감사 기록({@code audit.seal.verify}, 대상 {@code audit-seal})이 원본이고, 이 기록은 봉인과 R2 내보내기에
 * 함께 든다. 기록은 두 가지다:
 * <ul>
 * <li>행마다의 [검증]: 대상 순번이 봉인 순번, 상세 {@code result}.
 * <li>매일 검증과 [전체 봉인 검증]의 실행 기록: 대상 순번이 비어 있고, 상세에 범위({@code fromSeq}~{@code toSeq}), 기록이 바뀐 봉인({@code mismatched}), 범위
 * 안에서 검증하지 않은 봉인({@code skipped})이 있다. 범위에 들고 {@code skipped}에 없는 봉인은 {@code mismatched}에 있으면 {@code MISMATCH}, 없으면
 * {@code OK}다.
 * </ul>
 * 봉인마다 두 가지 가운데 가장 최근 기록(id가 큰 것)이 마지막 결과다. 둘 다 부분 색인({@code audit_log_seal_verify_ix}, {@code (target_id, id)})으로 찾는다.
 * 행마다의 기록은 그 순번으로 찾는다. 실행 기록은 순번이 빈 기록을 최근 것부터 읽다가 그 봉인이 범위에 든 첫 기록에서 멈춘다(보통 가장 최근 실행 하나만 읽는다).
 */
public class SealCheckRepository {

    /** 감사 기록의 대상 종류. */
    static final String TARGET_TYPE = "audit-seal";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public SealCheckRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 봉인 하나의 마지막 검증.
     *
     * @param seq
     *            봉인 순번
     * @param purged
     *            파기한 봉인인지
     * @param result
     *            마지막 검증 결과. 검증한 적이 없으면 {@code null}
     * @param checkedAt
     *            마지막 검증 시각. 검증한 적이 없으면 {@code null}
     */
    public record LastCheck(long seq, boolean purged, @Nullable SealVerification result,
            @Nullable Instant checkedAt) {
    }

    /**
     * 모든 봉인(파기한 것 포함)의 마지막 검증을 순번 순서로 읽는다.
     */
    public List<LastCheck> lastChecks() {
        return jdbcClient
                .sql("""
                        SELECT s.seq, s.purged_at, v.result, v.occurred_at
                          FROM kasl_audit.audit_seal s
                          LEFT JOIN LATERAL (
                               SELECT c.result, c.occurred_at FROM (
                                      (SELECT l.id, l.detail ->> 'result' AS result, l.occurred_at
                                         FROM kasl_audit.audit_log l
                                        WHERE l.action = :action AND l.target_type = :targetType
                                          AND l.target_id = CAST(s.seq AS text)
                                        ORDER BY l.id DESC
                                        LIMIT 1)
                                      UNION ALL
                                      (SELECT l.id,
                                              CASE WHEN l.detail -> 'mismatched' @> to_jsonb(s.seq) THEN 'MISMATCH' ELSE 'OK' END,
                                              l.occurred_at
                                         FROM kasl_audit.audit_log l
                                        WHERE l.action = :action AND l.target_type = :targetType
                                          AND l.target_id IS NULL
                                          AND (l.detail ->> 'fromSeq')::bigint <= s.seq
                                          AND (l.detail ->> 'toSeq')::bigint >= s.seq
                                          AND NOT coalesce(l.detail -> 'skipped' @> to_jsonb(s.seq), false)
                                        ORDER BY l.id DESC
                                        LIMIT 1)) c
                                ORDER BY c.id DESC
                                LIMIT 1) v ON true
                         ORDER BY s.seq
                        """)
                .param("action", CoreAuditAction.AUDIT_SEAL_VERIFY.code())
                .param("targetType", TARGET_TYPE)
                .query((row, rowNumber) -> {
                    String result = row.getString("result");
                    Timestamp checkedAt = row.getTimestamp("occurred_at");
                    return new LastCheck(row.getLong("seq"), row.getTimestamp("purged_at") != null,
                            result == null ? null : SealVerification.valueOf(result),
                            checkedAt == null ? null : checkedAt.toInstant());
                })
                .list();
    }

    /**
     * 그 이름의 ShedLock 잠금을 지금 누가 쥐고 있는지. 잠금 시각은 DB 시각(UTC)으로 적힌다({@code usingDbTime}).
     */
    public boolean lockHeld(String name) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.shedlock
                 WHERE name = :name AND lock_until > (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')
                """)
                .param("name", name)
                .query(Long.class)
                .single() > 0;
    }
}
