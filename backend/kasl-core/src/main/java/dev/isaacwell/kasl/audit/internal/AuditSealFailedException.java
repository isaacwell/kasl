package dev.isaacwell.kasl.audit.internal;

/**
 * 감사 로그 봉인이 여러 번 시도해도 잠금을 얻지 못했을 때 던진다. 오래 열린 기록 트랜잭션이 있다는 뜻이다. 봉인하지 못한 행은 다음 봉인에 들어간다.
 */
public class AuditSealFailedException extends RuntimeException {

    /**
     * @param attempts
     *            시도한 횟수
     * @param cause
     *            마지막 실패
     */
    public AuditSealFailedException(int attempts, Throwable cause) {
        super("감사 로그 봉인 실패: 잠금을 " + attempts + "번 얻지 못했습니다", cause);
    }
}
