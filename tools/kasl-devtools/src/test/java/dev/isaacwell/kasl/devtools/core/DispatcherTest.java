package dev.isaacwell.kasl.devtools.core;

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

class DispatcherTest {

    private static final Set<Workspace.Kind> KASL = EnumSet.of(Workspace.Kind.KASL);
    private static final Set<Workspace.Kind> SITE = EnumSet.of(Workspace.Kind.SITE);
    private static final Set<Workspace.Kind> BOTH = EnumSet.of(Workspace.Kind.KASL, Workspace.Kind.SITE);

    /** 출력을 모으는 환경. */
    private record Captured(Context context, ByteArrayOutputStream out, ByteArrayOutputStream err) {

        String stdout() {
            return out.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n");
        }

        String stderr() {
            return err.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n");
        }
    }

    /** 실행한 명령과 인자를 적는다. */
    private static final class Calls {

        private final List<String> calls = new ArrayList<>();

        CommandAction action(String label) {
            return (context, args) -> {
                calls.add(label + " " + args);
                return Exit.OK;
            };
        }

        List<String> calls() {
            return calls;
        }
    }

    private static Captured createContext(Workspace.Kind kind, Cleanups cleanups) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        Path root = Path.of("")
                .toAbsolutePath();
        Context context = new Context(new Workspace(root, kind), root, Map.of(),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8),
                cleanups);
        return new Captured(context, out, err);
    }

    private static Captured createContext(Workspace.Kind kind) {
        return createContext(kind, new Cleanups());
    }

    private static Command createCommand(String path, Set<Workspace.Kind> kinds, Section section, boolean hidden,
            CommandAction action) {
        return new Command() {
            @Override
            public String name() {
                return path;
            }

            @Override
            public String summary() {
                return path + " 설명";
            }

            @Override
            public String usage() {
                return "사용법: ./kasl " + path + " [인자…]";
            }

            @Override
            public Section section() {
                return section;
            }

            @Override
            public Set<Workspace.Kind> workspaces() {
                return kinds;
            }

            @Override
            public boolean hidden() {
                return hidden;
            }

            @Override
            public int run(Context context, List<String> args) throws Exception {
                return action.run(context, args);
            }
        };
    }

    private static Command createCommand(String path, Set<Workspace.Kind> kinds, CommandAction action) {
        return createCommand(path, kinds, Section.CHECK, false, action);
    }

    private static Command createCommand(String path, CommandAction action) {
        return createCommand(path, KASL, action);
    }

    /** check(그룹이자 명령)와 하위 명령, 명령만 있는 그룹(demo), 숨긴 명령을 가진 KASL 저장소의 등록. */
    private static Dispatcher createRepoDispatcher(Calls calls) {
        return new Dispatcher("./kasl", List.of(
                createCommand("build", KASL, Section.BUILD_TEST, false, calls.action("build")),
                createCommand("check", calls.action("check")),
                createCommand("check all", calls.action("check all")),
                createCommand("check deploy", calls.action("check deploy")),
                createCommand("check expected", KASL, Section.CHECK, true, calls.action("check expected")),
                createCommand("demo app", KASL, Section.RUN, false, calls.action("demo app")),
                createCommand("demo app down", KASL, Section.RUN, false, calls.action("demo app down")),
                createCommand("demo services", KASL, Section.RUN, false, calls.action("demo services")),
                createCommand("new site", KASL, Section.REPO, false, calls.action("new site")),
                createCommand("test e2e", KASL, Section.BUILD_TEST, false, calls.action("repo test e2e")),
                createCommand("test e2e", SITE, Section.BUILD_TEST, false, calls.action("site test e2e")),
                createCommand("release", SITE, Section.RELEASE, false, calls.action("release")),
                createCommand("ops deploy", BOTH, Section.OPS, false, calls.action("ops deploy"))));
    }

    @Nested
    @DisplayName("경로 맞추기 테스트")
    class MatchTest {

        @Test
        @DisplayName("가장 긴 경로가 이기고, 남은 인자를 넘긴다")
        void dispatch_longestPath_wins() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = createRepoDispatcher(calls);

            // When
            int deploy = dispatcher.dispatch(createContext(Workspace.Kind.KASL).context(), "check", "deploy", "--x");
            int check = dispatcher.dispatch(createContext(Workspace.Kind.KASL).context(), "check", "--strict");
            int down = dispatcher.dispatch(createContext(Workspace.Kind.KASL).context(), "demo", "app", "down");

            // Then
            assertThat(List.of(deploy, check, down)).containsOnly(Exit.OK);
            assertThat(calls.calls()).containsExactly("check deploy [--x]", "check [--strict]", "demo app down []");
        }

        @Test
        @DisplayName("하위 명령이 없는 경로는 남은 인자를 모두 넘긴다(-로 시작하지 않아도)")
        void dispatch_leafPath_passesPositionalArgs() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = createRepoDispatcher(calls);

            // When
            int code = dispatcher.dispatch(createContext(Workspace.Kind.KASL).context(), "new", "site", "../my-site",
                    "--yes");

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(calls.calls()).containsExactly("new site [../my-site, --yes]");
        }

        @Test
        @DisplayName("명령의 종료 코드를 그대로 돌려준다")
        void dispatch_command_returnsCode() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);
            Dispatcher dispatcher = new Dispatcher("./kasl", List.of(createCommand("echo", (c, a) -> a.equals(List.of(
                    "down", "--purge")) ? Exit.SKIPPED : 1)));

            // When
            int code = dispatcher.dispatch(captured.context(), "echo", "down", "--purge");

            // Then
            assertThat(code).isEqualTo(Exit.SKIPPED);
        }

        @Test
        @DisplayName("명령 그룹 이름만 주면 그 그룹의 명령을 표준 오류에 찍고 2로 끝난다")
        void dispatch_groupOnly_printsGroupAndReturnsUsage() {
            // Given
            Calls calls = new Calls();
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = createRepoDispatcher(calls).dispatch(captured.context(), "demo");

            // Then
            assertThat(code).isEqualTo(Exit.USAGE);
            assertThat(captured.stdout()).isEmpty();
            assertThat(captured.stderr()).contains("사용법: ./kasl demo <하위 명령>", "demo app", "demo app down",
                    "demo services");
            assertThat(calls.calls()).isEmpty();
        }

        @Test
        @DisplayName("명령보다 긴 그룹이 맞으면(check docs) 앞 명령의 인자로 넘기지 않고 그룹의 명령을 알리며 2로 끝난다")
        void dispatch_groupLongerThanCommand_printsGroupHelp() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = new Dispatcher("./kasl", List.of(createCommand("check", calls.action("check")),
                    createCommand("check docs sample", calls.action("check docs sample"))));
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = dispatcher.dispatch(captured.context(), "check", "docs");

            // Then
            assertThat(code).isEqualTo(Exit.USAGE);
            assertThat(captured.stderr()).contains("사용법: ./kasl check docs <하위 명령>", "check docs sample");
            assertThat(calls.calls()).isEmpty();
        }

        @Test
        @DisplayName("하위 명령이 있는 경로 뒤의 모르는 낱말은 쓸 수 있는 하위 명령(숨긴 것 빼고)을 알리고 2로 끝난다")
        void dispatch_wrongSubcommand_returnsUsage() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = createRepoDispatcher(calls);
            Captured onCommand = createContext(Workspace.Kind.KASL);
            Captured onGroup = createContext(Workspace.Kind.KASL);

            // When
            int commandCode = dispatcher.dispatch(onCommand.context(), "check", "foo");
            int groupCode = dispatcher.dispatch(onGroup.context(), "demo", "foo");

            // Then
            assertThat(commandCode).isEqualTo(Exit.USAGE);
            assertThat(onCommand.stderr()).startsWith("check의 하위 명령이 아닙니다: foo\n")
                    .contains("  사용할 수 있는 것   all, deploy\n", "./kasl help check\n");
            assertThat(groupCode).isEqualTo(Exit.USAGE);
            assertThat(onGroup.stderr()).startsWith("demo의 하위 명령이 아닙니다: foo\n")
                    .contains("  사용할 수 있는 것   app, services\n");
            assertThat(calls.calls()).isEmpty();
        }

        @Test
        @DisplayName("Alias는 고정 인자를 앞에 붙여 대상의 구현에 넘긴다")
        void dispatch_alias_prependsFixedArgs() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = new Dispatcher("./kasl", List.of(new Alias("demo app", calls.action("e2e-real"),
                    List.of("up"), "데모를 실행합니다", Section.RUN, KASL),
                    new Alias("test e2e demo", calls.action(
                            "e2e-real"), List.of("run"), "확인합니다", Section.BUILD_TEST, KASL)));

            // When
            dispatcher.dispatch(createContext(Workspace.Kind.KASL).context(), "demo", "app", "--alt");
            dispatcher.dispatch(createContext(Workspace.Kind.KASL).context(), "test", "e2e", "demo",
                    "--project=webkit");

            // Then
            assertThat(calls.calls()).containsExactly("e2e-real [up, --alt]", "e2e-real [run, --project=webkit]");
        }
    }

    @Nested
    @DisplayName("작업 트리 종류 테스트")
    class KindTest {

        @Test
        @DisplayName("같은 경로가 종류마다 있으면 지금 종류의 것을 실행한다")
        void dispatch_samePathPerKind_runsCurrentKind() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = createRepoDispatcher(calls);

            // When
            dispatcher.dispatch(createContext(Workspace.Kind.KASL).context(), "test", "e2e");
            dispatcher.dispatch(createContext(Workspace.Kind.SITE).context(), "test", "e2e");
            dispatcher.dispatch(createContext(Workspace.Kind.SITE).context(), "ops", "deploy");

            // Then
            assertThat(calls.calls()).containsExactly("repo test e2e []", "site test e2e []", "ops deploy []");
        }

        @Test
        @DisplayName("다른 종류의 명령이면 어디서 쓰는지 알리고 2로 끝난다")
        void dispatch_otherKind_returnsUsage() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = createRepoDispatcher(calls);
            Captured inRepo = createContext(Workspace.Kind.KASL);
            Captured inSite = createContext(Workspace.Kind.SITE);

            // When
            int repoCode = dispatcher.dispatch(inRepo.context(), "release", "build");
            int siteCode = dispatcher.dispatch(inSite.context(), "check", "deploy");

            // Then
            assertThat(repoCode).isEqualTo(Exit.USAGE);
            assertThat(inRepo.stderr()).isEqualTo("이 명령은 사이트 프로젝트에서 사용합니다: ./kasl release\n");
            assertThat(siteCode).isEqualTo(Exit.USAGE);
            assertThat(inSite.stderr()).isEqualTo("이 명령은 KASL 저장소에서 사용합니다: ./kasl check deploy\n");
            assertThat(calls.calls()).isEmpty();
        }

        @Test
        @DisplayName("UNKNOWN에서는 명령을 실행하지 않고 2로 끝나며, help와 --list는 0이다")
        void dispatch_unknownWorkspace_onlyHelpAndList() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = createRepoDispatcher(calls);
            Captured run = createContext(Workspace.Kind.UNKNOWN);
            Captured help = createContext(Workspace.Kind.UNKNOWN);
            Captured list = createContext(Workspace.Kind.UNKNOWN);

            // When
            int runCode = dispatcher.dispatch(run.context(), "build");
            int helpCode = dispatcher.dispatch(help.context(), "help");
            int listCode = dispatcher.dispatch(list.context(), "--list");

            // Then
            assertThat(runCode).isEqualTo(Exit.USAGE);
            assertThat(run.stderr()).startsWith("저장소 루트를 찾지 못했습니다.");
            assertThat(helpCode).isEqualTo(Exit.OK);
            assertThat(help.stdout()).contains("저장소 밖이라 모든 명령을 표시합니다", "build", "release");
            assertThat(listCode).isEqualTo(Exit.OK);
            assertThat(list.stdout()).contains("build", "release");
            assertThat(calls.calls()).isEmpty();
        }
    }

    @Nested
    @DisplayName("모르는 명령 테스트")
    class UnknownTest {

        @Test
        @DisplayName("모르는 명령은 알림과 목록 안내를 찍고 2로 끝난다")
        void dispatch_unknownCommand_returnsUsage() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = createRepoDispatcher(new Calls()).dispatch(captured.context(), "zzzzzz");

            // Then
            assertThat(code).isEqualTo(Exit.USAGE);
            assertThat(captured.stderr()).isEqualTo("모르는 명령입니다: zzzzzz\n명령 목록: ./kasl help\n");
        }

        @Test
        @DisplayName("하이픈으로 이은 이름은 -를 빈칸으로 보고 비슷한 명령을 제안한다")
        void dispatch_oldHyphenName_suggestsPath() {
            // Given
            Captured hyphen = createContext(Workspace.Kind.KASL);
            Captured typo = createContext(Workspace.Kind.KASL);
            Dispatcher dispatcher = createRepoDispatcher(new Calls());

            // When
            int hyphenCode = dispatcher.dispatch(hyphen.context(), "check-all");
            int typoCode = dispatcher.dispatch(typo.context(), "biuld");

            // Then
            assertThat(hyphenCode).isEqualTo(Exit.USAGE);
            assertThat(hyphen.stderr()).contains("모르는 명령입니다: check-all\n비슷한 명령: check all\n");
            assertThat(typoCode).isEqualTo(Exit.USAGE);
            assertThat(typo.stderr()).contains("비슷한 명령: build\n");
        }

        @Test
        @DisplayName("숨긴 명령과 다른 종류의 명령은 제안하지 않는다")
        void dispatch_hiddenOrOtherKind_notSuggested() {
            // Given
            Captured hidden = createContext(Workspace.Kind.KASL);
            Captured otherKind = createContext(Workspace.Kind.SITE);
            Dispatcher dispatcher = createRepoDispatcher(new Calls());

            // When
            dispatcher.dispatch(hidden.context(), "check-expectd");
            dispatcher.dispatch(otherKind.context(), "biuld");

            // Then
            assertThat(hidden.stderr()).doesNotContain("check expected");
            assertThat(otherKind.stderr()).doesNotContain("비슷한 명령");
        }

        @Test
        @DisplayName("편집 거리는 레벤시테인 거리다")
        void distance_levenshtein() {
            // When, Then
            assertThat(Dispatcher.distance("biuld", "build")).isEqualTo(2);
            assertThat(Dispatcher.distance("check all", "check all")).isZero();
            assertThat(Dispatcher.distance("", "run")).isEqualTo(3);
            assertThat(Dispatcher.distance("tset", "test")).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("도움말과 목록 테스트")
    class HelpTest {

        @Test
        @DisplayName("인자가 없으면 사람용 목록을 표준 오류에 찍고 2로 끝난다")
        void dispatch_noArgs_overviewToStderr() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = createRepoDispatcher(new Calls()).dispatch(captured.context());

            // Then
            assertThat(code).isEqualTo(Exit.USAGE);
            assertThat(captured.stdout()).isEmpty();
            assertThat(captured.stderr()).startsWith("사용법: ./kasl <명령>")
                    .contains("빌드와 테스트\n");
        }

        @Test
        @DisplayName("help, --help, -h는 같은 목록을 표준 출력에 찍고 0으로 끝난다")
        void dispatch_help_overviewToStdout() {
            // Given
            Dispatcher dispatcher = createRepoDispatcher(new Calls());
            Captured none = createContext(Workspace.Kind.KASL);
            dispatcher.dispatch(none.context());

            for (String arg : List.of("help", "--help", "-h")) {
                Captured captured = createContext(Workspace.Kind.KASL);

                // When
                int code = dispatcher.dispatch(captured.context(), arg);

                // Then
                assertThat(code).as(arg)
                        .isEqualTo(Exit.OK);
                assertThat(captured.stderr()).as(arg)
                        .isEmpty();
                assertThat(captured.stdout()).as(arg)
                        .isEqualTo(none.stderr());
            }
        }

        @Test
        @DisplayName("경로 바로 뒤의 --help, -h는 명령을 실행하지 않고 사용법을 표준 출력에 찍는다")
        void dispatch_pathThenHelp_printsUsage() {
            // Given
            Calls calls = new Calls();
            Dispatcher dispatcher = createRepoDispatcher(calls);
            Captured help = createContext(Workspace.Kind.KASL);
            Captured shortHelp = createContext(Workspace.Kind.KASL);
            Captured viaHelp = createContext(Workspace.Kind.KASL);

            // When
            int code = dispatcher.dispatch(help.context(), "check", "deploy", "--help");
            int shortCode = dispatcher.dispatch(shortHelp.context(), "check", "deploy", "-h");
            int viaCode = dispatcher.dispatch(viaHelp.context(), "help", "check", "deploy");

            // Then
            assertThat(List.of(code, shortCode, viaCode)).containsOnly(Exit.OK);
            assertThat(help.stdout()).isEqualTo(
                    "./kasl check deploy: check deploy 설명\n\n사용법: ./kasl check deploy [인자…]\n");
            assertThat(shortHelp.stdout()).isEqualTo(help.stdout());
            assertThat(viaHelp.stdout()).isEqualTo(help.stdout());
            assertThat(calls.calls()).isEmpty();
        }

        @Test
        @DisplayName("help <명령 그룹>은 숨긴 명령까지 그룹의 모든 명령을 보인다")
        void dispatch_helpGroup_includesHidden() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = createRepoDispatcher(new Calls()).dispatch(captured.context(), "help", "check");

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(captured.stdout()).contains("  check           check 설명\n", "  check all       check all 설명\n",
                    "  check expected  check expected 설명\n");
        }

        @Test
        @DisplayName("help에 모르는 경로를 주면 2로 끝난다")
        void dispatch_helpUnknown_returnsUsage() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = createRepoDispatcher(new Calls()).dispatch(captured.context(), "help", "nope");

            // Then
            assertThat(code).isEqualTo(Exit.USAGE);
            assertThat(captured.stderr()).startsWith("모르는 명령입니다: nope\n");
        }

        @Test
        @DisplayName("--list는 한 줄에 경로 하나와 설명을 찍는다: 지금 종류의 것만, 숨긴 것은 빼고, 접지 않는다")
        void dispatch_list_onePathPerLine() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = createRepoDispatcher(new Calls()).dispatch(captured.context(), "--list");

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(captured.stdout()).isEqualTo("""
                    build          build 설명
                    check          check 설명
                    check all      check all 설명
                    check deploy   check deploy 설명
                    demo app       demo app 설명
                    demo app down  demo app down 설명
                    demo services  demo services 설명
                    new site       new site 설명
                    test e2e       test e2e 설명
                    ops deploy     ops deploy 설명
                    """);
        }

        @Test
        @DisplayName("--list --all은 다른 종류의 명령도 찍고 어디서 쓰는지 붙인다")
        void dispatch_listAll_marksOtherKinds() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = createRepoDispatcher(new Calls()).dispatch(captured.context(), "--list", "--all");

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(captured.stdout()).contains("test e2e       test e2e 설명\n",
                    "test e2e       test e2e 설명  (사이트 프로젝트에서)\n", "release        release 설명  (사이트 프로젝트에서)\n",
                    "ops deploy     ops deploy 설명\n")
                    .doesNotContain("check expected");
        }

        @Test
        @DisplayName("--list 뒤의 모르는 인자는 2다")
        void dispatch_listWithUnknownArg_returnsUsage() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);

            // When
            int code = createRepoDispatcher(new Calls()).dispatch(captured.context(), "--list", "--bogus");

            // Then
            assertThat(code).isEqualTo(Exit.USAGE);
        }

        @Test
        @DisplayName("사람용 목록은 구역 차례로 모으고, 한 구역의 명령 그룹이 많으면 하위 명령을 한 줄로 접는다")
        void overview_sectionsAndFolding_snapshot() {
            // Given
            List<Command> commands = new ArrayList<>();
            commands.add(createCommand("doctor", KASL, Section.REPO, false, (c, a) -> 0));
            commands.add(createCommand("build", KASL, Section.BUILD_TEST, false, (c, a) -> 0));
            commands.add(createCommand("test unit", KASL, Section.BUILD_TEST, false, (c, a) -> 0));
            commands.add(createCommand("check", KASL, Section.CHECK, false, (c, a) -> 0));
            for (String sub : List.of("leaks", "deploy", "migrations", "template", "upgrade")) {
                commands.add(createCommand("check " + sub, KASL, Section.CHECK, false, (c, a) -> 0));
            }
            commands.add(createCommand("check expected", KASL, Section.CHECK, true, (c, a) -> 0));
            commands.add(createCommand("release", SITE, Section.RELEASE, false, (c, a) -> 0));
            Dispatcher dispatcher = new Dispatcher("./kasl", commands);

            // When
            String overview = dispatcher.overview(Workspace.Kind.KASL);

            // Then
            assertThat(overview).isEqualTo("""
                    사용법: ./kasl <명령> [인자…]   (Windows 명령 프롬프트: kasl <명령>)
                            ./kasl help <명령>   명령의 자세한 사용법
                            ./kasl --list        명령 목록(한 줄에 하나)

                    빌드와 테스트
                      build              build 설명
                      test unit          test unit 설명

                    검사
                      check              check 설명
                      check <하위 명령>  leaks, deploy, migrations, template, upgrade

                    KASL 저장소 관리
                      doctor             doctor 설명
                    """);
        }
    }

    @Nested
    @DisplayName("오류 처리 테스트")
    class ErrorTest {

        @Test
        @DisplayName("DevToolException은 알림 한 줄을 표준 오류에 찍고 그 종료 코드로 끝난다")
        void dispatch_devToolException_printsMessageAndCode() {
            // Given
            Captured captured = createContext(Workspace.Kind.KASL);
            Dispatcher dispatcher = new Dispatcher("./kasl", List.of(createCommand("die", (c, a) -> {
                throw new DevToolException(4, "검증 실패");
            })));

            // When
            int code = dispatcher.dispatch(captured.context(), "die");

            // Then
            assertThat(code).isEqualTo(4);
            assertThat(captured.stderr()).isEqualTo("검증 실패\n");
        }

        @Test
        @DisplayName("명령이 실패해도 등록한 정리를 돌린다")
        void dispatch_failingCommand_runsCleanups() {
            // Given
            Cleanups cleanups = new Cleanups();
            StringBuilder ran = new StringBuilder();
            Captured captured = createContext(Workspace.Kind.KASL, cleanups);
            Dispatcher dispatcher = new Dispatcher("./kasl", List.of(createCommand("fail", (c, a) -> {
                c.cleanups()
                        .register("내리기", () -> ran.append("down"));
                throw DevToolException.fail("멈춤");
            })));

            // When
            dispatcher.dispatch(captured.context(), "fail");

            // Then
            assertThat(ran).hasToString("down");
        }
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("(경로, 종류)가 겹치는 명령은 받지 않고, 종류가 다르면 같은 경로를 받는다")
        void constructor_duplicatePathAndKind_throws() {
            // Given
            List<Command> same = List.of(createCommand("test e2e", BOTH, (c, x) -> 0), createCommand("test e2e",
                    SITE, (c, x) -> 0));
            List<Command> differentKinds = List.of(createCommand("test e2e", KASL, (c, x) -> 0), createCommand(
                    "test e2e", SITE, (c, x) -> 0));

            // When, Then
            assertThatThrownBy(() -> new Dispatcher("./kasl", same)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("명령이 겹칩니다: test e2e (사이트 프로젝트)");
            assertThat(new Dispatcher("./kasl", differentKinds).commands()).hasSize(2);
        }

        @Test
        @DisplayName("경로 형식이 틀리거나 help이면 받지 않는다")
        void constructor_invalidPath_throws() {
            // When, Then
            for (String path : List.of("", "Check", "check  all", "a b c d", "-x", "check --all", "help", "help me")) {
                assertThatThrownBy(() -> new Dispatcher("./kasl", List.of(createCommand(path, (c, x) -> 0)))).as(path)
                        .isInstanceOf(IllegalArgumentException.class);
            }
        }

        @Test
        @DisplayName("작업 트리 종류가 비었거나 UNKNOWN이 있으면 받지 않는다")
        void constructor_badWorkspaces_throws() {
            // When, Then
            assertThatThrownBy(() -> new Dispatcher("./kasl", List.of(createCommand("a", EnumSet.noneOf(
                    Workspace.Kind.class), (c, x) -> 0)))).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new Dispatcher("./kasl", List.of(createCommand("a", EnumSet.of(
                    Workspace.Kind.SITE, Workspace.Kind.UNKNOWN), (c, x) -> 0)))).isInstanceOf(
                            IllegalArgumentException.class);
        }
    }
}
