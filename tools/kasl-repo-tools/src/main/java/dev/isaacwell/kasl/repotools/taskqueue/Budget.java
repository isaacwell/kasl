package dev.isaacwell.kasl.repotools.taskqueue;

import java.util.Locale;
import java.util.Optional;

import dev.isaacwell.kasl.devtools.core.HostResources;

/**
 * 대기열이 쓸 수 있는 자원.
 *
 * <pre>
 *   CPU          = 리눅스: 이 PC의 CPU − 1 / macOS·Windows: min(이 PC, podman machine)의 CPU − 1
 *   메모리        = 이 PC의 쓸 수 있는 메모리 − 2GB. 이 PC 몫과 컨테이너 몫을 합친 것이 여기서 나간다
 *   컨테이너 메모리 = 리눅스: 메모리와 같다(따로 묶지 않는다) / macOS·Windows: 그 가운데 podman machine 안에서 쓸 수 있는 몫(머신 전체 − 2GB)
 * </pre>
 *
 * macOS·Windows의 podman machine은 이 PC의 CPU와 메모리를 나눠 쓰는 가상 머신이다. 머신의 vCPU는 이 PC의 논리 CPU 위에서 돌고, 머신이 쓰는 메모리는 이 PC의 메모리에서
 * 나간다(WSL2·libkrun은 머신이 쓰는 만큼 이 PC에서 가져간다). 그래서 CPU와 메모리 모두 이 PC 기준으로 합쳐 세고, 머신의 크기는 그 안에서 컨테이너가 쓸 수 있는 상한으로만 쓴다. 이 PC
 * 몫과 머신 몫을 따로 세면 합이 실제의 약 두 배가 되어 너무 많은 작업을 함께 시작한다.
 *
 * podman machine의 크기를 읽지 못하면 이 PC 기준만 쓴다({@code Workers.standalone}과 같다).
 *
 * @param cpu
 *            CPU 예산(코어)
 * @param memoryGb
 *            메모리 예산(GB): 이 PC 몫과 컨테이너 몫의 합
 * @param containerGb
 *            그 가운데 컨테이너 몫의 상한(GB). 리눅스면 {@code memoryGb}와 같다
 * @param machine
 *            컨테이너가 podman machine 안에서 도는가(macOS·Windows이고 머신의 크기를 읽었을 때). 표에 메모리를 둘로 나눠 보일지만 정한다
 */
public record Budget(double cpu, double memoryGb, double containerGb, boolean machine) {

    private static final double GIB = 1024.0 * 1024 * 1024;

    /** 비용을 더한 소수의 오차 때문에 예산에 딱 맞는 작업이 거부되지 않게 두는 여유. */
    private static final double EPSILON = 1e-9;

    /** 컨테이너가 이 PC에서 도는 예산(리눅스). 인자는 남길 몫을 뺀 값이다. */
    public static Budget shared(double cpu, double gb) {
        return new Budget(cpu, gb, gb, false);
    }

    /**
     * 컨테이너가 머신에서 도는 예산(macOS·Windows). 인자는 남길 몫을 뺀 값이다.
     *
     * @param memoryGb
     *            이 PC의 쓸 수 있는 메모리 − 2GB(머신이 쓰는 메모리도 여기서 나간다)
     * @param containerGb
     *            머신 전체 − 2GB
     */
    public static Budget machine(double cpu, double memoryGb, double containerGb) {
        return new Budget(cpu, memoryGb, containerGb, true);
    }

    /**
     * 이 PC와 podman machine의 크기를 잰 값으로 예산을 정한다.
     *
     * @param containersOnHost
     *            컨테이너가 이 PC에서 도는가({@link HostResources#containersOnHost()})
     * @param vm
     *            podman machine의 크기. 읽지 못했으면 비어 있다
     */
    public static Budget of(int hostCpus, HostResources.Memory memory, boolean containersOnHost,
            Optional<HostResources.Vm> vm) {
        double memoryGb = memory.availableBytes() / GIB - Costs.RESERVED_GB;
        if (containersOnHost || vm.isEmpty()) {
            return shared(hostCpus - Costs.RESERVED_CPUS, memoryGb);
        }
        HostResources.Vm box = vm.get();
        return machine(Math.min(hostCpus, box.cpus()) - Costs.RESERVED_CPUS, memoryGb,
                box.memoryBytes() / GIB - Costs.RESERVED_GB);
    }

    /** {@code used}를 쓰고 있을 때 {@code add}가 더 들어가는가. */
    public boolean fits(Cost used, Cost add) {
        Cost total = used.plus(add);
        return total.cpu() <= cpu + EPSILON && total.totalGb() <= memoryGb + EPSILON
                && total.containerGb() <= containerGb + EPSILON;
    }

    /** 이 PC의 메모리가 머신보다 적어 컨테이너 몫도 이 PC의 메모리에 묶이는가(머신을 키워도 늘지 않는다). */
    public boolean hostMemoryBinds() {
        return machine && memoryGb < containerGb;
    }

    @Override
    public String toString() {
        if (!machine) {
            return String.format(Locale.ROOT, "CPU %.0f, 메모리 %.1fGB", cpu, memoryGb);
        }
        return String.format(Locale.ROOT, "CPU %.0f, 메모리 %.1fGB(이 PC와 머신을 합쳐), 그 가운데 컨테이너 %.1fGB까지", cpu, memoryGb,
                containerGb);
    }
}
