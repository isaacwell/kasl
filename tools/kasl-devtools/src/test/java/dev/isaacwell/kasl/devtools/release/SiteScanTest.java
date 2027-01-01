package dev.isaacwell.kasl.devtools.release;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.codecheck.SquawkSamples;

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

    @Nested
    @DisplayName("스키마 변경 표시 테스트")
    class MarksTest {

        @Test
        @DisplayName("점검 표시도 이유가 있는 호환 표시도 없는 파일만 고른다")
        void undeclared_marks_onlyWithoutMark(@TempDir Path root) throws IOException {
            // Given
            Files.writeString(root.resolve("V1__a.sql"), "SELECT 1;\n");
            Files.writeString(root.resolve("V2__b.sql"), "-- kasl:maintenance-required\nSELECT 1;\n");
            Files.writeString(root.resolve("V3__c.sql"),
                    "-- kasl:compatible-with-previous-app: 새 테이블뿐이다\r\nSELECT 1;\n");
            Files.writeString(root.resolve("V4__d.sql"), "-- kasl:compatible-with-previous-app: \nSELECT 1;\n");

            // When
            List<String> found = SiteScan.undeclared(root, List.of("V1__a.sql", "V2__b.sql", "V3__c.sql",
                    "V4__d.sql"));

            // Then
            assertThat(found).containsExactly("V1__a.sql", "V4__d.sql");
        }

        @Test
        @DisplayName("squawk의 무시 주석이 있는 파일을 찾는다")
        void ignoringSquawk_comment_found(@TempDir Path root) throws IOException {
            // Given
            Files.writeString(root.resolve("V1__a.sql"), "SELECT 1;\n");
            Files.writeString(root.resolve("V2__b.sql"),
                    "-- squawk-ignore ban-drop-column\nALTER TABLE a DROP COLUMN b;\n");

            // When & Then
            assertThat(SiteScan.ignoringSquawk(root, List.of("V1__a.sql", "V2__b.sql"))).containsExactly("V2__b.sql");
        }

        @Test
        @DisplayName("deploy/site.conf가 blue-green을 선택한 사이트만 무중단 배포로 본다(파일이 없으면 아니다)")
        void blueGreen_siteConf_readsStrategy(@TempDir Path root) throws IOException {
            // Given
            boolean without = SiteScan.blueGreen(root);
            Files.createDirectories(root.resolve("deploy"));
            Files.writeString(root.resolve("deploy/site.conf"), "DEPLOY_STRATEGY=single\n");
            boolean single = SiteScan.blueGreen(root);
            Files.writeString(root.resolve("deploy/site.conf"), "DEPLOY_STRATEGY=\"blue-green\"\n");

            // When & Then
            assertThat(without).isFalse();
            assertThat(single).isFalse();
            assertThat(SiteScan.blueGreen(root)).isTrue();
        }
    }

    @Nested
    @DisplayName("SquawkSamples 테스트")
    class SquawkSamplesTest {

        @Test
        @DisplayName("자기 견본에서 찾지 못한 규칙을 알린다(다른 견본에서 찾은 것은 세지 않는다)")
        void missed_ruleOnOtherSample_reported() {
            // Given
            Map<String, String> samples = Map.of("ban-drop-column", "a", "ban-drop-table", "b");
            String output = """
                    ban-drop-column.sql:1:1: warning: ban-drop-column 설명
                    ban-drop-column.sql:1:1: warning: ban-drop-table 설명
                    """;

            // When & Then
            assertThat(SquawkSamples.missed(samples, output)).containsExactly("ban-drop-table");
        }
    }
}
