package dev.isaacwell.kasl.devtools.site.upgradecheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.GradleProperties;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeNotes;
import dev.isaacwell.kasl.devtools.site.SiteFixture;

class UpgradeCheckCommandTest {

    /** 필수 항목이 둘인 안내(이 도구에 든 안내에는 아직 항목이 없다). 버전은 이 도구의 버전이라 kaslVersion 이하다. */
    private static final UpgradeNotes NOTES = UpgradeNotes.parse(KaslVersion.current(), """
            옛 사이트의 파일을 정리한다.

            == required copier 답변 파일을 지운다
            copier를 더 쓰지 않는다.
            ? absent .copier-answers.yml

            == required 옛 릴리스 스크립트(ci/)를 지운다
            ? absent ci/release.sh
            """);

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("이미 마친 버전이면 볼 안내가 없고 0이다")
        void run_upToDate_ok(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new UpgradeCheckCommand().run(SiteFixture.createContext(root, out), List.of());

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("새로 볼 업그레이드 안내가 없습니다");
        }

        @Test
        @DisplayName("이 도구에 든 안내: 첫 공개 버전의 안내는 머리말만 있어 앞 버전의 사이트도 0으로 끝나고 kaslUpgradedVersion을 올린다")
        void run_bundledNotes_firstRelease(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Path properties = GradleProperties.of(root);
            Files.writeString(properties, Files.readString(properties)
                    .replaceAll("(?m)^kaslUpgradedVersion=.*$", "kaslUpgradedVersion=0.0.1"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new UpgradeCheckCommand().run(SiteFixture.createContext(root, out), List.of());

            // Then
            assertThat(code).as(out.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("== KASL 0.1.0", "첫 공개 버전");
            assertThat(GradleProperties.get(properties, GradleProperties.KASL_UPGRADED_VERSION))
                    .isEqualTo(KaslVersion.current());
        }

        @Test
        @DisplayName("kaslUpgradedVersion이 없는 사이트는 필수 항목이 남으면 1, 처리한 뒤에는 0이고 kaslUpgradedVersion을 올린다")
        void run_oldSite_blocksThenRecords(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Path properties = GradleProperties.of(root);
            Files.writeString(properties, Files.readString(properties)
                    .replaceAll("(?m)^kaslUpgradedVersion=.*\\n", ""));
            Files.writeString(root.resolve(".copier-answers.yml"), "site_code: church\n");
            Files.createDirectories(root.resolve("ci"));
            Files.writeString(root.resolve("ci/release.sh"), "#!/bin/sh\n");
            ByteArrayOutputStream first = new ByteArrayOutputStream();
            ByteArrayOutputStream second = new ByteArrayOutputStream();

            // When
            int blocked = new UpgradeCheckCommand(() -> List.of(NOTES)).run(SiteFixture.createContext(root, first),
                    List.of());
            Files.delete(root.resolve(".copier-answers.yml"));
            Files.delete(root.resolve("ci/release.sh"));
            Files.delete(root.resolve("ci"));
            int passed = new UpgradeCheckCommand(() -> List.of(NOTES)).run(SiteFixture.createContext(root, second),
                    List.of());

            // Then
            assertThat(blocked).isEqualTo(1);
            assertThat(first.toString(StandardCharsets.UTF_8)).contains("== KASL " + KaslVersion.current(),
                    "[필수] copier 답변 파일을 지운다 — 남음", "필수 항목 2개가 남았습니다");
            assertThat(passed).as(second.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(GradleProperties.get(properties, GradleProperties.KASL_UPGRADED_VERSION))
                    .isEqualTo(KaslVersion.current());
        }

        @Test
        @DisplayName("꺼낸 부품을 보이고 --diff면 꺼낸 버전의 원본(받아 둔 npm 패키지)과 지금 버전의 원본 차이를 보인다")
        void run_swizzledDiff(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Path pkg = root.resolve("frontend/node_modules/@isaacwell/kasl");
            Files.createDirectories(pkg.resolve("src"));
            Files.writeString(pkg.resolve("package.json"), "{\"version\":\"2.0.0\"}");
            Files.writeString(pkg.resolve("src/Layout.tsx"), "a\nb2\nc\n");
            Files.writeString(pkg.resolve("swizzle.json"),
                    "[{\"id\":\"layout\",\"source\":\"src/Layout.tsx\",\"target\":\"frontend/src/ui/SiteLayout.tsx\",\"modes\":[\"copy\"]}]");
            Files.createDirectories(root.resolve("frontend/src/ui"));
            Files.writeString(root.resolve("frontend/src/ui/SiteLayout.tsx"),
                    "// kasl-swizzled layout copy from 1.0.0\na\nb\nc\n");
            Path cached = root.resolve("build/kasl-upgrade/npm/1.0.0/isaacwell-kasl-1.0.0.tgz");
            Files.createDirectories(cached.getParent());
            Files.write(cached, createTarball("package/src/Layout.tsx", "a\nb\nc\n"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new UpgradeCheckCommand().run(SiteFixture.createContext(root, out), List.of("--diff"));

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains(
                    "layout (copy, KASL 1.0.0에서 꺼냄) frontend/src/ui/SiteLayout.tsx", "--- src/Layout.tsx (KASL 1.0.0)",
                    "+++ src/Layout.tsx (KASL 2.0.0)", "    -b", "    +b2");
        }
    }

    @Nested
    @DisplayName("LineDiff.unified 테스트")
    class UnifiedTest {

        @Test
        @DisplayName("같으면 빈 문자열, 다르면 문맥 3줄의 hunk를 만든다")
        void unified_hunks() {
            // When
            String same = LineDiff.unified("a", "x\ny\n", "b", "x\r\ny\r\n");
            String diff = LineDiff.unified("a", "1\n2\n3\n4\n5\n6\n7\n8\n9\n10\n", "b",
                    "1\n2\n3\n4\nfive\n6\n7\n8\n9\n10\n");

            // Then
            assertThat(same).isEmpty();
            assertThat(diff).isEqualTo("--- a\n+++ b\n@@ -2,7 +2,7 @@\n 2\n 3\n 4\n-5\n+five\n 6\n 7\n 8\n");
        }
    }

    @Nested
    @DisplayName("TarEntries.find 테스트")
    class FindTest {

        @Test
        @DisplayName("ustar 파일에서 이름으로 파일을 찾는다")
        void find_entry() throws IOException {
            // Given
            byte[] tarball = createTarball("package/src/Layout.tsx", "내용\n");

            // When
            byte[] found;
            try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(tarball))) {
                found = TarEntries.find(in, "package/src/Layout.tsx");
            }

            // Then
            assertThat(found).isNotNull();
            assertThat(new String(found, StandardCharsets.UTF_8)).isEqualTo("내용\n");
        }
    }

    /** 파일 하나를 든 tar.gz(앞에 다른 파일 하나를 둔다). */
    static byte[] createTarball(String name, String content) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            writeEntry(gzip, "package/package.json", "{}".getBytes(StandardCharsets.UTF_8));
            writeEntry(gzip, name, content.getBytes(StandardCharsets.UTF_8));
            gzip.write(new byte[1024]);
        }
        return bytes.toByteArray();
    }

    private static void writeEntry(GZIPOutputStream out, String name, byte[] content) throws IOException {
        byte[] header = new byte[512];
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(nameBytes, 0, header, 0, nameBytes.length);
        byte[] size = String.format(Locale.ROOT, "%011o", content.length)
                .getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(size, 0, header, 124, size.length);
        header[156] = '0';
        out.write(header);
        out.write(content);
        out.write(new byte[(512 - content.length % 512) % 512]);
    }
}
