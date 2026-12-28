package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.KaslDevtools;
import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Dispatcher;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;

class DevServicesCommandTest {

    private static Context createContext(Path root, Map<String, String> env) {
        PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
        return new Context(new Workspace(root, Workspace.Kind.KASL), root, env, sink, sink, new Cleanups());
    }

    @Nested
    @DisplayName("settings 테스트")
    class SettingsTest {

        @Test
        @DisplayName("KASL 저장소의 개발용 컨테이너(demo start --no-app)는 기본값(demo, 도구의 개발 이미지 목록, 코어의 부트스트랩 SQL)을 쓴다")
        void settings_noEnv_usesKaslRepoDefaults(@TempDir Path root) {
            // Given
            Context context = createContext(root, Map.of());

            // When
            ServicesSettings settings = DevServicesCommand.settings(context);

            // Then
            assertThat(settings.site()).isEqualTo("demo");
            assertThat(settings.imagesEnv()).isNull();
            assertThat(settings.stateFile()).isEqualTo(root.resolve("build/dev-services/demo.env"));
            assertThat(settings.bootstrapSql())
                    .isEqualTo(root.resolve("backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql"));
        }

        @Test
        @DisplayName("e2e-real처럼 사이트 코드와 상태 폴더를 환경 변수로 바꿀 수 있다")
        void settings_envOverrides_areApplied(@TempDir Path root) {
            // Given
            Context context = createContext(root,
                    Map.of("KASL_DEV_SITE", "demoe2e", "KASL_DEV_STATE_DIR", root.resolve("build/e2e-real")
                            .toString()));

            // When
            ServicesSettings settings = DevServicesCommand.settings(context);

            // Then
            assertThat(settings.stateFile()).isEqualTo(root.resolve("build/e2e-real/demoe2e.env"));
            assertThat(settings.site()).isEqualTo("demoe2e");
        }

        @Test
        @DisplayName("컨테이너·볼륨 이름에는 작업 트리 id를 붙여 다른 작업 트리와 겹치지 않는다")
        void settings_twoCheckouts_useDifferentContainerNames(@TempDir Path parent) {
            // Given
            Path first = parent.resolve("kasl");
            Path second = parent.resolve("kasl-worktree");
            Map<String, String> env = Map.of("KASL_DEV_SITE", "demoe2e");

            // When
            ServicesSettings one = DevServicesCommand.settings(createContext(first, env));
            ServicesSettings again = DevServicesCommand.settings(createContext(first, env));
            ServicesSettings other = DevServicesCommand.settings(createContext(second, env));

            // Then
            assertThat(one.dbContainer()).isEqualTo("demoe2e-" + CheckoutId.of(first) + "-dev-db");
            assertThat(one.dbVolume()).isEqualTo("demoe2e-" + CheckoutId.of(first) + "-dev-db-data");
            assertThat(again.dbContainer()).isEqualTo(one.dbContainer());
            assertThat(other.dbContainer()).isNotEqualTo(one.dbContainer());
            assertThat(other.imagingContainer()).isNotEqualTo(one.imagingContainer());
            assertThat(one.site()).isEqualTo("demoe2e");
        }

        @Test
        @DisplayName("KASL_DEV_NAME_SUFFIX를 주면 같은 작업 트리·같은 사이트 코드라도 이름이 갈린다(실제 서버 E2E의 스택)")
        void settings_nameSuffix_separatesNamesInSameCheckout(@TempDir Path root) {
            // Given
            Map<String, String> plain = Map.of("KASL_DEV_SITE", "demoe2e", "KASL_DEV_NAME_SUFFIX", "");
            Map<String, String> webkit = Map.of("KASL_DEV_SITE", "demoe2e", "KASL_DEV_NAME_SUFFIX", "webkit");

            // When
            ServicesSettings one = DevServicesCommand.settings(createContext(root, plain));
            ServicesSettings other = DevServicesCommand.settings(createContext(root, webkit));

            // Then
            assertThat(one.dbContainer()).isEqualTo("demoe2e-" + CheckoutId.of(root) + "-dev-db");
            assertThat(other.dbContainer()).isEqualTo("demoe2e-" + CheckoutId.of(root) + "-webkit-dev-db");
            assertThat(other.dbVolume()).isEqualTo("demoe2e-" + CheckoutId.of(root) + "-webkit-dev-db-data");
            assertThat(other.imagingContainer()).isNotEqualTo(one.imagingContainer());
            assertThat(other.site()).isEqualTo("demoe2e");
        }

        @Test
        @DisplayName("이름 조각의 모양이 틀리면 사용법 오류(2)다")
        void names_badSuffix_usageError() {
            // When / Then
            for (String bad : List.of("WebKit", "-webkit", "web kit", "a".repeat(21), "웹킷")) {
                assertThatThrownBy(() -> DevServicesCommand.names("demoe2e-1a2b3c4d", bad))
                        .isInstanceOf(DevToolException.class)
                        .extracting(e -> ((DevToolException) e).exitCode())
                        .isEqualTo(Exit.USAGE);
            }
        }
    }

    @Nested
    @DisplayName("RepoCommands.all 테스트")
    class AllTest {

        @Test
        @DisplayName("kasl-devtools의 명령과 함께 이어도 KASL 저장소에서는 모든 저장소 경로가 이 저장소의 명령으로 찾아지고, 사이트에서는 저장소 명령이 보이지 않는다")
        void all_withDevtoolsCommands_repoPathsResolveToRepoCommandsInKasl() {
            // Given
            List<Command> repo = RepoCommands.all();
            List<Command> all = new ArrayList<>(KaslDevtools.commands());
            all.addAll(repo);

            // When
            Dispatcher dispatcher = new Dispatcher(KaslDevtools.PROGRAM, all);

            // Then
            assertThat(repo).allMatch(command -> command.workspaces()
                    .equals(Set.of(Workspace.Kind.KASL)));
            for (Command command : repo) {
                assertThat(dispatcher.command(command.name(), Workspace.Kind.KASL)).get()
                        .isSameAs(command);
            }
            assertThat(dispatcher.command("demo start", Workspace.Kind.KASL)).isPresent();
            assertThat(dispatcher.command("check schema-sql", Workspace.Kind.SITE)).isEmpty();
            assertThat(dispatcher.command("new site", Workspace.Kind.SITE)).isEmpty();
        }
    }
}
