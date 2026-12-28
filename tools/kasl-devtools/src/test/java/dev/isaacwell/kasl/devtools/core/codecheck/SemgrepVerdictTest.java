package dev.isaacwell.kasl.devtools.core.codecheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;

import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.ProcResult;

/** semgrep 결과의 판정: 오류, 예외 주석, 경로 예외. */
class SemgrepVerdictTest {

    private static final Set<String> RULES = Set.of("kasl-sql-string-concat", "kasl-react-dangerous-html");

    /** 지어낸 예외 주석. 이 파일이 검사의 예외 주석으로 읽히지 않게 나눠 적는다. */
    private static final String MARK = "// " + "nosemgrep";

    private static String result(String rule, String path, int line) {
        return """
                {"check_id": "tmp.%s", "path": "%s", "start": {"line": %d}, "extra": {"message": "첫 줄\\n둘째 줄"}}"""
                .formatted(rule, path, line);
    }

    private static String json(List<String> results, String errors) {
        return "{\"results\": [" + String.join(",", results) + "], \"errors\": [" + errors + "]}";
    }

    private static void write(Path root, String file, String text) throws IOException {
        Path path = root.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text, StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("judge 테스트")
    class JudgeTest {

        @Test
        @DisplayName("예외가 없는 결과는 남고 메시지는 첫 줄만 쓴다")
        void judge_plainFinding_isLeft(@TempDir Path tree) throws IOException {
            // Given
            write(tree, "src/main/java/A.java", "class A {}\n");

            // When
            SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(json(List.of(result("kasl-sql-string-concat",
                    "src/main/java/A.java", 1)), ""), tree, List.of("src/main/java/A.java"), RULES, List.of());

            // Then
            assertThat(verdict.ok()).isFalse();
            assertThat(verdict.findings()).extracting(SemgrepVerdict.Finding::describe)
                    .containsExactly("src/main/java/A.java:1: kasl-sql-string-concat: 첫 줄");
        }

        @Test
        @DisplayName("규칙 id와 까닭을 적은 주석은 그 줄과 다음 줄의 결과를 덮는다")
        void judge_wellFormedAnnotation_excusesFinding(@TempDir Path tree) throws IOException {
            // Given
            write(tree, "a/B.java", "class B {\n    " + MARK + ": kasl-sql-string-concat -- 테스트 도우미\n    x();\n}\n");

            // When
            SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(json(List.of(result("kasl-sql-string-concat",
                    "a/B.java", 3)), ""), tree, List.of("a/B.java"), RULES, List.of());

            // Then
            assertThat(verdict.ok()).isTrue();
            assertThat(verdict.excused()).isEqualTo(1);
        }

        @Test
        @DisplayName("JSX 주석 형식도 알아본다")
        void judge_jsxAnnotation_excusesFinding(@TempDir Path tree) throws IOException {
            // Given
            write(tree, "src/a.tsx", "{/* nosemgrep: kasl-react-dangerous-html -- 서버가 정화한 HTML */}\n<div />\n");

            // When
            SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(json(List.of(result("kasl-react-dangerous-html",
                    "src/a.tsx", 2)), ""), tree, List.of("src/a.tsx"), RULES, List.of());

            // Then
            assertThat(verdict.ok()).isTrue();
        }

        @Test
        @DisplayName("규칙 id나 까닭이 없는 주석, 규칙 파일에 없는 id는 실패다")
        void judge_malformedAnnotation_isProblem(@TempDir Path tree) throws IOException {
            // Given
            write(tree, "a/C.java", MARK + "\nx();\n" + MARK + ": kasl-sql-string-concat\ny();\n" + MARK
                    + ": kasl-unknown -- 까닭\nz();\n");

            // When
            SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(json(List.of(), ""), tree, List.of("a/C.java"),
                    RULES, List.of());

            // Then
            assertThat(verdict.problems()).hasSize(3)
                    .allSatisfy(problem -> assertThat(problem).startsWith("a/C.java:"));
        }

        @Test
        @DisplayName("덮는 결과가 없는 낡은 주석과 낡은 경로 예외는 실패다")
        void judge_staleExceptions_areProblems(@TempDir Path tree) throws IOException {
            // Given
            write(tree, "a/D.java", MARK + ": kasl-sql-string-concat -- 옛 까닭\nsafe();\n");
            SemgrepVerdict.PathException exception = new SemgrepVerdict.PathException("kasl-java-process-exec",
                    "tools/", "개발 도구");

            // When
            SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(json(List.of(), ""), tree, List.of("a/D.java"),
                    RULES, List.of(exception));

            // Then
            assertThat(verdict.problems()).hasSize(2);
        }

        @Test
        @DisplayName("경로 예외는 그 규칙의 그 경로 아래 결과만 덮는다")
        void judge_pathException_coversOnlyItsRuleAndPath(@TempDir Path tree) {
            // Given
            SemgrepVerdict.PathException exception = new SemgrepVerdict.PathException("kasl-java-process-exec",
                    "tools/", "개발 도구");
            String results = json(List.of(result("kasl-java-process-exec", "tools/a/Proc.java", 5),
                    result("kasl-java-process-exec", "backend/a/App.java", 5)), "");

            // When
            SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(results, tree, List.of(), RULES, List.of(exception));

            // Then
            assertThat(verdict.findings()).extracting(SemgrepVerdict.Finding::path)
                    .containsExactly("backend/a/App.java");
            assertThat(verdict.problems()).isEmpty();
        }

        @Test
        @DisplayName("semgrep의 errors가 하나라도 있으면 실패다")
        void judge_semgrepError_isProblem(@TempDir Path tree) {
            // When
            SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(json(List.of(),
                    "{\"type\": \"Syntax error\", \"path\": \"a/E.java\", \"message\": \"읽지 못함\"}"), tree, List.of(),
                    RULES, List.of());

            // Then
            assertThat(verdict.ok()).isFalse();
            assertThat(verdict.problems()).singleElement()
                    .asString()
                    .contains("a/E.java");
        }

        @Test
        @DisplayName("테스트 코드의 주석은 보지 않는다")
        void judge_annotationInTestCode_isIgnored(@TempDir Path tree) throws IOException {
            // Given
            write(tree, "m/src/test/java/F.java", MARK + "\n");

            // When
            SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(json(List.of(), ""), tree,
                    List.of("m/src/test/java/F.java"), RULES, List.of());

            // Then
            assertThat(verdict.ok()).isTrue();
        }
    }

    @Nested
    @DisplayName("read 테스트")
    class ReadTest {

        @Test
        @DisplayName("종료 코드 0과 결과 JSON이면 읽는다")
        void read_successfulRun_returnsJson() {
            // Given
            ProcResult result = new ProcResult("semgrep", 0, json(List.of(), ""), "", false);

            // When
            JsonNode json = SemgrepVerdict.read(result);

            // Then
            assertThat(json.path("results")
                    .isArray()).isTrue();
        }

        @Test
        @DisplayName("종료 코드가 0이어도 출력이 비었으면 결과 0건으로 보지 않고 읽지 못한 것으로 본다")
        void read_emptyOutput_throws() {
            // Given
            ProcResult result = new ProcResult("semgrep", 0, "", "", false);

            // When / Then
            assertThatThrownBy(() -> SemgrepVerdict.read(result)).isInstanceOf(SemgrepVerdict.UnreadableOutput.class);
        }

        @Test
        @DisplayName("시간 제한을 넘겼으면 출력이 있어도 읽지 못한 것으로 본다")
        void read_timedOut_throws() {
            // Given
            ProcResult result = new ProcResult("semgrep", Exit.TIMEOUT, json(List.of(), ""), "", true);

            // When / Then
            assertThatThrownBy(() -> SemgrepVerdict.read(result)).isInstanceOf(SemgrepVerdict.UnreadableOutput.class)
                    .hasMessageContaining("시간 제한");
        }

        @Test
        @DisplayName("종료 코드가 0이 아니면(semgrep 치명 오류, 컨테이너 기동 실패) 읽지 못한 것으로 본다")
        void read_nonZeroExit_throws() {
            // Given
            ProcResult result = new ProcResult("semgrep", 2, json(List.of(), ""), "", false);

            // When / Then
            assertThatThrownBy(() -> SemgrepVerdict.read(result)).isInstanceOf(SemgrepVerdict.UnreadableOutput.class)
                    .hasMessageContaining("종료 코드 2");
        }

        @Test
        @DisplayName("results·errors 배열이 없는 JSON은 읽지 못한 것으로 본다")
        void read_missingArrays_throws() {
            // When / Then
            assertThatThrownBy(() -> SemgrepVerdict.read("{\"results\": []}"))
                    .isInstanceOf(SemgrepVerdict.UnreadableOutput.class);
        }

        @Test
        @DisplayName("객체가 아닌 JSON은 읽지 못한 것으로 본다")
        void read_notObject_throws() {
            // When / Then
            assertThatThrownBy(() -> SemgrepVerdict.read("[]")).isInstanceOf(SemgrepVerdict.UnreadableOutput.class);
        }
    }

    @Nested
    @DisplayName("isSource 테스트")
    class IsSourceTest {

        @Test
        @DisplayName("e2e 폴더의 Java 파일은 테스트 코드가 아니므로 예외 주석을 찾는다")
        void isSource_javaInE2ePackage_isSource() {
            // When
            boolean source = SemgrepVerdict.isSource("tools/x/src/main/java/dev/e2e/Run.java");

            // Then
            assertThat(source).isTrue();
        }

        @Test
        @DisplayName("e2e 폴더의 TypeScript 파일은 테스트 코드라 보지 않는다")
        void isSource_typeScriptInE2e_isNotSource() {
            // When
            boolean source = SemgrepVerdict.isSource("frontend/e2e/login.ts");

            // Then
            assertThat(source).isFalse();
        }
    }

    @Nested
    @DisplayName("ruleIds 테스트")
    class RuleIdsTest {

        @Test
        @DisplayName("규칙 파일의 규칙 id를 차례로 읽는다")
        void ruleIds_rulesFile_readsIds() {
            // When
            Set<String> ids = SemgrepVerdict.ruleIds("rules:\n  - id: kasl-a\n    x: 1\n  - id: kasl-b\n");

            // Then
            assertThat(ids).containsExactly("kasl-a", "kasl-b");
        }
    }
}
