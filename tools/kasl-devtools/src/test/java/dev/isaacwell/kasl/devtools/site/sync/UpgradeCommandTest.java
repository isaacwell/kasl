package dev.isaacwell.kasl.devtools.site.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.site.SiteFixture;

class UpgradeCommandTest {

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("KASL이 관리하는 파일 맞추기가 통과하면 업그레이드 안내 검사를 이어서 실행하고 그 코드로 끝낸다")
        void run_syncPasses_runsCheck(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            CommandAction sync = (context, args) -> {
                calls.add("sync " + args);
                return Exit.OK;
            };
            CommandAction check = (context, args) -> {
                calls.add("check " + args);
                return Exit.FAIL;
            };

            // When
            int code = new UpgradeCommand(sync, check).run(SiteFixture.createContext(dir, new ByteArrayOutputStream()),
                    List.of());

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(calls).containsExactly("sync []", "check []");
        }

        @Test
        @DisplayName("KASL이 관리하는 파일 맞추기가 실패하면 업그레이드 안내 검사를 실행하지 않는다")
        void run_syncFails_skipsCheck(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            CommandAction sync = (context, args) -> {
                calls.add("sync");
                return Exit.FAIL;
            };
            CommandAction check = (context, args) -> {
                calls.add("check");
                return Exit.OK;
            };

            // When
            int code = new UpgradeCommand(sync, check).run(SiteFixture.createContext(dir, new ByteArrayOutputStream()),
                    List.of());

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(calls).containsExactly("sync");
        }

        @Test
        @DisplayName("--check는 KASL이 관리하는 파일을 비교만 하고 업그레이드 안내 검사를 실행하지 않는다")
        void run_check_comparesOnly(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            CommandAction sync = (context, args) -> {
                calls.add("sync " + args);
                return Exit.OK;
            };
            CommandAction check = (context, args) -> {
                calls.add("check " + args);
                return Exit.OK;
            };

            // When
            int code = new UpgradeCommand(sync, check).run(SiteFixture.createContext(dir, new ByteArrayOutputStream()),
                    List.of("--check"));

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(calls).containsExactly("sync [--check]");
        }

        @Test
        @DisplayName("--diff는 KASL이 관리하는 파일을 맞춘 뒤 업그레이드 안내 검사에 --diff를 넘긴다")
        void run_diff_passesDiffToCheck(@TempDir Path dir) throws Exception {
            // Given
            List<String> calls = new ArrayList<>();
            CommandAction sync = (context, args) -> {
                calls.add("sync " + args);
                return Exit.OK;
            };
            CommandAction check = (context, args) -> {
                calls.add("check " + args);
                return Exit.OK;
            };

            // When
            int code = new UpgradeCommand(sync, check).run(SiteFixture.createContext(dir, new ByteArrayOutputStream()),
                    List.of("--diff"));

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(calls).containsExactly("sync []", "check [--diff]");
        }

        @Test
        @DisplayName("모르는 옵션은 사용법 오류로 끝난다")
        void run_unknownOption_usageError(@TempDir Path dir) {
            // Given
            UpgradeCommand upgrade = new UpgradeCommand((context, args) -> Exit.OK, (context, args) -> Exit.OK);

            // When, Then
            assertThatThrownBy(() -> upgrade.run(SiteFixture.createContext(dir, new ByteArrayOutputStream()), List.of(
                    "--force"))).isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(
                            Exit.USAGE));
        }
    }
}
