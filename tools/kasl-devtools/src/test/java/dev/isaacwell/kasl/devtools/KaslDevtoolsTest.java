package dev.isaacwell.kasl.devtools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandProvider;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Dispatcher;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/** 진입점의 명령 모으기. */
class KaslDevtoolsTest {

    /**
     * 프레임워크 제공자가 등록하는 사이트 경로(등록 차례, {@code --list}의 차례).
     */
    static final String[] SITE_PATHS = {"build", "build backend", "build frontend", "test unit",
            "test unit backend", "test unit frontend", "format", "format backend", "format frontend",
            "test e2e", "update dependency-locks", "update dependency-locks backend",
            "update dependency-locks frontend", "start", "stop", "status", "restart", "reset", "dev", "pull images",
            "build image", "check image", "check leaks", "check code", "check all", "site init", "site customize",
            "site conditions", "new feature", "extract samples",
            "upgrade", "release build", "release scan", "release verify", "release load", "sbom find",
            "sbom scan"};

    private static Command createCommand(String name, String summary) {
        return new Command() {

            @Override
            public String name() {
                return name;
            }

            @Override
            public String summary() {
                return summary;
            }

            @Override
            public Section section() {
                return Section.SITE;
            }

            @Override
            public Set<Workspace.Kind> workspaces() {
                return EnumSet.of(Workspace.Kind.SITE);
            }

            @Override
            public int run(Context context, List<String> args) {
                return 0;
            }
        };
    }

    private static Context createContext(Workspace.Kind kind, ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(Path.of("."), kind), Path.of("."), Map.of(), stream, stream, new Cleanups());
    }

    @Nested
    @DisplayName("commands 테스트")
    class CommandsTest {

        private static CommandProvider createProvider(int order, String... names) {
            List<Command> commands = new ArrayList<>();
            for (String name : names) {
                commands.add(createCommand(name, "p" + order));
            }
            return new CommandProvider() {

                @Override
                public List<Command> commands() {
                    return commands;
                }

                @Override
                public int order() {
                    return order;
                }
            };
        }

        @Test
        @DisplayName("이 모듈만 있으면 ServiceLoader로 프레임워크 제공자만 찾는다: 빌드·테스트·실행, 검사, 사이트 관리, 릴리스 차례의 사이트 경로")
        void commands_frameworkOnly_siteAndRelease() {
            // When, Then
            assertThat(KaslDevtools.commands()).extracting(Command::name)
                    .containsExactly(SITE_PATHS);
        }

        @Test
        @DisplayName("프레임워크 명령은 모두 사이트 저장소의 명령이라 KASL 저장소의 --list에는 없고 사이트의 --list에는 한 줄에 하나씩 있다")
        void commands_framework_siteOnly() {
            // Given
            Dispatcher dispatcher = new Dispatcher(KaslDevtools.PROGRAM, KaslDevtools.commands());
            ByteArrayOutputStream siteOut = new ByteArrayOutputStream();
            ByteArrayOutputStream repoOut = new ByteArrayOutputStream();

            // When
            int siteCode = dispatcher.dispatch(createContext(Workspace.Kind.SITE, siteOut), "--list");
            int repoCode = dispatcher.dispatch(createContext(Workspace.Kind.KASL, repoOut), "--list");

            // Then
            assertThat(List.of(siteCode, repoCode)).containsOnly(0);
            assertThat(KaslDevtools.commands()).allMatch(command -> command.workspaces()
                    .equals(Set.of(Workspace.Kind.SITE)));
            assertThat(siteOut.toString(StandardCharsets.UTF_8)
                    .lines()
                    .map(line -> line.split("\\s{2,}", -1)[0])).containsExactly(SITE_PATHS);
            assertThat(repoOut.toString(StandardCharsets.UTF_8)).isEmpty();
        }

        @Test
        @DisplayName("제공자는 order 순으로 잇는다(프레임워크 0이 권장 인프라 100보다 앞)")
        void commands_providers_sortedByOrder() {
            // Given
            List<CommandProvider> providers = List.of(createProvider(100, "deploy"), createProvider(0, "services"));

            // When
            List<Command> commands = KaslDevtools.commands(providers);

            // Then
            assertThat(commands).extracting(Command::name)
                    .containsExactly("services", "deploy");
        }

        @Test
        @DisplayName("두 제공자의 명령이 (경로, 작업 트리 종류)로 겹치면 진입점이 받지 않는다")
        void commands_duplicateAcrossProviders_rejected() {
            // Given
            List<Command> commands = KaslDevtools.commands(List.of(createProvider(0, "release"), createProvider(100,
                    "release")));

            // When, Then
            assertThatThrownBy(() -> new Dispatcher(KaslDevtools.PROGRAM, commands)).isInstanceOf(
                    IllegalArgumentException.class)
                    .hasMessage("명령이 겹칩니다: release (사이트 프로젝트)");
        }
    }

    @Nested
    @DisplayName("unknownCommandHint 테스트")
    class UnknownCommandHintTest {

        @Test
        @DisplayName("kaslInfra=none인 사이트만 모르는 명령에 권장 인프라 안내를 덧붙인다")
        void unknownCommandHint_none_mentionsKaslInfra() {
            // When, Then
            assertThat(KaslDevtools.unknownCommandHint("none")).contains("kaslInfra=none")
                    .contains("kaslInfra=recommended");
            assertThat(KaslDevtools.unknownCommandHint("recommended")).isNull();
            assertThat(KaslDevtools.unknownCommandHint(null)).isNull();
        }

        @Test
        @DisplayName("안내가 있으면 모르는 명령 줄 다음에 찍고 종료 코드는 2다")
        void dispatch_unknownWithHint_printsHint() {
            // Given
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            PrintStream stream = new PrintStream(err, true, StandardCharsets.UTF_8);
            Context context = new Context(new Workspace(Path.of("."), Workspace.Kind.SITE), Path.of("."), Map.of(),
                    stream, stream, new Cleanups());
            Dispatcher dispatcher = new Dispatcher(KaslDevtools.PROGRAM, List.of(),
                    KaslDevtools.unknownCommandHint("none"));

            // When
            int code = dispatcher.dispatch(context, "deploy");

            // Then
            assertThat(code).isEqualTo(2);
            assertThat(err.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n"))
                    .isEqualTo("모르는 명령입니다: deploy\n" + GuideText.fold(KaslDevtools.NONE_HINT)
                            + "\n명령 목록: ./kasl help\n");
        }
    }
}
