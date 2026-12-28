package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OwnedProcessTest {

    private static final Instant STARTED = Instant.parse("2026-12-17T01:02:03.456Z");
    private static final String JAR = "/w/build/libs/app.jar";
    private static final OwnedProcess.Rules LINUX = new OwnedProcess.Rules(OwnedProcess.LINUX_TOLERANCE, true);
    private static final OwnedProcess.Rules EXACT = new OwnedProcess.Rules(OwnedProcess.EXACT_TOLERANCE, false);

    private static OwnedProcess.Recorded createRecorded() {
        return new OwnedProcess.Recorded(4242, STARTED);
    }

    private static OwnedProcess.Observed createObserved(Instant started, String commandLine) {
        return new OwnedProcess.Observed(Optional.of(started), Optional.of(commandLine), Optional.empty());
    }

    private static OwnedProcess.Observed createWindowsObserved(Instant started) {
        return new OwnedProcess.Observed(Optional.of(started), Optional.empty(), Optional.empty());
    }

    @Nested
    @DisplayName("judge 테스트")
    class JudgeTest {

        @Test
        @DisplayName("명령줄과 인자를 모르면(Windows의 JDK) 시작 시각이 같은 것만으로 자기 것이다")
        void judge_noCommandLine_startDecides() {
            // When, Then
            assertThat(OwnedProcess.judge(createRecorded(), createWindowsObserved(STARTED), JAR, EXACT))
                    .isEqualTo(OwnedProcess.Match.OURS);
        }

        @Test
        @DisplayName("같은 번호를 물려받은 프로세스(시작 시각이 다르고 명령줄로도 보이지 못함)는 자기 것으로 보지 않고 기록을 남길 UNPROVEN이다")
        void judge_reusedPid_unproven() {
            // Given
            OwnedProcess.Observed windows = createWindowsObserved(STARTED.plus(Duration.ofMinutes(5)));

            // When, Then
            assertThat(List.of(OwnedProcess.judge(createRecorded(), windows, JAR, EXACT), OwnedProcess.judge(
                    createRecorded(), windows, JAR, LINUX))).containsOnly(OwnedProcess.Match.UNPROVEN);
        }

        @Test
        @DisplayName("Windows·macOS는 허용 차이가 몇 밀리초뿐이라 10밀리초가 달라도 자기 것이 아니다")
        void judge_exactOs_smallGapRejected() {
            // Given
            OwnedProcess.Observed close = createWindowsObserved(STARTED.plusMillis(3));
            OwnedProcess.Observed off = createWindowsObserved(STARTED.plusMillis(10));

            // When, Then
            assertThat(List.of(OwnedProcess.judge(createRecorded(), close, JAR, EXACT), OwnedProcess.judge(
                    createRecorded(), off, JAR, EXACT))).containsExactly(OwnedProcess.Match.OURS,
                            OwnedProcess.Match.UNPROVEN);
        }

        @Test
        @DisplayName("리눅스의 JDK가 부팅 시각을 초 단위로 다시 계산해 생기는 1초 어긋남은 같은 시작으로 본다")
        void judge_linuxWithinTolerance_ours() {
            // Given
            OwnedProcess.Observed linux = new OwnedProcess.Observed(Optional.of(STARTED.plusSeconds(1)),
                    Optional.empty(), Optional.empty());

            // When, Then
            assertThat(OwnedProcess.judge(createRecorded(), linux, JAR, LINUX)).isEqualTo(OwnedProcess.Match.OURS);
        }

        @Test
        @DisplayName("리눅스에서 시계가 옮겨져 시작 시각이 크게 달라도 명령줄에 marker가 있으면 자기 것이다")
        void judge_linuxClockJumpWithMarker_ours() {
            // Given
            OwnedProcess.Observed jumped = createObserved(STARTED.plus(Duration.ofHours(3)), "java -jar " + JAR);

            // When, Then
            assertThat(List.of(OwnedProcess.judge(createRecorded(), jumped, JAR, LINUX), OwnedProcess.judge(
                    createRecorded(), jumped, JAR, EXACT))).containsExactly(OwnedProcess.Match.OURS,
                            OwnedProcess.Match.UNPROVEN);
        }

        @Test
        @DisplayName("시작 시각을 모르면 명령줄에 marker가 없는 한 UNPROVEN이다(끄지 않는다)")
        void judge_unknownStart_unproven() {
            // Given
            OwnedProcess.Observed unknown = new OwnedProcess.Observed(Optional.empty(), Optional.empty(),
                    Optional.empty());

            // When, Then
            assertThat(OwnedProcess.judge(createRecorded(), unknown, JAR, EXACT))
                    .isEqualTo(OwnedProcess.Match.UNPROVEN);
        }

        @Test
        @DisplayName("명령줄을 아는데 명령줄에도 인자에도 marker가 없으면 다른 프로그램(GONE)이고, 인자에만 있어도 자기 것이다")
        void judge_commandLineKnown_markerChecked() {
            // Given
            OwnedProcess.Observed other = new OwnedProcess.Observed(Optional.of(STARTED), Optional.of(
                    "java -jar other.jar"), Optional.of(List.of("-jar", "other.jar")));
            OwnedProcess.Observed argumentsOnly = new OwnedProcess.Observed(Optional.of(STARTED), Optional.empty(),
                    Optional.of(List.of("-jar", JAR)));

            // When, Then
            assertThat(List.of(OwnedProcess.judge(createRecorded(), other, JAR, LINUX), OwnedProcess.judge(
                    createRecorded(), argumentsOnly, JAR, LINUX),
                    OwnedProcess.judge(createRecorded(), other, "",
                            LINUX)))
                    .containsExactly(OwnedProcess.Match.GONE, OwnedProcess.Match.OURS,
                            OwnedProcess.Match.OURS);
        }

        @Test
        @DisplayName("명령줄이 길어 잘렸으면(리눅스의 JDK는 인자를 비우고 앞부분만 준다) marker가 없어도 시작 시각으로 정한다")
        void judge_truncatedCommandLine_startDecides() {
            // Given
            OwnedProcess.Observed same = createObserved(STARTED, "java -cp /w/a.jar:/w/b");
            OwnedProcess.Observed other = createObserved(STARTED.plus(Duration.ofMinutes(5)), "java -cp /w/a.jar:/w/b");

            // When, Then
            assertThat(List.of(OwnedProcess.judge(createRecorded(), same, JAR, LINUX), OwnedProcess.judge(
                    createRecorded(), other, JAR, LINUX))).containsExactly(OwnedProcess.Match.OURS,
                            OwnedProcess.Match.UNPROVEN);
        }
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("record가 쓰는 형식(PID=·STARTED=)을 읽는다")
        void parse_currentFormat_read() {
            // When, Then
            assertThat(OwnedProcess.parse(OwnedProcess.format(4242, STARTED.toString()))).contains(createRecorded());
        }

        @Test
        @DisplayName("번호만 적힌 것, 시작 시각이 빈 것, 깨진 값은 비어 있다")
        void parse_oldOrBroken_empty() {
            // When, Then
            assertThat(List.of(OwnedProcess.parse("4242\n"), OwnedProcess.parse(OwnedProcess.format(4242, "")),
                    OwnedProcess.parse("PID=abc\nSTARTED=" + STARTED + "\n"), OwnedProcess.parse(
                            "PID=4242\nSTARTED=어제\n"),
                    OwnedProcess.parse(""))).allMatch(Optional::isEmpty);
        }
    }

    @Nested
    @DisplayName("lookup·stop 테스트")
    class LookupTest {

        @Test
        @DisplayName("pid 파일이 없거나 번호만 적혀 있으면 GONE이고, stop은 아무것도 끄지 않고 파일만 지운다")
        void stop_missingOrOldFormat_gone(@TempDir Path dir) throws IOException {
            // Given: 번호만 적힌 파일의 번호는 이 테스트를 돌리는 JVM의 것이다(꺼지면 안 된다)
            Path old = dir.resolve("old.pid");
            Files.writeString(old, ProcessHandle.current()
                    .pid() + "\n");

            // When
            OwnedProcess.Match missing = OwnedProcess.lookup(dir.resolve("none.pid"), "")
                    .match();
            OwnedProcess.Match stopped = OwnedProcess.stop(old, "", Duration.ofSeconds(1))
                    .match();

            // Then
            assertThat(List.of(missing, stopped, Files.exists(old))).containsExactly(OwnedProcess.Match.GONE,
                    OwnedProcess.Match.GONE, false);
        }

        @Test
        @DisplayName("살아 있는 번호의 시작 시각이 기록과 다르면 stop은 끄지 않고 pid 파일도 지우지 않는다")
        void stop_startDiffers_keepsProcessAndFile(@TempDir Path dir) throws IOException {
            // Given: 이 테스트를 돌리는 JVM을 한 시간 앞에 시작한 것으로 적는다
            Path pidFile = dir.resolve("app.pid");
            Files.writeString(pidFile, OwnedProcess.format(ProcessHandle.current()
                    .pid(),
                    Instant.now()
                            .minus(Duration.ofHours(1))
                            .toString()));

            // When
            OwnedProcess.Lookup found = OwnedProcess.stop(pidFile, "", Duration.ofSeconds(1));

            // Then
            assertThat(List.of(found.match(), found.pid(), Files.exists(pidFile))).containsExactly(
                    OwnedProcess.Match.UNPROVEN, ProcessHandle.current()
                            .pid(),
                    true);
        }

        @Test
        @DisplayName("띄운 프로세스는 pid 파일로 다시 찾고, stop은 그것을 끄고 파일을 지운다")
        void stop_recordedChild_killed(@TempDir Path dir) throws Exception {
            // Given
            Process child = new ProcessBuilder(Helper.command("sleep", "60")).start();
            try {
                Path pidFile = dir.resolve("app.pid");
                OwnedProcess.record(pidFile, child.toHandle());
                Optional<ProcessHandle> found = OwnedProcess.find(pidFile, Helper.class.getName());

                // When
                OwnedProcess.Match stopped = OwnedProcess.stop(pidFile, "", Duration.ofSeconds(10))
                        .match();
                // Windows는 끝났다고 알린 직후에도 Process.isAlive()가 잠깐 true일 수 있다
                child.waitFor(5, TimeUnit.SECONDS);

                // Then
                assertThat(List.of(found.map(ProcessHandle::pid), stopped, child.isAlive(), Files.exists(pidFile)))
                        .containsExactly(Optional.of(child.pid()), OwnedProcess.Match.OURS, false, false);
            } finally {
                child.destroyForcibly();
                child.waitFor(10, TimeUnit.SECONDS);
            }
        }
    }

    @Nested
    @DisplayName("unprovenNotice 테스트")
    class UnprovenNoticeTest {

        @Test
        @DisplayName("무엇이 남았는지와 그 번호를 확인하는 명령을 알린다")
        void unprovenNotice_pid_includesCheck() {
            // When
            String notice = OwnedProcess.unprovenNotice(Path.of("build/run-dev/start-app.pid"), 4242);

            // Then
            assertThat(notice).contains("기록과 시작 시각이 다른 프로세스가 같은 번호로 살아 있습니다(pid 4242", "start-app.pid",
                    Os.isWindows() ? "ProcessId=4242" : "ps -o pid,lstart,args -p 4242");
        }
    }
}
