package dev.isaacwell.kasl.repotools.taskqueue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * 대기열의 계산. 프로세스를 띄우지 않는다: 언제 무엇을 시작할지만 정한다({@link QueueRunner}가 띄운다).
 *
 * <ol>
 * <li><b>계획</b>({@link #plan}): 작업을 예상 시간이 긴 순서로 고정해 세우고(같으면 준 순서), 브라우저 작업의 일꾼 수를 대기열을 시작하기 전에 전체 예산으로 정한다
 * ({@link Costs#concurrentWorkers}, {@code --jobs 1}이면 {@link Costs#standaloneWorkers}). 실행 중에는 바꾸지 않는다.
 * <li><b>시작</b>({@link #next}): 작업이 시작하거나 끝날 때마다 부른다. 기다리는 작업을 앞에서부터 보며 비용 전체가 남은 예산에 들어가는 작업을 모두 시작한다(first-fit 백필).
 * 동시에 도는 작업 수는 {@code --jobs}를 넘지 않는다.
 * <li><b>교착 막기</b>: 도는 작업이 없는데 아무것도 들어가지 않으면 맨 앞 작업을 혼자 시작한다. 작업 수가 정해져 있어 끝내 시작하지 못하는 작업은 없다.
 * <li>{@code --jobs 1}이면 고정 순서대로 하나씩 돈다(백필로 순서를 바꾸지 않는다).
 * </ol>
 *
 * 한 작업이 실패해도 나머지는 계속 돈다(이 계산은 결과를 보지 않는다). 더 시작하지 않으려면({@code --fail-fast}, 중단) {@link #stop()}.
 */
public final class Scheduler {

    /**
     * 계획한 작업.
     *
     * @param workers
     *            브라우저 일꾼 수. 일꾼이 없는 작업은 0
     * @param cost
     *            대기열에서 시작할지 판단하는 비용
     */
    public record Planned(TaskSpec spec, int workers, Cost cost) {

        public String name() {
            return spec.name();
        }
    }

    /**
     * 대기열의 계획.
     *
     * @param jobs
     *            동시에 도는 작업 수의 상한({@code --jobs}). null이면 예산만으로 정한다
     * @param order
     *            시작을 살피는 순서
     */
    public record Plan(Budget budget, @Nullable Integer jobs, List<Planned> order) {

        public Plan {
            order = List.copyOf(order);
        }

        /** 하나씩 도는가({@code --jobs 1}). */
        public boolean sequential() {
            Integer cap = jobs;
            return cap != null && cap == 1;
        }

        /** 이름으로 찾는다. 계획에 없으면 {@link IllegalArgumentException}. */
        public Planned get(String name) {
            for (Planned task : order) {
                if (task.name()
                        .equals(name)) {
                    return task;
                }
            }
            throw new IllegalArgumentException("계획에 없는 작업입니다: " + name);
        }

        /** 대기열을 시작하기 전에 찍는 표: 예산, 상한, 작업마다 일꾼 수와 비용과 예상 시간. 이름 칸은 가장 긴 이름에 맞춘다. */
        public List<String> table() {
            int width = "작업".length();
            for (Planned task : order) {
                width = Math.max(width, task.name()
                        .length());
            }
            Integer cap = jobs;
            String limit = cap == null ? "동시 작업 수는 예산으로 정함" : "동시 작업 최대 " + cap + "개(--jobs " + cap + ")";
            List<String> lines = new ArrayList<>();
            lines.add("== 대기열 계획 (예산: " + budget + ", " + limit + ")");
            for (Planned task : order) {
                Cost cost = task.cost();
                String workers = task.workers() == 0 ? "-" : String.valueOf(task.workers());
                String memory = budget.machine()
                        ? String.format(Locale.ROOT, "이 PC %4.1fGB  컨테이너 %4.1fGB", cost.hostGb(), cost.containerGb())
                        : String.format(Locale.ROOT, "메모리 %4.1fGB", cost.totalGb());
                lines.add(String.format(Locale.ROOT, "   %-" + width + "s  일꾼 %s  CPU %4.1f  %s  예상 %d초", task.name(),
                        workers, cost.cpu(), memory, task.spec()
                                .expectedSeconds()));
            }
            return List.copyOf(lines);
        }
    }

    private final Plan plan;
    private final List<Planned> waiting;
    private final Map<String, Planned> running = new LinkedHashMap<>();
    private Cost used = Cost.ZERO;
    private boolean stopped;

    public Scheduler(Plan plan) {
        this.plan = plan;
        this.waiting = new ArrayList<>(plan.order());
    }

    /**
     * 계획을 세운다. 같은 입력이면 같은 계획이 나온다.
     *
     * @param jobs
     *            동시에 도는 작업 수의 상한({@code --jobs}, 1 이상). null이면 예산만으로 정한다
     */
    public static Plan plan(Budget budget, List<TaskSpec> tasks, @Nullable Integer jobs) {
        if (jobs != null && jobs < 1) {
            throw new IllegalArgumentException("--jobs는 1 이상입니다: " + jobs);
        }
        Set<String> names = new HashSet<>();
        for (TaskSpec task : tasks) {
            if (!names.add(task.name())) {
                throw new IllegalArgumentException("작업 이름이 겹칩니다: " + task.name());
            }
        }
        boolean sequential = jobs != null && jobs == 1;
        List<TaskSpec> sorted = new ArrayList<>(tasks);
        // List.sort는 안정 정렬이라 예상 시간이 같으면 준 순서가 유지된다
        sorted.sort(Comparator.comparingLong(TaskSpec::expectedSeconds)
                .reversed());
        List<Planned> order = new ArrayList<>();
        for (TaskSpec task : sorted) {
            WorkerCost worker = task.worker();
            int workers = 0;
            if (worker != null) {
                workers = sequential
                        ? Costs.standaloneWorkers(budget, worker)
                        : Costs.concurrentWorkers(budget, worker);
            }
            order.add(new Planned(task, workers, task.cost(workers)));
        }
        return new Plan(budget, jobs, order);
    }

    public Plan plan() {
        return plan;
    }

    /**
     * 지금 시작할 작업을 정하고 도는 것으로 적는다. 작업이 시작하거나 끝날 때마다(그리고 처음에) 부른다. 돌려준 순서대로 시작한다.
     */
    public List<Planned> next() {
        List<Planned> started = new ArrayList<>();
        if (stopped || waiting.isEmpty()) {
            return started;
        }
        if (plan.sequential()) {
            if (running.isEmpty()) {
                start(waiting.getFirst(), started);
            }
            return started;
        }
        Integer cap = plan.jobs();
        for (Planned task : List.copyOf(waiting)) {
            if (cap != null && running.size() >= cap) {
                break;
            }
            if (plan.budget()
                    .fits(used, task.cost())) {
                start(task, started);
            }
        }
        if (started.isEmpty() && running.isEmpty()) {
            // 교착 막기: 예산이 작아 맨 앞 작업도 들어가지 않는다
            start(waiting.getFirst(), started);
        }
        return started;
    }

    private void start(Planned task, List<Planned> started) {
        waiting.remove(task);
        running.put(task.name(), task);
        used = used.plus(task.cost());
        started.add(task);
    }

    /** 작업이 끝났다(통과든 실패든). 이어서 {@link #next()}를 부른다. */
    public void finished(String name) {
        Planned task = running.remove(name);
        if (task == null) {
            throw new IllegalArgumentException("돌고 있지 않은 작업입니다: " + name);
        }
        used = running.isEmpty() ? Cost.ZERO : used.minus(task.cost());
    }

    /** 더 시작하지 않는다({@code --fail-fast}, 중단). 도는 작업은 끝까지 둔다. */
    public void stop() {
        stopped = true;
    }

    /** 아직 시작하지 않은 작업(순서대로). */
    public List<Planned> waiting() {
        return List.copyOf(waiting);
    }

    /** 도는 작업의 이름(시작한 순서대로). */
    public List<String> running() {
        return List.copyOf(running.keySet());
    }

    /** 도는 작업의 비용 합. */
    public Cost used() {
        return used;
    }

    /** 다 끝났는가: 도는 것이 없고 더 시작할 것도 없다. */
    public boolean done() {
        return running.isEmpty() && (stopped || waiting.isEmpty());
    }
}
