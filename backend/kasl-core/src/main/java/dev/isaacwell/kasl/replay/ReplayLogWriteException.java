package dev.isaacwell.kasl.replay;

/**
 * 다시 적용 기록을 파일에 쓰지 못했을 때 던진다. 커밋 직전에 던지므로 트랜잭션이 되돌려지고 작업은 실패한다.
 *
 * <p>
 * 기록 없이 삭제나 차단이 커밋되면, 복원했을 때 그 변경이 조용히 되살아난다. 그래서 디스크가 가득 찬 것 같은 상황에서는 작업을 막는 쪽을 고른다.
 */
public class ReplayLogWriteException extends RuntimeException {

    /**
     * @param cause
     *            쓰기 실패의 원인
     */
    public ReplayLogWriteException(Throwable cause) {
        super("다시 적용 기록을 파일에 쓸 수 없어 작업을 되돌립니다", cause);
    }
}
