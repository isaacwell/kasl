package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import dev.isaacwell.kasl.repotools.TrackedFiles;

/**
 * KASL 저장소의 CI({@code .github/workflows/ci.yml})가 전체 검사의 단계를 빠짐없이 한 번씩 돌리는지 본다. 단계마다 작업을 나눠 돌리므로, 단계를 더하고 matrix에 넣지
 * 않으면 그 단계는 CI에서 아무도 돌리지 않는다. matrix의 단계를 풀면 {@link Stages#ALL}과 같아야 모든 작업의 통과가 전체 검사 한 번의 통과와 같다.
 */
class CiWorkflowTest {

    /** Gradle 의존성 캐시를 저장하는 하나뿐인 작업. */
    private static final String SAVE_JOB = "gradle-cache";

    private static final String RESTORE = "actions/cache/restore@";

    private static final String SAVE = "actions/cache/save@";

    private static final String CACHE_PATH = "~/.gradle/caches/modules-2";

    private static final String NOT_EMPTY_CACHE_STAGE = "matrix.stage != 'dependency-locks'";

    private static final String VERIFY_STEP = "받은 캐시의 파일 확인";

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
        @DisplayName("required 작업은 캐시를 저장하는 작업 말고 다른 모든 작업을 기다리고 앞 작업이 실패해도 돈다")
        void required_needsAllOtherJobs() throws IOException {
            // Given
            Map<Object, Object> jobs = jobs();
            Map<Object, Object> required = map(jobs.get("required"));

            // When
            List<String> needs = list(required.get("needs"));

            // Then
            Set<Object> others = new LinkedHashSet<>(jobs.keySet());
            others.remove("required");
            // 검사가 아니다. 저장하지 못해도 다음 실행이 다시 저장한다
            others.remove(SAVE_JOB);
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

    /** 이름이 {@code job}인 작업의 단계 가운데 {@code prefix}의 Action을 쓰는 것. */
    private static List<Map<Object, Object>> using(Map<Object, Object> job, String prefix) {
        return ReleaseWorkflowTest.steps(job)
                .stream()
                .filter(step -> String.valueOf(step.get("uses"))
                        .startsWith(prefix))
                .toList();
    }

    @Nested
    @DisplayName("Gradle 의존성 캐시 테스트")
    class GradleCacheTest {

        @Test
        @DisplayName("모든 워크플로에서 캐시를 저장하는 작업은 main에서만 도는 ci.yml의 하나뿐이고(PR과 태그는 저장하지 않는다), 읽는 작업은 그 작업과 리눅스의 검사뿐이다")
        void cache_savedOnlyOnMain() throws IOException, InterruptedException {
            // Given
            List<String> saving = new ArrayList<>();
            List<String> restoring = new ArrayList<>();

            // When
            for (String file : TrackedFiles.list(ReleaseWorkflowTest.root(), ".github/workflows/*.yml",
                    ".github/workflows/*.yaml")) {
                ReleaseWorkflowTest.jobs(file)
                        .forEach((name, value) -> {
                            Map<Object, Object> job = map(value);
                            for (Map<Object, Object> step : ReleaseWorkflowTest.steps(job)) {
                                String uses = String.valueOf(step.get("uses"));
                                // 저장과 읽기가 한데 있는 actions/cache는 PR에서도 저장한다. setup-*의 cache 입력과 gradle/actions도 같다
                                assertThat(uses).as(file + " " + name)
                                        .doesNotStartWith("actions/cache@")
                                        .doesNotStartWith("gradle/");
                                if (step.get("with") instanceof Map<?, ?> with) {
                                    assertThat(with.containsKey("cache")).as(file + " " + name)
                                            .isFalse();
                                }
                            }
                            if (!using(job, SAVE).isEmpty()) {
                                saving.add(file + " " + name);
                            }
                            if (!using(job, RESTORE).isEmpty()) {
                                restoring.add(file + " " + name);
                            }
                        });
            }

            // Then
            assertThat(saving).containsExactly(".github/workflows/ci.yml " + SAVE_JOB);
            assertThat(restoring).containsExactly(".github/workflows/ci.yml " + SAVE_JOB,
                    ".github/workflows/ci.yml check");
            assertThat(map(jobs().get(SAVE_JOB))).containsEntry("if", "github.ref == 'refs/heads/main'")
                    .containsEntry("continue-on-error", true)
                    .containsEntry("permissions", Map.of("contents", "read"));
        }

        @Test
        @DisplayName("저장하는 작업은 받은 의존성만 담고, 엄격한 검증으로 받기만 하며 테스트를 돌리지 않는다")
        void save_onlyDownloadedModules() throws IOException {
            // Given
            Map<Object, Object> job = map(jobs().get(SAVE_JOB));

            // When
            Map<Object, Object> save = map(using(job, SAVE).getFirst()
                    .get("with"));
            List<String> gradle = ReleaseWorkflowTest.steps(job)
                    .stream()
                    .map(step -> String.valueOf(step.get("run")))
                    .filter(run -> run.contains("gradlew") || run.contains("kasl-repo "))
                    .toList();

            // Then
            assertThat(save).containsEntry("path", CACHE_PATH);
            assertThat(gradle).singleElement()
                    .asString()
                    .contains("--dependency-verification strict", "kaslResolveLockFiles spotlessCheck")
                    .doesNotContain(" test", " build", " check ");
            Matcher script = Pattern.compile("--init-script (\\S+)")
                    .matcher(gradle.getFirst());
            assertThat(script.find()).isTrue();
            assertThat(ReleaseWorkflowTest.root()
                    .resolve(script.group(1))).isRegularFile();
        }

        @Test
        @DisplayName("검사는 저장한 것과 같은 경로와 키로 읽고, 받지 못해도 실패하지 않으며, 빈 캐시로 보는 dependency-locks에는 주지 않는다")
        void restore_sameKeyAndOptional() throws IOException {
            // Given
            Map<Object, Object> check = map(jobs().get("check"));

            // When
            Map<Object, Object> lookup = map(using(map(jobs().get(SAVE_JOB)), RESTORE).getFirst()
                    .get("with"));
            Map<Object, Object> restore = using(check, RESTORE).getFirst();
            Map<Object, Object> with = map(restore.get("with"));

            // Then
            assertThat(with).containsEntry("path", CACHE_PATH)
                    .containsEntry("key", lookup.get("key"));
            assertThat(lookup).containsEntry("path", CACHE_PATH)
                    .containsEntry("lookup-only", true);
            assertThat(String.valueOf(with.get("key"))).startsWith(String.valueOf(with.get("restore-keys")));
            assertThat(restore).containsEntry("continue-on-error", true)
                    .containsEntry("if", NOT_EMPTY_CACHE_STAGE);
        }

        @Test
        @DisplayName("받은 캐시는 Gradle을 처음 부르기 전에 확인한다")
        void verify_beforeGradle() throws IOException {
            // Given
            List<Map<Object, Object>> steps = ReleaseWorkflowTest.steps(map(jobs().get("check")));

            // When
            int verify = ReleaseWorkflowTest.indexOf(steps, VERIFY_STEP);

            // Then
            assertThat(String.valueOf(steps.get(verify - 1)
                    .get("uses"))).startsWith(RESTORE);
            assertThat(steps.get(verify)).containsEntry("if", NOT_EMPTY_CACHE_STAGE)
                    .doesNotContainKey("continue-on-error");
            assertThat(steps.subList(0, verify)
                    .toString()).doesNotContain("kasl-repo ", "gradlew");
        }
    }

    @Nested
    @DisplayName("받은 캐시의 파일 확인 단계 테스트")
    @EnabledOnOs(value = OS.LINUX, disabledReason = "이 단계는 리눅스 러너의 bash로 실행됩니다")
    class VerifyCacheTest {

        private static final String ARTIFACT = "aopalliance/aopalliance/1.0/SHA1/aopalliance-1.0.jar";

        @TempDir
        Path home;

        private Path cached(String path, String text) throws IOException {
            Path file = home.resolve(".gradle/caches/modules-2/files-2.1")
                    .resolve(path);
            Files.createDirectories(file.getParent());
            return Files.writeString(file, text, StandardCharsets.UTF_8);
        }

        /** 저장소의 검증 파일 대신 {@code text}의 sha256을 적은 검증 파일을 두고 단계의 셸을 그대로 돌린다. */
        private String verify(String matched, String text) throws Exception {
            List<Map<Object, Object>> steps = ReleaseWorkflowTest.steps(map(jobs().get("check")));
            String run = String.valueOf(steps.get(ReleaseWorkflowTest.indexOf(steps, VERIFY_STEP))
                    .get("run"));
            Path script = Files.writeString(home.resolve("step.sh"), run, StandardCharsets.UTF_8);
            String sha256 = HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(text.getBytes(StandardCharsets.UTF_8)));
            for (String file : List.of("gradle/verification-metadata.xml",
                    "backend/gradle-plugin/gradle/verification-metadata.xml")) {
                Path metadata = home.resolve("tree")
                        .resolve(file);
                Files.createDirectories(metadata.getParent());
                Files.writeString(metadata, """
                        <component group="aopalliance" name="aopalliance" version="1.0">
                           <artifact name="aopalliance-1.0.jar">
                              <sha256 value="%s" origin="Generated by Gradle"/>
                           </artifact>
                        </component>
                        """.formatted(sha256), StandardCharsets.UTF_8);
            }
            Path log = home.resolve("log");
            ProcessBuilder builder = new ProcessBuilder("bash", "-e", script.toString())
                    .directory(home.resolve("tree")
                            .toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(log.toFile());
            builder.environment()
                    .putAll(Map.of("HOME", home.toString(), "RUNNER_TEMP", home.toString(), "MATCHED", matched));
            Process process = builder.start();
            assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue();
            String out = Files.readString(log, StandardCharsets.UTF_8);
            assertThat(process.exitValue()).as(out)
                    .isZero();
            return out;
        }

        @Test
        @DisplayName("검증 파일의 sha256과 같은 파일은 남기고, 내용이 다르거나 적혀 있지 않은 파일은 지운다")
        void verify_keepsOnlyVerifiedFiles() throws Exception {
            // Given
            Path same = cached(ARTIFACT, "그대로");
            Path changed = cached(ARTIFACT.replace("SHA1", "SHA1-2"), "바뀜");
            Path unknown = cached("evil/evil/1.0/SHA1/evil 1.0.jar", "그대로");

            // When
            String out = verify("gradle-modules-v1-key", "그대로");

            // Then
            assertThat(same).exists();
            assertThat(changed).doesNotExist();
            assertThat(unknown).doesNotExist();
            assertThat(out).contains("파일 3개 가운데", "맞지 않는 2개를 지웠습니다");
        }

        @Test
        @DisplayName("캐시를 받지 못했으면 반쯤 풀린 것까지 모두 지우고 성공으로 끝난다")
        void verify_notRestored_clearsAll() throws Exception {
            // Given
            cached(ARTIFACT, "그대로");

            // When
            verify("", "그대로");

            // Then
            assertThat(home.resolve(".gradle/caches/modules-2")).doesNotExist();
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
