package dev.isaacwell.kasl.devtools.core.upgrade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 안내 파일의 형식, 검사의 종류마다의 결과, 볼 안내 고르기, 릴리스 빌드를 막는 항목. */
class UpgradeNotesTest {

    private static final String NOTES = """
            # 주석
            머리글 줄

            == required 답변 파일을 지운다
            copier를 쓰지 않는다.
            ? absent .copier-answers.yml
            ? not-contains README.md "copier \\"update\\""

            == advice 확인할 것
            사람이 본다.
            """;

    private static UpgradeNotes.Check createCheck(String line) {
        return UpgradeNotes.parseCheck("9.9.9", 1, line);
    }

    private static Path createSite(Path root) throws IOException {
        Files.createDirectories(root.resolve("backend/src/test/java/kr/or/x"));
        Files.writeString(root.resolve("backend/src/test/java/kr/or/x/SiteApplicationTest.java"), "class A {}");
        Files.writeString(root.resolve("README.md"), "# 사이트\n");
        Files.writeString(root.resolve("application.yaml"), """
                # 설정
                kasl:
                  admin:
                    path: /mgr-x   # 주석
                    "quoted key": 1
                  notes: |
                    fake: key
                  list:
                    - name: item
                spring.datasource.url: jdbc:x
                """);
        Files.writeString(root.resolve("package.json"), "{\"engines\":{\"node\":\">=22\"},\"n\":1,\"o\":{\"a\":true}}");
        Files.createDirectories(root.resolve("gradle/wrapper"));
        Files.writeString(root.resolve("gradle/wrapper/gradle-wrapper.properties"),
                "distributionUrl=https\\://services.gradle.org/distributions/gradle-9.2-bin.zip\n");
        return root;
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("머리글, 항목(종류, 제목, 본문), 검사(따옴표 인자)를 읽고 주석은 버린다")
        void parse_validNotes_readsItemsAndChecks() {
            // When
            UpgradeNotes notes = UpgradeNotes.parse("0.2.0", NOTES);

            // Then
            assertThat(notes.intro()).containsExactly("머리글 줄");
            assertThat(notes.items()).hasSize(2);
            UpgradeNotes.Item first = notes.items()
                    .getFirst();
            assertThat(first.level()).isEqualTo(UpgradeNotes.Level.REQUIRED);
            assertThat(first.title()).isEqualTo("답변 파일을 지운다");
            assertThat(first.body()).containsExactly("copier를 쓰지 않는다.");
            assertThat(first.checks()).extracting(UpgradeNotes.Check::kind)
                    .containsExactly("absent", "not-contains");
            assertThat(first.checks()
                    .get(1)
                    .args()).containsExactly("README.md", "copier \"update\"");
            assertThat(first.checks()
                    .get(1)
                    .describe()).isEqualTo("not-contains README.md \"copier \\\"update\\\"\"");
            assertThat(notes.items()
                    .get(1)
                    .checks()).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"== must 제목", "== required", "? absent x", "== advice 제목\n? missing x",
                "== advice 제목\n? absent", "== advice 제목\n? absent /etc/passwd", "== advice 제목\n? absent ../x",
                "== advice 제목\n? contains a \"열림", "== advice 제목\n? json-value a /b"})
        @DisplayName("틀린 형식은 줄 번호와 함께 거부한다")
        void parse_invalid_throwsWithLine(String text) {
            // When, Then
            assertThatThrownBy(() -> UpgradeNotes.parse("0.2.0", text)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("0.2.0.txt 줄");
        }

        @Test
        @DisplayName("이 도구에 든 안내는 모두 형식이 맞다")
        void bundled_allParse() {
            // When
            List<UpgradeNotes> all = UpgradeGate.bundled();

            // Then
            assertThat(all).extracting(UpgradeNotes::version)
                    .contains("0.1.0");
            // 첫 공개 버전이라 이전 버전에서 올라올 사이트가 없다: 머리말만 있고 항목은 없다
            UpgradeNotes first = all.getFirst();
            assertThat(first.version()).isEqualTo("0.1.0");
            assertThat(first.intro()).anySatisfy(line -> assertThat(line).contains("첫 공개 버전"));
            assertThat(first.items()).isEmpty();
        }
    }

    @Nested
    @DisplayName("evaluate 테스트")
    class EvaluateTest {

        @Test
        @DisplayName("exists·absent: 경로와 glob(**)")
        void evaluate_existsAbsent(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When, Then
            assertThat(UpgradeChecks.evaluate(root, createCheck("exists README.md"))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("absent README.md"))
                    .passed()).isFalse();
            assertThat(UpgradeChecks.evaluate(root, createCheck("absent ci/"))
                    .passed()).isTrue();
            UpgradeChecks.Result glob = UpgradeChecks.evaluate(root,
                    createCheck("absent backend/src/test/java/**/SiteApplicationTest.java"));
            assertThat(glob.passed()).isFalse();
            assertThat(glob.detail()).contains("backend/src/test/java/kr/or/x/SiteApplicationTest.java");
            assertThat(UpgradeChecks.evaluate(root, createCheck("exists backend/**/Nothing*.java"))
                    .passed()).isFalse();
        }

        @Test
        @DisplayName("contains·not-contains: 파일이 없으면 contains는 실패, not-contains는 통과")
        void evaluate_contains(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When, Then
            assertThat(UpgradeChecks.evaluate(root, createCheck("contains README.md \"# 사이트\""))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("contains README.md copier"))
                    .passed()).isFalse();
            assertThat(UpgradeChecks.evaluate(root, createCheck("contains none.md x"))
                    .detail()).isEqualTo("파일이 없습니다");
            assertThat(UpgradeChecks.evaluate(root, createCheck("not-contains README.md 사이트"))
                    .passed()).isFalse();
            assertThat(UpgradeChecks.evaluate(root, createCheck("not-contains none.md x"))
                    .passed()).isTrue();
        }

        @Test
        @DisplayName("yaml-key: 들여쓴 사전과 따옴표·점 키를 보고, 여러 줄 글과 목록 안은 보지 않는다")
        void evaluate_yamlKey(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When, Then
            assertThat(UpgradeChecks.evaluate(root, createCheck("yaml-key application.yaml kasl.admin.path"))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("yaml-key application.yaml \"kasl.admin.quoted key\""))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("yaml-key application.yaml spring.datasource.url"))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("yaml-key application.yaml kasl.notes.fake"))
                    .passed()).isFalse();
            assertThat(UpgradeChecks.evaluate(root, createCheck("yaml-key application.yaml kasl.list.name"))
                    .passed()).isFalse();
            assertThat(UpgradeChecks.evaluate(root, createCheck("yaml-key application.yaml kasl.admin.missing"))
                    .passed()).isFalse();
        }

        @Test
        @DisplayName("json-value: JSON 포인터의 값을 글로 비교한다")
        void evaluate_jsonValue(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When, Then
            assertThat(UpgradeChecks.evaluate(root, createCheck("json-value package.json /engines/node \">=22\""))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("json-value package.json /n 1"))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("json-value package.json /o \"{\\\"a\\\":true}\""))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("json-value package.json /engines/node 20"))
                    .detail()).contains(">=22");
            assertThat(UpgradeChecks.evaluate(root, createCheck("json-value package.json /none x"))
                    .detail()).isEqualTo("값이 없습니다");
        }

        @Test
        @DisplayName("gradle-min: wrapper의 Gradle 버전(빠진 수는 0)을 비교한다")
        void evaluate_gradleMin(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When, Then
            assertThat(UpgradeChecks.evaluate(root, createCheck("gradle-min 9.2.0"))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("gradle-min 9.1"))
                    .passed()).isTrue();
            assertThat(UpgradeChecks.evaluate(root, createCheck("gradle-min 9.2.1"))
                    .passed()).isFalse();
            assertThat(UpgradeChecks.toSemVer("9.3-rc-1")).isEqualTo("9.3.0-rc.1");
        }
    }

    @Nested
    @DisplayName("applicable 테스트")
    class ApplicableTest {

        @Test
        @DisplayName("마친 버전 초과, 쓰는 버전 이하의 안내만 고른다. 마친 버전이 없으면 쓰는 버전 이하 전부")
        void applicable_range() {
            // Given
            List<UpgradeNotes> all = List.of("0.1.0", "0.2.0-rc.1", "0.2.0", "0.3.0")
                    .stream()
                    .map(version -> UpgradeNotes.parse(version, ""))
                    .toList();

            // When, Then
            assertThat(UpgradeGate.applicable(all, "0.1.0", "0.2.0")).extracting(UpgradeNotes::version)
                    .containsExactly("0.2.0-rc.1", "0.2.0");
            assertThat(UpgradeGate.applicable(all, "0.2.0-rc.1", "0.2.0")).extracting(UpgradeNotes::version)
                    .containsExactly("0.2.0");
            assertThat(UpgradeGate.applicable(all, null, "0.2.0-rc.1")).extracting(UpgradeNotes::version)
                    .containsExactly("0.1.0", "0.2.0-rc.1");
        }
    }

    @Nested
    @DisplayName("pendingRequired 테스트")
    class PendingRequiredTest {

        @Test
        @DisplayName("통과하지 못한 필수 항목만 릴리스 빌드를 막는다(권고와 검사 없는 항목은 막지 않는다)")
        void pendingRequired_onlyFailingRequired(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            Files.writeString(root.resolve(".copier-answers.yml"), "x: 1\n");
            UpgradeNotes notes = UpgradeNotes.parse("0.2.0", NOTES + """

                    == advice 권고
                    ? exists nothing
                    """);

            // When
            List<String> pending = UpgradeGate.pendingRequired(UpgradeGate.evaluate(root, List.of(notes)));

            // Then
            assertThat(pending)
                    .containsExactly(
                            "KASL 0.2.0: 답변 파일을 지운다 (absent .copier-answers.yml: 남아 있습니다: .copier-answers.yml)");
        }

        @Test
        @DisplayName("사이트의 gradle.properties로 볼 안내를 골라 돌린다: kaslUpgradedVersion이 없는 사이트는 kaslVersion 이하 안내의 필수 항목이 남는다")
        void pendingRequired_siteProperties(@TempDir Path dir) throws IOException {
            // Given
            List<UpgradeNotes> all = List.of(UpgradeNotes.parse("0.1.0", """
                    == required 옛 릴리스 스크립트를 지운다
                    ? absent ci/release.sh
                    """), UpgradeNotes.parse("0.2.0", """
                    == required 다음 버전의 항목
                    ? exists nothing
                    """));
            Files.writeString(dir.resolve("gradle.properties"), "kaslVersion=0.1.0\n");
            Files.createDirectories(dir.resolve("ci"));
            Files.writeString(dir.resolve("ci/release.sh"), "#!/bin/sh\n");
            Path upgraded = dir.resolve("upgraded");
            Files.createDirectories(upgraded.resolve("ci"));
            Files.writeString(upgraded.resolve("gradle.properties"), "kaslVersion=0.1.0\nkaslUpgradedVersion=0.1.0\n");

            // When
            List<String> old = UpgradeGate.pendingRequired(dir, all);
            List<String> current = UpgradeGate.pendingRequired(upgraded, all);

            // Then
            assertThat(old).containsExactly(
                    "KASL 0.1.0: 옛 릴리스 스크립트를 지운다 (absent ci/release.sh: 남아 있습니다: ci/release.sh)");
            assertThat(current).isEmpty();
        }

        @Test
        @DisplayName("이 도구에 든 안내로 돌린다: 첫 공개 버전에는 필수 항목이 없어 앞 버전의 사이트도 막지 않는다")
        void pendingRequired_bundled_firstRelease(@TempDir Path dir) throws IOException {
            // Given
            Files.writeString(dir.resolve("gradle.properties"), "kaslVersion=0.1.0\nkaslUpgradedVersion=0.0.1\n");

            // When
            List<String> pending = UpgradeGate.pendingRequired(dir);

            // Then
            assertThat(pending).isEmpty();
        }
    }
}
