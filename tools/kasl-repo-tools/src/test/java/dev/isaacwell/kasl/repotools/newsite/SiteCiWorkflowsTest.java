package dev.isaacwell.kasl.repotools.newsite;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * 사이트 템플릿의 두 CI 워크플로(GitHub Actions, Forgejo Actions)가 어긋나지 않는지. 두 파일은 러너 준비만 다르고 작업 구성(작업 이름, 작업마다 부르는
 * {@code ./kasl check all --only …}, 차례, image 작업의 조건, 시간 상한, 읽기 전용 권한)은 같아야 한다. GitHub 쪽의 고정 버전(Node, uv, Action SHA)은
 * 저장소의 것과 같아야 한다.
 */
class SiteCiWorkflowsTest {

    private static final Path ROOT = Path.of("../..")
            .toAbsolutePath()
            .normalize();

    private static final Path TEMPLATE = ROOT.resolve("tools/kasl-new-site/src/main/site-template");

    private static final Pattern CHECK_ALL = Pattern.compile("\\./kasl check all --only [a-z,]+");

    private static final Pattern USES = Pattern.compile("uses: (actions/[a-z-]+)@([0-9a-f]{40}) # (v[0-9.]+)");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> yaml(Path path) throws IOException {
        return (Map<String, Object>) new Yaml(new SafeConstructor(new LoaderOptions())).load(read(path));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> jobs(Map<String, Object> workflow) {
        return (Map<String, Map<String, Object>>) Objects.requireNonNull(workflow.get("jobs"), "jobs");
    }

    /** 작업마다 run 줄에서 찾은 {@code ./kasl check all --only …}. */
    @SuppressWarnings("unchecked")
    private static Map<String, List<String>> checkAllLines(Map<String, Object> workflow) {
        Map<String, List<String>> lines = new LinkedHashMap<>();
        jobs(workflow).forEach((id, job) -> {
            List<String> found = new ArrayList<>();
            for (Map<String, Object> step : (List<Map<String, Object>>) Objects.requireNonNull(job.get("steps"), id)) {
                Object run = step.get("run");
                if (run != null) {
                    Matcher matcher = CHECK_ALL.matcher(run.toString());
                    while (matcher.find()) {
                        found.add(matcher.group());
                    }
                }
            }
            lines.put(id, found);
        });
        return lines;
    }

    private static Map<String, Object> github() throws IOException {
        return yaml(TEMPLATE.resolve(".github/workflows/ci.yml"));
    }

    private static Map<String, Object> forgejo() throws IOException {
        return yaml(TEMPLATE.resolve(".forgejo/workflows/ci.yml"));
    }

    /** 작업 하나의 값(없으면 null). */
    private static Map<String, Object> pick(Map<String, Object> workflow, String key) {
        Map<String, Object> picked = new LinkedHashMap<>();
        jobs(workflow).forEach((id, job) -> picked.put(id, job.get(key)));
        return picked;
    }

    @Nested
    @DisplayName("두 워크플로의 작업 구성 테스트")
    class JobsTest {

        @Test
        @DisplayName("작업 이름, 작업마다 부르는 ./kasl check all --only, needs, image의 if, 시간 상한이 같다")
        void jobs_sameShape() throws IOException {
            // When
            Map<String, Object> github = github();
            Map<String, Object> forgejo = forgejo();

            // Then
            assertThat(jobs(github).keySet()).containsExactlyElementsOf(jobs(forgejo).keySet());
            assertThat(checkAllLines(github)).isEqualTo(checkAllLines(forgejo))
                    .containsEntry("build", List.of("./kasl check all --only build"))
                    .containsEntry("scan", List.of("./kasl check all --only leaks,code"))
                    .containsEntry("image", List.of("./kasl check all --only image"));
            assertThat(pick(github, "needs")).isEqualTo(pick(forgejo, "needs"));
            assertThat(pick(github, "if")).isEqualTo(pick(forgejo, "if"))
                    .containsEntry("image", "github.ref == 'refs/heads/main'");
            assertThat(pick(github, "timeout-minutes")).isEqualTo(pick(forgejo, "timeout-minutes"));
        }

        @Test
        @DisplayName("권한은 읽기 전용이다: GitHub은 최상위 빈 권한과 작업마다 contents: read, Forgejo는 최상위 contents: read")
        void permissions_readOnly() throws IOException {
            // When
            Map<String, Object> github = github();
            Map<String, Object> forgejo = forgejo();

            // Then
            assertThat(github.get("permissions")).isEqualTo(Map.of());
            assertThat(pick(github, "permissions").values()).allSatisfy(permissions -> assertThat(permissions)
                    .isEqualTo(Map.of("contents", "read")));
            assertThat(forgejo.get("permissions")).isEqualTo(Map.of("contents", "read"));
            assertThat(pick(forgejo, "permissions").values()).allSatisfy(permissions -> assertThat(permissions)
                    .isNull());
        }

        @Test
        @DisplayName("두 워크플로 모두 push와 pull request에서 돈다. GitHub은 push를 main으로 한정하고 손으로도 실행할 수 있다")
        @SuppressWarnings("unchecked")
        void on_mainPushAndPullRequest() throws IOException {
            // SnakeYAML(YAML 1.1)은 키 on을 참(true)으로 읽는다
            Map<Object, Object> github = (Map<Object, Object>) (Map<?, ?>) github();
            Map<Object, Object> forgejo = (Map<Object, Object>) (Map<?, ?>) forgejo();
            Map<String, Object> githubOn = (Map<String, Object>) Objects.requireNonNull(github.get(true), "on");
            Map<String, Object> forgejoOn = (Map<String, Object>) Objects.requireNonNull(forgejo.get(true), "on");

            // Then
            assertThat(githubOn).containsOnlyKeys("push", "pull_request", "workflow_dispatch");
            assertThat(githubOn.get("push")).isEqualTo(Map.of("branches", List.of("main")));
            assertThat(forgejoOn).containsKeys("push", "pull_request");
            assertThat(forgejoOn.get("push")).isNull();
        }

        @Test
        @DisplayName("GitHub 워크플로는 비밀 값과 캐시를 쓰지 않고, GitHub이 만든 Action만 쓰며, 소켓은 build·image 작업에만 넘긴다")
        void github_noSecretsNoCacheOnlyGithubActions() throws IOException {
            // When
            String text = read(TEMPLATE.resolve(".github/workflows/ci.yml"));
            Map<String, Object> github = github();

            // Then
            assertThat(text)
                    .doesNotContain("secrets.", "actions/cache", "cache: npm", "cache: gradle", "enable-cache: true")
                    .contains("package-manager-cache: false");
            assertThat(text.lines()
                    .filter(line -> line.strip()
                            .startsWith("- uses: ")
                            || line.strip()
                                    .startsWith("uses: "))
                    .toList()).allSatisfy(
                            line -> assertThat(USES.matcher(line.strip()
                                    .replaceFirst("^- ", ""))
                                    .matches()).as(line)
                                    .isTrue());
            assertThat(text).contains("persist-credentials: false");
            Map<String, List<String>> sockets = new LinkedHashMap<>();
            jobs(github).forEach((id, job) -> sockets.put(id, job.toString()
                    .contains("podman.socket") ? List.of("socket") : List.of()));
            assertThat(sockets).containsEntry("build", List.of("socket"))
                    .containsEntry("image", List.of("socket"))
                    .containsEntry("scan", List.of());
        }
    }

    @Nested
    @DisplayName("GitHub 워크플로의 고정 버전 테스트")
    class PinsTest {

        @Test
        @DisplayName("Node 버전은 정확한 버전이고 저장소의 frontend/.nvmrc와 같으며 템플릿 package.json의 engines 범위 안이다")
        void nodeVersion_sameAsNvmrcAndInEngines() throws IOException {
            // Given
            String nvmrc = read(ROOT.resolve("frontend/.nvmrc")).strip();
            String engines = read(TEMPLATE.resolve("frontend/package.json.tmpl"));
            Matcher range = Pattern.compile("\"node\": \">=(\\d+)\\.(\\d+)\\.(\\d+) <(\\d+)\"")
                    .matcher(engines);

            // When
            String text = read(TEMPLATE.resolve(".github/workflows/ci.yml"));
            Matcher pinned = Pattern.compile("node-version: \"([0-9.]+)\"")
                    .matcher(text);
            List<String> versions = new ArrayList<>();
            while (pinned.find()) {
                versions.add(pinned.group(1));
            }

            // Then
            assertThat(versions).isNotEmpty()
                    .allSatisfy(version -> assertThat(version).isEqualTo(nvmrc)
                            .matches("\\d+\\.\\d+\\.\\d+"));
            assertThat(range.find()).as("package.json.tmpl의 engines.node")
                    .isTrue();
            int[] min = {Integer.parseInt(range.group(1)), Integer.parseInt(range.group(2)),
                    Integer.parseInt(range.group(3))};
            int maxMajor = Integer.parseInt(range.group(4));
            Matcher parts = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)")
                    .matcher(nvmrc);
            assertThat(parts.matches()).as("frontend/.nvmrc")
                    .isTrue();
            int[] node = {Integer.parseInt(parts.group(1)), Integer.parseInt(parts.group(2)),
                    Integer.parseInt(parts.group(3))};
            assertThat(node[0]).isLessThan(maxMajor);
            assertThat(Arrays.compare(node, min)).isGreaterThanOrEqualTo(0);
        }

        @Test
        @DisplayName("uv는 저장소 CI와 같은 버전·sha256(검사 도구 목록의 고정값)을 공식 릴리스에서 받아 대조한다(제3자 Action을 쓰지 않는다)")
        void uv_sameVersionAsRepoAndVerified() throws IOException {
            // Given
            String pins = read(ROOT.resolve("tools/kasl-devtools/src/main/resources/kasl/check-images.env"));
            Matcher repoUv = Pattern
                    .compile("(?m)^BIN_UV_LINUX_AMD64=https://github\\.com/astral-sh/uv/releases/download/"
                            + "([0-9.]+)/uv-x86_64-unknown-linux-gnu\\.tar\\.gz@sha256:([0-9a-f]{64})$")
                    .matcher(pins);

            // When
            String text = read(TEMPLATE.resolve(".github/workflows/ci.yml"));
            Matcher siteUv = Pattern.compile("UV_VERSION: \"([0-9.]+)\"")
                    .matcher(text);
            Matcher siteSha = Pattern.compile("UV_SHA256: ([0-9a-f]{64})")
                    .matcher(text);

            // Then
            assertThat(repoUv.find()).as("검사 도구 목록의 uv 고정값")
                    .isTrue();
            assertThat(siteUv.find()).isTrue();
            assertThat(siteUv.group(1)).isEqualTo(repoUv.group(1));
            assertThat(siteSha.find()).isTrue();
            assertThat(siteSha.group(1)).isEqualTo(repoUv.group(2));
            assertThat(text).doesNotContain("uses: astral-sh/")
                    .containsPattern("UV_SHA256: [0-9a-f]{64}")
                    .contains("https://github.com/astral-sh/uv/releases/download/${UV_VERSION}/"
                            + "uv-x86_64-unknown-linux-gnu.tar.gz", "sha256sum --check --strict -");
        }

        @Test
        @DisplayName("Action은 저장소 CI가 쓰는 것과 같은 커밋 SHA다")
        void actions_sameShaAsRepo() throws IOException {
            // Given
            Map<String, String> repo = new LinkedHashMap<>();
            Matcher repoUses = USES.matcher(read(ROOT.resolve(".github/workflows/ci.yml")));
            while (repoUses.find()) {
                repo.put(repoUses.group(1), repoUses.group(2));
            }

            // When
            Matcher siteUses = USES.matcher(read(TEMPLATE.resolve(".github/workflows/ci.yml")));
            TreeSet<String> used = new TreeSet<>();
            while (siteUses.find()) {
                used.add(siteUses.group(1));
                assertThat(repo).as(siteUses.group(1))
                        .containsEntry(siteUses.group(1), siteUses.group(2));
            }

            // Then
            assertThat(used).containsExactly("actions/checkout", "actions/setup-java", "actions/setup-node",
                    "actions/upload-artifact");
        }
    }
}
