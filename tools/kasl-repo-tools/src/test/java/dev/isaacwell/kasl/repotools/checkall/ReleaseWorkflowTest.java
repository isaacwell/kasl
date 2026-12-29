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
import java.util.Set;
import java.util.TreeSet;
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
 * 릴리스 워크플로({@code .github/workflows/release.yml})의 배포 규칙을 본다. 단계의 셸은 {@link ReleaseWorkflowShellTest}가 돌려 본다.
 *
 * <ul>
 * <li>권한과 비밀 값은 필요한 자리에만 있다.</li>
 * <li>되돌릴 수 없는 일은 정한 차례로 한다. npm이 공개되기 전에는 GitHub 릴리스를 만들지 않는다.</li>
 * <li>작업 사이의 파일은 만든 작업이 낸 id와 sha256으로만 받는다.</li>
 * </ul>
 */
class ReleaseWorkflowTest {

    private static final String FILE = ".github/workflows/release.yml";

    static final String STAGE_STEP = "npm 단계 배포 (첫 버전)";

    static final String TRUSTED_STEP = "npm 신뢰된 배포 (첫 버전 뒤)";

    static final String CENTRAL_STEP = "Maven Central";

    static final String PREFLIGHT_STEP = "npm 신뢰된 배포 설정 미리 확인 (첫 버전 뒤)";

    private static final String RENEW = "npm의 신뢰된 배포 설정이 저장소·파일 이름·환경 이름에 묶여 있습니다. 바꾸면 두 패키지의 설정도 다시 만드세요";

    private static final Pattern SECRET = Pattern.compile("secrets\\.([A-Z_]+)");

    static Path root() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    private static String read(String relative) throws IOException {
        return Files.readString(root().resolve(relative), StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    static Map<Object, Object> map(@Nullable Object value) {
        assertThat(value).isInstanceOf(Map.class);
        return (Map<Object, Object>) Objects.requireNonNull(value);
    }

    private static Map<Object, Object> workflow(String file) throws IOException {
        return map(new Yaml(new SafeConstructor(new LoaderOptions())).load(read(file)));
    }

    static Map<Object, Object> jobs(String file) throws IOException {
        return map(workflow(file).get("jobs"));
    }

    private static Map<Object, Object> job(String name) throws IOException {
        return map(jobs(FILE).get(name));
    }

    static List<Map<Object, Object>> steps(Map<Object, Object> job) {
        List<Map<Object, Object>> steps = new ArrayList<>();
        if (job.get("steps") instanceof List<?> listed) {
            for (Object step : listed) {
                steps.add(map(step));
            }
        }
        return steps;
    }

    static int indexOf(List<Map<Object, Object>> steps, String name) {
        for (int index = 0; index < steps.size(); index++) {
            if (name.equals(steps.get(index)
                    .get("name"))) {
                return index;
            }
        }
        throw new AssertionError("단계가 없습니다: " + name);
    }

    static Map<Object, Object> step(String job, String name) throws IOException {
        List<Map<Object, Object>> steps = steps(job(job));
        return steps.get(indexOf(steps, name));
    }

    private static List<?> needs(String job) throws IOException {
        Object needs = job(job).get("needs");
        return needs instanceof List<?> listed ? listed : List.of(String.valueOf(needs));
    }

    @Nested
    @DisplayName("권한과 비밀 값 테스트")
    class PermissionsTest {

        @Test
        @DisplayName("모든 워크플로는 최상위 권한을 비우고 작업마다 권한을 적는다. id-token은 그 가운데 release.yml의 publish 작업에만 있고, contents 쓰기는 GitHub 릴리스를 만드는 작업에만 있다")
        void permissions_onlyWhereNeeded() throws IOException, InterruptedException {
            // When
            List<String> idToken = new ArrayList<>();
            for (String file : TrackedFiles.list(root(), ".github/workflows/*.yml", ".github/workflows/*.yaml")) {
                // 최상위에 적은 권한은 권한을 적지 않은 모든 작업이 받는다
                assertThat(workflow(file).get("permissions")).as(file)
                        .isEqualTo(Map.of());
                jobs(file).forEach((name, job) -> {
                    if (map(map(job).get("permissions")).containsKey("id-token")) {
                        idToken.add(file + " " + name);
                    }
                });
            }
            List<Object> contentsWrite = new ArrayList<>();
            jobs(FILE).forEach((name, job) -> {
                if ("write".equals(map(map(job).get("permissions")).get("contents"))) {
                    contentsWrite.add(name);
                }
            });

            // Then
            assertThat(idToken).containsExactly(FILE + " publish");
            assertThat(contentsWrite).containsExactly("github-release");
        }

        @Test
        @DisplayName("npm 토큰은 단계 배포 단계의 환경 변수 하나로만 들어가고, 다른 단계에는 남아 있는지만 넘긴다")
        void npmToken_onlyInStageStep() throws IOException {
            // When
            List<String> uses = new ArrayList<>();
            jobs(FILE).forEach((jobName, job) -> {
                assertThat(String.valueOf(map(job).get("env"))).doesNotContain("secrets.");
                for (Map<Object, Object> step : steps(map(job))) {
                    if (step.toString()
                            .contains("secrets.NPM_STAGE_TOKEN")) {
                        uses.add(jobName + " / " + step.get("name") + " / " + step.get("env"));
                    }
                }
            });

            // Then
            assertThat(uses).containsExactly(
                    "publish / " + STAGE_STEP + " / {NODE_AUTH_TOKEN=${{ secrets.NPM_STAGE_TOKEN }}}",
                    "publish / 남은 토큰 알림 / {TOKEN_LEFT=${{ secrets.NPM_STAGE_TOKEN != '' }}}");
        }

        @Test
        @DisplayName("배포할 패키지를 만들거나 확인하는 워크플로에는 캐시가 없다(다른 실행이 남긴 파일이 패키지에 닿지 않는다)")
        void cache_neverInRelease() throws IOException {
            for (String file : List.of(FILE, ".github/workflows/release-rehearsal.yml")) {
                jobs(file).forEach((name, job) -> assertThat(job.toString()).as(file + " " + name)
                        .doesNotContain("actions/cache", "gradle/actions", "setup-gradle", ".gradle/caches"));
            }
        }

        @Test
        @DisplayName("전체 검사(gate)는 캐시를 읽으므로 결과만 넘긴다: ci.yml은 출력이 없고, 릴리스는 자기 build·publish 작업의 아티팩트만 id로 받는다")
        void gate_passesNoFiles() throws IOException {
            // When
            Map<Object, Object> ci = workflow(".github/workflows/ci.yml");
            Map<Object, Object> triggers = map(ci.containsKey("on") ? ci.get("on") : ci.get(true));

            // Then
            assertThat(triggers.get("workflow_call")).isNull();
            assertThat(jobs(FILE).toString()).doesNotContain("needs.gate.outputs");
            jobs(FILE).forEach((name, job) -> steps(map(job)).stream()
                    .filter(step -> String.valueOf(step.get("uses"))
                            .startsWith("actions/download-artifact@"))
                    .forEach(step -> assertThat(map(step.get("with"))).as(String.valueOf(name))
                            .containsKey("artifact-ids")));
        }

        @Test
        @DisplayName("비밀 값은 release 환경의 publish 작업에서만 쓰고 정한 다섯뿐이며, 그 작업은 저장소의 코드를 받거나 Gradle을 돌리지 않는다")
        void secrets_onlyInPublishJob() throws IOException {
            // When
            Set<String> names = new TreeSet<>();
            List<Object> jobsWithSecrets = new ArrayList<>();
            jobs(FILE).forEach((name, job) -> {
                Matcher secret = SECRET.matcher(job.toString());
                while (secret.find()) {
                    names.add(secret.group(1));
                    if (!jobsWithSecrets.contains(name)) {
                        jobsWithSecrets.add(name);
                    }
                }
            });

            // Then
            assertThat(names).containsExactly("CENTRAL_TOKEN_PASSWORD", "CENTRAL_TOKEN_USERNAME", "KASL_SIGNING_KEY",
                    "KASL_SIGNING_PASSWORD", "NPM_STAGE_TOKEN");
            assertThat(jobsWithSecrets).containsExactly("publish");
            assertThat(job("publish").toString()).doesNotContain("actions/checkout", "gradlew", "./kasl-repo",
                    "npm ci", "npm install");
        }
    }

    @Nested
    @DisplayName("배포 차례 테스트")
    class OrderTest {

        @Test
        @DisplayName("법령 확인 조건은 태그와 버전을 맞춘 뒤, 패키지를 만들기 전에 네트워크 없이 본다")
        void lawGate_beforePackages() throws IOException {
            // Given
            List<Map<Object, Object>> steps = steps(job("build"));

            // When
            int gate = indexOf(steps, "법령 확인 조건");

            // Then
            assertThat(gate).isBetween(indexOf(steps, "태그와 버전") + 1, indexOf(steps, "패키지와 첨부 파일") - 1);
            assertThat(steps.get(gate)
                    .get("run")).isEqualTo("./kasl-repo check laws --offline --release \"$VERSION\"");
        }

        @Test
        @DisplayName("방식은 레지스트리를 본 npm-plan의 결과로만 정하고, 단계 배포는 Maven Central 앞, 신뢰된 배포는 뒤다")
        void publish_modeAndOrder() throws IOException {
            // Given
            List<Map<Object, Object>> steps = steps(job("publish"));

            // When
            int stage = indexOf(steps, STAGE_STEP);
            int central = indexOf(steps, CENTRAL_STEP);
            int trusted = indexOf(steps, TRUSTED_STEP);

            // Then
            assertThat(needs("publish").toString()).contains("verify-attachments", "npm-plan");
            assertThat(stage).isLessThan(central);
            assertThat(trusted).isGreaterThan(central);
            assertThat(indexOf(steps, PREFLIGHT_STEP)).isLessThan(indexOf(steps, "Maven 파일에 서명"))
                    .isLessThan(central);
            assertThat(steps.get(indexOf(steps, PREFLIGHT_STEP))
                    .get("if")).isEqualTo("needs.npm-plan.outputs.mode == 'trusted'");
            assertThat(steps.get(stage)
                    .get("if")).isEqualTo("needs.npm-plan.outputs.mode == 'stage'");
            assertThat(steps.get(trusted)
                    .get("if")).isEqualTo("needs.npm-plan.outputs.mode == 'trusted'");
            assertThat(steps(job("npm-plan")).toString()).contains("./kasl-repo release npm-plan");
        }

        @Test
        @DisplayName("GitHub 릴리스는 npm 공개를 기다린 작업 뒤에만 만들고, 레지스트리 확인은 그 뒤다")
        void githubRelease_afterNpmPublic() throws IOException {
            // When / Then
            assertThat(needs("npm-public").toString()).contains("publish");
            assertThat(needs("github-release").toString()).contains("npm-public");
            assertThat(needs("verify-registry").toString()).contains("github-release");
            List<Object> creating = new ArrayList<>();
            jobs(FILE).forEach((name, job) -> {
                assertThat(map(job)).as(String.valueOf(name))
                        .doesNotContainKeys("if", "continue-on-error");
                if (job.toString()
                        .contains("gh release create")) {
                    creating.add(name);
                }
            });
            assertThat(creating).containsExactly("github-release");
        }

        @Test
        @DisplayName("새 사이트를 확인하는 두 작업은 사이트의 README처럼 잠금 파일을 만든 뒤에 빌드한다(생성기는 잠금 파일을 만들지 않아 프론트 설치가 멈춘다)")
        void newSite_locksBeforeBuild() throws IOException {
            for (String name : List.of("verify-attachments", "verify-registry")) {
                // Given
                List<Map<Object, Object>> steps = steps(job(name));

                // When
                int locks = indexOf(steps, "만든 사이트의 잠금 파일");
                int build = indexOf(steps, "만든 사이트의 빌드");

                // Then
                assertThat(locks).as(name)
                        .isLessThan(build);
                assertThat(steps.get(locks)).as(name)
                        .containsEntry("run", "./kasl update dependency-locks")
                        .containsEntry("working-directory", "site");
            }
        }

        @Test
        @DisplayName("작업 사이의 파일은 이름이 아니라 만든 작업이 낸 아티팩트 id로 받고, 바로 뒤에 그 작업이 낸 sha256으로 체크섬 목록을 확인한다")
        void artifacts_byIdAndChecksum() throws IOException {
            // Given
            Map<String, String> producers = Map.of("verify-attachments", "build", "publish", "build", "npm-public",
                    "publish", "github-release", "publish");

            // When
            List<Object> downloading = new ArrayList<>();
            jobs(FILE).forEach((name, job) -> {
                List<Map<Object, Object>> steps = steps(map(job));
                for (int index = 0; index < steps.size(); index++) {
                    if (!String.valueOf(steps.get(index)
                            .get("uses"))
                            .startsWith("actions/download-artifact@")) {
                        continue;
                    }
                    downloading.add(name);
                    String outputs = "needs." + producers.get(name) + ".outputs.";
                    assertThat(map(steps.get(index)
                            .get("with"))).as(String.valueOf(name))
                            .isEqualTo(Map.of("artifact-ids", "${{ " + outputs + "artifact-id }}", "path", "release"));
                    Map<Object, Object> check = steps.stream()
                            .filter(step -> "체크섬".equals(step.get("name")))
                            .findFirst()
                            .orElseThrow();
                    assertThat(steps.indexOf(check)).as(String.valueOf(name))
                            .isBetween(index + 1, index + 3);
                    assertThat(check.get("env")).as(String.valueOf(name))
                            .isEqualTo(Map.of("CHECKSUMS_SHA256", "${{ " + outputs + "checksums-sha256 }}"));
                }
            });

            // Then
            assertThat(downloading).containsExactlyInAnyOrderElementsOf(producers.keySet());
            for (String producer : List.of("build", "publish")) {
                assertThat(map(job(producer).get("outputs"))).containsEntry("artifact-id",
                        "${{ steps.artifact.outputs.artifact-id }}")
                        .containsEntry("checksums-sha256", "${{ steps.checksums.outputs.sha256 }}");
            }
        }

        @Test
        @DisplayName("작업 사이의 파일은 환경 승인을 기다리는 동안(30일) 사라지지 않게 실행 하나의 상한(35일)만큼 둔다")
        void artifacts_outliveApproval() throws IOException {
            // When
            List<Object> days = new ArrayList<>();
            jobs(FILE).forEach((name, job) -> {
                for (Map<Object, Object> step : steps(map(job))) {
                    if (String.valueOf(step.get("uses"))
                            .startsWith("actions/upload-artifact@")) {
                        days.add(map(step.get("with")).get("retention-days"));
                    }
                }
            });

            // Then
            assertThat(days).containsExactly(35, 35);
        }

        @Test
        @DisplayName("npm의 신뢰된 배포 설정과 묶인 값(환경, 러너, 패키지의 저장소 주소)이 그대로다")
        void trustedPublisher_boundValues() throws IOException {
            // Given
            Map<Object, Object> publish = job("publish");
            List<String> packages = List.of("frontend/packages/kasl-config/package.json",
                    "frontend/packages/kasl/package.json");

            // When / Then
            assertThat(publish.get("environment")).as(RENEW)
                    .isEqualTo("release");
            assertThat(publish.get("runs-on")).as("신뢰된 배포는 GitHub 호스팅 러너에서만 됩니다")
                    .isEqualTo("ubuntu-24.04");
            for (String file : packages) {
                assertThat(read(file)).as(RENEW)
                        .contains("\"url\": \"git+https://github.com/isaacwell/kasl.git\"")
                        .doesNotContain("\"private\": true");
            }
        }

        @Test
        @DisplayName("Node는 npm stage가 든 npm(11.15 이상)을 담은 24.24.0 이상이다")
        void node_hasNpmStage() throws IOException {
            // When
            String[] node = read("frontend/.nvmrc").strip()
                    .split("\\.", -1);

            // Then
            assertThat(Integer.parseInt(node[0]) * 1000 + Integer.parseInt(node[1])).isGreaterThanOrEqualTo(24_024);
        }
    }
}
