package dev.isaacwell.kasl.repotools.taskqueue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.ToLongFunction;

/**
 * 가짜 시계로 대기열을 돌린다: 작업을 시작하면 {@code duration} 뒤에 끝나는 것으로 보고, 끝날 때마다 {@link Scheduler#next()}를 부른다. 프로세스는 띄우지 않는다.
 */
final class Simulation {

    /** 작업 하나의 시작과 끝(초). */
    record Span(String name, long start, long end, int workers) {
    }

    /**
     * 결과.
     *
     * @param spans
     *            시작한 순서대로
     * @param maxConcurrent
     *            함께 돈 작업 수의 최대
     * @param overBudget
     *            작업이 둘 이상 돌 때 예산을 넘은 적이 있는가
     */
    record Result(List<Span> spans, long end, int maxConcurrent, boolean overBudget) {

        Span span(String name) {
            return spans.stream()
                    .filter(span -> span.name()
                            .equals(name))
                    .findFirst()
                    .orElseThrow();
        }

        List<String> startOrder() {
            return spans.stream()
                    .map(Span::name)
                    .toList();
        }
    }

    private record Ending(long time, long sequence, String name) {
    }

    private Simulation() {
    }

    static Result run(Scheduler scheduler, ToLongFunction<Scheduler.Planned> duration) {
        Budget budget = scheduler.plan()
                .budget();
        PriorityQueue<Ending> endings = new PriorityQueue<>(
                Comparator.comparingLong(Ending::time)
                        .thenComparingLong(Ending::sequence));
        Map<String, Span> spans = new LinkedHashMap<>();
        long now = 0;
        long sequence = 0;
        int maxConcurrent = 0;
        boolean overBudget = false;
        while (true) {
            for (Scheduler.Planned task : scheduler.next()) {
                long end = now + duration.applyAsLong(task);
                spans.put(task.name(), new Span(task.name(), now, end, task.workers()));
                endings.add(new Ending(end, sequence++, task.name()));
            }
            int concurrent = scheduler.running()
                    .size();
            maxConcurrent = Math.max(maxConcurrent, concurrent);
            if (concurrent > 1 && !budget.fits(Cost.ZERO, scheduler.used())) {
                overBudget = true;
            }
            Ending ending = endings.poll();
            if (ending == null) {
                break;
            }
            now = ending.time();
            scheduler.finished(ending.name());
        }
        return new Result(new ArrayList<>(spans.values()), now, maxConcurrent, overBudget);
    }
}
