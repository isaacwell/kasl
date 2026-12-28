package dev.isaacwell.kasl.repotools.checkos;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongSupplier;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.GradleProperties;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code ./kasl-repo check os}: Windows·macOS PC에서 OS에 따라 달라지는 경로(프로세스 띄우기와 인자, 경로·인코딩, 컨테이너 엔진 연결, 이 PC와 컨테이너 사이의 연결)를
 * 기존 명령으로 확인한다. 리눅스에서 도는 전체 검사({@code check all})를 대신하지 않는다. 릴리스 전에 실제 PC에서 한 번씩 돌린다.
 * <ul>
 * <li>단계({@link #STEPS})를 실행 스크립트({@code kasl-repo}, Windows는 {@code kasl-repo.cmd})로 차례로 돌리고 처음 실패한 단계에서 멈춘다. 함께 돌리지
 * 않는다: 메모리가 작은 PC에서는 함께 돌리면 불안정하게 실패한다.
 * <li>단계마다 걸린 시간을 찍고, 모두 통과하면 결과 한 줄({@link OsCheckLine})을 찍는다. 그 줄을 {@value OsCheckLine#RECORDS}에 더해 커밋하면
 * {@code release freeze}가 릴리스 조건으로 읽는다.
 * <li>건너뛴 단계(종료 코드 77)는 통과가 아니다: 확인하지 못한 것을 확인했다고 적지 않는다.
 * </ul>
 */
public final class CheckOsCommand implements Command {

    /** 단계 하나: 이름과 실행 스크립트에 줄 인자. */
    public record Step(String name, List<String> args) {
    }

    /** 단계. 차례대로 돈다. 순서는 싼 것부터: 앞에서 막히면 뒤의 긴 단계를 기다리지 않는다. */
    public static final List<Step> STEPS = List.of(new Step("doctor", List.of("doctor")),
            new Step("build", List.of("build")),
            new Step("new-site", List.of("test", "new-site", "--image", "--with-demo", "--check-generated")),
            new Step("e2e-chromium", List.of("test", "e2e", "demo", "--project=chromium")),
            new Step("ui-demo-chromium", List.of("test", "ui", "demo", "--project=chromium")),
            new Step("deploy", List.of("check", "deploy")));

    static final String USAGE = """
            사용법: ./kasl-repo check os
              Windows·macOS PC에서 OS에 따라 달라지는 경로를 기존 명령으로 차례로 확인합니다. 처음 실패한 단계에서 멈춥니다.
                doctor → build → test new-site --image --with-demo --check-generated
                → test e2e demo --project=chromium → test ui demo --project=chromium → check deploy
              모두 통과하면 결과 한 줄(kasl-os-check version=… os=… arch=… commit=… date=…)을 찍습니다.
              그 줄을 scripts/os-checked.txt에 더해 커밋하세요. 마이너 릴리스(x.y.0)의 release freeze가 Windows·macOS의 줄을 확인합니다.
              커밋하지 않은 변경이 있거나 git으로 커밋을 알 수 없으면 결과 줄의 커밋이 그 표시가 되어 릴리스 조건으로 치지 않습니다.
              Windows 16GB PC에서는 1.5~2시간쯤 걸립니다.""";

    /** 단계를 돌리고 종료 코드를 받는다. 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    public interface Runner {

        /**
         * 명령을 돌린다.
         *
         * @param command
         *            명령
         * @param dir
         *            작업 폴더
         * @return 종료 코드
         */
        int run(List<String> command, Path dir);
    }

    /** 결과 줄에 적는 이 PC와 작업 트리의 사실. 테스트는 가짜를 넣는다. */
    public interface Facts {

        /** KASL 버전. */
        String version(Path root);

        /** OS 이름({@link OsCheckLine#osName}). */
        String os();

        /** CPU 이름. */
        String arch();

        /** 확인한 커밋({@link OsCheckLine}의 {@code commit}). */
        String commit(Path root);

        /** 오늘. */
        LocalDate today();
    }

    private static final Facts REAL_FACTS = new Facts() {

        @Override
        public String version(Path root) {
            String version = GradleProperties.get(root.resolve("gradle.properties"), "version");
            return version == null || version.isBlank() ? OsCheckLine.UNKNOWN : version.strip();
        }

        @Override
        public String os() {
            return OsCheckLine.osName(Os.current());
        }

        @Override
        public String arch() {
            return Os.containerArch();
        }

        @Override
        public String commit(Path root) {
            ProcResult head = git(root, "rev-parse", "--verify", "--quiet", "HEAD");
            String hash = head == null || !head.ok() ? null : head.firstLine();
            if (hash == null || hash.isBlank()) {
                return OsCheckLine.UNKNOWN;
            }
            ProcResult status = git(root, "status", "--porcelain", "--untracked-files=no");
            if (status == null || !status.ok()) {
                return OsCheckLine.UNKNOWN;
            }
            return status.out()
                    .isBlank() ? hash.strip() : hash.strip() + OsCheckLine.DIRTY;
        }

        @Override
        public LocalDate today() {
            return LocalDate.now(ZoneId.systemDefault());
        }
    };

    private final Runner runner;

    private final Facts facts;

    private final LongSupplier nanoTime;

    /** 실제 단계로 만든다. */
    public CheckOsCommand() {
        this(CheckOsCommand::system, REAL_FACTS, System::nanoTime);
    }

    CheckOsCommand(Runner runner, Facts facts, LongSupplier nanoTime) {
        this.runner = runner;
        this.facts = facts;
        this.nanoTime = nanoTime;
    }

    @Override
    public String name() {
        return "check os";
    }

    @Override
    public String summary() {
        return "Windows·macOS에서 OS에 따라 달라지는 경로를 차례로 확인하고 결과 한 줄을 냅니다(릴리스 전)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.CHECK;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        if (!args.isEmpty()) {
            throw DevToolException.usage(USAGE);
        }
        Path root = context.root();
        String commit = facts.commit(root);
        if (!OsCheckLine.committed(commit)) {
            context.out()
                    .println(new GuideText().line("알림: 커밋하지 않은 변경이 있거나 커밋을 알 수 없습니다.")
                            .item("커밋", commit)
                            .text("통과해도 결과 줄을 릴리스 조건으로 인정하지 않습니다."));
        }
        List<String> rows = new ArrayList<>();
        long started = nanoTime.getAsLong();
        for (Step step : STEPS) {
            List<String> command = command(root, step);
            context.out()
                    .println("\n== check os: " + step.name() + " (./kasl-repo " + String.join(" ", step.args()) + ")");
            context.out()
                    .flush();
            long stepStarted = nanoTime.getAsLong();
            int code = runner.run(command, root);
            long seconds = seconds(nanoTime.getAsLong() - stepStarted);
            String result = code == Exit.OK ? "통과" : code == Exit.SKIPPED ? "건너뜀(77)" : "실패(종료 코드 " + code + ")";
            rows.add(row(step.name(), seconds, result));
            if (code != Exit.OK) {
                summary(context, rows, seconds(nanoTime.getAsLong() - started));
                context.out()
                        .println(GuideText
                                .fold("OS 확인 실패: " + step.name() + " 단계가 " + result + "로 끝나 멈췄습니다. 결과 줄은 내지 않습니다"));
                context.out()
                        .flush();
                return code == Exit.SKIPPED ? Exit.FAIL : code;
            }
        }
        summary(context, rows, seconds(nanoTime.getAsLong() - started));
        OsCheckLine line = new OsCheckLine(facts.version(root), facts.os(), facts.arch(), commit, facts.today()
                .toString());
        context.out()
                .println("OS 확인 통과. 아래 한 줄을 " + OsCheckLine.RECORDS + "에 더해 커밋하세요:");
        context.out()
                .println(line.format());
        context.out()
                .flush();
        return Exit.OK;
    }

    /** 단계의 명령: 실행 스크립트와 인자. */
    static List<String> command(Path root, Step step) {
        List<String> command = new ArrayList<>();
        command.add(root.resolve(Os.isWindows() ? "kasl-repo.cmd" : "kasl-repo")
                .toString());
        command.addAll(step.args());
        return command;
    }

    private static void summary(Context context, List<String> rows, long totalSeconds) {
        context.out()
                .println("\n== check os 요약");
        for (String row : rows) {
            context.out()
                    .println(row);
        }
        context.out()
                .println(row("전체", totalSeconds, ""));
    }

    /** 요약 표의 한 줄: 이름, 걸린 시간, 결과. */
    static String row(String name, long seconds, String result) {
        String text = name + " ".repeat(Math.max(1, NAME_COLUMNS + 1 - GuideText.columns(name)))
                + String.format(Locale.ROOT,
                        "%6d초 (%d분 %d초)  %s", seconds, seconds / 60, seconds % 60, result);
        return text.stripTrailing();
    }

    /** 요약 표의 이름 칸 너비(화면 칸). */
    private static final int NAME_COLUMNS = 18;

    private static long seconds(long nanos) {
        return Duration.ofNanos(nanos)
                .toSeconds();
    }

    private static @Nullable ProcResult git(Path root, String... args) {
        List<String> command = new ArrayList<>(List.of("git", "-C", root.toString()));
        command.addAll(List.of(args));
        try {
            return Proc.of(command)
                    .capture()
                    .stderr(Sink.discard())
                    .run();
        } catch (RuntimeException e) {
            // git이 없는 PC(압축 파일로 옮긴 작업 트리)
            return null;
        }
    }

    private static int system(List<String> command, Path dir) {
        return Proc.of(command)
                .dir(dir)
                .run()
                .exitCode();
    }
}
