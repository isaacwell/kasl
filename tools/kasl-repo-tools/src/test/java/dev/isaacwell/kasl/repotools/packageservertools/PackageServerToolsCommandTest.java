package dev.isaacwell.kasl.repotools.packageservertools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** 서버 도구 번들: 넣는 것, 차례, 권한, 같은 입력이면 같은 바이트. */
class PackageServerToolsCommandTest {

    /** 가짜 저장소: infra/server의 다섯 폴더와 restore, kasl-core의 두 파일. POSIX 권한이 있는 파일 시스템이면 두 스크립트에 실행 권한을 준다. */
    private static Path createRepo(Path root) throws IOException {
        for (String part : List.of("lib", "tools", "container", "host", "server")) {
            Files.createDirectories(root.resolve("infra/server/" + part));
            Files.writeString(root.resolve("infra/server/" + part + "/README.md"), part + "\n");
        }
        Path tool = root.resolve("infra/server/tools/kasl-deploy");
        Files.writeString(tool, "#!/usr/bin/env bash\n");
        makeExecutable(tool);
        Files.createDirectories(root.resolve("infra/server/host/templates"));
        Files.writeString(root.resolve("infra/server/host/templates/a.conf"), "a\n");
        Path restore = root.resolve("infra/server/restore");
        Files.writeString(restore, "#!/usr/bin/env bash\n");
        makeExecutable(restore);
        Path resources = root.resolve("backend/kasl-core/src/main/resources");
        Files.createDirectories(resources.resolve("db/bootstrap"));
        Files.createDirectories(resources.resolve("kasl/schema"));
        Files.writeString(resources.resolve("db/bootstrap/bootstrap.sql"), "CREATE ROLE app;\n");
        Files.writeString(resources.resolve("kasl/schema/host-job-status.schema.json"), "{}\n");
        return root;
    }

    private static void makeExecutable(Path file) throws IOException {
        if (file.getFileSystem()
                .supportedFileAttributeViews()
                .contains("posix")) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    private static List<String> listing(Path archive) throws IOException {
        List<String> lines = new ArrayList<>();
        try (InputStream in = Files.newInputStream(archive);
                TarArchiveInputStream tar = new TarArchiveInputStream(new GzipCompressorInputStream(in))) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextEntry()) != null) {
                String content = entry.isDirectory()
                        ? ""
                        : " " + new String(tar.readAllBytes(), StandardCharsets.UTF_8)
                                .strip();
                lines.add(String.format("%o %d:%d %s%s", entry.getMode(), entry.getLongUserId(),
                        entry.getLongGroupId(), entry.getName(), content));
            }
        }
        return lines;
    }

    @Nested
    @DisplayName("write 테스트")
    class WriteTest {

        @Test
        @DisplayName("폴더가 먼저인 이름 순으로, 실행 파일은 755·나머지 644·폴더 755, 소유자 0:0으로 묶는다")
        void write_repo_listsEntriesInOrderWithModes(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir.resolve("repo"));
            Path archive = dir.resolve("out/kasl-infra-server.tar.gz");

            // When
            PackageServerToolsCommand.write(archive,
                    PackageServerToolsCommand.items(root, PackageServerToolsCommand.versionText("1.2.0", "abc123"),
                            PackageServerToolsCommand.byContent(root)),
                    1_700_000_000L);

            // Then
            assertThat(listing(archive)).containsExactly("40755 0:0 kasl-infra-server/",
                    "40755 0:0 kasl-infra-server/container/",
                    "100644 0:0 kasl-infra-server/container/README.md container",
                    "40755 0:0 kasl-infra-server/host/", "100644 0:0 kasl-infra-server/host/README.md host",
                    "40755 0:0 kasl-infra-server/host/templates/",
                    "100644 0:0 kasl-infra-server/host/templates/a.conf a", "40755 0:0 kasl-infra-server/lib/",
                    "100644 0:0 kasl-infra-server/lib/README.md lib",
                    "100755 0:0 kasl-infra-server/restore #!/usr/bin/env bash", "40755 0:0 kasl-infra-server/server/",
                    "100644 0:0 kasl-infra-server/server/README.md server", "40755 0:0 kasl-infra-server/share/",
                    "100644 0:0 kasl-infra-server/share/VERSION KASL_VERSION=1.2.0\nCOMMIT=abc123",
                    "100644 0:0 kasl-infra-server/share/bootstrap.sql CREATE ROLE app;",
                    "100644 0:0 kasl-infra-server/share/host-job-status.schema.json {}",
                    "40755 0:0 kasl-infra-server/tools/", "100644 0:0 kasl-infra-server/tools/README.md tools",
                    "100755 0:0 kasl-infra-server/tools/kasl-deploy #!/usr/bin/env bash");
        }

        @Test
        @DisplayName("같은 입력과 시각이면 같은 바이트다(gzip 머리의 시각도 0)")
        void write_twice_sameBytes(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir.resolve("repo"));
            Path first = dir.resolve("a.tar.gz");
            Path second = dir.resolve("b.tar.gz");

            // When
            PackageServerToolsCommand.ExecutableBit executable = PackageServerToolsCommand.byContent(root);
            PackageServerToolsCommand.write(first, PackageServerToolsCommand.items(root, "v", executable), 1L);
            PackageServerToolsCommand.write(second, PackageServerToolsCommand.items(root, "v", executable), 1L);

            // Then
            assertThat(Files.mismatch(first, second)).isEqualTo(-1L);
        }
    }

    @Nested
    @DisplayName("executableBit 테스트")
    class ExecutableBitTest {

        @Test
        @DisabledOnOs(value = OS.WINDOWS, disabledReason = "POSIX 권한(rwx)은 리눅스·macOS의 파일 시스템에만 있습니다. Windows는 내용으로 확인합니다(byContent 테스트)")
        @DisplayName("POSIX 권한이 있는 파일 시스템이면 파일의 실행 권한을 그대로 쓴다")
        void executableBit_posix_usesFilePermissions(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir.resolve("repo"));
            Files.writeString(root.resolve("infra/server/host/kasl-plain"), "#!/usr/bin/env bash\n");

            // When
            PackageServerToolsCommand.ExecutableBit executable = PackageServerToolsCommand.executableBit(root);

            // Then
            assertThat(List.of(executable.of(root.resolve("infra/server/tools/kasl-deploy")),
                    executable.of(root.resolve("infra/server/host/kasl-plain")))).containsExactly(true, false);
        }

        @Test
        @DisplayName("POSIX 권한이 없으면(Windows) 내용으로 가린다: 첫 줄이 #!이고 예외 목록에 없으면 실행 파일, git의 기록은 보지 않는다")
        void byContent_shebangAndExceptions_decides(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir.resolve("repo"));
            Files.writeString(root.resolve("infra/server/host/kasl-new"), "#!/usr/bin/env bash\n");
            Files.writeString(root.resolve("infra/server/lib/notes.txt"), "# 메모\n");
            Files.createDirectories(root.resolve("infra/server/host/etc"));
            Files.writeString(root.resolve("infra/server/host/etc/nftables.conf.in"), "#!/usr/sbin/nft -f\n");

            // When
            PackageServerToolsCommand.ExecutableBit executable = PackageServerToolsCommand.byContent(root);

            // Then
            assertThat(List.of(executable.of(root.resolve("infra/server/tools/kasl-deploy")),
                    executable.of(root.resolve("infra/server/host/kasl-new")),
                    executable.of(root.resolve("infra/server/lib/notes.txt")),
                    executable.of(root.resolve("infra/server/host/etc/nftables.conf.in"))))
                    .containsExactly(true, true, false, false);
        }
    }
}
