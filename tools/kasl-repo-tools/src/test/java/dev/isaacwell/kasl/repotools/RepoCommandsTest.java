package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Dispatcher;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * KASL 저장소 명령의 경로 표. 경로를 바꾸면 이 표와 문서를 함께 고친다.
 */
class RepoCommandsTest {

    /** {@code ./kasl-repo --list}에 나오는 저장소 명령의 경로(등록 순서). 숨긴 {@code check expected}는 빠진다. */
    private static final List<String> LISTED = List.of(
            "build",
            "build backend",
            "build frontend",
            "test unit",
            "test unit backend",
            "test unit frontend",
            "format",
            "format backend",
            "format frontend",
            "test ui core",
            "test ui demo",
            "test e2e demo",
            "update dependency-locks",
            "update dependency-locks backend",
            "update dependency-locks frontend",
            "update public-api",
            "test new-site",
            "test upgrade",
            "demo start",
            "demo stop",
            "demo status",
            "demo restart",
            "demo reset",
            "demo dev",
            "styleguide dev",
            "pull images",
            "check all",
            "check os",
            "check leaks",
            "check code",
            "check deploy",
            "check schema-sql",
            "check public-api",
            "check dependency-locks",
            "check dependency-locks backend",
            "check dependency-locks frontend",
            "check pins",
            "check laws",
            "check squashed-schema-sql",
            "doctor",
            "build packages",
            "build public-tree",
            "new site",
            "release freeze",
            "release npm-plan",
            "build manual operator",
            "check manual operator",
            "build server-tools",
            "update password-list");

    private static Context createContext(Path root, OutputStream out) {
        PrintStream stdout = new PrintStream(out, true, StandardCharsets.UTF_8);
        PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
        return new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), stdout, sink, new Cleanups());
    }

    private static List<String> paths(List<Command> commands, boolean withHidden) {
        List<String> paths = new ArrayList<>();
        for (Command command : commands) {
            if (withHidden || !command.hidden()) {
                paths.add(command.name());
            }
        }
        return paths;
    }

    @Nested
    @DisplayName("all 테스트")
    class AllTest {

        @Test
        @DisplayName("저장소 명령의 경로는 표와 같고, 숨긴 명령은 check expected 하나다")
        void all_paths_sameAsTable() {
            // Given
            List<Command> commands = RepoCommands.all();

            // When
            List<String> listed = paths(commands, false);
            List<String> all = paths(commands, true);

            // Then
            assertThat(listed).containsExactlyElementsOf(LISTED);
            assertThat(all).hasSize(LISTED.size() + 1)
                    .contains("check expected");
        }

        @Test
        @DisplayName("경로는 1~3 낱말이고, 사용법은 ./kasl-repo로 시작하며, check로 시작하는 경로는 검사 구역이다")
        void all_eachCommand_pathUsageAndSectionFollowRules() {
            // Given
            List<Command> commands = RepoCommands.all();

            // When, Then
            for (Command command : commands) {
                String[] words = command.name()
                        .split(" ", -1);
                assertThat(words.length).as(command.name())
                        .isBetween(1, 3);
                assertThat(command.usage()).as(command.name())
                        .contains("./kasl-repo " + words[0]);
                assertThat(command.summary()).as(command.name())
                        .isNotBlank()
                        .doesNotContain("scripts/", "kasl-dev");
                if (words[0].equals("check")) {
                    assertThat(command.section()).as(command.name())
                            .isEqualTo(Section.CHECK);
                }
            }
        }
    }

    @Nested
    @DisplayName("--list 테스트")
    class ListTest {

        @Test
        @DisplayName("KASL 저장소의 --list는 한 줄에 경로 하나와 요약을 찍고, 저장소 명령은 표의 순서대로 나온다")
        void list_kasl_printsTablePathsInOrder(@TempDir Path root) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Dispatcher dispatcher = new Dispatcher(KaslDev.PROGRAM, RepoCommands.all());

            // When
            int exit = dispatcher.dispatch(createContext(root, out), "--list");

            // Then
            assertThat(exit).isZero();
            List<String> paths = new ArrayList<>();
            for (String line : out.toString(StandardCharsets.UTF_8)
                    .split("\n", -1)) {
                if (!line.isBlank()) {
                    paths.add(line.split("\\s{2,}", -1)[0]);
                }
            }
            assertThat(paths).containsExactlyElementsOf(LISTED);
        }
    }

    @Nested
    @DisplayName("test ui 그룹 테스트")
    class TestUiGroupTest {

        @Test
        @DisplayName("test ui만 주면 아무것도 돌리지 않고 core·demo를 표준 오류에 찍고 2로 끝난다")
        void dispatch_testUiWithoutSuite_groupHelpUsageExit(@TempDir Path root) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            Dispatcher dispatcher = new Dispatcher(KaslDev.PROGRAM, RepoCommands.all());
            Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(),
                    new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8),
                    new Cleanups());

            // When
            int exit = dispatcher.dispatch(context, "test", "ui");

            // Then
            assertThat(exit).isEqualTo(2);
            assertThat(out.toString(StandardCharsets.UTF_8)).isEmpty();
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("test ui core", "test ui demo");
        }
    }
}
