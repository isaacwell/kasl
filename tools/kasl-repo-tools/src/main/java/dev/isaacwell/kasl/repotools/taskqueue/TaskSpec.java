package dev.isaacwell.kasl.repotools.taskqueue;

import org.jspecify.annotations.Nullable;

/**
 * 대기열 작업 하나.
 *
 * @param name
 *            작업 이름({@code check all}의 단계 이름)
 * @param expectedSeconds
 *            예상 시간(초). 순서만 정한다: 긴 것이 앞에 선다
 * @param cost
 *            고정 비용. 브라우저 작업이면 일꾼과 상관없는 몫(없으면 {@link Cost#ZERO})
 * @param worker
 *            브라우저 일꾼 하나의 비용. 브라우저 작업이 아니면 null
 */
public record TaskSpec(String name, long expectedSeconds, Cost cost, @Nullable WorkerCost worker) {

    public TaskSpec {
        if (name.isBlank()) {
            throw new IllegalArgumentException("작업 이름이 비어 있습니다");
        }
        if (expectedSeconds < 0) {
            throw new IllegalArgumentException("예상 시간은 0 이상입니다: " + name);
        }
    }

    /** 일꾼이 없는 작업. */
    public static TaskSpec fixed(String name, long expectedSeconds, Cost cost) {
        return new TaskSpec(name, expectedSeconds, cost, null);
    }

    /** 브라우저 작업: 비용은 일꾼 수 × 일꾼 하나의 동시 비용. */
    public static TaskSpec browser(String name, long expectedSeconds, WorkerCost worker) {
        return new TaskSpec(name, expectedSeconds, Cost.ZERO, worker);
    }

    /** 브라우저 일꾼을 쓰는가. */
    public boolean usesWorkers() {
        return worker != null;
    }

    /** 일꾼 {@code workers}개로 대기열에서 돌 때의 비용(동시 비용). 일꾼이 없는 작업은 {@code workers}를 보지 않는다. */
    public Cost cost(int workers) {
        WorkerCost each = worker;
        return each == null
                ? cost
                : cost.plus(each.concurrent()
                        .times(workers));
    }
}
