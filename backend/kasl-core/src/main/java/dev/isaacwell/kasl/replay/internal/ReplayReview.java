package dev.isaacwell.kasl.replay.internal;

import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.replay.ReplayReport;

/**
 * {@code replay} 명령이 끝에 운영자에게 알릴 것을 덧붙이는 자리. 기록 하나하나는 문제가 없지만 모두 적용한 결과를 운영자가 알아야 할 때 쓴다. 미리 보기에서도 부른다. 아무것도 바꾸지 않고 명령의
 * 종료 코드에도 영향을 주지 않는다.
 */
public interface ReplayReview {

    /**
     * 알릴 것이 있으면 {@code invocation}에 쓴다.
     */
    void review(ReplayReport report, OpsInvocation invocation);
}
