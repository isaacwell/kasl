package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * 릴리스 예행 워크플로({@code .github/workflows/release-rehearsal.yml})를 본다.
 *
 * <ul>
 * <li>두 작업은 {@code release.yml}의 같은 이름 작업에서 여기 적은 차이만 뺀 것과 같다. 한쪽만 고치면 실패한다: 예행이 통과해도 릴리스가 실패하는 일을 막는다.</li>
 * <li>배포할 권한과 비밀 값이 없고, 배포하는 작업으로 이어지지 않는다.</li>
 * </ul>
 */
class ReleaseRehearsalWorkflowTest {

    private static final String RELEASE = "release.yml";

    private static final String REHEARSAL = "release-rehearsal.yml";

    private static final String BOTH = "release.yml과 release-rehearsal.yml의 단계를 같이 고치세요. 일부러 다르게 할 것이면 이 테스트에 적습니다";

    private static String read(String file) throws IOException {
        return Files.readString(Path.of("../../.github/workflows")
                .resolve(file), StandardCharsets.UTF_8);
    }

    private static Map<Object, Object> workflow(String file) throws IOException {
        return ReleaseWorkflowTest.map(new Yaml(new SafeConstructor(new LoaderOptions())).load(read(file)));
    }

    private static Map<Object, Object> jobs(String file) throws IOException {
        return ReleaseWorkflowTest.map(workflow(file).get("jobs"));
    }

    private static Map<Object, Object> job(String file, String name) throws IOException {
        return ReleaseWorkflowTest.map(jobs(file).get(name));
    }

    /** 맨 위의 on(YAML 1.1에서 on은 참으로 읽힌다). */
    private static Map<Object, Object> triggers(String file) throws IOException {
        Map<Object, Object> workflow = workflow(file);
        return ReleaseWorkflowTest.map(workflow.containsKey("on") ? workflow.get("on") : workflow.get(true));
    }

    /** release.yml의 build에서 태그가 있어야 하는 것과 아티팩트의 이름·보관 기간만 바꾼 것. 예행의 build는 이것과 같아야 한다. */
    private static Map<Object, Object> expectedBuild() throws IOException {
        Map<Object, Object> build = new LinkedHashMap<>(job(RELEASE, "build"));
        assertThat(build.remove("needs")).isEqualTo("gate");
        List<Object> steps = new ArrayList<>();
        for (Map<Object, Object> listed : ReleaseWorkflowTest.steps(build)) {
            Map<Object, Object> step = new LinkedHashMap<>(listed);
            String uses = String.valueOf(step.get("uses"));
            String name = String.valueOf(step.get("name"));
            if (name.equals("태그 커밋이 main에 있는지")) {
                continue;
            }
            if (uses.startsWith("actions/checkout@")) {
                // main의 이력은 위의 확인만 쓴다
                Map<Object, Object> with = new LinkedHashMap<>(ReleaseWorkflowTest.map(step.get("with")));
                assertThat(with.remove("fetch-depth")).isEqualTo(0);
                step.put("with", with);
            } else if (name.equals("태그와 버전")) {
                String run = String.valueOf(step.get("run"));
                String withoutTag = run.replaceFirst("(?s)if \\[ \"v\\$version\" != \"\\$TAG\" ]; then\n.*?\nfi\n", "");
                assertThat(withoutTag).isNotEqualTo(run);
                step.put("name", "버전");
                step.put("run", withoutTag);
                assertThat(step.remove("env")).isEqualTo(Map.of("TAG", "${{ github.ref_name }}"));
            } else if (name.equals("법령 확인 조건")) {
                step.put("if", "github.event_name == 'workflow_dispatch' && github.ref == 'refs/heads/main'");
            } else if (uses.startsWith("actions/upload-artifact@")) {
                Map<Object, Object> with = new LinkedHashMap<>(ReleaseWorkflowTest.map(step.get("with")));
                with.put("name", "release-rehearsal");
                with.put("retention-days", 7);
                step.put("with", with);
            }
            steps.add(step);
        }
        build.put("steps", steps);
        return build;
    }

    @Nested
    @DisplayName("release.yml과 같은 단계 테스트")
    class SameStepsTest {

        @Test
        @DisplayName("패키지 만들기는 태그가 있어야 하는 확인, 법령 확인 조건을 보는 때, 아티팩트의 이름·보관 기간 말고는 release.yml과 같다")
        void build_sameAsRelease() throws IOException {
            // When
            Map<Object, Object> build = job(REHEARSAL, "build");

            // Then
            assertThat(build).as(BOTH)
                    .isEqualTo(expectedBuild());
        }

        @Test
        @DisplayName("첨부 파일로 새 사이트 확인은 release.yml과 모두 같다")
        void verifyAttachments_sameAsRelease() throws IOException {
            // When
            Map<Object, Object> verify = job(REHEARSAL, "verify-attachments");

            // Then
            assertThat(verify).as(BOTH)
                    .isEqualTo(job(RELEASE, "verify-attachments"));
        }
    }

    @Nested
    @DisplayName("배포하지 않는지 테스트")
    class NoPublishTest {

        @Test
        @DisplayName("작업은 둘뿐이고 읽기 권한만 가지며, 환경·비밀 값·다른 워크플로를 쓰지 않는다")
        void rehearsal_cannotPublish() throws IOException {
            // When
            Map<Object, Object> jobs = jobs(REHEARSAL);

            // Then
            assertThat(jobs).containsOnlyKeys("build", "verify-attachments");
            assertThat(workflow(REHEARSAL).get("permissions")).isEqualTo(Map.of());
            assertThat(job(REHEARSAL, "build").get("permissions")).isEqualTo(Map.of("contents", "read"));
            assertThat(job(REHEARSAL, "verify-attachments").get("permissions")).isEqualTo(Map.of());
            jobs.forEach((name, job) -> assertThat(ReleaseWorkflowTest.map(job)).as(String.valueOf(name))
                    .doesNotContainKeys("environment", "uses", "secrets"));
            assertThat(jobs.toString()).doesNotContain("secrets.", "secrets[", "github.token");
        }

        @Test
        @DisplayName("예행은 예약과 손으로만 돌고, release.yml은 태그 push에만 돌아 예행이 끝나도 시작하지 않는다")
        void triggers_areSeparate() throws IOException {
            // When / Then
            assertThat(triggers(REHEARSAL)).containsOnlyKeys("schedule", "workflow_dispatch");
            assertThat(triggers(RELEASE)).containsOnlyKeys("push");
            assertThat(ReleaseWorkflowTest.map(triggers(RELEASE).get("push"))).containsOnlyKeys("tags");
        }
    }
}
