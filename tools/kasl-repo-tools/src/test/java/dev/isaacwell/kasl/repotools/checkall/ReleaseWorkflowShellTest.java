package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * 릴리스 워크플로의 단계에 적힌 셸을 그대로 꺼내 가짜
 * {@code npm}·{@code curl}·{@code gh}·{@code gpg}({@code src/test/resources/release-workflow/})와 함께 돌린다. 진짜 레지스트리와
 * GitHub에는 닿지 않는다. 기다리는 시간은 단계의 환경 변수({@code POLL_SECONDS}, {@code DEADLINE_SECONDS})를 덮어써 줄인다.
 */
@EnabledOnOs(value = OS.LINUX, disabledReason = "릴리스 워크플로의 단계는 리눅스 러너의 bash와 jq로 실행됩니다")
class ReleaseWorkflowShellTest {

    private static final String REGISTRY = "https://registry.npmjs.org/@isaacwell%2f";

    private static final String CONFIG_TGZ = "isaacwell-kasl-config-0.1.0.tgz";

    private static final String KASL_TGZ = "isaacwell-kasl-0.1.0.tgz";

    /** 가짜 로그인 값. 로그에 나오면 안 된다. */
    private static final String ID_TOKEN = "header.id-token-value.signature";

    private static final String EXCHANGED_TOKEN = "npm_exchanged-token-value";

    private record Run(int code, String out) {
    }

    /** 단계 하나를 돌리는 러너. 같은 러너에서 다시 돌리면 앞 시도의 상태가 남아 있다. */
    private static final class Runner {

        private final Path dir;

        private final Path fake;

        private int rules;

        Runner(Path parent) throws IOException {
            dir = Files.createTempDirectory(parent, "runner");
            fake = Files.createDirectory(dir.resolve("fake"));
            Files.createDirectory(dir.resolve("temp"));
            Files.createDirectory(dir.resolve("bin"));
            for (String name : List.of("curl", "npm", "gh", "gpg", "gpgconf")) {
                Path file = dir.resolve("bin")
                        .resolve(name);
                try (InputStream in = Objects.requireNonNull(ReleaseWorkflowShellTest.class.getResourceAsStream(
                        "/release-workflow/" + name))) {
                    Files.copy(in, file);
                }
                assertThat(file.toFile()
                        .setExecutable(true)).isTrue();
            }
            Files.createDirectory(dir.resolve("release"));
            for (String name : List.of(CONFIG_TGZ, KASL_TGZ, "kasl-new-site-0.1.0.jar")) {
                write("release/" + name, "내용 " + name);
            }
            checksums();
        }

        void write(String file, String text) throws IOException {
            Files.writeString(dir.resolve(file), text, StandardCharsets.UTF_8);
        }

        /** 체크섬 목록을 지금 파일로 다시 쓰고 그 목록의 sha256을 돌려준다. */
        String checksums() throws IOException {
            StringBuilder lines = new StringBuilder();
            for (String name : List.of(CONFIG_TGZ, KASL_TGZ, "kasl-new-site-0.1.0.jar")) {
                lines.append(hex("SHA-256", name))
                        .append("  ")
                        .append(name)
                        .append('\n');
            }
            write("release/SHA256SUMS", lines.toString());
            return hex("SHA-256", "SHA256SUMS");
        }

        /** 주소에 {@code match}가 든 요청에 {@code <상태 코드> <본문>}을 차례로 답한다. */
        Runner curl(String match, String... answers) throws IOException {
            Path rule = Files.createDirectories(fake.resolve("curl")
                    .resolve(String.format("%02d", rules++)));
            Files.writeString(rule.resolve("match"), match, StandardCharsets.UTF_8);
            Files.writeString(rule.resolve("answers"), String.join("\n", answers) + "\n", StandardCharsets.UTF_8);
            return this;
        }

        /** {@code npm stage list}가 볼 목록. 부르지 않으면 목록을 읽지 못한다. */
        Runner staged(String... items) throws IOException {
            write("fake/staged.json", "[" + String.join(",", items) + "]");
            return this;
        }

        byte[] digest(String algorithm, String file) throws IOException {
            try {
                return MessageDigest.getInstance(algorithm)
                        .digest(Files.readAllBytes(dir.resolve("release")
                                .resolve(file)));
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        }

        String hex(String algorithm, String file) throws IOException {
            return HexFormat.of()
                    .formatHex(digest(algorithm, file));
        }

        /** 단계가 부른 가짜 명령 가운데 {@code prefix}로 시작하는 것. */
        List<String> calls(String prefix) throws IOException {
            Path calls = fake.resolve("calls");
            return Files.exists(calls)
                    ? Files.readAllLines(calls, StandardCharsets.UTF_8)
                            .stream()
                            .filter(call -> call.startsWith(prefix))
                            .toList()
                    : List.of();
        }

        Run run(String job, String step) throws IOException, InterruptedException {
            return run(job, step, Map.of());
        }

        Run run(String job, String step, Map<String, String> overrides) throws IOException, InterruptedException {
            Map<Object, Object> found = ReleaseWorkflowTest.step(job, step);
            Path script = dir.resolve("step.sh");
            Files.writeString(script, String.valueOf(found.get("run")), StandardCharsets.UTF_8);
            Path log = dir.resolve("log");
            Object working = found.get("working-directory");
            ProcessBuilder builder = new ProcessBuilder("bash", "-e", script.toString())
                    .directory(working == null
                            ? dir.toFile()
                            : dir.resolve(String.valueOf(working))
                                    .toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(log.toFile());
            Map<String, String> env = builder.environment();
            env.put("PATH", dir.resolve("bin") + ":" + env.get("PATH"));
            env.put("FAKE", fake.toString());
            env.put("RUNNER_TEMP", dir.resolve("temp")
                    .toString());
            env.put("GITHUB_REPOSITORY", "isaacwell/kasl");
            env.put("VERSION", "0.1.0");
            env.put("TAG", "v0.1.0");
            env.put("ACTIONS_ID_TOKEN_REQUEST_URL", "https://actions.example/token?api-version=2.0");
            env.put("ACTIONS_ID_TOKEN_REQUEST_TOKEN", "request-token-value");
            if (found.get("env") != null) {
                ReleaseWorkflowTest.map(found.get("env"))
                        .forEach((name, value) -> {
                            String text = String.valueOf(value);
                            if (!text.contains("${{")) {
                                env.put(String.valueOf(name), text);
                            } else if (text.contains("secrets.")) {
                                env.put(String.valueOf(name), "secret-value");
                            }
                        });
            }
            if (env.containsKey("POLL_SECONDS")) {
                env.put("POLL_SECONDS", "0");
            }
            env.putAll(overrides);
            Process process = builder.start();
            assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue();
            return new Run(process.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
        }
    }

    private static void assertCode(Run run, int code) {
        assertThat(run.code()).as(run.out())
                .isEqualTo(code);
    }

    private static String stageCommand(String name) {
        return "npm stage publish --provenance --access public --tag next ./release/isaacwell-" + name + "-0.1.0.tgz";
    }

    private static String publishCommand(String name) {
        return "npm publish --provenance --access public --tag next --loglevel verbose ./release/isaacwell-" + name
                + "-0.1.0.tgz";
    }

    @Nested
    @DisplayName("태그 커밋이 main에 있는지 단계 테스트")
    class AncestorTest {

        private static void git(Path dir, String... args) throws IOException, InterruptedException {
            List<String> command = new ArrayList<>(List.of("git", "-c", "user.name=test", "-c",
                    "user.email=test@example.com"));
            command.addAll(List.of(args));
            ProcessBuilder builder = new ProcessBuilder(command).directory(dir.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD);
            // 이 PC의 git 설정에 기대지 않는다
            builder.environment()
                    .put("GIT_CONFIG_GLOBAL", "/dev/null");
            builder.environment()
                    .put("GIT_CONFIG_NOSYSTEM", "1");
            assertThat(builder.start()
                    .waitFor()).as(String.join(" ", command))
                    .isZero();
        }

        @Test
        @DisplayName("main에 병합된 커밋은 main이 더 나아갔어도 통과하고, main에 없는 커밋은 멈춘다")
        void ancestor_onlyCommitsOnMain(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            git(runner.dir, "init", "--quiet", "--initial-branch=main");
            git(runner.dir, "commit", "--quiet", "--allow-empty", "-m", "릴리스");
            git(runner.dir, "tag", "v0.1.0");
            git(runner.dir, "commit", "--quiet", "--allow-empty", "-m", "그 뒤");
            git(runner.dir, "update-ref", "refs/remotes/origin/main", "HEAD");
            git(runner.dir, "checkout", "--quiet", "v0.1.0");

            // When
            Run merged = runner.run("build", "태그 커밋이 main에 있는지");
            git(runner.dir, "commit", "--quiet", "--allow-empty", "-m", "병합되지 않은 커밋");
            Run unmerged = runner.run("build", "태그 커밋이 main에 있는지");

            // Then
            assertCode(merged, 0);
            assertCode(unmerged, 1);
            assertThat(unmerged.out()).contains("main에 없습니다");
        }
    }

    @Nested
    @DisplayName("체크섬 단계 테스트")
    class ChecksumTest {

        @Test
        @DisplayName("파일과 체크섬 목록을 함께 바꿔치기해도 만든 작업이 낸 sha256과 달라 멈춘다")
        void checksum_replacedWithOwnList_fails(@TempDir Path temp) throws IOException, InterruptedException {
            for (String job : List.of("verify-attachments", "publish", "npm-public", "github-release")) {
                // Given
                Runner runner = new Runner(temp);
                Map<String, String> built = Map.of("CHECKSUMS_SHA256", runner.checksums());

                // When
                Run same = runner.run(job, "체크섬", built);
                Run noOutput = runner.run(job, "체크섬", Map.of("CHECKSUMS_SHA256", ""));
                runner.write("release/" + KASL_TGZ, "바꿔치기한 내용");
                Run fileOnly = runner.run(job, "체크섬", built);
                runner.checksums();
                Run withList = runner.run(job, "체크섬", built);

                // Then
                assertCode(same, 0);
                assertCode(noOutput, 1);
                assertCode(fileOnly, 1);
                assertCode(withList, 1);
            }
        }

        @Test
        @DisplayName("서명한 뒤 다시 쓴 체크섬 목록의 sha256을 작업 출력으로 낸다")
        void checksum_rewritten_outputsDigest(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            runner.write("release/kasl-new-site-0.1.0.jar", "달라진 내용");
            Path output = runner.dir.resolve("output");

            // When
            Run result = runner.run("publish", "체크섬 다시", Map.of("GITHUB_OUTPUT", output.toString()));

            // Then
            assertCode(result, 0);
            assertThat(output).hasContent("sha256=" + runner.hex("SHA-256", "SHA256SUMS"));
            assertCode(runner.run("npm-public", "체크섬", Map.of("CHECKSUMS_SHA256", runner.hex("SHA-256",
                    "SHA256SUMS"))), 0);
        }
    }

    @Nested
    @DisplayName("Maven 파일에 서명 단계 테스트")
    class SignTest {

        private static final String BUNDLE = "release/kasl-maven-repo-0.1.0.zip";

        private static final String JAR = "dev/isaacwell/kasl/kasl-core/0.1.0/kasl-core-0.1.0.jar";

        private static Run sign(Runner runner, String... files) throws IOException, InterruptedException {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(runner.dir.resolve(BUNDLE)))) {
                for (String file : files) {
                    zip.putNextEntry(new ZipEntry(file));
                    zip.write(file.getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
            return runner.run("publish", "Maven 파일에 서명", Map.of("GITHUB_WORKSPACE", runner.dir.toString()));
        }

        private static List<String> names(Runner runner) throws IOException {
            try (ZipFile zip = new ZipFile(runner.dir.resolve(BUNDLE)
                    .toFile())) {
                return zip.stream()
                        .map(ZipEntry::getName)
                        .toList();
            }
        }

        @Test
        @DisplayName("체크섬이 아닌 파일에만 서명을 붙여 묶음을 다시 만들고, 키와 비밀번호 파일을 남기지 않는다")
        void sign_addsOnlySignatures(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);

            // When
            Run result = sign(runner, JAR, JAR + ".md5", JAR + ".sha1");

            // Then
            assertCode(result, 0);
            assertThat(names(runner)).containsExactly(JAR, JAR + ".asc", JAR + ".md5", JAR + ".sha1");
            assertThat(runner.dir.resolve("temp/gnupg")).doesNotExist();
            assertThat(runner.dir.resolve("temp/passphrase")).doesNotExist();
        }

        @Test
        @DisplayName("묶음에 Maven Central이 요구하지 않는 체크섬(.sha256, .sha512)이 있으면 키를 꺼내기 전에 멈춘다")
        void sign_optionalChecksums_fails(@TempDir Path temp) throws IOException, InterruptedException {
            for (String checksum : List.of(".sha256", ".sha512")) {
                // Given
                Runner runner = new Runner(temp);

                // When
                Run result = sign(runner, JAR, JAR + ".md5", JAR + ".sha1", JAR + checksum);

                // Then
                assertCode(result, 1);
                assertThat(result.out()).contains(JAR + checksum, "아무것도 올리지 않았습니다");
                assertThat(runner.calls("gpg")).isEmpty();
            }
        }
    }

    @Nested
    @DisplayName("npm 단계 배포 단계 테스트")
    class StageTest {

        private static Run stage(Runner runner) throws IOException, InterruptedException {
            return runner.run("publish", ReleaseWorkflowTest.STAGE_STEP);
        }

        /** npm API 문서의 단계 배포 항목. */
        private static String item(String name, String version, String tag, String shasum, String status) {
            return """
                    {"id":"1de6f3db-2ed9-4d72-b3dd-8f0e2b474a2f","packageName":"@isaacwell/%s","version":"%s","tag":"%s",\
                    "createdAt":"2026-03-16T09:00:00.000Z","actor":"octocat","actorType":"user","access":"public",\
                    "shasum":"%s","status":"%s"}"""
                    .formatted(name, version, tag, shasum, status);
        }

        @Test
        @DisplayName("두 패키지를 npm stage publish로 올린다(대기 목록을 읽지 못해도, 다른 버전이 기다리고 있어도)")
        void stage_firstRun_stagesBoth(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner listed = new Runner(temp).staged();
            Runner unlisted = new Runner(temp);
            Runner otherVersion = new Runner(temp).staged(item("kasl", "0.0.9", "next", "0", "staged"));

            for (Runner runner : List.of(listed, unlisted, otherVersion)) {
                // When
                Run result = stage(runner);

                // Then
                assertCode(result, 0);
                assertThat(runner.calls("npm")).containsExactly(stageCommand("kasl-config"), stageCommand("kasl"));
            }
        }

        @Test
        @DisplayName("다시 돌리면 이미 공개된 것과 같은 파일로 승인을 기다리는 것은 건너뛰고, 목록의 값을 로그에 남긴다")
        void stage_rerun_skipsDone(@TempDir Path temp) throws IOException, InterruptedException {
            for (String status : List.of("staged", "validating")) {
                // Given
                Runner runner = new Runner(temp).curl("kasl-config/0.1.0", "200 {}");
                String shasum = runner.hex("SHA-1", KASL_TGZ);
                runner.staged(item("kasl", "0.1.0", "next", shasum, status));

                // When
                Run result = stage(runner);

                // Then
                assertCode(result, 0);
                assertThat(runner.calls("npm")).isEmpty();
                assertThat(result.out()).contains("이미 공개되어", "이미 승인을 기다리고", "@isaacwell/kasl@0.1.0 tag=next status="
                        + status + " shasum=" + shasum);
            }
        }

        @Test
        @DisplayName("두 패키지가 모두 공개된 뒤에는 토큰을 지웠어도 건너뛴다")
        void stage_approved_needsNoToken(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp).curl("/0.1.0", "200 {}");

            // When
            Run result = runner.run("publish", ReleaseWorkflowTest.STAGE_STEP, Map.of("NODE_AUTH_TOKEN", ""));

            // Then
            assertCode(result, 0);
            assertThat(runner.calls("npm")).isEmpty();
        }

        @Test
        @DisplayName("승인을 기다리는 것의 파일이나 태그가 이번 것과 다르면 Reject하라고 하고 멈춘다")
        void stage_waitingDiffers_stops(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner otherFile = new Runner(temp);
            otherFile.staged(item("kasl-config", "0.1.0", "next", otherFile.hex("SHA-1", KASL_TGZ), "staged"));
            Runner otherTag = new Runner(temp);
            otherTag.staged(item("kasl-config", "0.1.0", "latest", otherTag.hex("SHA-1", CONFIG_TGZ), "staged"));

            for (Runner runner : List.of(otherFile, otherTag)) {
                // When
                Run result = stage(runner);

                // Then
                assertCode(result, 1);
                assertThat(result.out()).contains("Staged Packages에서 Reject한 뒤 다시 돌리세요");
                assertThat(runner.calls("npm")).isEmpty();
            }
        }

        @Test
        @DisplayName("승인을 기다리는 것의 상태가 모르는 값이면 건너뛰지 않고 멈춘다")
        void stage_unknownStatus_stops(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            runner.staged(item("kasl-config", "0.1.0", "next", runner.hex("SHA-1", CONFIG_TGZ), "blocked"));

            // When
            Run result = stage(runner);

            // Then
            assertCode(result, 1);
            assertThat(result.out()).contains("status=blocked", "상태를 알 수 없습니다");
            assertThat(runner.calls("npm")).isEmpty();
        }

        @Test
        @DisplayName("올릴 것이 있는데 토큰이 없으면 아무것도 올리지 않고 멈춘다")
        void stage_noToken_fails(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp).staged();

            // When
            Run result = runner.run("publish", ReleaseWorkflowTest.STAGE_STEP, Map.of("NODE_AUTH_TOKEN", ""));

            // Then
            assertCode(result, 1);
            assertThat(runner.calls("npm")).isEmpty();
            assertThat(result.out()).contains("NPM_STAGE_TOKEN");
        }

        @Test
        @DisplayName("레지스트리가 단계 배포를 거절하면 두 패키지를 Reject하고 다시 돌리라고 알린다")
        void stage_rejectedByRegistry_explains(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            runner.write("fake/npm-fails", "");

            // When
            Run result = stage(runner);

            // Then
            assertCode(result, 1);
            assertThat(result.out()).contains("두 패키지를 모두 Reject한 뒤");
        }
    }

    @Nested
    @DisplayName("npm 신뢰된 배포 단계 테스트")
    class TrustedTest {

        private static final String EXCHANGE = "/oidc/token/exchange/package/@isaacwell%2f";

        private static final String EXCHANGED = "201 {\"token_type\":\"oidc\",\"token\":\"" + EXCHANGED_TOKEN
                + "\",\"created\":\"2026-07-18T10:30:00.000Z\",\"expires\":\"2026-07-18T11:30:00.000Z\"}";

        private static final String REFUSED = "401 {\"message\":\"OIDC token exchange error - unauthorized\"}";

        private static Runner createRunner(Path temp) throws IOException {
            return new Runner(temp).curl(
                    "https://actions.example/token?api-version=2.0&audience=npm%3Aregistry.npmjs.org",
                    "200 {\"count\":1,\"value\":\"" + ID_TOKEN + "\"}");
        }

        @Test
        @DisplayName("미리 확인은 두 패키지의 토큰 교환을 해 보고, 받은 토큰을 로그에 남기지 않는다")
        void preflight_exchangesBoth_withoutLeaking(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = createRunner(temp).curl(EXCHANGE, EXCHANGED);

            // When
            Run result = runner.run("publish", ReleaseWorkflowTest.PREFLIGHT_STEP);

            // Then
            assertCode(result, 0);
            assertThat(runner.calls("POST")).containsExactly("POST https://registry.npmjs.org/-/npm/v1" + EXCHANGE
                    + "kasl-config", "POST https://registry.npmjs.org/-/npm/v1" + EXCHANGE + "kasl");
            assertThat(runner.fake.resolve("headers")).hasContent("""
                    Authorization: Bearer request-token-value
                    Authorization: Bearer %1$s
                    Authorization: Bearer %1$s
                    """.formatted(ID_TOKEN));
            assertThat(result.out()).doesNotContain(ID_TOKEN, EXCHANGED_TOKEN, "request-token-value");
        }

        @Test
        @DisplayName("한 패키지라도 토큰 교환이 되지 않으면 까닭을 남기고 멈춘다")
        void preflight_oneRefused_stops(@TempDir Path temp) throws IOException, InterruptedException {
            for (String answer : List.of(REFUSED, "404 {\"message\":\"package not found\"}", "503 <html>", "000 ",
                    "201 {}")) {
                // Given
                Runner runner = createRunner(temp).curl(EXCHANGE, EXCHANGED, answer);

                // When
                Run result = runner.run("publish", ReleaseWorkflowTest.PREFLIGHT_STEP);

                // Then
                assertCode(result, 1);
                assertThat(result.out()).contains("@isaacwell/kasl-config: 신뢰된 배포의 토큰 교환이 됩니다",
                        "@isaacwell/kasl: 신뢰된 배포의 토큰 교환이 되지 않습니다(상태 " + answer.substring(0, 3))
                        .doesNotContain(ID_TOKEN, EXCHANGED_TOKEN);
            }
        }

        @Test
        @DisplayName("이미 공개된 패키지는 미리 확인하지 않고, ID 토큰을 받지 못하면 멈춘다")
        void preflight_publishedOrNoIdToken(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner published = createRunner(temp).curl("/0.1.0", "200 {}");
            Runner noIdToken = new Runner(temp).curl("https://actions.example/", "500 {}");

            // When / Then
            assertCode(published.run("publish", ReleaseWorkflowTest.PREFLIGHT_STEP), 0);
            assertThat(published.calls("POST")).isEmpty();
            assertCode(noIdToken.run("publish", ReleaseWorkflowTest.PREFLIGHT_STEP), 1);
        }

        @Test
        @DisplayName("공개되지 않은 패키지만 npm publish로 올린다")
        void trusted_publishesOnlyMissing(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp).curl("kasl-config/0.1.0", "200 {}");

            // When
            Run result = runner.run("publish", ReleaseWorkflowTest.TRUSTED_STEP);

            // Then
            assertCode(result, 0);
            assertThat(runner.calls("npm")).containsExactly(publishCommand("kasl"));
        }

        @Test
        @DisplayName("npm publish가 E404로 실패해도 신뢰된 배포의 설정을 보라고 알리고 멈춘다")
        void trusted_fails_explains(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            runner.write("fake/npm-fails", "");

            // When
            Run result = runner.run("publish", ReleaseWorkflowTest.TRUSTED_STEP);

            // Then
            assertCode(result, 1);
            assertThat(runner.calls("npm")).containsExactly(publishCommand("kasl-config"));
            assertThat(result.out()).contains("신뢰된 배포의 설정을 봅니다");
        }
    }

    @Nested
    @DisplayName("이미 있는지 보는 요청 테스트")
    class LookupTest {

        @Test
        @DisplayName("레지스트리와 Maven Central의 404가 아닌 오류와 연결 실패는 없음으로 보지 않고 멈춘다")
        void lookup_otherStatus_stops(@TempDir Path temp) throws IOException, InterruptedException {
            for (String step : List.of(ReleaseWorkflowTest.STAGE_STEP, ReleaseWorkflowTest.TRUSTED_STEP,
                    ReleaseWorkflowTest.PREFLIGHT_STEP, ReleaseWorkflowTest.CENTRAL_STEP)) {
                for (String status : List.of("000", "403", "503")) {
                    // Given
                    Runner runner = new Runner(temp).curl("https://actions.example/", "200 {\"value\":\"" + ID_TOKEN
                            + "\"}")
                            .curl("/publisher/published", "200 {\"published\":false}")
                            .curl("https://", status + " ");

                    // When
                    Run result = runner.run("publish", step);

                    // Then
                    assertCode(result, 1);
                    assertThat(result.out()).as(step + " " + status)
                            .contains(status + "로 답했습니다. 없는 것으로 보지 않고 멈춥니다");
                    assertThat(runner.calls("npm")).isEmpty();
                    assertThat(runner.calls("POST")).isEmpty();
                }
            }
        }
    }

    @Nested
    @DisplayName("Maven Central 단계 테스트")
    class CentralTest {

        private static final String ID = "28570f16-da32-4c14-bd2e-c1acc0782365";

        private static Run central(Runner runner, String deadline) throws IOException, InterruptedException {
            return runner.run("publish", ReleaseWorkflowTest.CENTRAL_STEP, Map.of("DEADLINE_SECONDS", deadline));
        }

        private static Runner createUploading(Path temp, String... statuses) throws IOException {
            return new Runner(temp)
                    .curl("/publisher/published?namespace=dev.isaacwell.kasl&name=kasl-bom&version=0.1.0",
                            "200 {\"published\":false}")
                    .curl("/publisher/upload?publishingType=AUTOMATIC", "201 " + ID)
                    .curl("/publisher/status?id=" + ID, statuses);
        }

        private static String state(String state) {
            return "200 {\"deploymentId\":\"" + ID + "\",\"deploymentName\":\"kasl-0.1.0\",\"deploymentState\":\""
                    + state
                    + "\",\"purls\":[]}";
        }

        @Test
        @DisplayName("이미 있는 버전은 다시 올리지 않는다(받는 주소에 아직 보이지 않아도, Portal이 없다고 해도)")
        void central_alreadyThere_skips(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner portal = new Runner(temp).curl("/publisher/published", "200 {\"published\":true}");
            Runner repository = new Runner(temp).curl("/publisher/published", "200 {\"published\":false}")
                    .curl("repo1.maven.org", "200 <project/>");

            for (Runner runner : List.of(portal, repository)) {
                // When
                Run result = central(runner, "3600");

                // Then
                assertCode(result, 0);
                assertThat(result.out()).contains("이미 있어 건너뜁니다")
                        .doesNotContain("배포 id");
                assertThat(runner.calls("POST")).isEmpty();
            }
        }

        @Test
        @DisplayName("Portal이 토큰을 거절하거나 읽을 수 없는 답을 하면 올리지 않고 멈춘다")
        void central_portalUnclear_stops(@TempDir Path temp) throws IOException, InterruptedException {
            for (String answer : List.of("401 {\"httpStatus\":401,\"message\":\"Authentication required\"}", "000 ",
                    "503 <html>", "200 <html>", "200 {}")) {
                // Given
                Runner runner = new Runner(temp).curl("/publisher/published", answer);

                // When
                Run result = central(runner, "3600");

                // Then
                assertCode(result, 1);
                assertThat(runner.calls("POST")).isEmpty();
            }
        }

        @Test
        @DisplayName("상태를 묻다가 난 일시 오류는 넘기고 PUBLISHED까지 기다린다. 로그인 헤더 파일은 남기지 않는다")
        void central_transientErrors_continue(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = createUploading(temp, state("PENDING"), "000 ", "503 <html>", "404 {}", "200 <html>",
                    "429 {}", state("PUBLISHING"), state("PUBLISHED"));

            // When
            Run result = central(runner, "3600");

            // Then
            assertCode(result, 0);
            assertThat(runner.calls("POST")).hasSize(9);
            assertThat(runner.dir.resolve("temp")).isEmptyDirectory();
        }

        @Test
        @DisplayName("상태 조회의 영구 오류와 검증 실패는 바로 멈춘다")
        void central_permanentError_stops(@TempDir Path temp) throws IOException, InterruptedException {
            for (String answer : List.of("401 {\"message\":\"Authentication required\"}", "403 {}", "400 {}", state(
                    "FAILED"))) {
                // Given
                Runner runner = createUploading(temp, answer, state("PUBLISHED"));

                // When
                Run result = central(runner, "3600");

                // Then
                assertCode(result, 1);
                assertThat(runner.calls("POST")).hasSize(2);
            }
        }

        @Test
        @DisplayName("기한까지 PUBLISHED가 되지 않으면(일시 오류만 이어져도) 실패한다")
        void central_deadline_fails(@TempDir Path temp) throws IOException, InterruptedException {
            for (String answer : List.of(state("PUBLISHING"), "503 <html>")) {
                // Given
                Runner runner = createUploading(temp, answer);

                // When
                Run result = central(runner, "0");

                // Then
                assertCode(result, 1);
                assertThat(result.out()).contains("PUBLISHED가 되지 않았습니다");
            }
        }

        @Test
        @DisplayName("올리기가 실패하면 한 번만 올리고 Deployments를 보라고 알린다")
        void central_uploadFails_stops(@TempDir Path temp) throws IOException, InterruptedException {
            for (String answer : List.of("000 ", "400 bad bundle", "503 <html>")) {
                // Given
                Runner runner = new Runner(temp).curl("/publisher/published", "200 {\"published\":false}")
                        .curl("/publisher/upload", answer);

                // When
                Run result = central(runner, "3600");

                // Then
                assertCode(result, 1);
                assertThat(runner.calls("POST")).hasSize(1);
                assertThat(result.out()).contains("Deployments");
            }
        }
    }

    @Nested
    @DisplayName("npm 공개 기다리기 단계 테스트")
    class NpmPublicTest {

        private static final String STEP = "두 패키지의 공개와 파일 대조";

        private static String published(Runner runner, String file) throws IOException {
            return "200 {\"name\":\"@isaacwell/kasl\",\"version\":\"0.1.0\",\"dist\":{\"shasum\":\""
                    + runner.hex("SHA-1",
                            file)
                    + "\",\"integrity\":\"sha512-" + Base64.getEncoder()
                            .encodeToString(runner.digest("SHA-512", file))
                    + "\"}}";
        }

        @Test
        @DisplayName("아직 없거나 일시 오류면 계속 기다리고, 두 패키지가 같은 파일로 공개되면 통과한다")
        void npmPublic_transientThenSame_passes(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            runner.curl(REGISTRY + "kasl-config/0.1.0", "404 {}", "503 <html>", "000 ", "200 <html>", published(runner,
                    CONFIG_TGZ));
            runner.curl(REGISTRY + "kasl/0.1.0", published(runner, KASL_TGZ));

            // When
            Run result = runner.run("npm-public", STEP);

            // Then
            assertCode(result, 0);
            assertThat(runner.calls("GET")).hasSize(6);
            assertThat(result.out()).contains("@isaacwell/kasl-config@0.1.0: 공개됨", "@isaacwell/kasl@0.1.0: 공개됨");
        }

        @Test
        @DisplayName("공개된 파일의 sha512가 이 실행의 파일과 다르면 실패한다")
        void npmPublic_differentFile_fails(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            runner.curl(REGISTRY + "kasl-config/0.1.0", published(runner, CONFIG_TGZ));
            runner.curl(REGISTRY + "kasl/0.1.0", published(runner, CONFIG_TGZ));

            // When
            Run result = runner.run("npm-public", STEP);

            // Then
            assertCode(result, 1);
            assertThat(result.out()).contains("@isaacwell/kasl@0.1.0이 이 실행의 파일과 다릅니다");
        }

        @Test
        @DisplayName("한 패키지라도 기한까지 공개되지 않으면 실패한다")
        void npmPublic_deadline_fails(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            runner.curl(REGISTRY + "kasl-config/0.1.0", published(runner, CONFIG_TGZ));

            // When
            Run result = runner.run("npm-public", STEP, Map.of("DEADLINE_SECONDS", "0"));

            // Then
            assertCode(result, 1);
            assertThat(result.out()).contains("@isaacwell/kasl@0.1.0이 공개되지 않았습니다");
        }
    }

    @Nested
    @DisplayName("GitHub 릴리스 단계 테스트")
    class GithubReleaseTest {

        private static final String STEP = "GitHub 릴리스";

        private static Run release(Runner runner) throws IOException, InterruptedException {
            return runner.run("github-release", STEP);
        }

        private static String releases(Runner runner) throws IOException {
            return Files.readString(runner.fake.resolve("releases.json"), StandardCharsets.UTF_8);
        }

        @Test
        @DisplayName("초안으로 만들어 첨부를 모두 올린 뒤에만 공개하고, 1.0.0 전에는 사전 릴리스로 표시한다")
        void release_draftThenPublish(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);

            // When
            Run result = release(runner);

            // Then
            assertCode(result, 0);
            assertThat(runner.calls("gh release")).containsExactly("gh release create v0.1.0",
                    "gh release upload v0.1.0", "gh release edit v0.1.0");
            assertThat(releases(runner)).contains("\"draft\": false", "\"prerelease\": true", CONFIG_TGZ, KASL_TGZ,
                    "kasl-new-site-0.1.0.jar", "SHA256SUMS");
        }

        @Test
        @DisplayName("첨부를 올리다 실패하면 공개하지 않고, 다시 돌리면 남은 초안을 이어 가서 공개한다")
        void release_uploadFails_rerunContinues(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            runner.write("fake/upload-fails", "");

            // When
            Run failed = release(runner);
            String afterFailure = releases(runner);
            Run rerun = release(runner);

            // Then
            assertCode(failed, 1);
            assertThat(afterFailure).contains("\"draft\": true");
            assertCode(rerun, 0);
            assertThat(releases(runner)).contains("\"draft\": false");
            assertThat(runner.calls("gh release create")).hasSize(1);
        }

        @Test
        @DisplayName("같은 첨부로 이미 공개된 릴리스는 건너뛰고, 첨부가 다르면 고치지 않고 멈춘다")
        void release_alreadyPublished(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            Runner runner = new Runner(temp);
            assertCode(release(runner), 0);
            String published = releases(runner);
            int calls = runner.calls("gh release")
                    .size();

            // When
            Run same = release(runner);
            runner.write("release/" + KASL_TGZ, "다른 내용");
            Run different = release(runner);

            // Then
            assertCode(same, 0);
            assertCode(different, 1);
            assertThat(different.out()).contains("덮어쓰지 않고 멈춥니다");
            assertThat(runner.calls("gh release")).hasSize(calls);
            assertThat(releases(runner)).isEqualTo(published);
        }

        @Test
        @DisplayName("초안에 이 실행의 것이 아닌 첨부가 있거나 초안이 여럿이면 공개하지 않는다")
        void release_foreignDraft_stops(@TempDir Path temp) throws IOException, InterruptedException {
            // Given
            String draft = "{\"tag_name\":\"v0.1.0\",\"draft\":true,\"assets\":[{\"name\":\"other.zip\",\"digest\":null}]}";
            Runner extraFile = new Runner(temp);
            extraFile.write("fake/releases.json", "[" + draft + "]");
            Runner twoDrafts = new Runner(temp);
            twoDrafts.write("fake/releases.json", "[" + draft + "," + draft + "]");

            for (Runner runner : List.of(extraFile, twoDrafts)) {
                // When
                Run result = release(runner);

                // Then
                assertCode(result, 1);
                assertThat(result.out()).contains("초안을 지우고 다시 돌리세요");
                assertThat(runner.calls("gh release edit")).isEmpty();
            }
        }
    }
}
