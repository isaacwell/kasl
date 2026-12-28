package dev.isaacwell.kasl.devtools.release;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** check code: 도구에 넘길 파일 고르기. */
class SiteScanTest {

    @Nested
    @DisplayName("shellFiles 테스트")
    class ShellFilesTest {

        @Test
        @DisplayName("*.sh와 첫 64바이트에 sh·bash shebang이 있는 파일만 고르고 없는 파일은 뺀다")
        void shellFiles_mixed_picksShellScripts(@TempDir Path root) throws IOException {
            // Given
            Files.writeString(root.resolve("a.sh"), "echo\n");
            Files.writeString(root.resolve("tool"), "#!/usr/bin/env bash\necho\n");
            Files.writeString(root.resolve("posix"), "#!/bin/sh\n");
            Files.writeString(root.resolve("py"), "#!/usr/bin/env python3\n");
            Files.writeString(root.resolve("fish"), "#!/usr/bin/fish\n");
            Files.writeString(root.resolve("late"), "x".repeat(70) + "\n#!/bin/sh\n");

            // When
            List<String> found = SiteScan.shellFiles(root,
                    List.of("a.sh", "tool", "posix", "py", "fish", "late", "gone.sh"));

            // Then
            assertThat(found).containsExactly("a.sh", "tool", "posix");
        }
    }

    @Nested
    @DisplayName("migrations 테스트")
    class MigrationsTest {

        @Test
        @DisplayName("첫 줄이 점검 표시인 파일은 squawk에 넘기지 않는다(CRLF도)")
        void migrations_maintenanceMark_skipped(@TempDir Path root) throws IOException {
            // Given
            Files.writeString(root.resolve("V1__a.sql"), "CREATE TABLE a (id bigint);\n");
            Files.writeString(root.resolve("V2__b.sql"), "-- kasl:maintenance-required\nALTER TABLE a ADD x int;\n");
            Files.writeString(root.resolve("V3__c.sql"),
                    "-- kasl:maintenance-required\r\nALTER TABLE a ADD y int;\r\n");

            // When
            List<String> found = SiteScan.migrations(root, List.of("V1__a.sql", "V2__b.sql", "V3__c.sql"));

            // Then
            assertThat(found).containsExactly("V1__a.sql");
        }
    }
}
