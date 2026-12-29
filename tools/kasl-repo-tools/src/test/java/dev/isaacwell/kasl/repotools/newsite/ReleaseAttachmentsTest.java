package dev.isaacwell.kasl.repotools.newsite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReleaseAttachmentsTest {

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    /** 폴더 저장소와 npm 패키지 파일을 만든 상태의 저장소. */
    private static void createRoot(Path root, String mavenVersion, String npmVersion) throws IOException {
        write(root.resolve("gradle.properties"), "group=dev.isaacwell.kasl\nversion=" + mavenVersion + "\n");
        write(root.resolve("frontend/packages/kasl/package.json"),
                "{\"name\":\"@isaacwell/kasl\",\"version\":\"" + npmVersion
                        + "\"}");
        Path group = root.resolve("build/repo/dev/isaacwell/kasl");
        write(group.resolve("kasl-core/1.0.0/kasl-core-1.0.0.jar"), "core");
        write(group.resolve("kasl-core/1.0.0/kasl-core-1.0.0.pom"), "pom");
        write(group.resolve("kasl-core/1.0.0/kasl-core-1.0.0.pom.asc"), "sig");
        for (String checksum : List.of("md5", "sha1", "sha256", "sha512")) {
            write(group.resolve("kasl-core/1.0.0/kasl-core-1.0.0.jar." + checksum), checksum);
        }
        write(group.resolve("kasl-core/0.9.0/kasl-core-0.9.0.jar"), "old");
        write(group.resolve("kasl-core/maven-metadata.xml"), "meta");
        write(group.resolve("kasl-new-site/1.0.0/kasl-new-site-1.0.0.jar"), "generator");
        write(group.resolve(
                "base/dev.isaacwell.kasl.base.gradle.plugin/1.0.0/dev.isaacwell.kasl.base.gradle.plugin-1.0.0.pom"),
                "marker");
        write(root.resolve("build/npm/isaacwell-kasl-1.0.0.tgz"), "npm");
        write(root.resolve("build/npm/isaacwell-kasl-config-1.0.0.tgz"), "npm-config");
    }

    private static List<String> zipNames(Path zip) throws IOException {
        List<String> names = new ArrayList<>();
        try (InputStream file = Files.newInputStream(zip); ZipInputStream in = new ZipInputStream(file)) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                names.add(entry.getName());
            }
        }
        return names;
    }

    private static PrintStream quiet() {
        return new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("npm 파일 둘, Maven 저장소 묶음, 생성기 jar를 만들고 체크섬 파일을 마지막에 둔다")
        void create_givenPackages_writesAttachments(@TempDir Path root) throws Exception {
            // Given
            createRoot(root, "1.0.0", "1.0.0");

            // When
            List<Path> files = ReleaseAttachments.create(root, quiet());

            // Then
            assertThat(files).extracting(file -> file.getFileName()
                    .toString())
                    .containsExactly("isaacwell-kasl-1.0.0.tgz", "isaacwell-kasl-config-1.0.0.tgz",
                            "kasl-maven-repo-1.0.0.zip", "kasl-new-site-1.0.0.jar", "SHA256SUMS");
        }

        @Test
        @DisplayName("Maven 저장소 묶음에는 이 버전 폴더의 파일만 들고 다른 버전, maven-metadata, Maven Central이 요구하지 않는 체크섬(.sha256, .sha512)은 들지 않는다")
        void create_givenOtherVersionsAndMetadata_zipsOnlyThisVersion(@TempDir Path root) throws Exception {
            // Given
            createRoot(root, "1.0.0", "1.0.0");

            // When
            ReleaseAttachments.create(root, quiet());

            // Then
            assertThat(zipNames(root.resolve("build/release/kasl-maven-repo-1.0.0.zip"))).containsExactly(
                    "dev/isaacwell/kasl/base/dev.isaacwell.kasl.base.gradle.plugin/1.0.0/dev.isaacwell.kasl.base.gradle.plugin-1.0.0.pom",
                    "dev/isaacwell/kasl/kasl-core/1.0.0/kasl-core-1.0.0.jar",
                    "dev/isaacwell/kasl/kasl-core/1.0.0/kasl-core-1.0.0.jar.md5",
                    "dev/isaacwell/kasl/kasl-core/1.0.0/kasl-core-1.0.0.jar.sha1",
                    "dev/isaacwell/kasl/kasl-core/1.0.0/kasl-core-1.0.0.pom",
                    "dev/isaacwell/kasl/kasl-core/1.0.0/kasl-core-1.0.0.pom.asc",
                    "dev/isaacwell/kasl/kasl-new-site/1.0.0/kasl-new-site-1.0.0.jar");
        }

        @Test
        @DisplayName("SHA256SUMS는 sha256sum -c가 읽는 모양으로 첨부 파일마다 한 줄을 이름 순으로 적는다")
        void create_givenPackages_writesSha256Sums(@TempDir Path root) throws Exception {
            // Given
            createRoot(root, "1.0.0", "1.0.0");

            // When
            ReleaseAttachments.create(root, quiet());

            // Then
            Path dir = root.resolve("build/release");
            String expected = ReleaseAttachments.sha256(dir.resolve("isaacwell-kasl-1.0.0.tgz"))
                    + "  isaacwell-kasl-1.0.0.tgz\n"
                    + ReleaseAttachments.sha256(dir.resolve("isaacwell-kasl-config-1.0.0.tgz"))
                    + "  isaacwell-kasl-config-1.0.0.tgz\n"
                    + ReleaseAttachments.sha256(dir.resolve("kasl-maven-repo-1.0.0.zip"))
                    + "  kasl-maven-repo-1.0.0.zip\n"
                    + ReleaseAttachments.sha256(dir.resolve("kasl-new-site-1.0.0.jar"))
                    + "  kasl-new-site-1.0.0.jar\n";
            assertThat(Files.readString(dir.resolve("SHA256SUMS"), StandardCharsets.UTF_8)).isEqualTo(expected);
        }

        @Test
        @DisplayName("같은 폴더 저장소로 두 번 만들면 Maven 저장소 묶음의 바이트가 같다")
        void create_twice_sameZipBytes(@TempDir Path root) throws Exception {
            // Given
            createRoot(root, "1.0.0", "1.0.0");
            ReleaseAttachments.create(root, quiet());
            byte[] first = Files.readAllBytes(root.resolve("build/release/kasl-maven-repo-1.0.0.zip"));

            // When
            ReleaseAttachments.create(root, quiet());

            // Then
            assertThat(Files.readAllBytes(root.resolve("build/release/kasl-maven-repo-1.0.0.zip"))).isEqualTo(first);
        }

        @Test
        @DisplayName("만드는 PC의 시간대가 달라도 Maven 저장소 묶음의 바이트가 같다")
        void create_otherTimeZone_sameZipBytes(@TempDir Path root) throws Exception {
            // Given
            createRoot(root, "1.0.0", "1.0.0");
            Path zip = root.resolve("build/release/kasl-maven-repo-1.0.0.zip");
            TimeZone original = TimeZone.getDefault();
            List<byte[]> zips = new ArrayList<>();

            // When
            try {
                for (String zone : List.of("Asia/Seoul", "UTC", "America/New_York")) {
                    TimeZone.setDefault(TimeZone.getTimeZone(zone));
                    ReleaseAttachments.create(root, quiet());
                    zips.add(Files.readAllBytes(zip));
                }
            } finally {
                TimeZone.setDefault(original);
            }

            // Then
            assertThat(zips.get(1)).isEqualTo(zips.get(0));
            assertThat(zips.get(2)).isEqualTo(zips.get(0));
        }

        @Test
        @DisplayName("Maven 버전과 npm 버전이 다르면 만들지 않는다")
        void create_givenVersionMismatch_throws(@TempDir Path root) throws Exception {
            // Given
            createRoot(root, "1.0.0", "1.0.1");

            // When, Then
            assertThatThrownBy(() -> ReleaseAttachments.create(root, quiet())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("1.0.0")
                    .hasMessageContaining("1.0.1");
        }

        @Test
        @DisplayName("생성기 jar가 폴더 저장소에 없으면 만들지 않는다")
        void create_givenNoGeneratorJar_throws(@TempDir Path root) throws Exception {
            // Given
            createRoot(root, "1.0.0", "1.0.0");
            Files.delete(root.resolve("build/repo/dev/isaacwell/kasl/kasl-new-site/1.0.0/kasl-new-site-1.0.0.jar"));

            // When, Then
            assertThatThrownBy(() -> ReleaseAttachments.create(root, quiet())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl-new-site-1.0.0.jar");
        }
    }
}
