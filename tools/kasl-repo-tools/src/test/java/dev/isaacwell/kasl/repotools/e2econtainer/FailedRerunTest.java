package dev.isaacwell.kasl.repotools.e2econtainer;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 실패한 테스트만 기록을 켜고 다시 돌리기. Playwright 대신 가짜를 끼워 결과 파일({@code .last-run.json}, 다시 돌린 실행의 보고)을 흉내 낸다.
 */
class FailedRerunTest {

    /** 가짜 Playwright 한 번의 호출. */
    record Call(List<String> args, Map<String, String> env, Path output) {
    }

    /** 첫 실행과 다시 돌린 실행의 결과를 정해 둔 가짜. */
    static final class Fake implements FailedRerun.Playwright {

        final List<Call> calls = new ArrayList<>();
        private final int firstStatus;
        private final String lastRun;
        private final int secondStatus;
        private final String outcomes;
        private String firstOutcomes = "";

        /**
         * @param outcomes
         *            다시 돌린 실행의 보고({@code tests} 배열의 항목들). 빈 값이면 보고를 쓰지 않는다(아무것도 돌지 않음)
         */
        Fake(int firstStatus, String lastRun, int secondStatus, String outcomes) {
            this.firstStatus = firstStatus;
            this.lastRun = lastRun;
            this.secondStatus = secondStatus;
            this.outcomes = outcomes;
        }

        /** 첫 실행의 보고({@code tests} 배열의 항목들). 주지 않으면 쓰지 않는다. */
        Fake first(String items) {
            firstOutcomes = items;
            return this;
        }

        @Override
        public int run(List<String> extraArgs, Map<String, String> env, Path output) {
            calls.add(new Call(extraArgs, env, output));
            try {
                Path report = Path.of(Objects.requireNonNull(env.get(FailedRerun.OUTCOMES_ENV)));
                if (calls.size() == 1) {
                    Files.createDirectories(output);
                    if (!lastRun.isEmpty()) {
                        Files.writeString(output.resolve(".last-run.json"), lastRun);
                    }
                    if (!firstOutcomes.isEmpty()) {
                        Files.writeString(report, "{\"tests\":[" + firstOutcomes + "]}");
                    }
                    return firstStatus;
                }
                if (!outcomes.isEmpty()) {
                    Files.writeString(report, "{\"tests\":[" + outcomes + "]}");
                }
                return secondStatus;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static final String TWO_FAILED = "{\"status\":\"failed\",\"failedTests\":[\"a-1\",\"b-2\"]}";

    private static String test(String id, String project, String outcome) {
        return test(id, project, outcome, true);
    }

    private static String test(String id, String project, String outcome, boolean ran) {
        return "{\"id\":\"" + id + "\",\"project\":\"" + project + "\",\"outcome\":\"" + outcome
                + "\",\"ran\":" + ran + ",\"title\":\"메뉴 › 연다 " + id
                + "\",\"file\":\"e2e/menu.spec.ts\",\"line\":7}";
    }

    private static String run(Path dir, Fake fake, int[] status) {
        return run(dir, fake, FailedRerun.AfterCheck.NONE, status);
    }

    private static String run(Path dir, Fake fake, FailedRerun.AfterCheck after, int[] status) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        Path output = dir.resolve("core-webkit");
        status[0] = FailedRerun.run("core-webkit", output, dir.resolve("core-webkit-default-rerun"), fake, after,
                FailedRerun.Evidence.of(null, null), out);
        return bytes.toString(StandardCharsets.UTF_8)
                .replace(System.lineSeparator(), "\n");
    }

    @Test
    @DisplayName("첫 실행이 통과하면 기록 없이 한 번만 돈다")
    void run_firstPasses_runsOnceWithoutRecording(@TempDir Path dir) {
        // Given
        Fake fake = new Fake(0, "", 0, "");
        int[] status = new int[1];

        // When
        String out = run(dir, fake, status);

        // Then
        assertThat(status[0]).isZero();
        assertThat(fake.calls).hasSize(1);
        assertThat(fake.calls.getFirst()
                .env()).containsEntry("KASL_E2E_RECORD", "off")
                .containsEntry(FailedRerun.OUTCOMES_ENV, dir.resolve("core-webkit-default-rerun-first.json")
                        .toString());
        assertThat(fake.calls.getFirst()
                .args()).containsExactly("--reporter=list,@isaacwell/kasl-config/playwright-outcomes");
        assertThat(out).isEmpty();
    }

    @Test
    @DisplayName("처음 실패한 id가 다시 돌린 실행에서 모두 expected면 테스트마다 불안정 의심으로 적고 첫 실패의 코드를 돌려준다")
    void run_allFailedIdsExpected_flakyPerTest(@TempDir Path dir) {
        // Given
        Fake fake = new Fake(1, TWO_FAILED, 0, String.join(",", test("s-0", "setup", "expected"),
                test("a-1", "webkit", "expected"), test("b-2", "webkit", "expected")));
        int[] status = new int[1];

        // When
        String out = run(dir, fake, status);

        // Then
        assertThat(status[0]).isEqualTo(1);
        assertThat(fake.calls).hasSize(2);
        Call rerun = fake.calls.get(1);
        assertThat(rerun.args()).containsExactly("--last-failed",
                "--reporter=list,@isaacwell/kasl-config/playwright-outcomes");
        assertThat(rerun.env()).containsEntry("KASL_E2E_RECORD", "on")
                .containsEntry(FailedRerun.OUTCOMES_ENV, dir.resolve("core-webkit-default-rerun.json")
                        .toString());
        assertThat(rerun.output()).isEqualTo(dir.resolve("core-webkit-default-rerun"));
        assertThat(rerun.output()
                .resolve(".last-run.json")).hasContent(TWO_FAILED);
        assertThat(out).contains("실패한 테스트 2개만 trace·스크린샷을 켜고 다시 돌립니다")
                .contains("FLAKY: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 a-1 [webkit]\n")
                .contains("FLAKY: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 b-2 [webkit]\n")
                .contains("재현 0, 불안정 의심(통과) 2, 확인 못 함(건너뜀·돌지 않음) 0, 처음에 돌지 않음 0")
                .doesNotContain("s-0");
    }

    @Test
    @DisplayName("다시 돌린 결과는 실행의 통계가 아니라 처음 실패한 id로 맞춘다: 다른 테스트가 통과해도 그 id가 실패면 재현이다")
    void run_judgedByFailedIds(@TempDir Path dir) {
        // Given: 처음 실패한 a-1은 다시 실패, b-2는 통과, 처음 실패에 없던 c-3은 통과
        Fake fake = new Fake(1, TWO_FAILED, 1, String.join(",", test("a-1", "firefox", "unexpected"),
                test("b-2", "firefox", "expected"), test("c-3", "firefox", "expected")));
        int[] status = new int[1];

        // When
        String out = run(dir, fake, status);

        // Then
        assertThat(status[0]).isEqualTo(1);
        assertThat(out).contains("REPRODUCED: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 a-1 [firefox]\n")
                .contains("FLAKY: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 b-2 [firefox]\n")
                .doesNotContain("c-3")
                .contains("재현 1, 불안정 의심(통과) 1");
    }

    @Test
    @DisplayName("건너뛰었거나 다시 돌린 실행에 없는 id, 보고가 없는(아무것도 돌지 않은) 실행은 불안정 의심이 아니라 확인 못 함이다")
    void run_skippedOrMissing_unconfirmed(@TempDir Path dir) {
        // Given
        Fake skipped = new Fake(1, TWO_FAILED, 0, test("a-1", "webkit", "skipped"));
        Fake nothing = new Fake(1, TWO_FAILED, 1, "");
        int[] status = new int[1];

        // When
        String skippedOut = run(dir.resolve("skipped"), skipped, status);
        String nothingOut = run(dir.resolve("nothing"), nothing, status);

        // Then
        assertThat(skippedOut).contains("UNCONFIRMED: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 a-1 [webkit]\n")
                .contains("UNCONFIRMED: core-webkit: id b-2(보고에 없음)\n")
                .doesNotContain("FLAKY:");
        assertThat(nothingOut).contains("재현 0, 불안정 의심(통과) 0, 확인 못 함(건너뜀·돌지 않음) 2, 처음에 돌지 않음 0")
                .doesNotContain("FLAKY:");
    }

    @Test
    @DisplayName("실패한 테스트를 찾지 못하면(.last-run.json 없음) 다시 돌리지 않고, 앞선 실행의 .last-run.json은 첫 실행 전에 지운다")
    void run_noLastRun_doesNotRerun(@TempDir Path dir) throws IOException {
        // Given: 앞선 실행이 남긴 목록
        Path stale = dir.resolve("core-webkit/.last-run.json");
        Files.createDirectories(stale.getParent());
        Files.writeString(stale, TWO_FAILED);
        Fake fake = new Fake(1, "", 0, "");
        int[] status = new int[1];

        // When
        String out = run(dir, fake, status);

        // Then
        assertThat(status[0]).isEqualTo(1);
        assertThat(fake.calls).hasSize(1);
        assertThat(out).contains("실패한 테스트를 찾지 못해");
    }

    @Test
    @DisplayName("테스트가 통과하고 뒤 검사만 실패하면 그 검사가 실패했다고 알리고 그 코드를 돌려준다")
    void run_onlyAfterCheckFails_saysSo(@TempDir Path dir) {
        // Given
        Fake fake = new Fake(0, "", 0, "");
        int[] status = new int[1];

        // When
        String out = run(dir, fake, new FailedRerun.AfterCheck("로그 누출 검사", () -> 1), status);

        // Then
        assertThat(status[0]).isEqualTo(1);
        assertThat(fake.calls).hasSize(1);
        assertThat(out).contains("테스트는 모두 통과했고 로그 누출 검사가 실패했습니다")
                .doesNotContain(".last-run.json");
    }

    @Test
    @DisplayName("뒤 검사는 첫 실행과 다시 돌린 실행 뒤에 모두 돌고, 다시 돌린 뒤의 실패도 알린다")
    void run_afterCheckRunsAfterBothRuns(@TempDir Path dir) {
        // Given
        AtomicInteger checks = new AtomicInteger();
        Fake fake = new Fake(1, TWO_FAILED, 0, test("a-1", "webkit", "expected"));
        int[] status = new int[1];

        // When
        String out = run(dir, fake, new FailedRerun.AfterCheck("로그 누출 검사", () -> checks.incrementAndGet() == 2 ? 1 : 0),
                status);

        // Then
        assertThat(checks).hasValue(2);
        assertThat(status[0]).isEqualTo(1);
        assertThat(out).contains("다시 돌린 뒤의 로그 누출 검사가 실패했습니다");
    }

    @Test
    @DisplayName("기본 다시 돌릴 결과 폴더는 <결과 폴더>-rerun이다")
    void run_defaultRerunDir(@TempDir Path dir) {
        // Given
        Fake fake = new Fake(1, TWO_FAILED, 0, "");

        // When
        FailedRerun.run("core-webkit", dir.resolve("core-webkit"), fake, FailedRerun.Evidence.of(null, null),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));

        // Then
        assertThat(fake.calls.get(1)
                .output()).isEqualTo(dir.resolve("core-webkit-rerun"));
    }

    @Test
    @DisplayName("처음 실패한 setup은 SETUP 줄로 다시 돌린 결과를 보이고, 그 때문에 처음에 돌지 않은 테스트는 불안정 의심이 아니라 NOT-RUN-FIRST다")
    void run_setupFailed_setupLineAndNotRunFirst(@TempDir Path dir) {
        // Given: 첫 실행에서 setup(s-0)이 실패해 a-1이 돌지 않았다. 다시 돌리자 둘 다 통과
        String lastRun = "{\"status\":\"failed\",\"failedTests\":[\"s-0\",\"a-1\"]}";
        Fake fake = new Fake(1, lastRun, 0, String.join(",", test("s-0", "setup", "expected"),
                test("a-1", "chromium", "expected"))).first(String.join(",", test("s-0", "setup", "unexpected"),
                        test("a-1", "chromium", "skipped", false)));
        int[] status = new int[1];

        // When
        String out = run(dir, fake, status);

        // Then
        assertThat(status[0]).isEqualTo(1);
        assertThat(out).contains("SETUP: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 s-0 [setup]: 다시 돌린 결과 통과\n")
                .contains("NOT-RUN-FIRST: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 a-1 [chromium]: 다시 돌린 결과 통과\n")
                .contains("setup(첫 관리자 등록) 1개가 처음에 실패했습니다")
                .contains("처음 실패한 테스트 1개를 다시 돌린 결과: 재현 0, 불안정 의심(통과) 0, 확인 못 함(건너뜀·돌지 않음) 0, 처음에 돌지 않음 1")
                .doesNotContain("FLAKY:");
    }

    @Test
    @DisplayName("처음 실패가 setup뿐이면 '0개를 다시 돌린 결과'가 아니라 setup이 실패했다고 적는다")
    void run_onlySetupFailed_saysSetup(@TempDir Path dir) {
        // Given
        String lastRun = "{\"status\":\"failed\",\"failedTests\":[\"s-0\"]}";
        Fake fake = new Fake(1, lastRun, 1, test("s-0", "setup", "unexpected"))
                .first(test("s-0", "setup", "unexpected"));
        int[] status = new int[1];

        // When
        String out = run(dir, fake, status);

        // Then
        assertThat(out).contains("SETUP: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 s-0 [setup]: 다시 돌린 결과 재현\n")
                .contains("처음 실패한 테스트는 setup뿐입니다")
                .doesNotContain("0개를 다시 돌린 결과");
    }

    @Test
    @DisplayName("다시 돌린 보고가 없어도 첫 실행의 보고로 setup을 가려 확인 못 함으로 세지 않는다")
    void run_noRerunReport_setupFromFirstReport(@TempDir Path dir) {
        // Given
        String lastRun = "{\"status\":\"failed\",\"failedTests\":[\"s-0\",\"a-1\"]}";
        Fake fake = new Fake(1, lastRun, 1, "").first(String.join(",", test("s-0", "setup", "unexpected"),
                test("a-1", "chromium", "unexpected")));
        int[] status = new int[1];

        // When
        String out = run(dir, fake, status);

        // Then
        assertThat(out).contains("SETUP: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 s-0 [setup]: 다시 돌린 결과 확인 못 함\n")
                .contains("UNCONFIRMED: core-webkit: e2e/menu.spec.ts:7 메뉴 › 연다 a-1 [chromium]\n")
                .contains("확인 못 함(건너뜀·돌지 않음) 1,");
    }

    @Test
    @DisplayName("시작할 때 앞선 실행의 다시 돌린 결과(폴더와 두 보고)를 지운다: 첫 실행이 통과해도 옛 trace가 남지 않는다")
    void run_clearsStaleRerun(@TempDir Path dir) throws IOException {
        // Given
        Path rerun = dir.resolve("core-webkit-default-rerun");
        Files.createDirectories(rerun.resolve("old-test"));
        Files.writeString(rerun.resolve("old-test/trace.zip"), "old");
        Files.writeString(dir.resolve("core-webkit-default-rerun.json"), "{}");
        Files.writeString(dir.resolve("core-webkit-default-rerun-first.json"), "{}");
        Fake fake = new Fake(0, "", 0, "");
        int[] status = new int[1];

        // When
        run(dir, fake, status);

        // Then
        assertThat(rerun).doesNotExist();
        assertThat(dir.resolve("core-webkit-default-rerun.json")).doesNotExist();
        assertThat(dir.resolve("core-webkit-default-rerun-first.json")).doesNotExist();
    }

    @Test
    @DisplayName("실패 목록이 비었거나 없으면 id가 없다. 같은 id는 한 번만 센다")
    void failedIds_emptyOrDuplicate(@TempDir Path dir) throws IOException {
        // Given
        Path empty = dir.resolve("empty.json");
        Files.writeString(empty, "{\"status\":\"failed\",\"failedTests\":[]}");
        Path twice = dir.resolve("twice.json");
        Files.writeString(twice, "{\"status\":\"failed\",\"failedTests\":[\"a-1\",\"a-1\"]}");

        // When / Then
        assertThat(FailedRerun.failedIds(empty)).isEmpty();
        assertThat(FailedRerun.failedIds(dir.resolve("없음"))).isEmpty();
        assertThat(FailedRerun.failedIds(twice)).containsExactly("a-1");
    }

    /** 첫 실행의 실패한 테스트 하나의 보고. 오류 문구는 JSON 글 그대로 준다. */
    private static String failed(String id, String... messages) {
        StringBuilder errors = new StringBuilder();
        for (String message : messages) {
            errors.append(errors.isEmpty() ? "" : ",")
                    .append("{\"message\":\"")
                    .append(message)
                    .append("\",\"at\":\"menu.spec.ts:12\",\"code\":\"> 12 | await expect(menu).toBeVisible();\"}");
        }
        String item = test(id, "firefox", "unexpected");
        return item.substring(0, item.length() - 1) + ",\"errors\":[" + errors + "]}";
    }

    /** 첫 실행이 실패한 테스트의 결과 폴더를 남기는 가짜로 돌린다. 다시 돌린 실행은 통과한다. */
    private static String runWithEvidence(Path dir, @Nullable Path markers, String context) {
        Path output = dir.resolve("real-firefox");
        Fake fake = new Fake(1, "{\"status\":\"failed\",\"failedTests\":[\"a-1\"]}", 0,
                test("a-1", "firefox", "expected"))
                .first(failed("a-1", "Error: 보이지 않습니다\\n\\nExpected: visible\\nReceived: marker-value-0123456789"));
        FailedRerun.Playwright playwright = (args, env, target) -> {
            int status = fake.run(args, env, target);
            try {
                if (fake.calls.size() == 1) {
                    Path result = Files.createDirectories(target.resolve("menu-연다-firefox"));
                    Files.writeString(result.resolve("error-context.md"), context);
                    Files.writeString(result.resolve("shot.png"), "그림");
                    Path passed = Files.createDirectories(target.resolve("menu-닫는다-firefox"));
                    Files.writeString(passed.resolve("shot.png"), "그림");
                } else {
                    // 다시 돌리기 전에 이미 남아 있다
                    assertThat(dir.resolve("evidence/e2e-firefox/menu-연다-firefox/error-context.md")).exists();
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return status;
        };
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int status = FailedRerun.run("e2e-firefox", output, dir.resolve("real-firefox-rerun"), playwright,
                FailedRerun.AfterCheck.NONE, FailedRerun.Evidence.of(dir.resolve("evidence")
                        .toString(), markers),
                new PrintStream(bytes, true, StandardCharsets.UTF_8));
        assertThat(status).isEqualTo(1);
        return bytes.toString(StandardCharsets.UTF_8)
                .replace(System.lineSeparator(), "\n");
    }

    @Test
    @DisplayName("실제 서버 E2E의 첫 실패는 다시 돌리기 전에 오류 문구를 찍고 자료를 남기되 표시 값을 가리고 그림은 남기지 않는다")
    void run_firstFailureRealServer_keepsMaskedEvidence(@TempDir Path dir) throws Exception {
        // Given
        Path markers = Files.writeString(dir.resolve("log-leak-markers.txt"), "+marker-value-0123456789\n");

        // When
        String out = runWithEvidence(dir, markers, "- textbox: marker-value-0123456789\n- text: 회원\n");

        // Then
        assertThat(out).contains("""
                FIRST-ERROR: e2e-firefox: e2e/menu.spec.ts:7 메뉴 › 연다 a-1 [firefox]
                FIRST-ERROR: | 위치: menu.spec.ts:12
                FIRST-ERROR: | > 12 | await expect(menu).toBeVisible();
                FIRST-ERROR: | Error: 보이지 않습니다
                FIRST-ERROR: | Expected: visible
                FIRST-ERROR: | Received: ma…(23자)
                """)
                .contains("FLAKY: e2e-firefox:")
                .doesNotContain("marker-value");
        Path kept = dir.resolve("evidence/e2e-firefox/menu-연다-firefox");
        assertThat(kept.resolve("error-context.md")).hasContent("- textbox: ma…(23자)\n- text: 회원\n");
        assertThat(kept.resolve("shot.png")).doesNotExist();
    }

    @Test
    @DisplayName("가짜 API의 화면 E2E는 실패한 테스트가 찍은 스크린샷도 남기고 통과한 테스트의 것은 남기지 않는다")
    void run_firstFailureFakeApi_keepsScreenshots(@TempDir Path dir) {
        // When
        runWithEvidence(dir, null, "- text: 회원\n");

        // Then
        assertThat(dir.resolve("evidence/e2e-firefox/menu-연다-firefox/shot.png")).exists();
        assertThat(dir.resolve("evidence/e2e-firefox/menu-닫는다-firefox")).doesNotExist();
    }

    @Test
    @DisplayName("자료를 남기지 못해도 다시 돌리고 판정은 그대로다")
    void run_evidenceFails_stillReruns(@TempDir Path dir) throws Exception {
        // Given: 폴더를 만들 자리에 파일이 있다
        Path blocked = Files.writeString(dir.resolve("blocked"), "");
        Fake fake = new Fake(1, TWO_FAILED, 0,
                test("a-1", "firefox", "expected") + "," + test("b-2", "firefox", "expected"));
        FailedRerun.Playwright playwright = (args, env, target) -> {
            int status = fake.run(args, env, target);
            try {
                Files.writeString(Files.createDirectories(target.resolve("t"))
                        .resolve("error-context.md"), "x");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return status;
        };
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        // When
        int status = FailedRerun.run("core-webkit", dir.resolve("out"), playwright,
                FailedRerun.Evidence.of(blocked.toString(), null),
                new PrintStream(bytes, true, StandardCharsets.UTF_8));

        // Then
        assertThat(status).isEqualTo(1);
        assertThat(fake.calls).hasSize(2);
        assertThat(bytes.toString(StandardCharsets.UTF_8)).contains("첫 실패의 자료를 남기지 못했습니다")
                .contains("불안정 의심(통과) 2");
    }

    @Test
    @DisplayName("오류 문구는 테스트 수, 오류 수, 줄 수의 상한을 넘지 않고 줄인 수를 적는다")
    void errorLines_overLimits_areCut(@TempDir Path dir) throws Exception {
        // Given
        String longMessage = String.join("\\n", Collections.nCopies(FailedRerun.ERROR_LINES + 4, "줄"));
        List<String> ids = new ArrayList<>();
        List<String> items = new ArrayList<>();
        for (int i = 0; i < FailedRerun.ERROR_TESTS + 2; i++) {
            ids.add("t-" + i);
            items.add(failed("t-" + i, longMessage, "둘", "셋", "넷"));
        }
        Path report = Files.writeString(dir.resolve("first.json"), "{\"tests\":[" + String.join(",", items) + "]}");

        // When
        List<String> lines = FailedRerun.errorLines("core", FailedRerun.readReport(report), ids);

        // Then
        assertThat(lines).contains("| …그 밖에 4줄", "| …그 밖의 오류 1개")
                .endsWith("core: …그 밖에 실패한 테스트 2개")
                .doesNotContain("| 넷");
        assertThat(lines.stream()
                .filter("| 줄"::equals)).hasSize(FailedRerun.ERROR_TESTS * FailedRerun.ERROR_LINES);
    }
}
