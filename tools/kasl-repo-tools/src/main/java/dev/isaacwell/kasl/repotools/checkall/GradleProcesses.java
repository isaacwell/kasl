package dev.isaacwell.kasl.repotools.checkall;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.isaacwell.kasl.devtools.core.Os;

/**
 * 이 PC에 실행 중인 Gradle 데몬과 그 worker 프로세스({@code Gradle Worker Daemon})의 수와 메모리를 한 줄로 적는다. 대기열의 예산을 잴 때 함께 찍는다. 다른 작업
 * 트리·셸·프로젝트의 것까지 이 PC 전체를 센다. 빌드가 끝난 뒤에도 데몬이 메모리를 차지하고 있으면 쓸 수 있는 메모리로 정하는 예산이 그만큼 줄어 전체 검사가 느려지기 때문이다. 판정에는 쓰지 않고,
 * 아무것도 멈추지 않는다(다른 작업의 데몬일 수 있다).
 *
 * <p>
 * 명령줄은 JDK의 {@link ProcessHandle}로 읽고, 메모리(RSS)는 리눅스에서만 {@code /proc/<pid>/status}로 읽는다. Windows는 JDK가 다른 프로세스의 인자를 주지
 * 않아 세지 못하므로 그렇다고 적는다.
 *
 * <p>
 * Gradle 데몬은 이 도구가 띄운 것이 아니라서 pid 파일·시작 시각({@code OwnedProcess})으로 알아볼 수 없고, 명령줄의 주 클래스 이름으로만 구분한다. 그래서 세기에만 쓰고 끄는 데 쓰지
 * 않는다. 명령줄을 모르는 프로세스는 세지 않는다.
 */
final class GradleProcesses {

    private static final double GIB = 1024.0 * 1024 * 1024;

    /** Gradle 데몬의 주 클래스. */
    static final String DAEMON_MAIN = "org.gradle.launcher.daemon.bootstrap.GradleDaemon";

    /** Gradle이 worker 프로세스의 마지막 인자로 주는 이름. */
    static final String WORKER_NAME = "Gradle Worker Daemon";

    private GradleProcesses() {
    }

    /** 프로세스 하나: 명령줄과 RSS(바이트, 모르면 -1). */
    record Seen(String command, long rssBytes) {
    }

    /** 이 PC의 프로세스를 읽어 줄을 만든다. */
    static String line() {
        if (Os.isWindows()) {
            return "   Gradle 데몬: 이 OS에서는 다른 프로세스의 명령줄을 읽지 못해 세지 않습니다(판정에는 쓰지 않습니다)";
        }
        List<Seen> seen = new ArrayList<>();
        long self = ProcessHandle.current()
                .pid();
        ProcessHandle.allProcesses()
                .filter(process -> process.pid() != self)
                .forEach(process -> {
                    String commandLine = commandLine(process);
                    if (commandLine.contains(DAEMON_MAIN) || commandLine.contains(WORKER_NAME)) {
                        seen.add(new Seen(commandLine, Os.isLinux() ? linuxRss(process.pid()) : -1));
                    }
                });
        return line(seen);
    }

    /**
     * 프로세스의 명령줄. 리눅스는 {@code /proc/<pid>/cmdline}을 직접 읽는다: JDK의 {@code commandLine()}은 그 길이가 4096바이트를 넘으면 잘린 값을 주는데,
     * Gradle 데몬은 클래스패스·JVM 인자가 길어 주 클래스 이름이 잘린다. 다른 OS와 읽지 못한 때는 JDK의 값을 쓴다.
     */
    private static String commandLine(ProcessHandle process) {
        if (Os.isLinux()) {
            try {
                byte[] raw = Files.readAllBytes(Path.of("/proc", Long.toString(process.pid()), "cmdline"));
                if (raw.length > 0) {
                    return new String(raw, StandardCharsets.UTF_8).replace('\0', ' ');
                }
            } catch (IOException | RuntimeException e) {
                // 이미 끝났거나 읽을 권한이 없다: JDK의 값으로 넘어간다
            }
        }
        return process.info()
                .commandLine() // process-info-allowed: 세기만 하고 아무것도 끄지 않는다. Windows는 line()이 먼저 건너뛴다
                .orElse("");
    }

    /** 읽은 프로세스로 만든 줄. */
    static String line(List<Seen> processes) {
        int daemons = 0;
        int workers = 0;
        long bytes = 0;
        boolean allKnown = true;
        for (Seen process : processes) {
            if (process.command()
                    .contains(DAEMON_MAIN)) {
                daemons++;
            } else if (process.command()
                    .contains(WORKER_NAME)) {
                workers++;
            } else {
                continue;
            }
            if (process.rssBytes() < 0) {
                allKnown = false;
            } else {
                bytes += process.rssBytes();
            }
        }
        String memory = daemons + workers == 0
                ? ""
                : allKnown ? String.format(Locale.ROOT, ", 메모리 %.1fGB", bytes / GIB) : ", 메모리는 이 OS에서 재지 않습니다";
        return String.format(Locale.ROOT,
                "   실행 중인 Gradle 데몬 %d개·worker(Gradle Worker Daemon) %d개(이 PC 전체, 다른 프로젝트 포함%s. 판정에는 쓰지 않습니다)", daemons,
                workers,
                memory);
    }

    /** {@code /proc/<pid>/status}의 VmRSS(바이트). 읽지 못하면(이미 끝남, 권한) 0: 끝난 프로세스는 메모리를 쓰지 않는다. */
    private static long linuxRss(long pid) {
        try {
            for (String line : Files.readAllLines(Path.of("/proc", Long.toString(pid), "status"),
                    StandardCharsets.UTF_8)) {
                if (line.startsWith("VmRSS:")) {
                    // "VmRSS: 123456 kB"
                    return Long.parseLong(line.replaceAll("[^0-9]", "")) * 1024;
                }
            }
        } catch (IOException | RuntimeException e) {
            return 0;
        }
        return 0;
    }
}
