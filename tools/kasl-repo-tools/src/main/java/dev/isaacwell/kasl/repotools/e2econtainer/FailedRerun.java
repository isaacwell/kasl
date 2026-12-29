package dev.isaacwell.kasl.repotools.e2econtainer;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.LogLeaks;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 처음에는 trace·스크린샷 없이 돌리고, 실패한 테스트만 기록을 켜고 다시 돌린다. {@code test ui core|demo}와 {@code test e2e demo}의 {@value #OPTION}이
 * 쓴다.
 *
 * <ol>
 * <li>시작할 때 이전 실행의 {@code .last-run.json}과 다시 돌린 결과(폴더와 보고)를 지운다. Playwright가 새로 쓰지 못하고 끝났을 때 이전 목록으로 다시 돌거나, 이전 trace가
 * 이번 것처럼 남지 않게 한다.
 * <li>첫 실행: {@code KASL_E2E_RECORD=off}(Playwright 설정의 {@code kaslRecording()}이 trace·스크린샷을 끈다). 리포터
 * {@code @isaacwell/kasl-config/playwright-outcomes}를 더해 테스트마다 id·프로젝트·결과·돌았는지·오류를 {@code <다시 돌릴 폴더>-first.json}에 적는다.
 * <li>실패하면 다시 돌리기 전에 첫 실패의 오류 문구를 {@value #FIRST_ERROR} 줄로 찍고, {@value #EVIDENCE_ENV}가 있으면 자료({@link Evidence})를 그 폴더에
 * 남긴다. 불안정 의심은 다시 돌린 기록에 실패가 없어 첫 실패의 자료로만 원인을 볼 수 있다.
 * <li>실패하면 결과 폴더의 {@code .last-run.json}(Playwright가 쓴다)에서 실패한 테스트의 id를 읽어, 그것만({@code --last-failed})
 * {@code KASL_E2E_RECORD=on}으로 다시 돌린다. Playwright는 시작할 때 결과 폴더를 비우므로 다시 돌릴 결과 폴더를 따로 받고 첫 실행의 {@code .last-run.json}을
 * 그리로 복사한다. 다시 돌린 실행의 보고는 {@code <다시 돌릴 폴더>.json}이다.
 * <li>판정은 테스트 id로 한다. 처음 실패한 id마다 한 줄을 찍는다:
 * <ul>
 * <li>setup 프로젝트(첫 관리자 등록): {@value #SETUP} 줄에 다시 돌린 결과(재현, 통과, 확인 못 함)를 적는다. 테스트의 수에는 넣지 않는다.
 * <li>첫 실행에서 돌지 않은 테스트(앞의 setup이 실패해 시작하지 않음 등): {@value #NOT_RUN_FIRST} 줄. 처음에 실패한 것이 아니므로 불안정 의심이 아니다.
 * <li>그 밖: 다시 돌린 결과가 {@code expected}면 불안정 의심({@value #FLAKY}), {@code unexpected}·{@code flaky}면
 * 재현({@value #REPRODUCED}), 건너뛰었거나 돌지 않았으면 확인 못 함({@value #UNCONFIRMED}).
 * </ul>
 * {@code check all}은 이 줄을 세어 단계의 결과에 적는다. 프로젝트는 다시 돌린 보고에서, 없으면 첫 실행의 보고에서 읽는다. 둘 다 없으면 setup인지 모르므로 확인 못 함으로 센다.
 * <li><b>첫 실패는 그대로 실패다</b>(불안정한 테스트를 두지 않는다). 다시 돌린 결과와 상관없이 첫 실행의 종료 코드를 돌려준다.
 * <li>실행이 끝날 때마다 뒤 검사({@link AfterCheck}, 실제 서버 E2E의 로그 누출 검사)를 돌린다. 테스트가 모두 통과했어도 뒤 검사가 실패하면 다시 돌리지 않고 그 종료 코드로 끝낸다.
 * <li>실패한 테스트를 찾지 못하면(서버를 실행하지 못함, 중단 등) 다시 돌리지 않고 그렇다고 알린다.
 * </ol>
 */
public final class FailedRerun {

    /** {@code test ui}·{@code test e2e demo}·{@code check all}의 옵션. */
    public static final String OPTION = "--trace-on-rerun";

    /** Playwright 설정이 읽는 환경 변수({@code @isaacwell/kasl-config/playwright}의 {@code kaslRecording()}). */
    public static final String RECORD_ENV = "KASL_E2E_RECORD";

    /** 처음 실패하고 다시 돌리자 통과한 테스트의 줄 머리. {@code check all}이 단계의 기록에서 모은다. */
    public static final String FLAKY = "FLAKY:";

    /** 다시 돌려도 실패한 테스트의 줄 머리. */
    public static final String REPRODUCED = "REPRODUCED:";

    /** 다시 돌린 실행에서 건너뛰었거나 돌지 않은 테스트의 줄 머리. */
    public static final String UNCONFIRMED = "UNCONFIRMED:";

    /** 첫 실행에서 돌지 않은 테스트(앞의 setup 실패 등)의 줄 머리. */
    public static final String NOT_RUN_FIRST = "NOT-RUN-FIRST:";

    /** 처음 실패한 setup(첫 관리자 등록)의 줄 머리. 테스트의 수에 넣지 않는다. */
    public static final String SETUP = "SETUP:";

    /** 첫 실패의 오류 문구의 줄 머리. {@code check all}이 단계의 기록에서 모아 화면(CI의 작업 기록)에 찍는다. */
    public static final String FIRST_ERROR = "FIRST-ERROR:";

    /** 첫 실패의 자료를 남길 폴더의 환경 변수. {@code check all}이 단계의 기록 옆으로 준다. 없으면 남기지 않는다(결과 폴더가 그대로 있다). */
    public static final String EVIDENCE_ENV = "KASL_E2E_EVIDENCE_DIR";

    /** 오류 문구를 찍는 테스트 수, 테스트마다 오류 수, 오류마다 문구의 줄 수, 한 줄의 글자 수의 상한. */
    static final int ERROR_TESTS = 5;
    static final int ERRORS_PER_TEST = 3;
    static final int ERROR_LINES = 8;
    static final int ERROR_COLUMNS = 240;

    /** 자료를 남기는 실패한 테스트 수의 상한. */
    static final int EVIDENCE_TESTS = 20;

    /** 실패한 테스트의 결과 폴더에 Playwright가 쓰는 자료(오류와 그때의 화면 구조). 기록을 꺼도 쓴다. */
    static final String ERROR_CONTEXT = "error-context.md";

    static final String LAST_RUN = ".last-run.json";

    /** 두 실행에 더하는 Playwright 리포터(테스트마다 id·프로젝트·결과·돌았는지를 {@value #OUTCOMES_ENV}에 적는다). */
    static final String OUTCOMES_REPORTER = "@isaacwell/kasl-config/playwright-outcomes";

    static final String OUTCOMES_ENV = "KASL_E2E_OUTCOMES_FILE";

    /** 첫 관리자 등록 프로젝트: 실패한 테스트에 딸려 다시 돈다. */
    static final String SETUP_PROJECT = "setup";

    /** Playwright를 한 번 돌린다. */
    @FunctionalInterface
    public interface Playwright {

        /**
         * Playwright를 한 번 돌린다.
         *
         * @param extraArgs
         *            더 붙일 Playwright 인자(리포터, 다시 돌릴 때 {@code --last-failed})
         * @param env
         *            더 줄 환경 변수({@value #RECORD_ENV} 등)
         * @param output
         *            결과 폴더({@code --output})
         * @return 종료 코드
         */
        int run(List<String> extraArgs, Map<String, String> env, Path output);
    }

    /**
     * Playwright가 끝날 때마다 도는 검사(실제 서버 E2E의 로그 누출 검사).
     *
     * @param name
     *            알림에 쓰는 이름
     * @param check
     *            종료 코드를 돌려주는 검사
     */
    public record AfterCheck(String name, IntSupplier check) {

        /** 검사가 없을 때. */
        public static final AfterCheck NONE = new AfterCheck("", () -> 0);
    }

    /**
     * 리포터가 적은 테스트 하나.
     *
     * @param project
     *            Playwright 프로젝트 이름
     * @param outcome
     *            {@code test.outcome()}
     * @param ran
     *            돌았는가(결과가 하나라도 있는가)
     * @param title
     *            {@code 파일:줄 제목 [프로젝트]}
     * @param errors
     *            실패의 오류들
     */
    record Reported(String project, String outcome, boolean ran, String title, List<Failure> errors) {
    }

    /**
     * 리포터가 적은 오류 하나.
     *
     * @param message
     *            문구(예상·실제가 든다)
     * @param at
     *            난 자리({@code 파일:줄}). 모르면 빈 글
     * @param code
     *            그 줄의 코드. 모르면 빈 글
     */
    record Failure(String message, String at, String code) {
    }

    /**
     * 첫 실패의 자료를 남기는 방법. CI가 공개로 올리므로 글은 {@link LogLeaks#mask}로 가린다.
     *
     * @param directory
     *            남길 폴더(그 아래 {@code <이름>/<테스트의 결과 폴더>/}). null이면 남기지 않는다
     * @param markers
     *            가릴 표시 값의 파일(실제 서버 E2E). null이면 가짜 API의 화면이다: 비밀 값이 없으므로 테스트가 찍은 스크린샷도 남긴다. 실제 서버의 그림은 가릴 수 없어 남기지 않는다
     */
    public record Evidence(@Nullable Path directory, @Nullable Path markers) {

        /** 환경 변수({@value #EVIDENCE_ENV})의 폴더. 없으면 남기지 않는다. */
        public static Evidence of(@Nullable String directory, @Nullable Path markers) {
            return new Evidence(directory == null || directory.isEmpty() ? null : Path.of(directory), markers);
        }

        private LogLeaks.Markers readMarkers() {
            Path file = markers;
            return file == null ? new LogLeaks.Markers(Set.of(), Set.of()) : LogLeaks.readMarkers(file);
        }
    }

    /**
     * 처음 실패한 id 하나의 판정.
     *
     * @param prefix
     *            줄 머리({@link #FLAKY} 등)
     * @param title
     *            {@code 파일:줄 제목 [프로젝트]}, 보고에 없으면 id
     * @param rerun
     *            다시 돌린 결과(통과, 재현, 확인 못 함)
     */
    record Verdict(String prefix, String title, String rerun) {
    }

    private FailedRerun() {
    }

    /**
     * {@link #run(String, Path, Path, Playwright, AfterCheck, Evidence, PrintStream)}: 다시 돌릴 결과 폴더는
     * {@code <결과 폴더>-rerun}, 뒤 검사 없음.
     */
    public static int run(String label, Path output, Playwright playwright, Evidence evidence, PrintStream out) {
        return run(label, output, output.resolveSibling(output.getFileName() + "-rerun"), playwright, AfterCheck.NONE,
                evidence, out);
    }

    /** 다시 돌린 실행의 보고: {@code <다시 돌릴 폴더>.json}. */
    static Path rerunReport(Path rerun) {
        return rerun.resolveSibling(rerun.getFileName() + ".json");
    }

    /** 첫 실행의 보고: {@code <다시 돌릴 폴더>-first.json}. */
    static Path firstReport(Path rerun) {
        return rerun.resolveSibling(rerun.getFileName() + "-first.json");
    }

    /** 다시 돌린 결과(폴더, 두 보고)를 지운다. 이전 실행의 trace가 이번 것처럼 남지 않게 한다. */
    public static void clear(Path rerun) {
        FileOps.deleteRecursively(rerun);
        try {
            Files.deleteIfExists(rerunReport(rerun));
            Files.deleteIfExists(firstReport(rerun));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 기록 없이 돌리고, 실패하면 실패한 테스트만 기록을 켜고 다시 돌린다.
     *
     * @param label
     *            알림에 쓰는 이름(예: {@code core-webkit})
     * @param output
     *            첫 실행의 결과 폴더
     * @param rerun
     *            다시 돌릴 결과 폴더(보고는 그 옆의 {@code <폴더>.json}, 첫 실행의 보고는 {@code <폴더>-first.json})
     * @param after
     *            Playwright가 끝날 때마다 도는 검사
     * @param evidence
     *            첫 실패의 자료를 남기는 방법
     * @return 첫 실행의 종료 코드. 그것이 0이면 뒤 검사의 종료 코드
     */
    public static int run(String label, Path output, Path rerun, Playwright playwright, AfterCheck after,
            Evidence evidence, PrintStream out) {
        try {
            Files.deleteIfExists(output.resolve(LAST_RUN));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        clear(rerun);
        String reporter = "--reporter=list," + OUTCOMES_REPORTER;
        int first = playwright.run(List.of(reporter),
                Map.of(RECORD_ENV, "off", OUTCOMES_ENV, firstReport(rerun).toString()), output);
        int firstAfter = after.check()
                .getAsInt();
        if (first == 0) {
            if (firstAfter != 0) {
                out.printf("== %s: 테스트는 모두 통과했고 %s가 실패했습니다(다시 돌리지 않습니다)%n", label, after.name());
                out.flush();
            }
            return firstAfter;
        }
        List<String> failed = failedIds(output.resolve(LAST_RUN));
        reportFirst(label, output, readReport(firstReport(rerun)), failed, evidence, out);
        if (failed.isEmpty()) {
            out.printf("== %s: 실패한 테스트를 찾지 못해(%s 없음. 서버를 실행하지 못했거나 중단됨) 기록을 켜고 다시 돌리지 않습니다%n", label,
                    LAST_RUN);
            out.flush();
            return first;
        }
        try {
            Files.createDirectories(rerun);
            Files.copy(output.resolve(LAST_RUN), rerun.resolve(LAST_RUN));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        out.printf("== %s: 실패한 테스트 %d개만 trace·스크린샷을 켜고 다시 돌립니다(첫 실패는 그대로 실패로 남습니다. 기록: %s)%n", label,
                failed.size(), rerun);
        out.flush();
        playwright.run(List.of("--last-failed", reporter),
                Map.of(RECORD_ENV, "on", OUTCOMES_ENV, rerunReport(rerun).toString()), rerun);
        int secondAfter = after.check()
                .getAsInt();
        List<Verdict> verdicts = verdicts(readReport(firstReport(rerun)), readReport(rerunReport(rerun)), failed);
        Map<String, Integer> counts = new HashMap<>();
        for (Verdict verdict : verdicts) {
            counts.merge(verdict.prefix(), 1, Integer::sum);
            if (verdict.prefix()
                    .equals(FLAKY)
                    || verdict.prefix()
                            .equals(REPRODUCED)
                    || verdict.prefix()
                            .equals(UNCONFIRMED)) {
                out.printf("%s %s: %s%n", verdict.prefix(), label, verdict.title());
            } else {
                out.printf("%s %s: %s: 다시 돌린 결과 %s%n", verdict.prefix(), label, verdict.title(), verdict.rerun());
            }
        }
        out.println(summary(label, counts, rerun));
        if (secondAfter != 0) {
            out.printf("== %s: 다시 돌린 뒤의 %s가 실패했습니다%n", label, after.name());
        }
        out.flush();
        return first;
    }

    /** 첫 실패의 오류 문구를 찍고 자료를 남긴다. 다시 돌리기 전에 부른다. 여기서 실패해도 알리기만 하고 판정과 다시 돌리기는 그대로 간다. */
    private static void reportFirst(String label, Path output, Map<String, Reported> first, List<String> failed,
            Evidence evidence, PrintStream out) {
        try {
            LogLeaks.Markers secrets = evidence.readMarkers();
            for (String line : errorLines(label, first, failed)) {
                out.println(FIRST_ERROR + " " + cut(LogLeaks.mask(line, secrets)));
            }
            Path directory = evidence.directory();
            if (directory != null) {
                Path target = directory.resolve(label);
                int kept = keepEvidence(output, target, secrets, evidence.markers() == null);
                out.printf("== %s: 첫 실패의 자료(%s)를 테스트 %d개만큼 남겼습니다: %s%n", label, ERROR_CONTEXT, kept, target);
            }
        } catch (IOException | UncheckedIOException | DevToolException e) {
            out.printf("== %s: 첫 실패의 자료를 남기지 못했습니다: %s%n", label, e.getMessage());
        }
        out.flush();
    }

    /** 첫 실패의 오류 문구. 테스트마다 제목 한 줄과 {@code | }로 시작하는 줄들이고, 수의 상한을 넘으면 줄인 수를 적는다. */
    static List<String> errorLines(String label, Map<String, Reported> first, List<String> failedIds) {
        List<Reported> tests = new ArrayList<>();
        for (String id : failedIds) {
            Reported test = first.get(id);
            if (test != null && !test.errors()
                    .isEmpty()) {
                tests.add(test);
            }
        }
        List<String> lines = new ArrayList<>();
        for (Reported test : tests.subList(0, Math.min(ERROR_TESTS, tests.size()))) {
            lines.add(label + ": " + test.title());
            List<Failure> errors = test.errors();
            for (Failure error : errors.subList(0, Math.min(ERRORS_PER_TEST, errors.size()))) {
                if (!error.at()
                        .isEmpty()) {
                    lines.add("| 위치: " + error.at());
                }
                if (!error.code()
                        .isEmpty()) {
                    lines.add("| " + error.code());
                }
                List<String> message = error.message()
                        .lines()
                        .filter(line -> !line.isBlank())
                        .toList();
                for (String line : message.subList(0, Math.min(ERROR_LINES, message.size()))) {
                    lines.add("| " + line);
                }
                if (message.size() > ERROR_LINES) {
                    lines.add("| …그 밖에 " + (message.size() - ERROR_LINES) + "줄");
                }
            }
            if (errors.size() > ERRORS_PER_TEST) {
                lines.add("| …그 밖의 오류 " + (errors.size() - ERRORS_PER_TEST) + "개");
            }
        }
        if (tests.size() > ERROR_TESTS) {
            lines.add(label + ": …그 밖에 실패한 테스트 " + (tests.size() - ERROR_TESTS) + "개");
        }
        return List.copyOf(lines);
    }

    /** 긴 줄을 자른다. 가린 뒤에 부른다: 먼저 자르면 잘린 값이 표시 값과 맞지 않아 남는다. */
    private static String cut(String line) {
        return line.length() <= ERROR_COLUMNS ? line : line.substring(0, ERROR_COLUMNS) + "…";
    }

    /** 실패한 테스트({@value #ERROR_CONTEXT}가 있는 결과 폴더)의 자료를 옮겨 적고 그 테스트 수를 돌려준다. */
    private static int keepEvidence(Path output, Path target, LogLeaks.Markers secrets, boolean images)
            throws IOException {
        FileOps.deleteRecursively(target);
        if (!Files.isDirectory(output)) {
            return 0;
        }
        List<Path> contexts;
        try (Stream<Path> files = Files.walk(output)) {
            contexts = files.filter(file -> file.getFileName()
                    .toString()
                    .equals(ERROR_CONTEXT))
                    .sorted()
                    .limit(EVIDENCE_TESTS)
                    .toList();
        }
        for (Path context : contexts) {
            Path source = context.resolveSibling("");
            Path directory = target.resolve(output.relativize(context))
                    .resolveSibling("");
            Files.createDirectories(directory);
            Files.writeString(directory.resolve(ERROR_CONTEXT), LogLeaks.mask(Files.readString(context), secrets));
            if (images) {
                try (DirectoryStream<Path> shots = Files.newDirectoryStream(source, "*.png")) {
                    for (Path image : shots) {
                        Files.copy(image, directory.resolve(image.getFileName()));
                    }
                }
            }
        }
        return contexts.size();
    }

    /** 다시 돌린 결과를 한 줄로. 처음 실패가 setup뿐이면 "0개"가 아니라 setup이 실패했다고 적는다. */
    static String summary(String label, Map<String, Integer> counts, Path rerun) {
        int flaky = counts.getOrDefault(FLAKY, 0);
        int reproduced = counts.getOrDefault(REPRODUCED, 0);
        int unconfirmed = counts.getOrDefault(UNCONFIRMED, 0);
        int notRun = counts.getOrDefault(NOT_RUN_FIRST, 0);
        int setup = counts.getOrDefault(SETUP, 0);
        int tests = flaky + reproduced + unconfirmed + notRun;
        String setupNote = setup == 0 ? "" : String.format("setup(첫 관리자 등록) %d개가 처음에 실패했습니다(위 %s 줄). ", setup, SETUP);
        if (tests == 0) {
            return String.format("== %s: %s처음 실패한 테스트는 setup뿐입니다. 첫 실패는 실패로 남깁니다(기록: %s)", label, setupNote, rerun);
        }
        return String.format(
                "== %s: %s처음 실패한 테스트 %d개를 다시 돌린 결과: 재현 %d, 불안정 의심(통과) %d, 확인 못 함(건너뜀·돌지 않음) %d, 처음에 돌지 않음 %d. 첫 실패는 실패로 남깁니다(기록: %s)",
                label, setupNote, tests, reproduced, flaky, unconfirmed, notRun, rerun);
    }

    /** {@code .last-run.json}의 실패한 테스트 id. 없거나 읽지 못하면 빈 목록. 같은 id는 한 번만. */
    static List<String> failedIds(Path lastRun) {
        if (!Files.isRegularFile(lastRun)) {
            return List.of();
        }
        try {
            JsonNode tests = new ObjectMapper().readTree(Files.readString(lastRun))
                    .path("failedTests");
            List<String> ids = new ArrayList<>();
            for (JsonNode id : tests) {
                if (id.isString()) {
                    ids.add(id.asString());
                }
            }
            return List.copyOf(new LinkedHashSet<>(ids));
        } catch (IOException | JacksonException e) {
            return List.of();
        }
    }

    /** 리포터가 적은 파일을 읽어 테스트 id로 묶는다. 없거나 읽지 못하면 빈 맵. */
    static Map<String, Reported> readReport(Path report) {
        Map<String, Reported> byId = new HashMap<>();
        if (!Files.isRegularFile(report)) {
            return byId;
        }
        try {
            for (JsonNode test : new ObjectMapper().readTree(Files.readString(report))
                    .path("tests")) {
                String project = test.path("project")
                        .asString("");
                String title = test.path("file")
                        .asString("") + ":"
                        + test.path("line")
                                .asInt(0)
                        + " " + test.path("title")
                                .asString("")
                        + " [" + project + "]";
                byId.put(test.path("id")
                        .asString(""),
                        new Reported(project, test.path("outcome")
                                .asString(""),
                                test.path("ran")
                                        .asBoolean(true),
                                title, failures(test.path("errors"))));
            }
        } catch (IOException | JacksonException e) {
            byId.clear();
        }
        return byId;
    }

    private static List<Failure> failures(JsonNode errors) {
        List<Failure> failures = new ArrayList<>();
        for (JsonNode error : errors) {
            failures.add(new Failure(error.path("message")
                    .asString(""),
                    error.path("at")
                            .asString(""),
                    error.path("code")
                            .asString("")));
        }
        return List.copyOf(failures);
    }

    /**
     * 처음 실패한 id마다 판정한다(클래스 설명의 규칙). 프로젝트·제목은 다시 돌린 보고에서, 없으면 첫 실행의 보고에서 읽는다.
     */
    static List<Verdict> verdicts(Map<String, Reported> first, Map<String, Reported> rerun, List<String> failedIds) {
        List<Verdict> verdicts = new ArrayList<>();
        for (String id : new LinkedHashSet<>(failedIds)) {
            Reported before = first.get(id);
            Reported after = rerun.get(id);
            Reported known = after != null ? after : before;
            String title = known != null ? known.title() : "id " + id + "(보고에 없음)";
            String result = rerunResult(after);
            if (known != null && known.project()
                    .equals(SETUP_PROJECT)) {
                verdicts.add(new Verdict(SETUP, title, result));
            } else if (before != null && !before.ran()) {
                verdicts.add(new Verdict(NOT_RUN_FIRST, title, result));
            } else if (result.equals("통과")) {
                verdicts.add(new Verdict(FLAKY, title, result));
            } else if (result.equals("재현")) {
                verdicts.add(new Verdict(REPRODUCED, title, result));
            } else {
                verdicts.add(new Verdict(UNCONFIRMED, title, result));
            }
        }
        return List.copyOf(verdicts);
    }

    private static String rerunResult(@Nullable Reported after) {
        if (after == null) {
            return "확인 못 함";
        }
        return switch (after.outcome()) {
            case "expected" -> "통과";
            case "unexpected", "flaky" -> "재현";
            default -> "확인 못 함";
        };
    }
}
