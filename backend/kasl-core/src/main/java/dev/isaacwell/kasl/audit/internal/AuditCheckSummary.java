package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditCheckVerdict;
import org.jspecify.annotations.Nullable;

/**
 * 감사 기록 한 행의 확인 상태를 줄인 것. 감사 로그 목록의 "확인 결과" 칸에 쓴다.
 *
 * @param verdict
 *            가장 최근 확인 결과의 판단. 확인 결과가 없으면 {@code null}
 * @param results
 *            적은 확인 결과의 수(판단이 바뀌면 덧붙이므로 여럿일 수 있다)
 * @param openRequests
 *            답을 받지 못한 사유 확인(소명) 요청의 수
 */
public record AuditCheckSummary(@Nullable AuditCheckVerdict verdict, int results, int openRequests) {

    /** 확인 결과도 요청도 없는 기록. */
    public static final AuditCheckSummary NONE = new AuditCheckSummary(null, 0, 0);
}
