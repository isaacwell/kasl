package dev.isaacwell.kasl.repotools.npmplan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.checkpins.Http;

/** npm 배포 방식 정하기: 첫 버전, 그 뒤 버전, 다시 돌리기, 하나만 있는 중간 상태, 레지스트리의 뜻밖의 답. 레지스트리는 가짜다. */
class NpmPlanCommandTest {

    private static final String CONFIG = "@isaacwell/kasl-config";

    private static final String KASL = "@isaacwell/kasl";

    private static final Http.Response MISSING = new Http.Response(404, Map.of(), "{\"error\":\"Not found\"}");

    private static Http.Response versions(String name, String... versions) {
        StringBuilder body = new StringBuilder("{\"name\":\"" + name + "\",\"versions\":{");
        for (int index = 0; index < versions.length; index++) {
            body.append(index == 0 ? "" : ",")
                    .append('"')
                    .append(versions[index])
                    .append("\":{}");
        }
        return new Http.Response(200, Map.of(), body.append("}}")
                .toString());
    }

    private static Http registry(Http.Response config, Http.Response kasl) {
        Map<String, Http.Response> answers = Map.of("https://registry.npmjs.org/@isaacwell%2fkasl-config", config,
                "https://registry.npmjs.org/@isaacwell%2fkasl", kasl);
        return (url, headers) -> {
            Http.Response answer = answers.get(url);
            if (answer == null) {
                throw new AssertionError("모르는 주소: " + url);
            }
            return answer;
        };
    }

    /** 명령을 돌리고 작업 출력 파일의 내용을 돌려준다. */
    private static String plan(Path dir, Http http, String version) throws Exception {
        Path output = dir.resolve("output");
        Context context = new Context(new Workspace(dir, Workspace.Kind.KASL), dir, Map.of(),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                new PrintStream(OutputStream.nullOutputStream()), new Cleanups());
        int code = new NpmPlanCommand(http).run(context, List.of(version, "--output", output.toString()));
        assertThat(code).isEqualTo(Exit.OK);
        return Files.readString(output, StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("방식 테스트")
    class ModeTest {

        @Test
        @DisplayName("두 패키지가 레지스트리에 없으면(404) 단계 배포다")
        void run_bothMissing_stage(@TempDir Path dir) throws Exception {
            // When
            String output = plan(dir, registry(MISSING, MISSING), "0.1.0");

            // Then
            assertThat(output).isEqualTo("mode=stage\n");
        }

        @Test
        @DisplayName("승인 전이라 자리 표시 버전만 있으면 아직 단계 배포다")
        void run_placeholderOnly_stage(@TempDir Path dir) throws Exception {
            // When
            String output = plan(dir, registry(versions(CONFIG, "0.0.0-stage"), MISSING), "0.1.0");

            // Then
            assertThat(output).isEqualTo("mode=stage\n");
        }

        @Test
        @DisplayName("첫 버전이 하나만 또는 모두 승인된 뒤 같은 릴리스를 다시 돌려도 단계 배포다")
        void run_firstVersionPublished_sameRelease_stage(@TempDir Path dir) throws Exception {
            // When
            String one = plan(Files.createDirectory(dir.resolve("one")), registry(versions(CONFIG, "0.0.0-stage",
                    "0.1.0"), versions(KASL, "0.0.0-stage")), "0.1.0");
            String both = plan(Files.createDirectory(dir.resolve("both")), registry(versions(CONFIG, "0.0.0-stage",
                    "0.1.0"), versions(KASL, "0.0.0-stage", "0.1.0")), "0.1.0");

            // Then
            assertThat(one).isEqualTo("mode=stage\n");
            assertThat(both).isEqualTo("mode=stage\n");
        }

        @Test
        @DisplayName("앞 버전이 두 패키지에 모두 있으면 신뢰된 배포이고, 하나만 올라간 뒤 다시 돌려도 같다")
        void run_earlierVersionInBoth_trusted(@TempDir Path dir) throws Exception {
            // When
            String fresh = plan(Files.createDirectory(dir.resolve("fresh")), registry(versions(CONFIG, "0.0.0-stage",
                    "0.1.0"), versions(KASL, "0.0.0-stage", "0.1.0")), "0.1.1");
            String again = plan(Files.createDirectory(dir.resolve("again")), registry(versions(CONFIG, "0.1.0",
                    "0.1.1"), versions(KASL, "0.1.0")), "0.1.1");

            // Then
            assertThat(fresh).isEqualTo("mode=trusted\n");
            assertThat(again).isEqualTo("mode=trusted\n");
        }

        @Test
        @DisplayName("앞 버전이 한 패키지에만 있으면 정하지 않고 어느 쪽인지 알리며 멈춘다")
        void run_earlierVersionInOne_fails(@TempDir Path dir) {
            // Given
            Http registry = registry(versions(CONFIG, "0.0.0-stage", "0.1.0"), versions(KASL, "0.0.0-stage"));

            // When / Then
            assertThatThrownBy(() -> plan(dir, registry, "0.1.1")).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("있는 패키지: @isaacwell/kasl-config /")
                    .hasMessageContaining("없는 패키지: @isaacwell/kasl.")
                    .hasMessageContaining("Staged Packages");
            assertThat(dir.resolve("output")).doesNotExist();
        }
    }

    @Nested
    @DisplayName("레지스트리의 답 테스트")
    class AnswerTest {

        @ParameterizedTest
        @ValueSource(ints = {401, 403, 429, 500, 503})
        @DisplayName("404가 아닌 오류는 없음으로 보지 않고 멈춘다")
        void run_otherStatus_fails(int status, @TempDir Path dir) {
            // Given
            Http registry = registry(new Http.Response(status, Map.of(), "{}"), MISSING);

            // When / Then
            assertThatThrownBy(() -> plan(dir, registry, "0.1.0")).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("상태 코드 " + status);
            assertThat(dir.resolve("output")).doesNotExist();
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "<html>점검 중</html>", "{}", "[]", "{\"name\":\"@isaacwell/kasl-config\"}",
                "{\"name\":\"@isaacwell/kasl-config\",\"versions\":{}}",
                "{\"name\":\"other\",\"versions\":{\"1.0.0\":{}}}"})
        @DisplayName("200이어도 이 패키지의 버전 목록이 아니면 멈춘다")
        void run_unreadableBody_fails(String body, @TempDir Path dir) {
            // Given
            Http registry = registry(new Http.Response(200, Map.of(), body), MISSING);

            // When / Then
            assertThatThrownBy(() -> plan(dir, registry, "0.1.0")).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("상태를 읽지 못했습니다");
        }

        @Test
        @DisplayName("레지스트리에 닿지 못하면 멈춘다")
        void run_unreachable_fails(@TempDir Path dir) {
            // Given
            Http registry = (url, headers) -> {
                throw new Http.Unreachable("registry.npmjs.org에 닿지 못했습니다");
            };

            // When / Then
            assertThatThrownBy(() -> plan(dir, registry, "0.1.0")).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("닿지 못했습니다");
        }
    }

    @Nested
    @DisplayName("인자 테스트")
    class ArgumentsTest {

        @ParameterizedTest
        @ValueSource(strings = {"0.1", "v0.1.0", "--output", "0.1.0-rc.1"})
        @DisplayName("세 자리 버전이 아니면 사용법 오류다")
        void run_badVersion_usage(String version, @TempDir Path dir) {
            // When / Then
            assertThatThrownBy(() -> plan(dir, registry(MISSING, MISSING), version)).isInstanceOf(
                    DevToolException.class)
                    .hasMessageContaining("사용법");
        }
    }
}
