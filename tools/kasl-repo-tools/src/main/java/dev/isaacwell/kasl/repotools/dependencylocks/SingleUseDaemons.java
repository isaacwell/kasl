package dev.isaacwell.kasl.repotools.dependencylocks;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * {@code gradlew --no-daemon}이 띄운 일회용 데몬(single-use daemon)이 끝나길 기다린다.
 *
 * <p>
 * 이 저장소는 {@code gradle.properties}에 {@code org.gradle.jvmargs}를 두므로 {@code --no-daemon}이어도 Gradle 클라이언트는 그 설정의 일회용 데몬을
 * 띄워 빌드를 맡긴다("To honour the JVM settings for this build a single-use Daemon process will be forked"). 데몬은 빌드 결과를 보낸 뒤
 * 클라이언트와의 연결을 먼저 끊고, 그다음에 {@code GRADLE_USER_HOME/caches/<버전>}의 캐시를 닫고 오래된 캐시·데몬 기록을 지운 뒤 끝난다. 클라이언트({@code gradlew})는
 * 연결이 끊기면 바로 끝난다. 그 직후 {@code GRADLE_USER_HOME}을 지우면 데몬이 아직 쓰고 있는 {@code caches/<버전>}이 비지 않아
 * {@code DirectoryNotEmptyException}이 난다.
 *
 * <p>
 * 데몬은 자기 기록을 {@code GRADLE_USER_HOME/daemon/<버전>/daemon-<pid>.out.log}에 쓴다. 이 캐시는 다른 빌드의 데몬이 쓰지 않으므로 파일 이름의 pid가 기다릴
 * 데몬이다. 그 프로세스가 끝날 때까지 기다리되, 데몬이 이미 끝나 같은 pid를 다른 프로세스가 받았으면 기다리지 않는다({@link #startedBy}).
 */
final class SingleUseDaemons {

    /** 데몬이 캐시를 닫고 정리를 마치는 데 넉넉한 시간. 넘으면 캐시를 지우지 않고 남은 pid를 알리며 실패한다. */
    static final Duration TIMEOUT = Duration.ofMinutes(2);

    private static final Pattern LOG = Pattern.compile("daemon-(\\d+)\\.out\\.log");

    private SingleUseDaemons() {
    }

    /** {@code GRADLE_USER_HOME/daemon/<버전>/}의 기록 파일로 본 데몬: pid와 기록 파일을 마지막으로 고친 시각. */
    record Daemon(long pid, Instant logModified) {
    }

    /** 이 {@code GRADLE_USER_HOME}을 쓴 데몬. 데몬을 띄우지 않았으면(빌드가 클라이언트 안에서 돌았으면) 비어 있다. */
    static List<Daemon> recorded(Path gradleUserHome) {
        Path daemonDir = gradleUserHome.resolve("daemon");
        List<Daemon> daemons = new ArrayList<>();
        if (!Files.isDirectory(daemonDir)) {
            return daemons;
        }
        try (Stream<Path> files = Files.walk(daemonDir, 2)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .toList()) {
                Matcher matcher = LOG.matcher(file.getFileName()
                        .toString());
                if (matcher.matches()) {
                    daemons.add(new Daemon(Long.parseLong(matcher.group(1)), Files.getLastModifiedTime(file)
                            .toInstant()));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return daemons;
    }

    /**
     * 이 {@code GRADLE_USER_HOME}을 쓴 데몬이 모두 끝날 때까지 기다린다.
     *
     * @throws DevToolException
     *             {@code timeout} 안에 끝나지 않은 데몬이 있으면
     */
    static void awaitExit(Path gradleUserHome, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        for (Daemon daemon : recorded(gradleUserHome)) {
            Optional<ProcessHandle> process = ProcessHandle.of(daemon.pid())
                    .filter(handle -> startedBy(handle.info()
                            .startInstant(), daemon.logModified()));
            if (process.isEmpty()) {
                continue;
            }
            try {
                process.get()
                        .onExit()
                        .get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            } catch (TimeoutException e) {
                throw DevToolException.fail("Gradle 데몬(pid " + daemon.pid() + ")이 " + timeout.toSeconds()
                        + "초 안에 끝나지 않았습니다. 이 데몬이 쓰는 임시 캐시를 지우지 않습니다: " + gradleUserHome);
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
                throw DevToolException.fail("Gradle 데몬(pid " + daemon.pid() + ")이 끝나기를 기다리는 동안 중단되었습니다");
            } catch (ExecutionException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /**
     * 지금 그 pid의 프로세스가 기록 파일을 쓴 데몬인가. 데몬은 기록 파일을 고치기 전에 시작했으므로, 마지막 수정보다 뒤에 시작한 프로세스는 데몬이 끝난 뒤 같은 pid를 받은 다른 프로세스다. 시작
     * 시각을 모르면 데몬으로 본다: 기다림이 길어질 수는 있어도 쓰는 중인 캐시를 지우지는 않는다.
     */
    static boolean startedBy(Optional<Instant> processStart, Instant logModified) {
        return processStart.map(start -> !start.isAfter(logModified))
                .orElse(true);
    }
}
