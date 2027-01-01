package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 이 도구가 띄운 프로세스를 pid 파일로 다시 알아본다. 다른 프로그램이 같은 번호를 물려받았을 수 있으므로 번호만으로는 끄지 않는다.
 *
 * <p>
 * 증거는 시작 시각이다: 띄울 때 pid와 {@link ProcessHandle.Info#startInstant()}를 함께 pid 파일에 적고, 다시 볼 때 그 번호의 프로세스가 살아 있고 시작 시각이 적힌
 * 것과 같으면(OS의 허용 차이 안, {@link Rules}) 자기 것이다. 시작 시각은 리눅스·macOS·Windows 모두 JDK가 준다.
 *
 * <p>
 * 명령줄({@code commandLine()}·{@code arguments()})은 요구하지 않는다: Windows의 JDK가 주지 않는다(그 OS의 {@code ProcessHandleImpl}은 실행 파일
 * 경로·시작 시각·CPU 시간·사용자만 채운다). 명령줄을 아는 OS에서는 함께 본다: 전부 아는데 {@code marker}(jar 경로 등)가 없으면 다른 프로그램이다. 리눅스의 JDK는 명령줄이 한
 * 페이지(4KB)를 넘으면 인자를 비우고 앞부분만 주므로, 인자를 모르면 marker가 없어도 다른 프로그램으로 보지 않고 시작 시각으로 정한다. 리눅스는 시계가 옮겨지면(NTP, 절전 뒤) JDK가 다시
 * 계산하는 시작 시각도 함께 옮겨지므로, 명령줄에 marker가 있으면 시작 시각이 크게 달라도 자기 것으로 본다.
 *
 * <p>
 * 판정은 셋이다({@link Match}). 살아 있는데 자기 것임을 보이지 못한 프로세스({@link Match#UNPROVEN})는 끄지 않고 pid 파일도 지우지 않는다: 지우면 정말 자기 것이었을 때 다시
 * 찾을 길이 없어진다. 호출하는 쪽은 {@link #unprovenNotice}로 알린다. pid 파일이 없거나 형식이 다르거나 시작 시각이 비었거나 그 번호가 끝났으면 {@link Match#GONE}이다.
 * 같은 실행 안에서 띄운 프로세스는 이것과 따로 {@link Cleanups}가 핸들로 끈다(pid 파일을 거치지 않는다).
 *
 * <p>
 * 다른 곳에서 {@code ProcessHandle.Info}의 명령줄을 읽지 않는다: {@code ProcessInfoUsageTest}(kasl-repo-tools)가 이 파일 밖의 사용을 막는다. 꼭
 * 필요하면 그 줄에 {@value #ALLOW_COMMENT}와 이유를 적는다.
 */
public final class OwnedProcess {

    /** 이 파일 밖에서 명령줄을 읽는 줄에 붙이는 허용 표시. 뒤에 이유를 적는다. */
    public static final String ALLOW_COMMENT = "process-info-allowed:";

    /**
     * 리눅스의 허용 차이. 리눅스의 JDK는 시작 시각을 부팅 시각(초 단위인 {@code /proc/stat}의 btime)에 클록 틱을 더해 만들므로 JVM마다 1초까지 어긋날 수 있다. 그 안에 같은
     * 번호의 다른 프로세스가 시작하려면 우리 프로세스가 시작 직후 끝나고 번호가 곧바로 다시 쓰여야 한다.
     */
    static final Duration LINUX_TOLERANCE = Duration.ofSeconds(2);

    /** Windows·macOS의 허용 차이. 커널이 적어 둔 생성 시각을 밀리초로 그대로 주므로 같은 프로세스면 같다. */
    static final Duration EXACT_TOLERANCE = Duration.ofMillis(5);

    private static final String PID_KEY = "PID=";
    private static final String STARTED_KEY = "STARTED=";

    private OwnedProcess() {
    }

    /** pid 파일의 판정. */
    public enum Match {
        /** 살아 있고 이 도구가 띄운 것이다. */
        OURS,
        /** pid 파일이 없거나 읽을 수 없거나, 그 번호가 끝났거나, 명령줄로 다른 프로그램임이 드러났다. pid 파일은 지워도 된다. */
        GONE,
        /** 그 번호가 살아 있지만 자기 것임을 보이지 못했다(시작 시각이 다르거나 모른다). 끄지 않고 pid 파일도 남긴다. */
        UNPROVEN
    }

    /**
     * pid 파일을 본 결과.
     *
     * @param pid
     *            pid 파일의 번호(읽지 못하면 0)
     * @param process
     *            {@link Match#OURS}일 때 그 프로세스
     */
    public record Lookup(Match match, long pid, Optional<ProcessHandle> process) {
    }

    /** OS의 허용 차이와 명령줄의 marker가 시작 시각의 차이를 덮는가. */
    record Rules(Duration tolerance, boolean markerOverridesStart) {

        static Rules forThisOs() {
            return Os.isLinux() ? new Rules(LINUX_TOLERANCE, true) : new Rules(EXACT_TOLERANCE, false);
        }
    }

    /** pid 파일에 적힌 것. */
    record Recorded(long pid, Instant started) {
    }

    /** 다시 본 프로세스. 모르는 값은 비어 있다(Windows의 명령줄). */
    record Observed(Optional<Instant> started, Optional<String> commandLine, Optional<List<String>> arguments) {

        static Observed of(ProcessHandle process) {
            ProcessHandle.Info info = process.info();
            return new Observed(info.startInstant(), info.commandLine(), info.arguments()
                    .map(List::of));
        }
    }

    /**
     * 띄운 프로세스의 pid와 시작 시각을 pid 파일에 적는다. 시작 시각을 모르면 번호만 적는다(다시 볼 때 자기 것으로 보지 않는다: 끄지 않는 쪽이 안전하다).
     */
    public static void record(Path pidFile, ProcessHandle process) {
        String started = process.info()
                .startInstant()
                .map(Instant::toString)
                .orElse("");
        try {
            Files.writeString(pidFile, format(process.pid(), started), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** pid 파일의 내용. */
    static String format(long pid, String started) {
        return PID_KEY + pid + "\n" + STARTED_KEY + started + "\n";
    }

    /** pid 파일을 읽는다. 없거나 모양이 다르거나 시작 시각이 비어 있으면 비어 있다. */
    static Optional<Recorded> read(Path pidFile) {
        if (!Files.isReadable(pidFile)) {
            return Optional.empty();
        }
        try {
            return parse(Files.readString(pidFile, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    static Optional<Recorded> parse(String text) {
        long pid = 0;
        Instant started = null;
        try {
            for (String raw : text.lines()
                    .toList()) {
                String line = raw.strip();
                if (line.startsWith(PID_KEY)) {
                    pid = Long.parseLong(line.substring(PID_KEY.length()));
                } else if (line.startsWith(STARTED_KEY) && line.length() > STARTED_KEY.length()) {
                    started = Instant.parse(line.substring(STARTED_KEY.length()));
                }
            }
        } catch (NumberFormatException | DateTimeException e) {
            return Optional.empty();
        }
        if (pid <= 0 || started == null) {
            return Optional.empty();
        }
        return Optional.of(new Recorded(pid, started));
    }

    /** pid 파일의 번호만(알림용). 읽지 못하면 0. 자기 것인지는 보지 않는다. */
    public static long recordedPid(Path pidFile) {
        return read(pidFile).map(Recorded::pid)
                .orElse(0L);
    }

    /**
     * pid 파일을 보고 판정한다.
     *
     * @param marker
     *            명령줄을 아는 OS에서 명령줄에 있어야 하는 글(jar 경로 등). 빈 문자열이면 보지 않는다
     */
    public static Lookup lookup(Path pidFile, String marker) {
        Optional<Recorded> recorded = read(pidFile);
        if (recorded.isEmpty()) {
            return new Lookup(Match.GONE, 0, Optional.empty());
        }
        long pid = recorded.get()
                .pid();
        Optional<ProcessHandle> alive = ProcessHandle.of(pid)
                .filter(ProcessHandle::isAlive);
        if (alive.isEmpty()) {
            return new Lookup(Match.GONE, pid, Optional.empty());
        }
        Match match = judge(recorded.get(), Observed.of(alive.get()), marker, Rules.forThisOs());
        return new Lookup(match, pid, match == Match.OURS ? alive : Optional.empty());
    }

    /** pid 파일의 프로세스가 살아 있고 이 도구가 띄운 것이면 그 핸들({@link #lookup}의 {@link Match#OURS}). */
    public static Optional<ProcessHandle> find(Path pidFile, String marker) {
        return lookup(pidFile, marker).process();
    }

    /**
     * pid 파일의 프로세스가 이 도구가 띄운 것이면 하위 프로세스까지 끄고({@link ProcessTree#kill}) pid 파일을 지운다. 그 번호가 끝났으면 pid 파일만 지운다. 살아 있는데 자기
     * 것임을 보이지 못하면({@link Match#UNPROVEN}) 끄지도 지우지도 않는다.
     *
     * @return 본 결과. 끈 것은 {@link Match#OURS}다
     */
    public static Lookup stop(Path pidFile, String marker, Duration grace) {
        Lookup found = lookup(pidFile, marker);
        if (found.match() == Match.UNPROVEN) {
            return found;
        }
        found.process()
                .ifPresent(handle -> ProcessTree.kill(handle, grace));
        delete(pidFile);
        return found;
    }

    /** pid 파일을 지운다(이 실행이 핸들로 이미 끈 뒤 등). */
    public static void delete(Path pidFile) {
        try {
            Files.deleteIfExists(pidFile);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@link Match#UNPROVEN}일 때 사람에게 보일 알림: 무엇이 남았고 어떻게 확인해 정리하는지. */
    public static String unprovenNotice(Path pidFile, long pid) {
        String check = Os.isWindows()
                ? "PowerShell에서 Get-CimInstance Win32_Process -Filter \"ProcessId=" + pid
                        + "\" | Select-Object ProcessId,CreationDate,CommandLine"
                : "ps -o pid,lstart,args -p " + pid;
        return "기록과 시작 시각이 다른 프로세스가 같은 번호로 살아 있습니다(pid " + pid + ", 기록 " + pidFile
                + "). 중지하지 않고 기록도 남겨 둡니다. " + check + "로 확인해, 이 도구가 실행한 앱이면 직접 중지하고, 아니면 기록 파일만 삭제하세요";
    }

    /**
     * 살아 있는 프로세스가 적어 둔 그것인가. 명령줄을 전부 알고(인자가 있고) {@code marker}가 없으면 다른 프로그램이다. 시작 시각이 허용 차이 안이면 자기 것이고, 다르면 리눅스에서 명령줄에
     * marker가 있을 때만 자기 것이다(시계가 옮겨진 경우). 시작 시각을 모르면 보이지 못한 것이다.
     */
    static Match judge(Recorded recorded, Observed observed, String marker, Rules rules) {
        boolean markerSeen = false;
        if (!marker.isEmpty()) {
            boolean inLine = observed.commandLine()
                    .map(line -> line.contains(marker))
                    .orElse(false);
            boolean inArguments = observed.arguments()
                    .map(arguments -> arguments.stream()
                            .anyMatch(argument -> argument.contains(marker)))
                    .orElse(false);
            markerSeen = inLine || inArguments;
            if (!markerSeen && observed.arguments()
                    .isPresent()) {
                return Match.GONE;
            }
        }
        if (observed.started()
                .isPresent()) {
            Duration gap = Duration.between(recorded.started(), observed.started()
                    .get())
                    .abs();
            if (gap.compareTo(rules.tolerance()) <= 0) {
                return Match.OURS;
            }
        }
        if (markerSeen && rules.markerOverridesStart()) {
            return Match.OURS;
        }
        return Match.UNPROVEN;
    }
}
