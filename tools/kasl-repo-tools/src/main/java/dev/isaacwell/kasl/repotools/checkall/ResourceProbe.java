package dev.isaacwell.kasl.repotools.checkall;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.sun.management.OperatingSystemMXBean;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.HostResources;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.SystemInfo;
import dev.isaacwell.kasl.devtools.core.Tools;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 자원 기록({@link ResourceLog})이 한 번에 읽는 값. 모든 OS에서 같은 방법으로 잰다. 테스트는 가짜로 바꿔 끼운다.
 *
 * <ul>
 * <li>이 PC의 CPU: JDK의 {@code OperatingSystemMXBean.getCpuLoad()}
 * <li>메모리: {@link HostResources}
 * <li>컨테이너별 CPU·메모리: {@code podman stats --no-stream --format "{{json .}}"}(macOS·Windows에서는 podman machine 안의 값)
 * </ul>
 */
@FunctionalInterface
interface ResourceProbe {

    /**
     * 컨테이너 하나. {@code cpuNanos}는 시작한 뒤 쓴 CPU 시간의 합이다. 두 번 읽은 차이를 그 사이의 시간으로 나누면 그동안 쓴 코어 수가 된다. 사이의 시간은
     * {@code systemNanos}(컨테이너 도구가 그 값을 읽은 때)의 차이로 잰다. {@code systemNanos}가 없으면(0) 기록하는 쪽의 시각을 쓴다.
     */
    record Container(String id, String name, long cpuNanos, long memoryBytes, long systemNanos) {
    }

    /**
     * 한 번 읽은 값.
     *
     * @param hostCpu
     *            이 PC 전체의 CPU 사용률(0~1). 읽지 못했으면 음수
     * @param containerError
     *            컨테이너 값을 읽지 못한 까닭. 읽었으면 null
     */
    record Sample(double hostCpu, HostResources.Memory memory, List<Container> containers,
            @Nullable String containerError) {
    }

    Sample sample();

    /** {@code podman stats}가 기다리는 시간. 기록 간격(30초)보다 짧다. */
    Duration STATS_TIMEOUT = Duration.ofSeconds(10);

    /**
     * 이 PC와 컨테이너 도구({@code KASL_CONTAINER}, 기본 podman)로 재는 것. 이 PC의 CPU 사용률은 앞서 부른 때부터의 값이므로 만들 때 한 번 불러 둔다.
     */
    static ResourceProbe system(String containerTool) {
        OperatingSystemMXBean bean = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        bean.getCpuLoad();
        return () -> {
            double cpu = bean.getCpuLoad();
            HostResources.Memory memory = SystemInfo.availableMemory();
            List<Container> containers = List.of();
            String error = null;
            if (!Tools.has(containerTool)) {
                error = containerTool + "가 없습니다";
            } else {
                try {
                    ProcResult result = Proc.of(containerTool, "stats", "--no-stream", "--format", "{{json .}}")
                            .capture()
                            .stderr(Sink.capture())
                            .timeout(STATS_TIMEOUT)
                            .run();
                    if (result.timedOut()) {
                        error = containerTool + " stats가 " + STATS_TIMEOUT.toSeconds() + "초 안에 끝나지 않았습니다";
                    } else if (!result.ok()) {
                        error = containerTool + " stats 실패(" + result.exitCode() + "): " + result.stderr()
                                .strip();
                    } else {
                        try {
                            containers = parseStats(result.stdout());
                        } catch (IllegalArgumentException e) {
                            error = e.getMessage();
                        }
                    }
                } catch (DevToolException e) {
                    error = e.getMessage();
                }
            }
            return new Sample(cpu, memory, containers, error);
        };
    }

    /**
     * {@code podman stats --no-stream --format "{{json .}}"}의 출력(줄마다 JSON 하나)을 읽는다. 이름({@code Name})이나 쓴 CPU
     * 시간({@code CPUNano})이 없는 줄(다른 컨테이너 도구의 형식)이 있으면 IllegalArgumentException. 메모리({@code MemUsage}, 바이트)와 읽은
     * 때({@code SystemNano})는 없으면 0이다.
     */
    static List<Container> parseStats(String output) {
        ObjectMapper mapper = new ObjectMapper();
        List<Container> containers = new ArrayList<>();
        for (String line : output.lines()
                .toList()) {
            String text = line.strip();
            if (text.isEmpty()) {
                continue;
            }
            JsonNode node;
            try {
                node = mapper.readTree(text);
            } catch (JacksonException e) {
                throw new IllegalArgumentException("컨테이너 stats의 줄을 읽지 못했습니다: " + text, e);
            }
            JsonNode cpu = node.path("CPUNano");
            JsonNode name = node.path("Name");
            if (!cpu.isNumber() || !name.isString()) {
                throw new IllegalArgumentException("컨테이너 stats에 CPUNano·Name이 없습니다: " + text);
            }
            containers.add(new Container(node.path("ContainerID")
                    .asString(name.asString()), name.asString(), cpu.asLong(),
                    node.path("MemUsage")
                            .asLong(0),
                    node.path("SystemNano")
                            .asLong(0)));
        }
        return List.copyOf(containers);
    }
}
