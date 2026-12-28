package dev.isaacwell.kasl.repotools.e2econtainer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.HostResources;
import dev.isaacwell.kasl.repotools.taskqueue.Budget;
import dev.isaacwell.kasl.repotools.taskqueue.Cost;
import dev.isaacwell.kasl.repotools.taskqueue.Costs;
import dev.isaacwell.kasl.repotools.taskqueue.WorkerCost;

/**
 * 가짜 API E2E의 Playwright 일꾼 수. 엔진에 맞는 비용을 고르고, 정한 수와 그 까닭을 알리는 줄을 만든다. 비용표와 계산은 {@link Costs}에 있다. 외부 상태를 읽지 않는 순수한 계산만
 * 둔다.
 *
 * <ul>
 * <li>엔진 하나로 혼자 도는 실행({@code ./kasl-repo test ui core --project=webkit})은 단독 비용으로 정한다({@link Costs#standaloneWorkers}).
 * <li>여러 엔진을 함께 돌리는 실행({@code ./kasl-repo test ui core}, {@code check all}의 대기열)은 대기열이 시작하기 전에 동시 비용으로 정해
 * ({@link Costs#concurrentWorkers}) 엔진마다의 실행에 {@code --workers=N}으로 넘긴다. 그 실행은 받은 값을 그대로 쓴다({@link #given}).
 * <li>인자에 {@code --workers}나 {@code -j}가 있으면 손대지 않는다(사람이나 대기열이 준 값이 먼저다).
 * <li>이 명령을 거치지 않고 {@code npx playwright test}로 바로 돌리면 Playwright 설정 파일의 {@code workers: 2}를 쓴다.
 * </ul>
 */
final class Workers {

    private static final double GIB = 1024.0 * 1024 * 1024;

    private Workers() {
    }

    /** 정한 일꾼 수와 그것을 알리는 줄. */
    record Plan(int workers, List<String> lines) {
    }

    /** 인자에 일꾼 수가 있는가({@code --workers N}, {@code --workers=N}, {@code -j N}, {@code -jN}). */
    static boolean given(List<String> playwrightArgs) {
        for (String arg : playwrightArgs) {
            if (arg.equals("--workers") || arg.startsWith("--workers=") || arg.equals("-j")
                    || arg.matches("-j=?[0-9]+%?")) {
                return true;
            }
        }
        return false;
    }

    /** 인자에 준 일꾼 수가 정수면 그 값. 없거나 백분율({@code 50%})이면 비어 있다. */
    static OptionalInt givenCount(List<String> playwrightArgs) {
        for (int index = 0; index < playwrightArgs.size(); index++) {
            String arg = playwrightArgs.get(index);
            @Nullable
            String value = null;
            if (arg.startsWith("--workers=")) {
                value = arg.substring("--workers=".length());
            } else if (arg.matches("-j=?[0-9]+")) {
                value = arg.replaceFirst("^-j=?", "");
            } else if ((arg.equals("--workers") || arg.equals("-j")) && index + 1 < playwrightArgs.size()) {
                value = playwrightArgs.get(index + 1);
            }
            if (value != null) {
                return value.matches("[0-9]+") ? OptionalInt.of(Integer.parseInt(value)) : OptionalInt.empty();
            }
        }
        return OptionalInt.empty();
    }

    /** 엔진의 일꾼 하나의 비용. WebKit만 따로이고 그 밖(Chromium, Firefox)은 같다. */
    static WorkerCost cost(String engine) {
        return engine.equals("webkit") ? Costs.WEBKIT_WORKER : Costs.CHROMIUM_FIREFOX_WORKER;
    }

    /**
     * 엔진 하나로 혼자 도는 실행의 일꾼 수를 정한다(단독 비용, {@link Costs#standaloneWorkers}). macOS·Windows에서 머신 때문에 이 PC 기준보다 줄었으면 머신을 키울
     * 크기를 함께 알린다.
     */
    static Plan standalone(int hostCpus, HostResources.Memory memory, boolean containersOnHost,
            Optional<HostResources.Vm> vm, String engine) {
        WorkerCost worker = cost(engine);
        Cost each = worker.standalone();
        double hostGb = memory.availableBytes() / GIB;
        Budget hostOnly = Budget.of(hostCpus, memory, true, Optional.empty());
        int hostWorkers = Costs.standaloneWorkers(hostOnly, worker);
        String host = String.format(Locale.ROOT, "CPU %d, 쓸 수 있는 메모리 %.1fGB", hostCpus, hostGb);
        if (containersOnHost) {
            return new Plan(hostWorkers, List.of(line(hostWorkers, host + ", " + describe(engine, each, true))));
        }
        if (vm.isEmpty()) {
            return new Plan(hostWorkers, List.of(line(hostWorkers,
                    host + ", podman machine의 크기를 읽지 못해(podman info) 이 PC 기준만, " + describe(engine, each, true))));
        }
        HostResources.Vm machine = vm.get();
        double machineGb = machine.memoryBytes() / GIB;
        int workers = Costs.standaloneWorkers(Budget.of(hostCpus, memory, false, vm), worker);
        List<String> lines = new ArrayList<>();
        lines.add(
                line(workers, host + String.format(Locale.ROOT, ", podman machine CPU %d·메모리 %.1fGB, ", machine.cpus(),
                        machineGb) + describe(engine, each, false)));
        if (workers < hostWorkers) {
            int cpusNeeded = (int) Math.ceil(hostWorkers * each.cpu()) + Costs.RESERVED_CPUS;
            long gbNeeded = (long) Math.ceil(hostWorkers * each.containerGb() + Costs.RESERVED_GB);
            lines.add(String.format(Locale.ROOT,
                    "   podman machine이 작아 브라우저 일꾼을 %d개에서 %d개로 줄였습니다. %d개로 늘리려면 머신을 CPU %d개·메모리 %dGB 이상으로 키우세요(키우는 명령은 ./kasl-repo check all이 동시 작업을 줄일 때 알리는 것과 같습니다).",
                    hostWorkers, workers, hostWorkers, Math.max(machine.cpus(), cpusNeeded),
                    Math.max(Math.round(machineGb), gbNeeded)));
        }
        return new Plan(workers, List.copyOf(lines));
    }

    /** 브라우저 컨테이너의 CPU 상한과 그것을 알리는 줄. 상한이 없으면 {@code cpus}가 null이고 줄은 비어 있을 수 있다. */
    record CpuLimit(@Nullable Double cpus, List<String> lines) {
    }

    /**
     * 브라우저 컨테이너의 CPU 상한({@code --cpus}). macOS·Windows에서만 준다. podman machine 안에서는 여러 작업의 브라우저 컨테이너와 DB가 같은 vCPU를 나눠 쓴다.
     * 상한이 없으면 한 컨테이너가 자기 예산의 두세 배를 써(Windows에서 잰 Firefox 컨테이너는 예산 4.8코어에 최고 10.5코어) 함께 도는 작업의 화면이 제때 그려지지 않는다. 상한은 대기열이
     * 이 작업에 잡은 CPU(일꾼 수 × 일꾼 하나의 비용)이고 머신의 CPU 수를 넘지 않는다. 리눅스는 주지 않는다: 커널이 이 PC의 모든 프로세스에 CPU를 나눠 주고, 최고 사용량이 예산을 조금 넘는
     * 때가 있어 상한을 주면 느려질 수 있다.
     *
     * @param machine
     *            podman machine(리눅스면 비어 있다)
     * @param each
     *            일꾼 하나의 비용(대기열이나 사람이 일꾼 수를 주었으면 동시 비용, 스스로 정했으면 단독 비용)
     */
    static CpuLimit containerCpus(boolean containersOnHost, Optional<HostResources.Machine> machine, int workers,
            Cost each) {
        if (containersOnHost) {
            return new CpuLimit(null, List.of());
        }
        if (machine.isEmpty()) {
            return new CpuLimit(null, List.of("== 브라우저 컨테이너 CPU 상한 없음 (podman machine의 크기를 읽지 못함(podman info))"));
        }
        if (!machine.get()
                .cpuLimits()) {
            return new CpuLimit(null, List.of(
                    "== 브라우저 컨테이너 CPU 상한 없음 (podman machine에서 컨테이너의 CPU를 묶을 수 없음: podman info의 cgroupControllers에 cpu가 없음)"));
        }
        int machineCpus = machine.get()
                .vm()
                .cpus();
        double cpus = Math.min(workers * each.cpu(), machineCpus);
        return new CpuLimit(cpus, List.of(String.format(Locale.ROOT,
                "== 브라우저 컨테이너 CPU 상한 %.2f (일꾼 %d × %.1f, podman machine CPU %d)", cpus, workers, each.cpu(),
                machineCpus)));
    }

    private static String describe(String engine, Cost each, boolean sharedMemory) {
        String memory = sharedMemory
                ? String.format(Locale.ROOT, "메모리 %.2fGB", each.totalGb())
                : String.format(Locale.ROOT, "이 PC %.2fGB·컨테이너 %.2fGB", each.hostGb(), each.containerGb());
        return String.format(Locale.ROOT, "%s 혼자, 일꾼 하나에 CPU %.1f·%s", engine, each.cpu(), memory);
    }

    private static String line(int workers, String reason) {
        return "== 브라우저 일꾼 " + workers + " (" + reason + ")";
    }
}
