package dev.isaacwell.kasl.devtools.site.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.PrintStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.WorkTreeId;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/** 개발용 컨테이너의 순수한 부분(설정, 상태 파일, 명령줄). 컨테이너는 띄우지 않는다. */
class ServicesTest {

    private static Context createContext(Path root, Map<String, String> env) {
        PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, env, sink, sink, new Cleanups());
    }

    private static ServicesSettings createSettings(Path stateDir) {
        return new ServicesSettings("demo", "demo", null, stateDir, Path.of("bootstrap.sql"), null);
    }

    @Nested
    @DisplayName("ServicesSettings.forSite 테스트")
    class ForSiteTest {

        @Test
        @DisplayName("사이트 코드는 application.yaml의 kasl.site.code에서 읽고 이미지는 도구의 목록, 경로는 사이트 프로젝트의 기본값을 쓴다")
        void forSite_applicationYaml_usesSiteDefaults(@TempDir Path root) throws IOException {
            // Given
            Path yaml = root.resolve("backend/src/main/resources/application.yaml");
            Files.createDirectories(yaml.getParent());
            Files.writeString(yaml, "kasl:\n  site:\n    # 사이트 코드\n    code: \"church\"\n    base-url: https://x\n");
            Files.createDirectories(root.resolve("deploy"));
            Files.writeString(root.resolve("deploy/site.conf"), "SITE=other\n");

            // When
            ServicesSettings settings = ServicesSettings.forSite(createContext(root, Map.of()));

            // Then
            assertThat(settings.site()).isEqualTo("church");
            assertThat(settings.imagesEnv()).isNull();
            assertThat(settings.stateFile()).isEqualTo(root.resolve("build/dev-services/church.env"));
            assertThat(settings.bootstrapSql()).isEqualTo(root.resolve("backend/build/kasl/bootstrap/bootstrap.sql"));
        }

        @Test
        @DisplayName("환경 변수가 기본값을 바꾸고 상대 경로는 작업 폴더에 대해 푼다")
        void forSite_envOverrides_resolveAgainstCwd(@TempDir Path root) {
            // Given
            Map<String, String> env = Map.of("KASL_DEV_SITE", "demoe2e", "KASL_DEV_STATE_DIR", "build/e2e-real",
                    "KASL_DEV_MAIL_IMAGE", "x@sha256:1");

            // When
            ServicesSettings settings = ServicesSettings.forSite(createContext(root, env));

            // Then
            assertThat(settings.pgpassFile()).isEqualTo(root.resolve("build/e2e-real/.demoe2e.pgpass"));
            assertThat(settings.mailImage()).isEqualTo("x@sha256:1");
            assertThat(settings.dbContainer()).isEqualTo("demoe2e-" + WorkTreeId.of(root) + "-dev-db");
            assertThat(settings.dbVolume()).isEqualTo("demoe2e-" + WorkTreeId.of(root) + "-dev-db-data");
        }

        @Test
        @DisplayName("사이트 코드를 알 수 없거나 형식이 틀리면 환경 변수로 지정하라고 알리고 멈춘다")
        void forSite_badSiteCode_fails(@TempDir Path root) {
            // Given
            Context context = createContext(root, Map.of("KASL_DEV_SITE", "Demo-1"));

            // When, Then
            assertThatThrownBy(() -> ServicesSettings.forSite(context)).isInstanceOf(DevToolException.class)
                    .hasMessage("사이트 코드를 알 수 없습니다. KASL_DEV_SITE 환경 변수로 지정하세요");
        }
    }

    @Nested
    @DisplayName("StateFile.lines 테스트")
    class StateFileLinesTest {

        @Test
        @DisplayName("상태 파일에 정해진 줄을 정해진 순서로 쓰고, 앱이 메일을 보낼 SMTP와 받은 메일의 화면 주소가 늘 있다")
        void lines_state_writesFixedOrder() {
            // Given
            StateFile state = new StateFile("demo", "15432", "apppw", "migpw", "18080", "18181",
                    new StateFile.MailPorts("11025", "18025"), "superpw");

            // When
            List<String> lines = state.lines();

            // Then
            assertThat(lines).containsExactly(
                    "# 개발용 컨테이너(start --no-app, start, dev)가 만든 파일. 개발 PC에서 앱에 주는 환경 변수다. 저장소에 추가하지 않는다.",
                    "KASL_ENVIRONMENT=development",
                    "SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:15432/demo?currentSchema=site",
                    "SPRING_DATASOURCE_USERNAME=app", "SPRING_DATASOURCE_PASSWORD=apppw", "KASL_MIGRATE_PASSWORD=migpw",
                    "KASL_IMAGING_BASEURL=http://127.0.0.1:18080", "KASL_IMAGING_SOURCEPORT=18181",
                    "KASL_IMAGING_SOURCEBASEURL=http://host.containers.internal:18181", "SPRING_MAIL_HOST=127.0.0.1",
                    "SPRING_MAIL_PORT=11025", "KASL_DEV_MAIL_UI=http://127.0.0.1:18025", "KASL_DEV_DB_PORT=15432",
                    "KASL_DEV_DB_SUPERUSER_PASSWORD=superpw");
        }
    }

    @Nested
    @DisplayName("Services.describe 테스트")
    class DescribeTest {

        @Test
        @DisplayName("컨테이너 이름과 포트를 한 줄에 하나씩 적고 주소를 줄 끝에 둔다")
        void describe_ports_onePerLine() {
            // Given
            GuideText guide = new GuideText();

            // When
            Services.describe(guide, "데이터베이스", "demo-dev-db", null);
            Services.describe(guide, "이메일 수신", "demo-dev-mail", List.of("1025/tcp -> 127.0.0.1:11025",
                    "8025/tcp -> 127.0.0.1:18025"));

            // Then
            assertThat(guide.toString()).isEqualTo("""
                    데이터베이스   실행하지 않음
                    이메일 수신    demo-dev-mail
                                   1025/tcp -> 127.0.0.1:11025
                                   8025/tcp -> 127.0.0.1:18025""".indent(2)
                    .stripTrailing());
        }
    }

    @Nested
    @DisplayName("Services.dbRunArgs 테스트")
    class DbRunArgsTest {

        @Test
        @DisplayName("DB 컨테이너는 루프백에만 게시하고 비밀번호는 파일로 건넨다")
        void dbRunArgs_settings_publishesLoopbackAndMountsPgpass(@TempDir Path stateDir) {
            // Given
            ServicesSettings settings = createSettings(stateDir);

            // When
            List<String> args = Services.dbRunArgs(settings, 15433, "postgres@sha256:1");

            // Then
            assertThat(args).containsSubsequence("--name", "demo-dev-db", "--label", "kasl.dev=demo", "--publish",
                    "127.0.0.1:15433:5432", "--volume", "demo-dev-db-data:/var/lib/postgresql", "--volume",
                    stateDir.resolve(".demo.pgpass") + ":/run/pgpass:ro,Z");
            assertThat(args.getLast()).isEqualTo("postgres@sha256:1");
            assertThat(String.join(" ", args)).doesNotContain("POSTGRES_PASSWORD=");
        }

        @Test
        @DisplayName("이름 접두어를 바꾸면 컨테이너·볼륨·레이블만 바뀌고 DB 이름과 상태 파일은 사이트 코드 그대로다")
        void dbRunArgs_withNames_changesOnlyHostNames(@TempDir Path stateDir) {
            // Given
            ServicesSettings settings = createSettings(stateDir).withNames("demo-1a2b3c4d");

            // When
            List<String> args = Services.dbRunArgs(settings, 15433, "postgres@sha256:1");

            // Then
            assertThat(args).containsSubsequence("--name", "demo-1a2b3c4d-dev-db", "--label",
                    "kasl.dev=demo-1a2b3c4d", "--volume", "demo-1a2b3c4d-dev-db-data:/var/lib/postgresql", "--env",
                    "POSTGRES_DB=demo");
            assertThat(settings.imagingContainer()).isEqualTo("demo-1a2b3c4d-dev-imaging");
            assertThat(settings.mailContainer()).isEqualTo("demo-1a2b3c4d-dev-mail");
            assertThat(settings.stateFile()).isEqualTo(stateDir.resolve("demo.env"));
            assertThat(settings.pgpassFile()).isEqualTo(stateDir.resolve(".demo.pgpass"));
        }

        @Test
        @DisplayName("DB 컨테이너는 이 기기의 아키텍처를 밝혀 다른 아키텍처의 같은 다이제스트 이미지를 에뮬레이션으로 띄우지 않는다")
        void dbRunArgs_settings_pinsHostArchitecture(@TempDir Path stateDir) {
            // Given
            ServicesSettings settings = createSettings(stateDir);

            // When
            List<String> args = Services.dbRunArgs(settings, 15433, "postgres@sha256:1");

            // Then
            assertThat(args).containsSubsequence("run", "--detach", "--arch", Services.hostArch());
        }
    }

    @Nested
    @DisplayName("Services.hostArch 테스트")
    class HostArchTest {

        @Test
        @DisplayName("JVM의 아키텍처 이름을 Podman의 이름(arm64, amd64)으로 바꾼다")
        void hostArch_thisMachine_returnsPodmanName() {
            // Given
            String jvmArch = System.getProperty("os.arch");

            // When
            String arch = Services.hostArch();

            // Then
            assertThat(arch).isEqualTo(switch (jvmArch) {
                case "aarch64", "arm64" -> "arm64";
                case "amd64", "x86_64" -> "amd64";
                default -> jvmArch;
            });
        }
    }

    @Nested
    @DisplayName("SourcePorts.claim 테스트")
    class SourcePortsClaimTest {

        @Test
        @DisplayName("아직 아무도 듣지 않아도 다른 imaging 컨테이너가 표시한 포트는 그 컨테이너가 있는 동안 건너뛴다")
        void claim_markedByLiveContainer_skipsPort(@TempDir Path dir) {
            // Given
            SourcePorts first = new SourcePorts(dir, name -> true, port -> true);
            int taken = first.claim(18181, "a-dev-imaging");

            // When
            int chosen = new SourcePorts(dir, name -> name.equals("a-dev-imaging"), port -> true).claim(18181,
                    "b-dev-imaging");

            // Then
            assertThat(taken).isEqualTo(18181);
            assertThat(chosen).isEqualTo(18182);
        }

        @Test
        @DisplayName("표시한 컨테이너가 지워졌거나 자기 표시면 그 포트를 다시 쓰고 듣고 있는 포트는 건너뛴다")
        void claim_staleOrOwnMarkOrBusy_handlesEach(@TempDir Path dir) {
            // Given
            new SourcePorts(dir, name -> true, port -> true).mark(18181, "gone-dev-imaging");
            new SourcePorts(dir, name -> true, port -> true).mark(18182, "b-dev-imaging");

            // When
            int reused = new SourcePorts(dir, name -> false, port -> true).claim(18181, "b-dev-imaging");
            int own = new SourcePorts(dir, name -> true, port -> port != 18181).claim(18181, "b-dev-imaging");

            // Then
            assertThat(reused).isEqualTo(18181);
            assertThat(own).isEqualTo(18182);
        }
    }
}
