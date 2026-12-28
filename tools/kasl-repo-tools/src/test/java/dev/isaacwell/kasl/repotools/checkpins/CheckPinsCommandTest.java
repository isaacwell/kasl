package dev.isaacwell.kasl.repotools.checkpins;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.checkpins.Judge.Release;
import dev.isaacwell.kasl.repotools.checkpins.PinList.Pin;

/**
 * 고정 버전 점검({@code check pins}). 7일 경계, 같은 태그의 새 빌드, 정규식 밖 버전, 바깥에 닿지 못한 때, 이미지 취약점, 받아들인 목록(대상의 형식, 만료, 만료일 상한, 요약)을
 * 본다. 바깥 출처는 가짜다.
 */
class CheckPinsCommandTest {

    private static final Instant NOW = Instant.parse("2026-12-22T00:00:00Z");

    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static final String DIGEST = "sha256:" + "a".repeat(64);

    private static final String OTHER_DIGEST = "sha256:" + "b".repeat(64);

    private static Instant daysAgo(long days) {
        return NOW.minusSeconds(days * 86_400);
    }

    /** 가짜 출처: 이름(목록의 첫 줄) → 버전, 같은 태그의 빌드. 닿지 못함을 흉내 낼 이름도 받는다. */
    private static final class FakeLookup implements Lookup {

        final Map<String, List<Release>> releases = new HashMap<>();

        final Map<String, Build> builds = new HashMap<>();

        final List<String> unreachable = new ArrayList<>();

        @Override
        public List<Release> releases(Pin pin) {
            if (unreachable.contains(pin.row()
                    .name())) {
                throw new Http.Unreachable("registry.example에 닿지 못했습니다");
            }
            return releases.getOrDefault(pin.row()
                    .name(), List.of());
        }

        @Override
        public @Nullable Build build(Pin pin) {
            return builds.get(pin.row()
                    .name());
        }
    }

    private static Path repo(Path root, String pins, String accepted) throws IOException {
        Files.createDirectories(root.resolve("scripts"));
        Files.writeString(root.resolve(PinList.FILE), pins, StandardCharsets.UTF_8);
        Files.writeString(root.resolve(AcceptedList.FILE), accepted, StandardCharsets.UTF_8);
        Files.writeString(root.resolve("images.env"), """
                IMAGE_WEB=docker.io/library/caddy:2.11.9@%s
                IMAGE_DB=docker.io/library/postgres:18@%s
                PYPI_TOOL=tool==1.2.0
                """.formatted(DIGEST, DIGEST), StandardCharsets.UTF_8);
        return root;
    }

    private record Run(int code, String out) {
    }

    private static Run run(Path root, Lookup lookup, ImageScan scan, String... args) {
        return run(root, lookup, scan, (containerfile, workDir) -> {
            throw new AssertionError("만든 이미지를 검사하지 않아야 합니다: " + containerfile);
        }, args);
    }

    private static Run run(Path root, Lookup lookup, ImageScan scan, BuiltImageScan builtScan, String... args) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out,
                new PrintStream(OutputStream.nullOutputStream()), new Cleanups());
        int code = new CheckPinsCommand(lookup, scan, builtScan, CLOCK).run(context, List.of(args));
        return new Run(code, bytes.toString(StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n"));
    }

    private static final String PINS = """
            web   images.env  env:IMAGE_WEB  image
            db    images.env  env:IMAGE_DB   image  tags=^18$
            tool  images.env  env:PYPI_TOOL  pypi
            """;

    private static final ImageScan CLEAN = reference -> List.of();

    @Nested
    @DisplayName("새 버전 테스트")
    class VersionsTest {

        @Test
        @DisplayName("배포 뒤 7일이 지난 새 버전이 있으면 올릴 것으로 실패한다")
        void run_releasedSevenDaysAgo_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            FakeLookup lookup = new FakeLookup();
            lookup.releases.put("web", List.of(new Release("2.11.10", daysAgo(7))));

            // When
            Run result = run(root, lookup, CLEAN, "--no-scan");

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("[올릴 것] web: 2.11.9 → 2.11.10 (2026-12-15 배포)")
                    .contains("실패:");
        }

        @Test
        @DisplayName("배포 뒤 7일이 안 된 새 버전은 기다림으로 적고 통과한다(풀리는 날과 함께)")
        void run_releasedSixDaysAgo_waits(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            FakeLookup lookup = new FakeLookup();
            lookup.releases.put("web", List.of(new Release("2.11.10", daysAgo(6))));

            // When
            Run result = run(root, lookup, CLEAN, "--no-scan");

            // Then
            assertThat(result.code()).isEqualTo(Exit.OK);
            assertThat(result.out()).contains("[기다림] web: 2.11.10 (2026-12-16 배포, 2026-12-23부터)")
                    .contains("통과:");
        }

        @Test
        @DisplayName("배포일을 모르는 새 버전은 올리라고 하지 않고 기다림으로 둔다")
        void run_unknownDate_waits(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            FakeLookup lookup = new FakeLookup();
            lookup.releases.put("tool", List.of(new Release("1.3.0", null)));

            // When
            Run result = run(root, lookup, CLEAN, "--no-scan");

            // Then
            assertThat(result.code()).isEqualTo(Exit.OK);
            assertThat(result.out()).contains("[기다림] tool: 1.3.0 (배포일을 알 수 없어 기다림으로 둡니다)");
        }

        @Test
        @DisplayName("정규식 밖 버전(메이저 버전이 다른 태그, 사전 릴리스)과 더 낮은 버전은 보지 않는다")
        void run_outsidePattern_ignored(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            FakeLookup lookup = new FakeLookup();
            lookup.releases.put("db", List.of(new Release("19", daysAgo(30)), new Release("18-alpine", daysAgo(30)),
                    new Release("17", daysAgo(30))));
            lookup.releases.put("tool", List.of(new Release("1.3.0rc1", daysAgo(30)), new Release("1.1.0", daysAgo(
                    90))));

            // When
            Run result = run(root, lookup, CLEAN, "--no-scan");

            // Then
            assertThat(result.code()).isEqualTo(Exit.OK);
            assertThat(result.out()).contains("최신 3/3자리");
        }

        @Test
        @DisplayName("같은 태그의 새 빌드는 올린 지 7일이 지났으면 실패하고, 안 됐으면 기다림이다")
        void run_sameTagRebuild_byPushDate(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            FakeLookup old = new FakeLookup();
            old.builds.put("db", new Lookup.Build(OTHER_DIGEST, daysAgo(8)));
            FakeLookup fresh = new FakeLookup();
            fresh.builds.put("db", new Lookup.Build(OTHER_DIGEST, daysAgo(2)));

            // When
            Run oldResult = run(root, old, CLEAN, "--no-scan");
            Run freshResult = run(root, fresh, CLEAN, "--no-scan");

            // Then
            assertThat(oldResult.code()).isEqualTo(Exit.FAIL);
            assertThat(oldResult.out()).contains("[새 빌드] db: 같은 태그 18의 새 빌드 " + OTHER_DIGEST + " (2026-12-14 push)");
            assertThat(freshResult.code()).isEqualTo(Exit.OK);
            assertThat(freshResult.out()).contains("[기다림] db: 같은 태그 18의 새 빌드");
        }

        @Test
        @DisplayName("rebuilds=no인 줄은 같은 태그의 새 빌드를 묻지 않는다")
        void run_rebuildsNo_skipsBuild(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, "web images.env env:IMAGE_WEB image rebuilds=no\n", "");
            FakeLookup lookup = new FakeLookup();
            lookup.builds.put("web", new Lookup.Build(OTHER_DIGEST, daysAgo(30)));

            // When
            Run result = run(root, lookup, CLEAN, "--no-scan");

            // Then
            assertThat(result.code()).isEqualTo(Exit.OK);
        }

        @Test
        @DisplayName("바깥에 닿지 못한 것만 있으면 확인하지 못함(종료 코드 4)이고, 올릴 것이 함께 있으면 실패(1)다")
        void run_unreachable_environmentUnlessFailure(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            FakeLookup onlyUnreachable = new FakeLookup();
            onlyUnreachable.unreachable.add("web");
            FakeLookup both = new FakeLookup();
            both.unreachable.add("web");
            both.releases.put("tool", List.of(new Release("1.2.1", daysAgo(10))));

            // When
            Run first = run(root, onlyUnreachable, CLEAN, "--no-scan");
            Run second = run(root, both, CLEAN, "--no-scan");

            // Then
            assertThat(first.code()).isEqualTo(Exit.ENVIRONMENT);
            assertThat(first.out()).contains("[확인 못함] web: registry.example에 닿지 못했습니다");
            assertThat(second.code()).isEqualTo(Exit.FAIL);
        }
    }

    @Nested
    @DisplayName("이미지 취약점 테스트")
    class ScanTest {

        private static final ImageScan ONE_FINDING = reference -> reference.startsWith("docker.io/library/caddy@")
                ? List.of(new ImageScan.Finding("CVE-2026-0001", "HIGH", "openssl", "3.0.1", "3.0.2", ""))
                : List.of();

        @Test
        @DisplayName("고칠 수 있는 HIGH 이상이 있으면 실패하고, 이미지는 다이제스트로 검사한다")
        void run_finding_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            List<String> scanned = new ArrayList<>();
            ImageScan scan = reference -> {
                scanned.add(reference);
                return ONE_FINDING.scan(reference);
            };

            // When
            Run result = run(root, new FakeLookup(), scan);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("[취약점] web: CVE-2026-0001 HIGH openssl 3.0.1 → 3.0.2");
            assertThat(scanned).containsExactly("docker.io/library/caddy@" + DIGEST,
                    "docker.io/library/postgres@" + DIGEST);
        }

        @Test
        @DisplayName("scan=built인 줄은 취약점을 만든 이미지에서만 보고, 새 빌드는 기반 이미지에서 그대로 알린다")
        void run_scanBuilt_scansBuiltImage(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, "app Containerfile from image tags=^25-jre$ scan=built\n", "");
            Path containerfile = root.resolve("Containerfile");
            Files.writeString(containerfile, "FROM docker.io/library/eclipse-temurin:25-jre@" + DIGEST + "\n",
                    StandardCharsets.UTF_8);
            FakeLookup lookup = new FakeLookup();
            lookup.builds.put("app", new Lookup.Build(OTHER_DIGEST, daysAgo(8)));
            List<Path> built = new ArrayList<>();
            ImageScan base = reference -> {
                throw new AssertionError("기반 이미지를 검사하지 않아야 합니다: " + reference);
            };

            // When
            Run clean = run(root, new FakeLookup(), base, (file, workDir) -> {
                built.add(file);
                return List.of();
            });
            Run vulnerable = run(root, lookup, base, (file, workDir) -> List.of(
                    new ImageScan.Finding("CVE-2026-0001", "HIGH", "libc6", "2.43-1", "2.43-2", "")));

            // Then
            assertThat(clean.code()).isEqualTo(Exit.OK);
            assertThat(built).containsExactly(containerfile);
            assertThat(vulnerable.code()).isEqualTo(Exit.FAIL);
            assertThat(vulnerable.out()).contains("[취약점] app: CVE-2026-0001 HIGH libc6 2.43-1 → 2.43-2")
                    .contains("[새 빌드] app: 같은 태그 25-jre의 새 빌드 " + OTHER_DIGEST);
        }

        @Test
        @DisplayName("7일이 안 된 새 버전이 있는 이미지의 취약점은 기다리지 않고 올릴 수 있는 후보로 함께 적는다")
        void run_findingWithWaitingVersion_notesException(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            FakeLookup lookup = new FakeLookup();
            lookup.releases.put("web", List.of(new Release("2.11.10", daysAgo(1))));

            // When
            Run result = run(root, lookup, ONE_FINDING);

            // Then
            assertThat(result.out()).containsOnlyOnce("7일이 안 된 새 버전이 있습니다")
                    .contains("[기다림] web: 7일이 안 된 새 버전이 있습니다");
        }

        @Test
        @DisplayName("받아들인 목록의 기간 안이면 받아들임으로 적고 통과한다")
        void run_acceptedActive_passes(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "web CVE-2026-0001 2026-12-22 고친 패키지가 아직 새 빌드에 없다\n");

            // When
            Run result = run(root, new FakeLookup(), ONE_FINDING);

            // Then
            assertThat(result.code()).isEqualTo(Exit.OK);
            assertThat(result.out()).contains("[받아들임] web: CVE-2026-0001")
                    .contains("2026-12-22까지: 고친 패키지가 아직 새 빌드에 없다");
        }

        @Test
        @DisplayName("받아들인 기간이 지나면 그 발견과 받아들임 줄이 모두 실패로 나온다")
        void run_acceptedExpired_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "web CVE-2026-0001 2026-12-21 고친 패키지가 아직 새 빌드에 없다\n");

            // When
            Run result = run(root, new FakeLookup(), ONE_FINDING);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("[취약점] web: CVE-2026-0001")
                    .contains("[만료된 받아들임] web: CVE-2026-0001를 받아들인 기간(2026-12-21까지)이 지났습니다");
        }

        @Test
        @DisplayName("받아들인 목록의 이름이 대상 목록에 없으면 실패한다")
        void run_acceptedUnknownName_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "gone CVE-2026-0002 2027-01-31 지운 이미지\n");

            // When
            Run result = run(root, new FakeLookup(), CLEAN);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("[만료된 받아들임] gone:");
        }

        private static final String GOSU = "usr/local/bin/gosu";

        /** 공식 postgres 이미지처럼 실행 파일 하나에서 나온 Go 표준 라이브러리 발견과, 경로·버전만 다른 발견. */
        private static final ImageScan GO_FINDINGS = reference -> reference.startsWith("docker.io/library/postgres@")
                ? List.of(new ImageScan.Finding("CVE-2026-0101", "HIGH", "stdlib", "v1.24.6", "1.25.10", GOSU),
                        new ImageScan.Finding("CVE-2026-0102", "CRITICAL", "stdlib", "v1.24.6", "1.25.13", GOSU),
                        new ImageScan.Finding("CVE-2026-0101", "HIGH", "stdlib", "v1.24.6", "1.25.10",
                                "usr/local/bin/other"),
                        new ImageScan.Finding("CVE-2026-0103", "HIGH", "stdlib", "v1.24.7", "1.25.10", GOSU))
                : List.of();

        @Test
        @DisplayName("경로 모양의 받아들임은 그 경로·패키지·버전의 발견만 받아들이고, 경로나 버전이 다르면 취약점으로 남는다")
        void run_acceptedPath_matchesOnlyThatTarget(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "db " + GOSU + "|stdlib|v1.24.6 2027-03-22 시작할 때만 쓰는 실행 파일\n");

            // When
            Run result = run(root, new FakeLookup(), GO_FINDINGS);

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("[받아들임] db: CVE-2026-0101 HIGH stdlib v1.24.6 → 1.25.10 [" + GOSU + "]")
                    .contains("[받아들임] db: CVE-2026-0102 CRITICAL stdlib v1.24.6 → 1.25.13 [" + GOSU + "]")
                    .contains("[취약점] db: CVE-2026-0101 HIGH stdlib v1.24.6 → 1.25.10 [usr/local/bin/other]")
                    .contains("[취약점] db: CVE-2026-0103 HIGH stdlib v1.24.7 → 1.25.10 [" + GOSU + "]");
        }

        @Test
        @DisplayName("받아들인 발견은 요약에 건수와 번호를 목록 줄마다 적는다")
        void run_accepted_listedInSummary(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "db " + GOSU + "|stdlib|v1.24.6 2027-03-22 시작할 때만 쓰는 실행 파일\n");
            Path summary = dir.resolve("summary.md");
            ImageScan onlyAccepted = reference -> GO_FINDINGS.scan(reference)
                    .subList(0, reference.startsWith("docker.io/library/postgres@") ? 2 : 0);

            // When
            Run result = run(root, new FakeLookup(), onlyAccepted, "--summary", summary.toString());

            // Then
            assertThat(result.code()).isEqualTo(Exit.OK);
            String expected = "받아들인 취약점 2건(scripts/pins-accepted.txt, 만료일에 다시 봅니다):\n  - db " + GOSU
                    + "|stdlib|v1.24.6 (2027-03-22까지) 2건: CVE-2026-0101, CVE-2026-0102";
            assertThat(result.out()
                    .substring(result.out()
                            .indexOf("== check pins 요약")))
                    .contains("받아들임 2")
                    .contains(expected);
            assertThat(Files.readString(summary, StandardCharsets.UTF_8)).contains(expected);
        }

        @Test
        @DisplayName("만료일이 오늘부터 90일을 넘으면 목록 오류로 멈추고, 90일째는 받는다")
        void run_acceptedTooFar_rejected(@TempDir Path dir) throws IOException {
            // Given
            Path tooFar = repo(dir.resolve("far"), PINS, "web CVE-2026-0001 2027-03-23 고친 패키지가 아직 새 빌드에 없다\n");
            Path limit = repo(dir.resolve("limit"), PINS, "web CVE-2026-0001 2027-03-22 고친 패키지가 아직 새 빌드에 없다\n");

            // When / Then
            assertThatThrownBy(() -> run(tooFar, new FakeLookup(), ONE_FINDING)).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("1번째 줄")
                    .hasMessageContaining("90일 안(2027-03-22까지)");
            assertThat(run(limit, new FakeLookup(), ONE_FINDING).code()).isEqualTo(Exit.OK);
        }

        @Test
        @DisplayName("대상은 CVE 번호나 경로|패키지|버전만 받는다")
        void parse_badTarget_throws() {
            // Given
            LocalDate today = LocalDate.of(2026, 12, 22);

            // When / Then
            assertThatThrownBy(() -> AcceptedList.parse("web GHSA-xxxx 2027-01-01 근거\n", today)).hasMessageContaining(
                    "대상은");
            assertThatThrownBy(() -> AcceptedList.parse("web a|b 2027-01-01 근거\n", today)).hasMessageContaining("대상은");
            assertThatThrownBy(() -> AcceptedList.parse("web a||v1 2027-01-01 근거\n", today)).hasMessageContaining(
                    "대상은");
            assertThat(AcceptedList.parse("web a/b|stdlib|v1 2027-01-01 근거\n", today)).singleElement()
                    .extracting(AcceptedList.Entry::id)
                    .isEqualTo("a/b|stdlib|v1");
        }

        @Test
        @DisplayName("trivy 결과는 자리(Target)를 담고, 같은 번호·패키지·버전도 자리가 다르면 따로 센다")
        void parse_keepsTarget() {
            // Given
            String json = """
                    {"Results": [
                      {"Target": "usr/local/bin/gosu", "Vulnerabilities": [
                        {"VulnerabilityID": "CVE-2026-0101", "Severity": "HIGH", "PkgName": "stdlib",
                         "InstalledVersion": "v1.24.6", "FixedVersion": "1.25.10"},
                        {"VulnerabilityID": "CVE-2026-0101", "Severity": "HIGH", "PkgName": "stdlib",
                         "InstalledVersion": "v1.24.6", "FixedVersion": "1.25.10"}]},
                      {"Target": "usr/local/bin/other", "Vulnerabilities": [
                        {"VulnerabilityID": "CVE-2026-0101", "Severity": "HIGH", "PkgName": "stdlib",
                         "InstalledVersion": "v1.24.6", "FixedVersion": "1.25.10"}]}]}
                    """;

            // When
            List<ImageScan.Finding> findings = ImageScan.parse(json);

            // Then
            assertThat(findings).extracting(ImageScan.Finding::target)
                    .containsExactly("usr/local/bin/gosu", "usr/local/bin/other");
        }

        @Test
        @DisplayName("검사하지 못하면(podman 없음 등) 확인하지 못함으로 적는다")
        void run_scanUnavailable_environment(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            ImageScan broken = reference -> {
                throw new Http.Unreachable("podman이 없어 이미지 취약점을 검사하지 못했습니다");
            };

            // When
            Run result = run(root, new FakeLookup(), broken);

            // Then
            assertThat(result.code()).isEqualTo(Exit.ENVIRONMENT);
            assertThat(result.out()).contains("[확인 못함] web: podman이 없어");
        }

        @Test
        @DisplayName("--summary는 결과 표를 파일 끝에 덧붙인다")
        void run_summary_appendsMarkdown(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir, PINS, "");
            Path summary = dir.resolve("summary.md");
            Files.writeString(summary, "앞 내용\n", StandardCharsets.UTF_8);

            // When
            run(root, new FakeLookup(), ONE_FINDING, "--summary", summary.toString());

            // Then
            assertThat(Files.readString(summary, StandardCharsets.UTF_8)).startsWith("앞 내용\n## 고정 버전 점검")
                    .contains("| 취약점 | web | CVE-2026-0001 HIGH openssl 3.0.1 → 3.0.2 |");
        }
    }

    @Nested
    @DisplayName("Judge 테스트")
    class JudgeTest {

        @Test
        @DisplayName("버전은 숫자 자리를 수로 비교한다")
        void compare_numericParts() {
            // When / Then
            assertThat(Judge.compare("3.4.10-alpine3.23", "3.4.9-alpine3.24")).isPositive();
            assertThat(Judge.compare("v0.12.0", "v0.9.9")).isPositive();
            assertThat(Judge.compare("resolute-20261123", "resolute-20261201")).isNegative();
            assertThat(Judge.compare("9.10", "9.9.2")).isPositive();
        }

        @Test
        @DisplayName("대기가 끝난 것 가운데 가장 높은 것을 올리고, 그보다 높은 대기 중인 것을 함께 알린다")
        void judge_readyAndWaiting() {
            // Given
            List<Release> releases = List.of(new Release("1.1.0", daysAgo(20)), new Release("1.2.0", daysAgo(9)),
                    new Release("1.3.0", daysAgo(1)));

            // When
            Judge.Verdict verdict = Judge.judge("1.0.0", Pattern.compile("^\\d+\\.\\d+\\.\\d+$"), releases, NOW);

            // Then
            assertThat(verdict.ready()).isEqualTo(releases.get(1));
            assertThat(verdict.waiting()).isEqualTo(releases.get(2));
        }
    }

    @Nested
    @DisplayName("PinList 테스트")
    class PinListTest {

        @Test
        @DisplayName("기본 정규식은 지금 태그의 숫자 자리만 바꾼 형태다")
        void defaultPattern_digitsOnly() {
            // When / Then
            assertThat(Pattern.compile(PinList.defaultPattern("v0.12.0"))
                    .matcher("v1.0.10")
                    .matches()).isTrue();
            assertThat(Pattern.compile(PinList.defaultPattern("v0.12.0"))
                    .matcher("v1.0.10-rc1")
                    .matches()).isFalse();
            assertThat(Pattern.compile(PinList.defaultPattern("v1.65.1-noble"))
                    .matcher("v1.66.0-jammy")
                    .matches()).isFalse();
        }

        @Test
        @DisplayName("이름이 겹치거나 모르는 종류·선택이면 줄 번호와 함께 멈춘다")
        void parse_invalid_throws() {
            // When / Then
            assertThatThrownBy(() -> PinList.parse("a f env:X image\na f env:Y image\n")).hasMessageContaining(
                    "2번째 줄")
                    .hasMessageContaining("겹칩니다");
            assertThatThrownBy(() -> PinList.parse("a f env:X docker\n")).hasMessageContaining("모르는 종류");
            assertThatThrownBy(() -> PinList.parse("a f env:X image latest=yes\n")).hasMessageContaining("모르는 선택");
            assertThatThrownBy(() -> PinList.parse("a f env:X image scan=built\n")).hasMessageContaining("모르는 선택");
        }

        @Test
        @DisplayName("태그 없는 다이제스트 참조는 tag=로 태그를 받고, 지금 버전이 tags=에 맞지 않으면 멈춘다")
        void resolve_refWithTagOption(@TempDir Path dir) throws IOException {
            // Given
            Files.writeString(dir.resolve("T.java"), "IMAGE = \"ghcr.io/o/r@" + DIGEST + "\";\n",
                    StandardCharsets.UTF_8);
            PinList.Row row = PinList.parse("t T.java ref image tag=v4.0.25\n")
                    .get(0);
            PinList.Row bad = PinList.parse("t T.java ref image tag=v4.0.25 tags=^v5\\.\n")
                    .get(0);

            // When
            Pin pin = PinList.resolve(dir, row);

            // Then
            assertThat(pin.source()).isEqualTo("ghcr.io/o/r");
            assertThat(pin.version()).isEqualTo("v4.0.25");
            assertThat(pin.digest()).isEqualTo(DIGEST);
            assertThatThrownBy(() -> PinList.resolve(dir, bad)).hasMessageContaining("tags=");
        }
    }
}
