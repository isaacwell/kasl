package dev.isaacwell.kasl.devtools.core;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * CPU 수와 메모리. 재는 법은 {@link HostResources}에 있고 Gradle 플러그인의 테스트 JVM 예산과 같은 코드다.
 */
public final class SystemInfo {

    private static final Duration COMMAND_TIMEOUT = Duration.ofSeconds(10);

    private SystemInfo() {
    }

    /** 쓸 수 있는 CPU 수({@code nproc}). 컨테이너의 제한도 따른다. */
    public static int cpus() {
        return HostResources.cpus();
    }

    /** 전체 메모리(바이트). */
    public static long totalMemoryBytes() {
        return HostResources.totalMemoryBytes();
    }

    /** 새로 쓸 수 있는 메모리와 그 값을 어디서 읽었는지({@link HostResources#availableMemory}). */
    public static HostResources.Memory availableMemory() {
        return HostResources.availableMemory(SystemInfo::run);
    }

    /** 새로 쓸 수 있는 메모리(바이트). */
    public static long availableMemoryBytes() {
        return availableMemory().availableBytes();
    }

    /** 컨테이너가 도는 가상 머신의 자원(macOS·Windows의 podman machine). 리눅스이거나 읽지 못하면 빈 값. */
    public static Optional<HostResources.Vm> containerVm() {
        return HostResources.containerVm(SystemInfo::run);
    }

    /** 컨테이너가 도는 가상 머신의 자원과 CPU 상한을 줄 수 있는지({@link HostResources#containerMachine}). 리눅스이거나 읽지 못하면 빈 값. */
    public static Optional<HostResources.Machine> containerMachine() {
        return HostResources.containerMachine(SystemInfo::run);
    }

    private static Optional<String> run(List<String> command) {
        if (!Tools.has(command.get(0))) {
            return Optional.empty();
        }
        try {
            ProcResult result = Proc.of(command)
                    .capture()
                    .stderr(Sink.discard())
                    .timeout(COMMAND_TIMEOUT)
                    .run();
            return result.ok() && !result.timedOut() ? Optional.of(result.stdout()) : Optional.empty();
        } catch (DevToolException e) {
            return Optional.empty();
        }
    }
}
