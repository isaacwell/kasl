package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * KASL 저장소의 CI({@code .github/workflows/ci.yml})가 전체 검사의 단계를 빠짐없이 한 번씩 돌리는지 본다. 단계마다 작업을 나눠 돌리므로, 단계를 더하고 matrix에 넣지
 * 않으면 그 단계는 CI에서 아무도 돌리지 않는다. matrix의 단계를 풀면 {@link Stages#ALL}과 같아야 모든 작업의 통과가 전체 검사 한 번의 통과와 같다.
 */
class CiWorkflowTest {

    private static Path workflow() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize()
                .resolve(".github/workflows/ci.yml");
    }

    private static Map<Object, Object> load() throws IOException {
        return map(new Yaml(new SafeConstructor(new LoaderOptions())).load(Files.readString(workflow(),
                StandardCharsets.UTF_8)));
    }

    /** YAML의 표. 없으면 테스트가 실패한다. */
    @SuppressWarnings("unchecked")
    private static Map<Object, Object> map(@Nullable Object value) {
        assertThat(value).isInstanceOf(Map.class);
        return (Map<Object, Object>) Objects.requireNonNull(value);
    }

    /** YAML의 글 목록. 없으면 테스트가 실패한다. */
    @SuppressWarnings("unchecked")
    private static List<String> list(@Nullable Object value) {
        assertThat(value).isInstanceOf(List.class);
        return (List<String>) Objects.requireNonNull(value);
    }

    /** YAML의 표 목록. 없으면 테스트가 실패한다. */
    @SuppressWarnings("unchecked")
    private static List<Map<Object, Object>> maps(@Nullable Object value) {
        assertThat(value).isInstanceOf(List.class);
        return (List<Map<Object, Object>>) Objects.requireNonNull(value);
    }

    private static Map<Object, Object> jobs() throws IOException {
        return map(load().get("jobs"));
    }

    private static List<String> matrixStages() throws IOException {
        Map<Object, Object> check = map(jobs().get("check"));
        Map<Object, Object> matrix = map(map(check.get("strategy")).get("matrix"));
        return list(matrix.get("stage"));
    }

    @Nested
    @DisplayName("matrix 테스트")
    class MatrixTest {

        @Test
        @DisplayName("matrix의 단계(묶음 이름은 풀어서)는 전체 검사의 단계와 순서까지 같고 겹치지 않는다")
        void matrix_expandedStages_equalAllStages() throws IOException {
            // Given
            List<String> stages = matrixStages();

            // When
            List<String> expanded = new ArrayList<>();
            for (String stage : stages) {
                expanded.addAll(Stages.expand(stage));
            }

            // Then
            assertThat(expanded).containsExactlyElementsOf(Stages.ALL);
        }

        @Test
        @DisplayName("단계를 부를 때 --all-engines를 준다(check all의 기본은 Chromium뿐이라 없으면 Firefox·WebKit을 아무도 돌리지 않는다)")
        void check_runsEveryEngine() throws IOException {
            // Given
            List<Map<Object, Object>> steps = maps(map(jobs().get("check")).get("steps"));

            // When
            List<String> runs = steps.stream()
                    .map(step -> String.valueOf(step.get("run")))
                    .filter(run -> run.contains("check all --only \"$STAGE\""))
                    .toList();

            // Then
            assertThat(runs).singleElement()
                    .asString()
                    .contains("./kasl-repo check all --only \"$STAGE\" --all-engines");
        }

        @Test
        @DisplayName("matrix의 이름은 모두 check all --only가 받는 이름이다")
        void matrix_names_areKnown() throws IOException {
            // When
            List<String> stages = matrixStages();

            // Then
            assertThat(stages).allMatch(Stages::known);
        }
    }

    @Nested
    @DisplayName("required 테스트")
    class RequiredTest {

        @Test
        @DisplayName("required 작업은 다른 모든 작업을 기다리고 앞 작업이 실패해도 돈다")
        void required_needsAllOtherJobs() throws IOException {
            // Given
            Map<Object, Object> jobs = jobs();
            Map<Object, Object> required = map(jobs.get("required"));

            // When
            List<String> needs = list(required.get("needs"));

            // Then
            Set<Object> others = new LinkedHashSet<>(jobs.keySet());
            others.remove("required");
            assertThat(List.<Object>copyOf(needs)).containsExactlyInAnyOrderElementsOf(others);
            assertThat(required.get("if")).isEqualTo("always()");
        }

        @Test
        @DisplayName("태그에서는 러너 배정이 잦게 실패하는 macOS 작업을 돌리지 않고 Intel 작업은 늘 돌린다(미배정 하나로 전체 결과가 실패하면 릴리스가 배포를 시작하지 않는다)")
        void macos_onTags_onlyIntelRuns() throws IOException {
            // When
            Map<Object, Object> jobs = jobs();

            // Then
            assertThat(map(jobs.get("tools-macos"))).containsEntry("if",
                    "${{ !startsWith(github.ref, 'refs/tags/') }}");
            assertThat(map(jobs.get("tools-macos-intel"))).doesNotContainKey("if");
        }
    }

    @Nested
    @DisplayName("on 테스트")
    class OnTest {

        @Test
        @DisplayName("릴리스 워크플로가 부를 수 있고(workflow_call) 태그에서는 따로 돌지 않는다")
        void on_workflowCallWithoutTags() throws IOException {
            // Given
            Map<Object, Object> workflow = load();

            // When
            // YAML 1.1에서 on은 참(true)으로 읽힌다
            Map<Object, Object> triggers = map(workflow.containsKey("on") ? workflow.get("on") : workflow.get(true));
            Map<Object, Object> push = map(triggers.get("push"));

            // Then
            assertThat(triggers).containsKey("workflow_call")
                    .containsKey("pull_request");
            assertThat(push).doesNotContainKey("tags");
        }
    }
}
