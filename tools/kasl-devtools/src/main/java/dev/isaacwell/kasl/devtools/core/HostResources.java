package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.management.OperatingSystemMXBean;

/**
 * 이 PC에서 새로 쓸 수 있는 메모리와 컨테이너가 도는 가상 머신(podman machine)의 자원.
 *
 * <p>
 * 이 파일 하나를 Gradle 플러그인(테스트 JVM의 예산, {@code TestJvms})이 빌드 때 그대로 복사해 컴파일한다(backend/gradle-plugin/build.gradle.kts
 * {@code hostResourcesSource}). 메모리를 재는 방법을 두 곳에 따로 적지 않기 위해서다. 그래서 JDK 밖의 것(JSpecify, 다른 devtools 부품)에 기대지 않고 null을
 * 돌려주지 않는다. 명령은 부르는 쪽이 준 함수로 돌린다(Gradle은 {@code providers.exec}, devtools는 {@link Proc}).
 *
 * <p>
 * OS별 "쓸 수 있는 메모리":
 * <ul>
 * <li>리눅스: {@code /proc/meminfo}의 {@code MemAvailable}(캐시를 비워 쓸 수 있는 몫까지 넣은 커널의 추정).
 * <li>macOS: {@code vm_stat}의 free + inactive + speculative + purgeable 페이지 × 페이지 크기. macOS는 남는 메모리를 캐시로 채우므로 JVM이 보는 빈
 * 메모리({@code free_count})는 늘 아주 작다. 활성 상태 보기의 "사용된 메모리"(앱 + 고정 + 압축)를 뺀 나머지, 곧 비우면 쓸 수 있는 몫이다. purgeable 일부가 inactive와
 * 겹칠 수 있어 전체 메모리를 넘지 않게 자른다.
 * <li>Windows: JVM의 {@code getFreeMemorySize()}. Windows에서는 {@code GlobalMemoryStatusEx}의 {@code ullAvailPhys}(대기 목록을
 * 넣은 "사용 가능" 메모리, 작업 관리자의 값)라서 그대로 쓴다.
 * <li>읽지 못하면 전체 메모리의 절반으로 잡는다(1로 떨어뜨리지 않는다). 어느 쪽인지 {@link Memory#source()}에 적는다.
 * </ul>
 *
 * <p>
 * 컨테이너 VM: 리눅스는 컨테이너가 이 PC에서 바로 돌므로 보지 않는다. macOS·Windows는 Testcontainers의 컨테이너가 podman machine 안에서 도므로
 * {@code podman info --format json}의 {@code host.cpus}·{@code host.memTotal}(머신 안의 값)을 읽는다.
 */
public final class HostResources {

    private static final Pattern PAGE_SIZE = Pattern.compile("page size of (\\d+) bytes");

    private static final Pattern VM_STAT_LINE = Pattern.compile("^Pages ([a-z ]+):\\s+(\\d+)\\.?\\s*$",
            Pattern.MULTILINE);

    private static final List<String> VM_STAT_AVAILABLE = List.of("free", "inactive", "speculative", "purgeable");

    private static final Pattern INFO_CPUS = Pattern.compile("\"(?:cpus|NCPU)\"\\s*:\\s*(\\d+)");

    private static final Pattern INFO_MEMORY = Pattern.compile("\"(?:memTotal|MemTotal)\"\\s*:\\s*(\\d+)");

    private static final Pattern INFO_CONTROLLERS = Pattern.compile("\"cgroupControllers\"\\s*:\\s*\\[([^\\]]*)\\]");

    private static final Pattern MEM_AVAILABLE = Pattern.compile("^MemAvailable:\\s+(\\d+)\\s*kB", Pattern.MULTILINE);

    private HostResources() {
    }

    /** 쓸 수 있는 메모리(바이트)와 그 값을 어디서 읽었는지. */
    public record Memory(long availableBytes, String source) {
    }

    /** 컨테이너가 도는 가상 머신의 CPU 수와 전체 메모리(바이트). */
    public record Vm(int cpus, long memoryBytes) {
    }

    /**
     * 컨테이너가 도는 가상 머신의 크기와, 그 안의 컨테이너에 CPU 상한({@code --cpus})을 줄 수 있는가.
     *
     * @param cpuLimits
     *            {@code podman info}의 {@code host.cgroupControllers}에 {@code cpu}가 있는가(루트 없는 Podman은 cgroup v2의 cpu 제어를
     *            넘겨받아야 {@code --cpus}를 받는다)
     */
    public record Machine(Vm vm, boolean cpuLimits) {
    }

    /** 쓸 수 있는 CPU 수. 컨테이너의 제한도 따른다. */
    public static int cpus() {
        return Runtime.getRuntime()
                .availableProcessors();
    }

    /** 전체 메모리(바이트). */
    public static long totalMemoryBytes() {
        return bean().getTotalMemorySize();
    }

    /**
     * 이 PC에서 쓸 수 있는 메모리. {@code run}은 명령을 돌려 성공하면 표준 출력을, 실패하거나 없으면 빈 값을 준다.
     */
    public static Memory availableMemory(Function<List<String>, Optional<String>> run) {
        Optional<String> meminfo = Optional.empty();
        String os = osName();
        if (isLinux(os)) {
            try {
                meminfo = Optional.of(Files.readString(Path.of("/proc/meminfo")));
            } catch (IOException e) {
                meminfo = Optional.empty();
            }
        }
        Optional<String> vmStat = isMac(os) ? run.apply(List.of("vm_stat")) : Optional.empty();
        OperatingSystemMXBean bean = bean();
        return availableMemory(os, meminfo, vmStat, bean.getFreeMemorySize(), bean.getTotalMemorySize());
    }

    /** {@link #availableMemory(Function)}의 판정. 읽은 값만으로 정한다. */
    static Memory availableMemory(String osName, Optional<String> meminfo, Optional<String> vmStat, long jvmFreeBytes,
            long totalBytes) {
        if (isLinux(osName)) {
            OptionalLong available = meminfo.map(HostResources::parseMemAvailable)
                    .orElse(OptionalLong.empty());
            if (available.isPresent()) {
                return new Memory(available.getAsLong(), "MemAvailable");
            }
            return halfOf(totalBytes, "/proc/meminfo를 읽지 못해");
        }
        if (isMac(osName)) {
            OptionalLong available = vmStat.map(HostResources::parseVmStat)
                    .orElse(OptionalLong.empty());
            if (available.isPresent()) {
                long bytes = totalBytes > 0 ? Math.min(available.getAsLong(), totalBytes) : available.getAsLong();
                return new Memory(bytes, "vm_stat");
            }
            return halfOf(totalBytes, "vm_stat을 읽지 못해");
        }
        if (isWindows(osName) && jvmFreeBytes > 0) {
            return new Memory(jvmFreeBytes, "Windows 사용 가능 메모리");
        }
        return halfOf(totalBytes, "이 OS에서는 재지 못해");
    }

    /**
     * 컨테이너가 도는 가상 머신의 자원. 리눅스(컨테이너가 이 PC에서 바로 돈다)이거나 읽지 못하면 빈 값이다.
     */
    public static Optional<Vm> containerVm(Function<List<String>, Optional<String>> run) {
        if (isLinux(osName())) {
            return Optional.empty();
        }
        return run.apply(List.of("podman", "info", "--format", "json"))
                .flatMap(HostResources::parsePodmanInfo);
    }

    /**
     * 컨테이너가 도는 가상 머신의 크기와 CPU 상한을 줄 수 있는지({@code podman info} 한 번). 리눅스(컨테이너가 이 PC에서 바로 돈다)이거나 읽지 못하면 빈 값.
     */
    public static Optional<Machine> containerMachine(Function<List<String>, Optional<String>> run) {
        if (isLinux(osName())) {
            return Optional.empty();
        }
        return run.apply(List.of("podman", "info", "--format", "json"))
                .flatMap(json -> parsePodmanInfo(json).map(vm -> new Machine(vm, parseCpuController(json))));
    }

    /** {@code podman info --format json}의 {@code cgroupControllers} 목록에 {@code cpu}가 있는가. 목록이 없으면 거짓. */
    static boolean parseCpuController(String json) {
        Matcher list = INFO_CONTROLLERS.matcher(json);
        if (!list.find()) {
            return false;
        }
        return Pattern.compile("\"cpu\"")
                .matcher(list.group(1))
                .find();
    }

    /** 컨테이너가 이 PC에서 바로 도는가(리눅스). 아니면 가상 머신 안에서 돈다. */
    public static boolean containersOnHost() {
        return isLinux(osName());
    }

    /** {@code /proc/meminfo}의 {@code MemAvailable}(kB)을 바이트로. */
    static OptionalLong parseMemAvailable(String meminfo) {
        Matcher matcher = MEM_AVAILABLE.matcher(meminfo);
        if (!matcher.find()) {
            return OptionalLong.empty();
        }
        return parseLong(matcher.group(1)).map(kb -> OptionalLong.of(kb * 1024))
                .orElse(OptionalLong.empty());
    }

    /** {@code vm_stat} 출력에서 free + inactive + speculative + purgeable 페이지의 바이트. 페이지 크기나 free 줄이 없으면 빈 값. */
    static OptionalLong parseVmStat(String vmStat) {
        Matcher size = PAGE_SIZE.matcher(vmStat);
        if (!size.find()) {
            return OptionalLong.empty();
        }
        Optional<Long> pageSize = parseLong(size.group(1));
        if (pageSize.isEmpty()) {
            return OptionalLong.empty();
        }
        long pages = 0;
        boolean free = false;
        Matcher line = VM_STAT_LINE.matcher(vmStat);
        while (line.find()) {
            String name = line.group(1)
                    .trim();
            if (VM_STAT_AVAILABLE.contains(name)) {
                Optional<Long> count = parseLong(line.group(2));
                if (count.isEmpty()) {
                    return OptionalLong.empty();
                }
                pages += count.get();
                free |= name.equals("free");
            }
        }
        return free ? OptionalLong.of(pages * pageSize.get()) : OptionalLong.empty();
    }

    /** {@code podman info --format json}(또는 {@code docker info}의 JSON)에서 CPU 수와 전체 메모리. */
    static Optional<Vm> parsePodmanInfo(String json) {
        Matcher cpus = INFO_CPUS.matcher(json);
        Matcher memory = INFO_MEMORY.matcher(json);
        if (!cpus.find() || !memory.find()) {
            return Optional.empty();
        }
        Optional<Long> cpuCount = parseLong(cpus.group(1));
        Optional<Long> memoryBytes = parseLong(memory.group(1));
        if (cpuCount.isEmpty() || memoryBytes.isEmpty() || cpuCount.get() < 1 || memoryBytes.get() < 1) {
            return Optional.empty();
        }
        return Optional.of(new Vm((int) Math.min(cpuCount.get(), Integer.MAX_VALUE), memoryBytes.get()));
    }

    private static Memory halfOf(long totalBytes, String why) {
        return new Memory(totalBytes / 2, why + " 전체 메모리의 절반으로 잡음");
    }

    private static Optional<Long> parseLong(String digits) {
        try {
            return Optional.of(Long.parseLong(digits));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static String osName() {
        return System.getProperty("os.name", "")
                .toLowerCase(Locale.ROOT);
    }

    private static boolean isLinux(String osName) {
        return osName.toLowerCase(Locale.ROOT)
                .contains("linux");
    }

    private static boolean isMac(String osName) {
        String lower = osName.toLowerCase(Locale.ROOT);
        return lower.contains("mac") || lower.contains("darwin");
    }

    private static boolean isWindows(String osName) {
        return osName.toLowerCase(Locale.ROOT)
                .startsWith("windows");
    }

    private static OperatingSystemMXBean bean() {
        return (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    }
}
