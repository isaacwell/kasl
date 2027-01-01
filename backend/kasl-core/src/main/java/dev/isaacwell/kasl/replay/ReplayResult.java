package dev.isaacwell.kasl.replay;

import org.jspecify.annotations.Nullable;

/**
 * 처리기가 기록 하나를 다시 적용한 결과.
 *
 * @param status
 *            결과
 * @param note
 *            보고에 함께 보일 짧은 설명. 정보주체를 식별하는 값을 넣지 않는다
 */
public record ReplayResult(ReplayStatus status, @Nullable String note) {

    /**
     * 기록대로 적용했다.
     */
    public static ReplayResult applied() {
        return new ReplayResult(ReplayStatus.APPLIED, null);
    }

    /**
     * 대상이 이미 그 상태이거나 없어서 건너뛰었다. 이 결과를 돌려주는 처리기는 저장한 것이 없어야 한다({@link ReplayHandler}).
     */
    public static ReplayResult skipped(String note) {
        return new ReplayResult(ReplayStatus.SKIPPED, note);
    }

    /**
     * 기록대로는 적용할 수 없어 더 닫힌 쪽으로 처리했다. 운영자가 확인하도록 보고에 남는다.
     */
    public static ReplayResult appliedClosed(String note) {
        return new ReplayResult(ReplayStatus.APPLIED_CLOSED, note);
    }
}
