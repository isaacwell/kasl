package dev.isaacwell.kasl.repotools.checkall;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;

/**
 * 전체 검사가 도는 동안의 자원 기록. {@link #INTERVAL}마다 이 PC의 CPU 사용률·쓸 수 있는 메모리와 컨테이너별 CPU(코어 수)·메모리를 읽어
 * {@code build/check-all/resources.log}에 한 줄씩 남긴다. 요약에는 단계별 이 PC CPU의 평균·최고와 브라우저 컨테이너별 평균 코어 수를 적는다. 판정에는 쓰지 않는다: 가짜
 * API E2E의 일꾼 수와 대기열의 비용표를 측정으로 정하기 위한 기록이다.
 *
 * <ul>
 * <li>컨테이너의 코어 수는 두 표본 사이에 쓴 CPU 시간을 그 사이의 시간으로 나눈 값이다. 처음 보인 컨테이너는 다음 표본부터 센다.
 * <li>브라우저 컨테이너는 이름({@code kasl-dev-browsers-<pid>-<번호>})의 pid가 어느 단계의 프로세스인지로 단계에 맞춘다. 다른 작업 트리·작업의 컨테이너도 같은 PC의 부하이므로
 * 기록에는 남지만 요약에는 넣지 않는다.
 * <li>컨테이너 값을 읽지 못하면 그 표본의 줄에 까닭을 적고 계속한다.
 * </ul>
 */
final class ResourceLog {

    /** 기록 간격. */
    static final Duration INTERVAL = Duration.ofSeconds(30);

    /** 기록 파일 이름(단계의 기록 폴더 안). */
    static final String FILE = "resources.log";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final double GB = 1024.0 * 1024 * 1024;

    /** 평균과 최고. */
    private static final class Stat {
        private int count;
        private double sum;
        private double max;
        private long maxMemory;

        void add(double value) {
            count++;
            sum += value;
            max = Math.max(max, value);
        }

        double average() {
            return count == 0 ? 0 : sum / count;
        }
    }

    private record Previous(long nanos, long cpuNanos) {
    }

    private final ResourceProbe probe;
    private final Path file;
    private final Duration interval;
    private final Supplier<Map<String, Set<Long>>> running;
    private final Map<String, Previous> previous = new HashMap<>();
    private final Map<String, Stat> host = new HashMap<>();
    /** 단계 → 브라우저 컨테이너 이름 → 코어 수. */
    private final Map<String, Map<String, Stat>> browsers = new HashMap<>();
    private int containerErrors;
    private @Nullable String lastContainerError;
    private volatile @Nullable Thread thread;
    private volatile boolean stopping;
    private final Object wake = new Object();

    /**
     * @param running
     *            지금 돌고 있는 단계와 그 프로세스의 pid(표본마다 부른다. 다른 스레드에서 불린다)
     */
    ResourceLog(ResourceProbe probe, Path file, Duration interval, Supplier<Map<String, Set<Long>>> running) {
        this.probe = probe;
        this.file = file;
        this.interval = interval;
        this.running = running;
    }

    /** 기록 파일을 비우고 머리 줄을 쓴 뒤 기록 스레드를 시작한다. */
    void start(int cpus) {
        write("# 자원 기록(" + interval.toSeconds() + "초마다, 판정에는 쓰지 않음). 이 PC의 CPU " + cpus
                + "개. 줄: 시각 | 이 PC CPU 사용률·쓸 수 있는 메모리 | 돌고 있는 단계 | 컨테이너 이름 코어 수·메모리 [단계]", false);
        Thread started = Thread.ofPlatform()
                .daemon()
                .name("check-all-resources")
                .unstarted(this::loop);
        thread = started;
        started.start();
    }

    private void loop() {
        try {
            sampleUntilStopped();
        } catch (UncheckedIOException e) {
            // 기록 파일에 쓰지 못하면 기록만 멈춘다(검사는 계속한다)
        }
    }

    private void sampleUntilStopped() {
        while (!stopping) {
            ResourceProbe.Sample sample;
            try {
                sample = probe.sample();
            } catch (RuntimeException e) {
                write(now() + " | 읽지 못함: " + e, true);
                sample = null;
            }
            if (sample != null) {
                write(record(System.nanoTime(), now(), sample, running.get()), true);
            }
            synchronized (wake) {
                if (stopping) {
                    break;
                }
                try {
                    wake.wait(interval.toMillis());
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                    return;
                }
            }
        }
    }

    private static String now() {
        return LocalDateTime.now(ZoneId.systemDefault())
                .format(TIME);
    }

    /**
     * 표본 하나를 셈에 넣고 기록 줄을 돌려준다.
     *
     * @param nanos
     *            읽은 때({@link System#nanoTime()}). 컨테이너가 읽은 때({@code SystemNano})를 주지 않을 때만 코어 수 계산에 쓴다
     * @param stages
     *            그때 돌고 있던 단계와 그 프로세스의 pid
     */
    synchronized String record(long nanos, String time, ResourceProbe.Sample sample, Map<String, Set<Long>> stages) {
        StringBuilder line = new StringBuilder(time).append(" | CPU ");
        if (sample.hostCpu() >= 0) {
            line.append(Math.round(sample.hostCpu() * 100))
                    .append('%');
            for (String stage : stages.keySet()) {
                host.computeIfAbsent(stage, name -> new Stat())
                        .add(sample.hostCpu());
            }
        } else {
            line.append("읽지 못함");
        }
        line.append(String.format(Locale.ROOT, " 메모리 %.1fGB", sample.memory()
                .availableBytes() / GB))
                .append(" | ")
                .append(stages.isEmpty() ? "-" : String.join(" ", stages.keySet()))
                .append(" |");
        String error = sample.containerError();
        if (error != null) {
            containerErrors++;
            lastContainerError = error;
            line.append(" 컨테이너 값을 읽지 못함: ")
                    .append(error);
            return line.toString();
        }
        Map<String, Previous> seen = new HashMap<>();
        for (ResourceProbe.Container container : sample.containers()) {
            // 그 사이의 시간은 컨테이너 도구가 값을 읽은 때(SystemNano)의 차이로 잰다: podman stats가 도는 시간이 이쪽 시각에 섞이지 않는다
            long at = container.systemNanos() > 0 ? container.systemNanos() : nanos;
            seen.put(container.id(), new Previous(at, container.cpuNanos()));
            Previous before = previous.get(container.id());
            String stage = stageOf(container.name(), stages);
            line.append(' ')
                    .append(container.name())
                    .append(' ');
            if (before == null || at <= before.nanos()) {
                line.append("-");
            } else {
                double cores = (container.cpuNanos() - before.cpuNanos()) / (double) (at - before.nanos());
                line.append(String.format(Locale.ROOT, "%.2f코어", cores));
                if (stage != null) {
                    Stat stat = browsers.computeIfAbsent(stage, name -> new LinkedHashMap<>())
                            .computeIfAbsent(container.name(), name -> new Stat());
                    stat.add(cores);
                    stat.maxMemory = Math.max(stat.maxMemory, container.memoryBytes());
                }
            }
            line.append(String.format(Locale.ROOT, " %.1fGB", container.memoryBytes() / GB));
            if (stage != null) {
                line.append(" [")
                        .append(stage)
                        .append(']');
            }
            line.append(';');
        }
        previous.clear();
        previous.putAll(seen);
        if (sample.containers()
                .isEmpty()) {
            line.append(" 없음");
        }
        return line.toString();
    }

    /** 브라우저 컨테이너를 띄운 프로세스가 속한 단계. 이 검사의 것이 아니면 null. */
    static @Nullable String stageOf(String containerName, Map<String, Set<Long>> stages) {
        if (!containerName.startsWith(BrowserContainer.NAME_PREFIX)) {
            return null;
        }
        String rest = containerName.substring(BrowserContainer.NAME_PREFIX.length());
        int dash = rest.indexOf('-');
        long pid;
        try {
            pid = Long.parseLong(dash < 0 ? rest : rest.substring(0, dash));
        } catch (NumberFormatException e) {
            return null;
        }
        for (Map.Entry<String, Set<Long>> stage : stages.entrySet()) {
            if (stage.getValue()
                    .contains(pid)) {
                return stage.getKey();
            }
        }
        return null;
    }

    /** 요약에 붙일 줄. 표본이 없는 단계는 적지 않는다. */
    synchronized List<String> summary(List<String> order, Path shownFile) {
        List<String> lines = new ArrayList<>();
        lines.add("자원(" + interval.toSeconds() + "초마다, 기록: " + shownFile + ". 판정에는 쓰지 않습니다):");
        // 이름 칸은 가장 긴 단계 이름에 맞춘다(ui-core-chromium 16자)
        int width = order.stream()
                .mapToInt(String::length)
                .max()
                .orElse(1);
        for (String stage : order) {
            Stat cpu = host.get(stage);
            Map<String, Stat> containers = browsers.getOrDefault(stage, Map.of());
            if (cpu == null && containers.isEmpty()) {
                continue;
            }
            StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "  %-" + width + "s", stage));
            if (cpu != null) {
                line.append(String.format(Locale.ROOT, " 이 PC CPU 평균 %d%%·최고 %d%%(표본 %d개)",
                        Math.round(cpu.average() * 100), Math.round(cpu.max * 100), cpu.count));
            }
            for (Map.Entry<String, Stat> container : containers.entrySet()) {
                Stat stat = container.getValue();
                line.append(String.format(Locale.ROOT, ", %s 평균 %.1f코어·최고 %.1f코어·메모리 최고 %.1fGB", container.getKey(),
                        stat.average(), stat.max, stat.maxMemory / GB));
            }
            lines.add(line.toString());
        }
        if (containerErrors > 0) {
            lines.add("  컨테이너 값을 읽지 못한 표본 " + containerErrors + "개(마지막 까닭: " + lastContainerError + ")");
        }
        return lines;
    }

    /**
     * 기록 스레드를 멈춘다. 읽는 중이면 그 표본이 끝날 때까지 기다린다(최대 {@code STATS_TIMEOUT} + 5초). 두 번째 호출부터는 아무것도 하지 않는다. 기다리는 동안 인터럽트되면 더
     * 기다리지 않고 인터럽트 상태를 되살린다: 부르는 쪽의 종료 코드나 예외를 가리지 않게 던지지 않는다.
     */
    void stop() {
        Thread started = thread;
        thread = null;
        stopping = true;
        synchronized (wake) {
            wake.notifyAll();
        }
        if (started == null) {
            return;
        }
        try {
            started.join(ResourceProbe.STATS_TIMEOUT.plusSeconds(5)
                    .toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
        }
    }

    private synchronized void write(String line, boolean append) {
        try {
            Files.createDirectories(file.toAbsolutePath()
                    .getParent());
            try (Writer writer = append
                    ? Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                            StandardOpenOption.APPEND)
                    : Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                writer.write(line);
                writer.write(System.lineSeparator());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
