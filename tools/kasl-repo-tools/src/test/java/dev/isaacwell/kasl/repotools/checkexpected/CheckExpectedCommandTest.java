package dev.isaacwell.kasl.repotools.checkexpected;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code check expected}: 통과한 단계의 기록에서 돌지 않은 테스트·검사의 수를 읽어 고정값({@code scripts/check-expected.txt})과 비교한다.
 */
class CheckExpectedCommandTest {

    private static final String EXPECTED = """
            playwright ui-core-firefox 7
            playwright e2e 0 0 1 0
            playwright e2e 0 1
            leak-scan backend :core:test :member:test
            leak-scan-none backend :tools:test
            """;
    private static final String LEAK_CORE = "로그 누출 검사(:core:test): 표시 값 12개와 개인정보·비밀 값의 형식을 출력 파일 3개에서 검색했고 발견된 것이 없습니다";
    private static final String LEAK_MEMBER = "로그 누출 검사(:member:test): 표시 값 4개와 개인정보·비밀 값의 형식을 출력 파일 2개에서 검색했고 발견된 것이 없습니다";
    private static final String UNSCANNED = "이 작업의 테스트가 알린 표시 값이 없어 검사하지 않았습니다(개인정보·비밀 값의 형식은 출력 파일 5개에서 검색했고 발견된 것이 없습니다)";

    private record Result(int code, String out) {
    }

    private static Result compare(String step, String... lines) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        CheckExpectedCommand.Expected expected = CheckExpectedCommand.parseExpected(EXPECTED, "check-expected.txt",
                step);
        int code = CheckExpectedCommand.compare(out, step, expected, List.of(lines), "check-expected.txt");
        return new Result(code, buffer.toString(StandardCharsets.UTF_8));
    }

    private static String[] playwrightRun(int skipped, int passed) {
        return skipped == 0
                ? new String[]{"Running tests", "  " + passed + " passed (1.0s)"}
                : new String[]{"Running tests", "  " + skipped + " skipped", "  " + passed + " passed (1.0s)"};
    }

    private static String[] concat(String[]... runs) {
        return Arrays.stream(runs)
                .flatMap(Arrays::stream)
                .toArray(String[]::new);
    }

    @Nested
    @DisplayName("compare 테스트")
    class CompareTest {

        @Test
        @DisplayName("앱 로그를 만들지 않는 작업으로 적어 둔 작업은 표시 값이 없어도 건너뛴 검사로 세지 않는다")
        void compare_leakNoneTaskUnscanned_isNotSkipped() {
            // When
            Result result = compare("backend", LEAK_CORE, LEAK_MEMBER, "로그 누출 검사(:tools:test): " + UNSCANNED);

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).doesNotContain("SKIPPED:")
                    .contains("앱 로그를 만들지 않는 작업으로 적어 둔 작업");
        }

        @Test
        @DisplayName("어디에도 적지 않은 작업이 표시 값 없이 끝나면 건너뛴 검사로 드러난다")
        void compare_unlistedTaskUnscanned_isSkipped() {
            // When
            Result result = compare("backend", LEAK_CORE, LEAK_MEMBER, "로그 누출 검사(:other:test): " + UNSCANNED);

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("SKIPPED: 로그 누출 검사(:other:test)");
        }

        @Test
        @DisplayName("돌지 않은 테스트의 수가 고정값과 같으면 통과")
        void compare_sameCount_passes() {
            // When
            Result result = compare("ui-core-firefox", playwrightRun(7, 100));

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("실행 1번에 7건으로 고정해 둔 수와 같습니다");
        }

        @Test
        @DisplayName("skipped가 고정값보다 많으면 실패")
        void compare_moreSkipped_fails() {
            // When
            Result result = compare("ui-core-firefox", playwrightRun(8, 99));

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("실행 순서대로 8건, 기대 7건");
        }

        @Test
        @DisplayName("skipped가 고정값보다 적어도 실패(고정값을 고쳐야 한다)")
        void compare_fewerSkipped_fails() {
            // When
            Result result = compare("ui-core-firefox", playwrightRun(0, 107));

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("실행 순서대로 0건, 기대 7건");
        }

        @Test
        @DisplayName("Playwright 실행이 하나도 없으면 실패")
        void compare_noRun_fails() {
            // When
            Result result = compare("ui-core-firefox", "아무 실행도 없었다");

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("(실행 없음)");
        }

        @Test
        @DisplayName("실행 수가 다른 다른 기대(WebKit 없음)와 같으면 통과")
        void compare_otherExpectation_passes() {
            // When
            Result result = compare("e2e", concat(playwrightRun(0, 10), playwrightRun(1, 4)));

            // Then
            assertThat(result.code()).isZero();
        }

        @Test
        @DisplayName("실행의 순서가 다르면 실패")
        void compare_differentOrder_fails() {
            // When
            Result result = compare("e2e",
                    concat(playwrightRun(0, 10), playwrightRun(0, 5), playwrightRun(0, 5), playwrightRun(1, 4)));

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("실행 순서대로 0 0 0 1건");
        }
        @Test
        @DisplayName("표시 값이 있어야 하는 작업이 모두 검사를 받으면 통과")
        void compare_allScanned_passes() {
            // When
            Result result = compare("backend", LEAK_CORE, LEAK_MEMBER);

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("로그 누출 검사(backend): 표시 값이 있어야 하는 작업 2개를 모두 검사했습니다");
        }

        @Test
        @DisplayName("표시 값이 있어야 하는 작업이 '검사하지 않았습니다'면 실패")
        void compare_requiredUnscanned_fails() {
            // When
            Result result = compare("backend", LEAK_CORE, "로그 누출 검사(:member:test): " + UNSCANNED);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("로그 누출 검사(:member:test): 표시 값이 있어야 하는 작업인데 알린 표시 값이 없어");
        }

        @Test
        @DisplayName("표시 값이 있어야 하는 작업의 결과 줄이 없으면 실패")
        void compare_requiredMissing_fails() {
            // When
            Result result = compare("backend", LEAK_CORE);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("로그 누출 검사(:member:test): 표시 값이 있어야 하는 작업인데 검사 결과 줄이 없습니다");
        }

        @Test
        @DisplayName("그 밖의 작업이 '검사하지 않았습니다'면 건너뛴 검사로 낸다")
        void compare_otherUnscanned_reportsSkipped() {
            // When
            Result result = compare("backend", LEAK_CORE, LEAK_MEMBER, "로그 누출 검사(:plain:test): " + UNSCANNED);

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("SKIPPED: 로그 누출 검사(:plain:test): 이 작업의 테스트가 알린 표시 값이 없어 검사하지 못했습니다");
        }

        @Test
        @DisplayName("Gradle 플러그인이 실제로 찍는 결과 줄 문구(LogLeakScan.Result.summary)를 검사한 것과 검사하지 않은 것으로 맞게 읽는다")
        void compare_pluginSummaryWording_readsScannedAndUnscanned() throws Exception {
            // Given
            List<String> summaries = pluginSummaries();

            // When
            Result result = compare("backend", "로그 누출 검사(:core:test): " + summaries.get(0),
                    "로그 누출 검사(:member:test): " + summaries.get(0), "로그 누출 검사(:plain:test): " + summaries.get(1));

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("표시 값이 있어야 하는 작업 2개를 모두 검사했습니다")
                    .contains("SKIPPED: 로그 누출 검사(:plain:test)");
        }
    }

    /** 저장소의 Gradle 플러그인 소스에서 summary()의 두 문구(검사함, 검사하지 않음)를 꺼내 ${…}를 숫자로 채운다. */
    private static List<String> pluginSummaries() throws Exception {
        Path source = Path.of("../../backend/gradle-plugin/src/main/kotlin/dev/isaacwell/kasl/gradle/LogLeakScan.kt")
                .toAbsolutePath()
                .normalize();
        String text = Files.readString(source);
        int start = text.indexOf("fun summary()");
        assertThat(start).as("LogLeakScan.kt의 summary()").isNotNegative();
        String body = text.substring(start, text.indexOf("\n    }", start));
        Matcher literal = Pattern.compile("\"([^\"]*)\"")
                .matcher(body);
        List<String> summaries = new ArrayList<>();
        while (literal.find()) {
            summaries.add(literal.group(1)
                    .replaceAll("\\$\\{[^}]*\\}", "3"));
        }
        assertThat(summaries).as("summary()의 문구: 검사함, 검사하지 않음 차례")
                .hasSize(2);
        assertThat(summaries.get(1)).contains("검사하지 않았습니다");
        return summaries;
    }

    @Nested
    @DisplayName("playwrightRuns 테스트")
    class PlaywrightRunsTest {

        @Test
        @DisplayName("did not run도 세고, 통과한 테스트 없이 끝난 실행의 수도 넣는다")
        void playwrightRuns_didNotRunWithoutPassed_countsTrailingRun() {
            // When
            List<Long> runs = CheckExpectedCommand.playwrightRuns(List.of("  3 did not run", "  2 skipped"));

            // Then
            assertThat(runs).containsExactly(5L);
        }

    }

    @Nested
    @DisplayName("parseExpected 테스트")
    class ParseExpectedTest {

        @Test
        @DisplayName("고정값 파일의 수가 숫자가 아니면 실패(1)")
        void parseExpected_notNumber_fails() {
            // When / Then
            assertThatThrownBy(
                    () -> CheckExpectedCommand.parseExpected("playwright ui-core-firefox seven\n", "x.txt",
                            "ui-core-firefox"))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("숫자가 아닙니다")
                    .extracting(e -> ((DevToolException) e).exitCode())
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("모르는 줄은 실패한다(다른 단계의 줄이어도)")
        void parseExpected_unknownLine_fails() {
            // When / Then
            assertThatThrownBy(() -> CheckExpectedCommand.parseExpected("bogus a b\n", "x.txt", "ui-core-firefox"))
                    .hasMessage("x.txt:1: 알 수 없는 줄입니다: bogus a b");
        }

    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("실제 고정값 파일(scripts/check-expected.txt)이 읽힌다")
        void run_realExpectedFile_passesForEmptyLog(@TempDir Path temp) throws Exception {
            // Given
            Path root = findRepoRoot();
            Path log = Files.writeString(temp.resolve("public.log"), "");
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
            Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out, out,
                    new Cleanups());

            // When
            int code = new CheckExpectedCommand().run(context, List.of("public", log.toString()));

            // Then
            assertThat(code).isZero();
            assertThat(buffer.toString(StandardCharsets.UTF_8)).doesNotContain("실패");
        }

        @Test
        @DisplayName("인자가 둘이나 셋이 아니면 사용법(2)")
        void run_wrongArgs_returnsUsage(@TempDir Path root) throws Exception {
            // Given
            PrintStream sink = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
            Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), sink, sink,
                    new Cleanups());

            // When
            int code = new CheckExpectedCommand().run(context, List.of("ui-core-firefox"));

            // Then
            assertThat(code).isEqualTo(2);
        }
    }

    /** 테스트가 도는 곳(모듈 폴더)에서 위로 올라가며 저장소 루트를 찾는다. */
    static Path findRepoRoot() {
        for (Path dir = Path.of("")
                .toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("scripts/check-expected.txt"))) {
                return dir;
            }
        }
        throw new IllegalStateException("저장소 루트를 찾지 못했습니다");
    }
}
