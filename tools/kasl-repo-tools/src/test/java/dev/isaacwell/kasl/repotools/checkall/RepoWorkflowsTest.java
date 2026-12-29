package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import dev.isaacwell.kasl.repotools.TrackedFiles;

/**
 * KASL 저장소의 GitHub Actions 워크플로({@code .github/workflows/})가 공통 규칙을 지키는지 본다.
 *
 * <ul>
 * <li>Action은 GitHub가 만든 것({@code actions/})만 커밋 해시로 고정하고 태그를 주석으로 적는다.</li>
 * <li>맨 위 권한은 비우고 작업마다 준다.</li>
 * <li>고정 버전 주간 점검과 법령 월간 확인은 읽기 권한만 갖는다. 의존성 그래프 올리기는 쓰기 권한이 있으므로 빌드 코드를 실행하지 않는다.</li>
 * <li>의존성 갱신 PR(Dependabot)도 전체 검사를 돈다: PR 조건에 걸러 내는 것이 없다.</li>
 * </ul>
 */
class RepoWorkflowsTest {

    private static final Pattern USES_LINE = Pattern.compile("(?m)^\\s*(?:-\\s+)?uses:\\s*(\\S+)(.*)$");

    /** 저장소 안의 폴더로 나뉜 Action(actions/cache/restore)도 GitHub의 것이다. */
    private static final Pattern PINNED_ACTION = Pattern.compile("actions/[a-z0-9-]+(?:/[a-z0-9-]+)?@[0-9a-f]{40}");

    private static Path root() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> map(@Nullable Object value) {
        assertThat(value).isInstanceOf(Map.class);
        return (Map<Object, Object>) Objects.requireNonNull(value);
    }

    private static Map<Object, Object> load(String relative) throws IOException {
        return map(new Yaml(new SafeConstructor(new LoaderOptions())).load(Files.readString(root().resolve(relative),
                StandardCharsets.UTF_8)));
    }

    /** 맨 위의 on(YAML 1.1에서 on은 참으로 읽힌다). */
    private static Map<Object, Object> triggers(Map<Object, Object> workflow) {
        return map(workflow.containsKey("on") ? workflow.get("on") : workflow.get(true));
    }

    private static List<String> workflows() throws IOException, InterruptedException {
        List<String> found = new ArrayList<>();
        for (String file : TrackedFiles.list(root(), ".github/workflows/*")) {
            if (file.endsWith(".yml") || file.endsWith(".yaml")) {
                found.add(file);
            }
        }
        return found;
    }

    @Nested
    @DisplayName("공통 규칙 테스트")
    class CommonTest {

        @Test
        @DisplayName("단계의 Action은 GitHub가 만든 것만 커밋 해시로 고정하고 태그를 주석으로 적는다(작업이 부르는 같은 저장소의 워크플로는 빼고)")
        void uses_githubActionsPinned() throws IOException, InterruptedException {
            // Given
            List<String> files = workflows();

            // When
            List<String> problems = new ArrayList<>();
            for (String file : files) {
                Matcher uses = USES_LINE.matcher(Files.readString(root().resolve(file), StandardCharsets.UTF_8));
                while (uses.find()) {
                    String target = uses.group(1);
                    if (target.startsWith("./.github/workflows/")) {
                        continue;
                    }
                    if (!PINNED_ACTION.matcher(target)
                            .matches()
                            || !uses.group(2)
                                    .strip()
                                    .startsWith("# v")) {
                        problems.add(file + ": " + target + uses.group(2));
                    }
                }
            }

            // Then
            assertThat(files).contains(".github/workflows/ci.yml", ".github/workflows/pins.yml",
                    ".github/workflows/dependency-graph.yml");
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("맨 위 권한은 비어 있고 작업마다 권한을 적는다")
        void permissions_emptyTopAndPerJob() throws IOException, InterruptedException {
            // When / Then
            for (String file : workflows()) {
                Map<Object, Object> workflow = load(file);
                assertThat(map(workflow.get("permissions"))).as(file)
                        .isEmpty();
                for (Map.Entry<Object, Object> job : map(workflow.get("jobs")).entrySet()) {
                    assertThat(map(job.getValue())).as(file + " " + job.getKey())
                            .containsKey("permissions");
                }
            }
        }
    }

    @Nested
    @DisplayName("pins 테스트")
    class PinsTest {

        @Test
        @DisplayName("주간 점검은 예약·손으로만 돌고 읽기 권한만 갖고 check pins를 작업 요약과 함께 돌린다")
        void pins_scheduledReadOnly() throws IOException {
            // Given
            Map<Object, Object> workflow = load(".github/workflows/pins.yml");

            // When
            Map<Object, Object> jobs = map(workflow.get("jobs"));
            String text = Files.readString(root().resolve(".github/workflows/pins.yml"), StandardCharsets.UTF_8);

            // Then
            assertThat(triggers(workflow).keySet()).containsExactlyInAnyOrder("schedule", "workflow_dispatch");
            for (Object job : jobs.values()) {
                assertThat(map(map(job).get("permissions"))).isEqualTo(Map.of("contents", "read"));
            }
            assertThat(text).contains("./kasl-repo check pins --summary \"$GITHUB_STEP_SUMMARY\"");
        }
    }

    @Nested
    @DisplayName("laws 테스트")
    class LawsTest {

        @Test
        @DisplayName("월간 확인은 매월 2일 예약·손으로만 돌고, 읽기 권한만 갖고 비밀 값 없이 날짜만 본다")
        void laws_scheduledReadOnlyOffline() throws IOException {
            // Given
            Map<Object, Object> workflow = load(".github/workflows/laws.yml");
            String text = Files.readString(root().resolve(".github/workflows/laws.yml"), StandardCharsets.UTF_8);

            // When
            Map<Object, Object> triggers = triggers(workflow);

            // Then
            assertThat(triggers.keySet()).containsExactlyInAnyOrder("schedule", "workflow_dispatch");
            assertThat(triggers.get("schedule")).isEqualTo(List.of(Map.of("cron", "0 23 1 * *")));
            for (Object job : map(workflow.get("jobs")).values()) {
                assertThat(map(map(job).get("permissions"))).isEqualTo(Map.of("contents", "read"));
            }
            assertThat(text).contains("./kasl-repo check laws --offline --summary \"$GITHUB_STEP_SUMMARY\"")
                    .doesNotContain("secrets.");
        }
    }

    @Nested
    @DisplayName("dependency-graph 테스트")
    class DependencyGraphTest {

        @Test
        @DisplayName("main push에서만 돌고, 쓰기 권한은 contents 하나이며, Gradle·npm·개발용 명령을 실행하지 않는다")
        void dependencyGraph_writeJobRunsNoBuildCode() throws IOException {
            // Given
            Map<Object, Object> workflow = load(".github/workflows/dependency-graph.yml");
            String text = Files.readString(root().resolve(".github/workflows/dependency-graph.yml"),
                    StandardCharsets.UTF_8);

            // When
            Map<Object, Object> push = map(triggers(workflow).get("push"));

            // Then
            assertThat(push.get("branches")).isEqualTo(List.of("main"));
            assertThat(triggers(workflow)).doesNotContainKey("pull_request")
                    .doesNotContainKey("pull_request_target");
            for (Object job : map(workflow.get("jobs")).values()) {
                assertThat(map(map(job).get("permissions"))).isEqualTo(Map.of("contents", "write"));
            }
            assertThat(text).doesNotContain("gradlew", "kasl-repo", "npm ", "npx ", "setup-java", "setup-node");
        }
    }

    @Nested
    @DisplayName("의존성 갱신 PR 테스트")
    class DependencyUpdatePrTest {

        @Test
        @DisplayName("CI의 PR 조건에 경로·브랜치 거르기가 없고, 작업 조건이 PR을 연 사람(Dependabot 등)으로 거르지 않는다")
        void ci_pullRequestsUnfiltered() throws IOException {
            // Given
            Map<Object, Object> workflow = load(".github/workflows/ci.yml");
            String text = Files.readString(root().resolve(".github/workflows/ci.yml"), StandardCharsets.UTF_8);

            // When
            Object pullRequest = triggers(workflow).get("pull_request");

            // Then
            assertThat(triggers(workflow)).containsKey("pull_request");
            assertThat(pullRequest == null || map(pullRequest).isEmpty()).isTrue();
            List<String> conditions = new ArrayList<>();
            Matcher condition = Pattern.compile("(?m)^\\s*if:.*$")
                    .matcher(text);
            while (condition.find()) {
                conditions.add(condition.group());
            }
            assertThat(conditions).isNotEmpty()
                    .noneMatch(line -> line.contains("actor") || line.contains("dependabot") || line.contains(
                            "head_ref") || line.contains("pull_request"));
        }
    }
}
