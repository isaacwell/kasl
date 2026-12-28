package dev.isaacwell.kasl.repotools.taskqueue;

/**
 * 브라우저 일꾼 하나의 비용. 둘은 쓰임이 다르다({@link Costs}).
 *
 * @param concurrent
 *            동시 비용: 대기열에서 작업을 시작할지 판단하고, 대기열의 일꾼 수를 정할 때만 쓴다
 * @param standalone
 *            단독 비용: 작업이 혼자 돌 때({@code --jobs 1}, {@code ./kasl-repo test ui}의 엔진 하나) 일꾼 수를 정할 때만 쓴다
 */
public record WorkerCost(Cost concurrent, Cost standalone) {
}
