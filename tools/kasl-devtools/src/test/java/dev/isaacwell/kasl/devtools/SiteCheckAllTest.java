package dev.isaacwell.kasl.devtools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.SiteFixture;

/** 사이트의 check all: 단계 고르기와 차례, 실패를 세는 법. */
class SiteCheckAllTest {

    /** 단계마다 정한 종료 코드를 내고 부른 차례와 build 통과 여부, --strict를 적는 가짜 단계. */
    private static Map<String, SiteCheckAll.Stage> createStages(Map<String, Integer> codes, List<String> calls) {
        Map<String, SiteCheckAll.Stage> stages = new LinkedHashMap<>();
        for (String name : SiteCheckAll.STAGES) {
            stages.put(name, (context, buildPassed, strict) -> {
                calls.add(name + (buildPassed ? "(build 통과)" : "") + (strict ? "(strict)" : ""));
                return codes.getOrDefault(name, Exit.OK);
            });
        }
        return stages;
    }

    /** CI처럼 환경 변수 {@code CI=true}가 있는 사이트 실행 맥락. */
    private static Context createCiContext(Path root, ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of("CI", "true"), stream, stream,
                new Cleanups());
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("인자가 없으면 모든 단계를 정한 차례로 돌린다")
        void parse_noArgs_allStages() {
            // When
            SiteCheckAll.Options options = SiteCheckAll.parse(List.of());

            // Then
            assertThat(options.stages()).containsExactly("build", "leaks", "code", "image");
            assertThat(options.strict()).isFalse();
        }

        @Test
        @DisplayName("--only로 고른 단계는 적은 차례가 아니라 정한 차례로 돈다(--only=도 받는다)")
        void parse_only_keepsStageOrder() {
            // When
            SiteCheckAll.Options spaced = SiteCheckAll.parse(List.of("--only", "code,leaks"));
            SiteCheckAll.Options joined = SiteCheckAll.parse(List.of("--only=image,build"));

            // Then
            assertThat(spaced.stages()).containsExactly("leaks", "code");
            assertThat(joined.stages()).containsExactly("build", "image");
        }

        @Test
        @DisplayName("--strict는 --only 앞뒤 어디에 와도 받는다")
        void parse_strict_setsStrict() {
            // When
            SiteCheckAll.Options alone = SiteCheckAll.parse(List.of("--strict"));
            SiteCheckAll.Options before = SiteCheckAll.parse(List.of("--strict", "--only", "code"));
            SiteCheckAll.Options after = SiteCheckAll.parse(List.of("--only=leaks", "--strict"));

            // Then
            assertThat(alone.strict()).isTrue();
            assertThat(alone.stages()).containsExactly("build", "leaks", "code", "image");
            assertThat(before.strict()).isTrue();
            assertThat(before.stages()).containsExactly("code");
            assertThat(after.strict()).isTrue();
            assertThat(after.stages()).containsExactly("leaks");
        }

        @Test
        @DisplayName("모르는 단계나 다른 인자는 사용법 오류(2)다")
        void parse_unknownStage_usageError() {
            // When, Then
            assertThatThrownBy(() -> SiteCheckAll.parse(List.of("--only", "ci")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            assertThatThrownBy(() -> SiteCheckAll.parse(List.of("--fast")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            assertThatThrownBy(() -> SiteCheckAll.parse(List.of("--strict", "--strict")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            assertThatThrownBy(() -> SiteCheckAll.parse(List.of("--only")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("모두 통과하면 0이고, image는 build가 이번 실행에서 통과한 것을 안다")
        void run_allPass_returnsOk(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            SiteCheckAll checkAll = new SiteCheckAll(createStages(Map.of(), calls));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = checkAll.run(SiteFixture.createContext(dir, out), List.of());

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(calls).containsExactly("build", "leaks(build 통과)", "code(build 통과)", "image(build 통과)");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("사이트 검사 통과");
        }

        @Test
        @DisplayName("build·leaks·code는 하나가 실패해도 끝까지 돌고, image는 앞 단계가 실패하면 돌리지 않으며 1로 끝난다")
        void run_earlyFailure_skipsImageAndFails(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            SiteCheckAll checkAll = new SiteCheckAll(createStages(Map.of("leaks", Exit.FAIL), calls));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = checkAll.run(SiteFixture.createContext(dir, out), List.of());

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(calls).containsExactly("build", "leaks(build 통과)", "code(build 통과)");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("leaks: 실패(종료 코드 1)",
                    "image: 실행하지 않음(앞 단계 실패)", "사이트 검사 실패");
        }

        @Test
        @DisplayName("--only image면 build를 돌리지 않았으므로 image가 jar를 스스로 빌드한다")
        void run_onlyImage_buildNotPassed(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            SiteCheckAll checkAll = new SiteCheckAll(createStages(Map.of(), calls));

            // When
            int code = checkAll.run(SiteFixture.createContext(dir, new ByteArrayOutputStream()), List.of("--only",
                    "image"));

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(calls).containsExactly("image");
        }

        @Test
        @DisplayName("--strict를 leaks·code 단계에 넘긴다")
        void run_strict_passesStrictToStages(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            SiteCheckAll checkAll = new SiteCheckAll(createStages(Map.of(), calls));

            // When
            int code = checkAll.run(SiteFixture.createContext(dir, new ByteArrayOutputStream()), List.of("--only",
                    "leaks,code", "--strict"));

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(calls).containsExactly("leaks(strict)", "code(strict)");
        }

        @Test
        @DisplayName("개발 PC에서 leaks·code가 건너뛴 검사(77)만 남기면 실패로 세지 않고, image도 돌며 마지막 줄에 건너뛴 검사가 있다고 적는다")
        void run_localSkipInCode_passesWithSkipNote(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            SiteCheckAll checkAll = new SiteCheckAll(createStages(Map.of("leaks", Exit.SKIPPED, "code", Exit.SKIPPED),
                    calls));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = checkAll.run(SiteFixture.createContext(dir, out), List.of());

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(calls).containsExactly("build", "leaks(build 통과)", "code(build 통과)", "image(build 통과)");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("leaks: 건너뛴 검사 있음", "code: 건너뛴 검사 있음",
                    "사이트 검사 통과(건너뛴 검사 있음)");
        }

        @Test
        @DisplayName("--strict면 leaks·code의 77도 실패로 세고 image를 돌리지 않는다")
        void run_strictSkip_fails(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            SiteCheckAll checkAll = new SiteCheckAll(createStages(Map.of("code", Exit.SKIPPED), calls));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = checkAll.run(SiteFixture.createContext(dir, out), List.of("--strict"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(calls).containsExactly("build(strict)", "leaks(build 통과)(strict)", "code(build 통과)(strict)");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("code: 실패(종료 코드 77)",
                    "image: 실행하지 않음(앞 단계 실패)", "사이트 검사 실패");
        }

        @Test
        @DisplayName("CI(CI=true)에서는 --strict가 없어도 leaks·code의 77을 실패로 센다")
        void run_ciSkip_fails(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            SiteCheckAll checkAll = new SiteCheckAll(createStages(Map.of("leaks", Exit.SKIPPED), calls));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = checkAll.run(createCiContext(dir, out), List.of("--only", "leaks"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("leaks: 실패(종료 코드 77)", "사이트 검사 실패");
        }

        @Test
        @DisplayName("leaks·code가 아닌 단계(build·image)가 77을 내면 개발 PC에서도 실패로 센다")
        void run_skipOutsideScanStages_fails(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            SiteCheckAll checkAll = new SiteCheckAll(createStages(Map.of("build", Exit.SKIPPED, "image",
                    Exit.SKIPPED), calls));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = checkAll.run(SiteFixture.createContext(dir, out), List.of("--only", "build"));
            int imageCode = checkAll.run(SiteFixture.createContext(dir, out), List.of("--only", "image"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(imageCode).isEqualTo(Exit.FAIL);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("build: 실패(종료 코드 77)",
                    "image: 실패(종료 코드 77)")
                    .doesNotContain("건너뛴 검사 있음");
        }
    }
}
