package dev.isaacwell.kasl.repotools.e2ereal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.LinkIssue;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.CheckoutId;

class E2eRealTest {

    @Nested
    @DisplayName("bootstrapUsername 테스트")
    class BootstrapUsernameTest {

        @Test
        @DisplayName("환경 변수, stack.env, 기본값 순서로 고른다")
        void bootstrapUsername_sources_followPriority() {
            // When / Then
            assertThat(E2eReal.bootstrapUsername("center-admin", "e2e-owner")).isEqualTo("center-admin");
            assertThat(E2eReal.bootstrapUsername(null, "center-admin")).isEqualTo("center-admin");
            assertThat(E2eReal.bootstrapUsername("", "")).isEqualTo("e2e-owner");
        }

        @Test
        @DisplayName("모양이 틀린 이름은 사용법 오류(2)다")
        void bootstrapUsername_badShape_usageError() {
            // When / Then
            for (String bad : List.of("ab", "Admin", "-admin", "a".repeat(33), "관리자")) {
                assertThatThrownBy(() -> E2eReal.bootstrapUsername(bad, null)).isInstanceOf(DevToolException.class)
                        .hasMessage("KASL_E2E_BOOTSTRAP_USERNAME의 모양이 틀렸습니다")
                        .extracting(e -> ((DevToolException) e).exitCode())
                        .isEqualTo(Exit.USAGE);
            }
        }
    }

    @Nested
    @DisplayName("demoJar 테스트")
    class DemoJarTest {

        @Test
        @DisplayName("버전은 gradle.properties의 version에서 온다")
        void demoJar_version_fromGradleProperties(@TempDir Path root) throws IOException {
            // Given
            Files.writeString(root.resolve("gradle.properties"), "org.gradle.caching=true\nversion=0.2.0\n");

            // When
            Path jar = E2eReal.demoJar(root);

            // Then
            assertThat(jar).isEqualTo(root.resolve("examples/demo-site/backend/build/dev-libs/demo-site-0.2.0.jar"));
        }

        @Test
        @DisplayName("판매하는 구성의 jar는 기본 구성의 jar를 덮어쓰지 않는 곳에 둔다")
        void keepSellingJar_defaultJarRebuilt_keepsSellingBuild(@TempDir Path root) throws IOException {
            // Given
            Files.writeString(root.resolve("gradle.properties"), "version=0.2.0\n");
            Path jar = E2eReal.demoJar(root);
            Files.createDirectories(jar.getParent());
            Files.writeString(jar, "판매하는 사이트");

            // When
            E2eReal.keepSellingJar(root);
            Files.writeString(jar, "기본 구성");

            // Then
            assertThat(Files.readString(E2eReal.sellingJar(root))).isEqualTo("판매하는 사이트");
        }

        @Test
        @DisplayName("version이 없으면 실패한다")
        void demoJar_noVersion_fails(@TempDir Path root) throws IOException {
            // Given
            Files.writeString(root.resolve("gradle.properties"), "org.gradle.caching=true\n");

            // When / Then
            assertThatThrownBy(() -> E2eReal.demoJar(root)).hasMessageContaining("version이 없습니다");
        }
    }

    @Nested
    @DisplayName("stack.env 테스트")
    class StackTest {

        @Test
        @DisplayName("up은 머리 주석과 Playwright가 읽을 다섯 값을 정한 순서로 쓴다")
        void stackLines_up_writesKeysInOrder() {
            // Given: 경로는 이 OS의 표기로 적는다(Playwright가 읽는 Node는 Windows 경로도 받는다)
            Path state = Path.of("/r/build/e2e-real");

            // When
            List<String> lines = E2eReal.stackLines("http://localhost:18400", "e2e-owner", state,
                    "http://127.0.0.1:18025");

            // Then
            assertThat(lines).containsExactly("# ./kasl-repo test e2e demo가 만든 파일. Playwright가 읽습니다.",
                    "KASL_E2E_BASE_URL=http://localhost:18400", "KASL_E2E_ADMIN_PATH=/kasl-admin",
                    "KASL_E2E_ADMIN_USERNAME=e2e-owner", "KASL_E2E_STATE_DIR=" + state,
                    "KASL_E2E_MAIL_URL=http://127.0.0.1:18025",
                    "KASL_E2E_VARIANT=default");
        }

        @Test
        @DisplayName("구성을 바꾸면 KASL_E2E_VARIANT 줄을 빼고 끝에 붙인다")
        void withVariant_existingStack_movesVariantToEnd() {
            // Given
            String stack = "# 머리\nKASL_E2E_BASE_URL=http://localhost:1\nKASL_E2E_VARIANT=default\nKASL_E2E_STATE_DIR=/s\n";

            // When
            String changed = E2eReal.withVariant(stack, "alt");

            // Then
            assertThat(changed)
                    .isEqualTo(
                            "# 머리\nKASL_E2E_BASE_URL=http://localhost:1\nKASL_E2E_STATE_DIR=/s\nKASL_E2E_VARIANT=alt\n");
            assertThat(E2eReal.withVariant(changed, "default"))
                    .endsWith("KASL_E2E_STATE_DIR=/s\nKASL_E2E_VARIANT=default\n");
        }

        @Test
        @DisplayName("주소에서 포트를 뗀다")
        void portOf_baseUrl_returnsPort() {
            // When / Then
            assertThat(E2eReal.portOf("http://localhost:18401")).isEqualTo(18401);
        }
    }

    @Nested
    @DisplayName("links 테스트")
    class LinksTest {

        @Test
        @DisplayName("확인 링크는 maintenance-preview 주소만 고른다")
        void links_previewLink_onlyPreviewPath() {
            // Given
            String output = "http://localhost:1/kasl-admin#a\nhttp://localhost:1/maintenance-preview#t=1\r\n";

            // When
            List<String> links = LinkIssue.links(output, E2eReal.previewLinkPattern("http://localhost:1"));

            // Then
            assertThat(links).containsExactly("http://localhost:1/maintenance-preview#t=1");
        }
    }

    @Nested
    @DisplayName("앱 인자와 환경 테스트")
    class AppTest {

        @Test
        @DisplayName("기본 구성은 localhost 주소, 점검 표시 파일과 데모의 테스트용 본인인증만, 둘째 구성은 AI와 초대 가입 설정을, 넷째 구성은 판매하는 사이트의 프로필을 더한다")
        void startArgs_variants_addTheirSettings() {
            // Given: 이 PC에서 도는 앱이 읽는 파일이라 이 OS의 표기다
            Path marker = Path.of("/s/maint/on");

            // When
            List<String> base = E2eReal.startArgs(18400, "default", marker);
            List<String> alt = E2eReal.startArgs(18400, "alt", marker);
            List<String> selling = E2eReal.startArgs(18400, "selling", marker);

            // Then
            assertThat(base).containsExactly("--server.port=18400", "--server.address=127.0.0.1",
                    "--kasl.site.base-url=http://localhost:18400", "--kasl.security.rate-limit.enabled=false",
                    "--kasl.maintenance.marker=" + marker, "--demo.member.test-identity=true");
            assertThat(alt).startsWith(base.toArray(String[]::new))
                    .contains("--kasl.member.signup-mode=invite", "--kasl.ai.enabled=true",
                            "--kasl.ai.visitor-assistant.max-questions=3")
                    .hasSize(base.size() + E2eReal.AI_INVITE_ARGS.size());
            assertThat(selling).startsWith(base.toArray(String[]::new))
                    .hasSize(base.size() + 1)
                    .endsWith("--spring.profiles.active=selling");
        }

        @Test
        @DisplayName("셋째 구성은 가입 승인, 이 PC를 앞단 서버로 믿기, 부가통신사업자, 국내 IP 목록 파일을 더한다")
        void guardedArgs_addsApprovalAndAccessControl() {
            // Given
            Path ranges = Path.of("/s/kr-ip-ranges");

            // When / Then
            assertThat(E2eReal.guardedArgs(ranges)).containsExactly("--kasl.member.signup-mode=approval",
                    "--kasl.proxy.trusted-addresses=127.0.0.1", "--kasl.legal.telecom-business=yes",
                    "--kasl.legal.preventive-measure-operator=no",
                    "--kasl.access.kr-ip-ranges-file=" + ranges);
        }

        @Test
        @DisplayName("컨테이너 상태 파일의 대문자 키 줄만 읽고(같은 키는 뒤의 값을 쓴다) 사이트 값을 더한다")
        void appEnv_servicesFile_exportsUppercaseKeys(@TempDir Path state) throws IOException {
            // Given
            Path file = state.resolve("demoe2e.env");
            Files.writeString(file, "# 주석\nSPRING_DATASOURCE_URL=jdbc:a\nlower=x\nKASL_X=1\nKASL_X=2\r\n",
                    StandardCharsets.UTF_8);

            // When
            Map<String, String> env = E2eReal.appEnv(file, state, "e2e-owner");

            // Then
            assertThat(env).containsEntry("SPRING_DATASOURCE_URL", "jdbc:a")
                    .containsEntry("KASL_X", "2")
                    .doesNotContainKey("lower")
                    .containsEntry("KASL_SITE_CODE", "demoe2e")
                    .containsEntry("KASL_FILES_DIR", state.resolve("uploads")
                            .toString())
                    .containsEntry("KASL_ADMIN_BOOTSTRAPUSERNAME", "e2e-owner")
                    .containsEntry("KASL_ADMIN_PATH", "/kasl-admin")
                    .containsEntry("KASL_STATUS_DIR", state.resolve("srv/demoe2e/status")
                            .toString());
        }

        @Test
        @DisplayName("점검 표시 파일은 초 단위 UTC 시각과 e2e-<pid>다")
        void maintMarkerLine_instantAndPid_formatsUtcSeconds() {
            // When
            String line = E2eReal.maintMarkerLine(Instant.parse("2026-12-02T01:02:03.456Z"), 4242);

            // Then
            assertThat(line).isEqualTo("2026-12-02T01:02:03Z e2e-4242\n");
        }

        @Test
        @DisplayName("엔진마다 횟수 제한 기록을 비우는 명령은 DB 컨테이너 안의 psql로 kasl.rate_limit만 지운다")
        void resetRateLimitsArgs_dbContainer_deletesRateLimitRows() {
            // When
            List<String> args = E2eReal.resetRateLimitsArgs("demoe2e-abcd1234-dev-db");

            // Then
            assertThat(args).containsExactly("exec", "demoe2e-abcd1234-dev-db", "psql", "--username=postgres",
                    "--dbname=demoe2e", "--no-psqlrc", "--quiet", "--set", "ON_ERROR_STOP=1", "--command",
                    "DELETE FROM kasl.rate_limit");
        }
    }

    @Nested
    @DisplayName("Stack 테스트")
    class StackListTest {

        @Test
        @DisplayName("세 엔진이 스택 하나씩에 한 번만 들고 첫 스택은 Chromium이다")
        void all_engines_eachOnceAndPrimaryFirst() {
            // When
            List<String> projects = Stack.ALL.stream()
                    .flatMap(stack -> stack.projects()
                            .stream())
                    .toList();

            // Then
            assertThat(projects).containsExactly("chromium", "firefox", "webkit");
            assertThat(Stack.ALL).allSatisfy(stack -> assertThat(stack.projects()).hasSize(1));
            assertThat(Stack.primary()
                    .projects()).containsExactly("chromium");
            assertThat(Stack.ALL.stream()
                    .map(Stack::name)
                    .distinct()
                    .count()).isEqualTo(Stack.ALL.size());
        }

        @Test
        @DisplayName("첫 스택은 상태 폴더·컨테이너 이름·잠금에 스택 이름을 붙이지 않고 결과 폴더도 따로 정하지 않는다")
        void primary_keepsPreviousNames(@TempDir Path root) {
            // Given
            Stack primary = Stack.primary();

            // When / Then
            assertThat(primary.stateDir(root)).isEqualTo(root.resolve("build/e2e-real"));
            assertThat(primary.names(root)).isEqualTo("demoe2e-" + CheckoutId.of(root));
            assertThat(primary.nameSuffix()).isEmpty();
            assertThat(primary.lockName()).isEqualTo("e2e-real");
            assertThat(primary.outputArgs()).isEmpty();
            assertThat(primary.playwrightArgs()).containsExactly("--project=chromium");
        }

        @Test
        @DisplayName("다른 스택은 상태 폴더·컨테이너 이름·잠금·Playwright 결과 폴더가 모두 따로다")
        void other_separatesEverything(@TempDir Path root) {
            // Given
            Stack webkit = Stack.ALL.get(2);

            // When / Then
            assertThat(webkit.stateDir(root)).isEqualTo(root.resolve("build/e2e-real/webkit"));
            assertThat(webkit.names(root)).isEqualTo("demoe2e-" + CheckoutId.of(root) + "-webkit");
            assertThat(webkit.nameSuffix()).isEqualTo("webkit");
            assertThat(webkit.lockName()).isEqualTo("e2e-real-webkit");
            // setup을 딸려 돌린다(--no-deps가 없다): WebKit 스택도 자기 서버에서 첫 관리자를 등록한다
            assertThat(webkit.playwrightArgs()).containsExactly("--project=webkit",
                    "--output=test-results/real-webkit");
        }

        @Test
        @DisplayName("이름의 모양이 틀리면 만들 수 없다")
        void constructor_badName_throws() {
            // When / Then
            assertThatThrownBy(() -> new Stack("Web Kit", "WebKit", List.of("webkit")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Engines.parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("인자가 없으면 Chromium 하나이고 --all-engines면 세 엔진이다. Playwright 인자는 없다")
        void parse_noArgs_chromiumOnly() {
            // When
            Engines engines = Engines.parse(List.of());

            // Then
            assertThat(engines.engines()).containsExactly("chromium");
            assertThat(engines.playwrightArgs()).isEmpty();
            assertThat(Engines.parse(List.of("--all-engines", "--", "a.spec.ts"))
                    .engines()).containsExactly("chromium", "firefox", "webkit");
        }

        @Test
        @DisplayName("--trace-on-rerun은 -- 앞에서 받고 Playwright 인자로 넘기지 않는다")
        void parse_traceOnRerun_flagNotPassedToPlaywright() {
            // When
            Engines on = Engines.parse(List.of("--trace-on-rerun", "--project=webkit"));
            Engines off = Engines.parse(List.of());

            // Then
            assertThat(on.traceOnRerun()).isTrue();
            assertThat(on.engines()).containsExactly("webkit");
            assertThat(on.playwrightArgs()).isEmpty();
            assertThat(off.traceOnRerun()).isFalse();
        }

        @Test
        @DisplayName("다시 돌릴 결과 폴더와 이름은 구성(기본·점검·둘째·셋째)마다 달라 한 실행의 다른 구성이 앞 구성의 기록을 덮지 않는다")
        void rerunDir_perVariant() {
            // Given
            Path output = Path.of("/r/examples/demo-site/frontend/test-results/real-firefox");
            Stack firefox = Stack.ALL.get(1);

            // When / Then
            assertThat(E2eReal.rerunDir(output, "")).isEqualTo(output.resolveSibling("real-firefox-default-rerun"));
            assertThat(E2eReal.rerunDir(output, "maintenance"))
                    .isEqualTo(output.resolveSibling("real-firefox-maintenance-rerun"));
            assertThat(E2eReal.rerunDir(output, "alt")).isEqualTo(output.resolveSibling("real-firefox-alt-rerun"));
            assertThat(E2eReal.rerunLabel(firefox, "alt")).isEqualTo("e2e-firefox-alt");
            assertThat(E2eReal.rerunLabel(firefox, "")).isEqualTo("e2e-firefox-default");
        }

        @Test
        @DisplayName("스택을 시작할 때 지우는 옛 다시 돌린 결과는 그 스택의 네 구성 것뿐이다(다른 스택의 real-<스택>-… 는 건드리지 않는다)")
        void oldReruns_onlyThisStacksVariants() {
            // Given
            Path output = Path.of("/r/examples/demo-site/frontend/test-results/real");

            // When / Then
            assertThat(E2eReal.oldReruns(output)).containsExactly(output.resolveSibling("real-default-rerun"),
                    output.resolveSibling("real-maintenance-rerun"), output.resolveSibling("real-alt-rerun"),
                    output.resolveSibling("real-guarded-rerun"), output.resolveSibling("real-selling-rerun"));
        }

        @Test
        @DisplayName("--project=X와 --project X를 -- 앞에서 여러 번 받고 겹친 것은 하나로, 차례는 chromium·firefox·webkit으로 맞춘다")
        void parse_projects_bothFormsDeduplicatedInOrder() {
            // When
            Engines engines = Engines
                    .parse(List.of("--project", "webkit", "--project=chromium", "--project=webkit", "--",
                            "a.spec.ts", "--grep", "로그인"));

            // Then
            assertThat(engines.engines()).containsExactly("chromium", "webkit");
            assertThat(engines.playwrightArgs()).containsExactly("a.spec.ts", "--grep", "로그인");
        }

        @Test
        @DisplayName("모르는 엔진, 값이 빠진 --project, -- 뒤의 엔진 옵션, --project와 --all-engines를 함께, -- 앞의 다른 인자는 사용법 오류(2)다")
        void parse_badArgs_usageError() {
            // When / Then
            for (List<String> bad : List.of(List.of("--project=setup"), List.of("--project"),
                    List.of("--", "--project=webkit"), List.of("--project=chromium", "--", "--project", "webkit"),
                    List.of("a.spec.ts"), List.of("--grep", "x"), List.of("--all-engines", "--project=webkit"),
                    List.of("--", "--all-engines"))) {
                assertThatThrownBy(() -> Engines.parse(bad)).as(bad.toString())
                        .isInstanceOf(DevToolException.class)
                        .extracting(e -> ((DevToolException) e).exitCode())
                        .isEqualTo(Exit.USAGE);
            }
        }
    }

    @Nested
    @DisplayName("Engines.stacks 테스트")
    class StacksTest {

        @Test
        @DisplayName("--all-engines면 모든 스택을 그대로 실행하고, 엔진을 고르지 않으면 첫 스택(Chromium)만 실행한다")
        void stacks_allEngines_allStacks() {
            // When
            List<Stack> stacks = Engines.parse(List.of("--all-engines"))
                    .stacks();

            // Then
            assertThat(stacks).isEqualTo(Stack.ALL);
            assertThat(Engines.parse(List.of())
                    .stacks()).extracting(Stack::name)
                    .containsExactly("chromium");
        }

        @Test
        @DisplayName("--project=webkit이면 WebKit 스택 하나만 실행한다")
        void stacks_webkit_webkitStackOnly() {
            // When
            List<Stack> stacks = Engines.parse(List.of("--project=webkit"))
                    .stacks();

            // Then
            assertThat(stacks).extracting(Stack::name)
                    .containsExactly("webkit");
            assertThat(stacks.getFirst()
                    .isPrimary()).isFalse();
            assertThat(stacks.getFirst()
                    .playwrightArgs()).containsExactly("--project=webkit", "--output=test-results/real-webkit");
        }

        @Test
        @DisplayName("고른 엔진과 겹치는 스택만 실행한다(첫 스택의 이름·폴더는 그대로)")
        void stacks_chromiumWebkit_chosenStacksOnly() {
            // When
            List<Stack> stacks = Engines.parse(List.of("--project=webkit", "--project=chromium"))
                    .stacks();

            // Then
            assertThat(stacks).extracting(Stack::name)
                    .containsExactly("chromium", "webkit");
            Stack first = stacks.getFirst();
            assertThat(first.isPrimary()).isTrue();
            assertThat(first.playwrightArgs()).containsExactly("--project=chromium");
            assertThat(first.lockName()).isEqualTo("e2e-real");
        }

        @Test
        @DisplayName("첫 스택의 엔진을 고르지 않으면 첫 스택은 띄우지 않고 고른 스택만 따로 이름으로 띄운다")
        void stacks_firefoxWebkit_otherStacksOnly() {
            // When
            List<Stack> stacks = Engines.parse(List.of("--project=firefox", "--project=webkit"))
                    .stacks();

            // Then
            assertThat(stacks).extracting(Stack::name)
                    .containsExactly("firefox", "webkit");
            assertThat(stacks).noneMatch(Stack::isPrimary);
            assertThat(stacks.getFirst()
                    .playwrightArgs()).containsExactly("--project=firefox", "--output=test-results/real-firefox");
        }
    }

    @Nested
    @DisplayName("E2eReal.variantArgs 테스트")
    class VariantArgsTest {

        @Test
        @DisplayName("Playwright 인자가 없으면 스택의 인자 그대로다(check all의 e2e 단계)")
        void variantArgs_noArgs_stackArgsOnly() {
            // When / Then
            assertThat(E2eReal.variantArgs(Stack.primary(), List.of())).containsExactly("--project=chromium");
        }

        @Test
        @DisplayName("Playwright 인자는 스택의 --project와 결과 폴더 뒤에 붙고 --pass-with-no-tests를 더한다")
        void variantArgs_args_appendedAfterStackArgs() {
            // Given
            Stack webkit = Stack.ALL.get(2);

            // When / Then
            assertThat(E2eReal.variantArgs(webkit, List.of("a.spec.ts", "--repeat-each=2"))).containsExactly(
                    "--project=webkit", "--output=test-results/real-webkit", "--pass-with-no-tests", "a.spec.ts",
                    "--repeat-each=2");
        }
    }

    @Nested
    @DisplayName("hasLeftovers 테스트")
    class HasLeftoversTest {

        private Context createContext(Path root, ByteArrayOutputStream output) throws IOException {
            Files.writeString(root.resolve("gradle.properties"), "version=0.1.0\n");
            PrintStream out = new PrintStream(output, true, StandardCharsets.UTF_8);
            return new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out, out, new Cleanups());
        }

        @Test
        @DisplayName("다른 스택의 상태 파일이 남아 있으면 남은 것으로 본다(예전 실행이 강제로 끝난 경우)")
        void hasLeftovers_stackFileLeft_true(@TempDir Path root) throws IOException {
            assumeTrue(Tools.has("podman") && Tools.has("node") && Tools.has("npm"), "podman·node·npm이 없습니다");
            // Given
            Stack webkit = E2eRealCommand.otherStacks()
                    .getFirst();
            Files.createDirectories(webkit.stateDir(root));
            Files.writeString(webkit.stateDir(root)
                    .resolve("stack.env"), "KASL_E2E_VARIANT=default\n");
            E2eReal e2e = new E2eReal(createContext(root, new ByteArrayOutputStream()), webkit, null);

            // When / Then
            assertThat(e2e.hasLeftovers()).isTrue();
        }
    }

    @Nested
    @DisplayName("startApp·stopApp 테스트")
    class AppProcessTest {

        /** /health에 200으로 답하고 기다리는 가짜 앱(실행 jar의 주 클래스). */
        private static final String FAKE_APP = """
                import com.sun.net.httpserver.HttpServer;
                import java.net.InetSocketAddress;

                public class FakeApp {
                    public static void main(String[] args) throws Exception {
                        int port = 0;
                        for (String arg : args) {
                            if (arg.startsWith("--server.port=")) {
                                port = Integer.parseInt(arg.substring("--server.port=".length()));
                            }
                        }
                        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
                        server.createContext("/health", exchange -> {
                            exchange.sendResponseHeaders(200, -1);
                            exchange.close();
                        });
                        server.start();
                        Thread.sleep(120_000);
                    }
                }
                """;

        /** 작업 트리 모양의 임시 폴더에 가짜 앱을 데모 jar 자리에 만든다. */
        private Context createContext(Path root, Cleanups cleanups) throws IOException {
            Files.writeString(root.resolve("gradle.properties"), "version=0.1.0\n");
            Path classes = Files.createDirectories(root.resolve("fake-src"));
            Path source = classes.resolve("FakeApp.java");
            Files.writeString(source, FAKE_APP);
            JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
            assertThat(compiler.run(null, null, null, "-d", classes.toString(), source.toString())).isZero();
            Path jar = E2eReal.demoJar(root);
            Files.createDirectories(root.resolve("examples/demo-site/backend/build/dev-libs"));
            Manifest manifest = new Manifest();
            manifest.getMainAttributes()
                    .put(Attributes.Name.MANIFEST_VERSION, "1.0");
            manifest.getMainAttributes()
                    .put(Attributes.Name.MAIN_CLASS, "FakeApp");
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
                out.putNextEntry(new JarEntry("FakeApp.class"));
                out.write(Files.readAllBytes(classes.resolve("FakeApp.class")));
                out.closeEntry();
            }
            PrintStream out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
            return new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out, out, cleanups);
        }

        private static int createFreePort() throws IOException {
            try (ServerSocket socket = new ServerSocket(0)) {
                return socket.getLocalPort();
            }
        }

        @Test
        @DisplayName("앱을 띄운 뒤 어디서 실패하든 명령이 끝날 때의 정리(Cleanups.runAll)가 앱을 끈다(pid 파일을 거치지 않는다)")
        void startApp_failureAfterStart_cleanupsStopApp(@TempDir Path root) throws Exception {
            assumeTrue(Tools.has("podman") && Tools.has("node") && Tools.has("npm"), "podman·node·npm이 없습니다");
            // Given
            Cleanups cleanups = new Cleanups();
            try {
                E2eReal e2e = new E2eReal(createContext(root, cleanups), Stack.primary(), null);
                e2e.startApp(createFreePort(), "default");
                ProcessHandle app = e2e.appProcess()
                        .orElseThrow();
                Files.delete(Stack.primary()
                        .stateDir(root)
                        .resolve("app.pid"));

                // When: 실패한 실행이 끝날 때 디스패처·종료 훅이 하는 일
                cleanups.runAll();
                app.onExit()
                        .get(10, TimeUnit.SECONDS);

                // Then
                assertThat(app.isAlive()).isFalse();
            } finally {
                cleanups.runAll();
            }
        }

        @Test
        @DisplayName("다른 인스턴스(다른 스택의 down 정리, 다음 실행)도 pid 파일의 시작 시각으로 그 앱을 알아보고 끈다")
        void stopApp_otherInstance_stopsByPidFile(@TempDir Path root) throws Exception {
            assumeTrue(Tools.has("podman") && Tools.has("node") && Tools.has("npm"), "podman·node·npm이 없습니다");
            // Given
            Cleanups cleanups = new Cleanups();
            try {
                Context context = createContext(root, cleanups);
                E2eReal starter = new E2eReal(context, Stack.primary(), null);
                starter.startApp(createFreePort(), "default");
                ProcessHandle app = starter.appProcess()
                        .orElseThrow();
                E2eReal other = new E2eReal(context, Stack.primary(), null);
                boolean seen = other.appRunning();

                // When
                other.stopApp();
                app.onExit()
                        .get(10, TimeUnit.SECONDS);

                // Then
                assertThat(List.of(seen, app.isAlive())).containsExactly(true, false);
            } finally {
                cleanups.runAll();
            }
        }

        @Test
        @DisplayName("pid 파일의 번호가 시작 시각이 다른 다른 프로세스(이 테스트의 JVM)이면 실행 중으로 보지 않고 끄지 않는다")
        void stopApp_startDiffers_notKilled(@TempDir Path root) throws Exception {
            assumeTrue(Tools.has("podman") && Tools.has("node") && Tools.has("npm"), "podman·node·npm이 없습니다");
            // Given
            Cleanups cleanups = new Cleanups();
            try {
                Context context = createContext(root, cleanups);
                Path pidFile = Stack.primary()
                        .stateDir(root)
                        .resolve("app.pid");
                Files.createDirectories(root.resolve("build/e2e-real"));
                Files.writeString(pidFile, "PID=" + ProcessHandle.current()
                        .pid() + "\nSTARTED=" + Instant.parse("2020-01-01T00:00:00Z") + "\n");
                E2eReal other = new E2eReal(context, Stack.primary(), null);

                // When
                boolean seen = other.appRunning();
                other.stopApp();

                // Then: 이 JVM이 살아 있으므로 테스트가 끝까지 돈다
                assertThat(List.of(seen, ProcessHandle.current()
                        .isAlive())).containsExactly(false, true);
            } finally {
                cleanups.runAll();
            }
        }

        @Test
        @DisplayName("이 실행이 띄운 앱은 핸들로 끄고 pid 파일은 다시 찾지 않고 지우기만 한다")
        void stopApp_ownHandle_deletesPidFileWithoutLookup(@TempDir Path root) throws Exception {
            assumeTrue(Tools.has("podman") && Tools.has("node") && Tools.has("npm"), "podman·node·npm이 없습니다");
            // Given: 핸들로 띄운 뒤 pid 파일을 이 테스트의 JVM을 가리키게 바꾼다(찾았다면 이 JVM을 끄려 했을 것이다)
            Cleanups cleanups = new Cleanups();
            try {
                E2eReal e2e = new E2eReal(createContext(root, cleanups), Stack.primary(), null);
                e2e.startApp(createFreePort(), "default");
                ProcessHandle app = e2e.appProcess()
                        .orElseThrow();
                Path pidFile = Stack.primary()
                        .stateDir(root)
                        .resolve("app.pid");
                OwnedProcess.record(pidFile, ProcessHandle.current());

                // When
                e2e.stopApp();
                app.onExit()
                        .get(40, TimeUnit.SECONDS);

                // Then
                assertThat(List.of(app.isAlive(), Files.exists(pidFile), ProcessHandle.current()
                        .isAlive())).containsExactly(false, false, true);
            } finally {
                cleanups.runAll();
            }
        }
    }

    @Nested
    @DisplayName("firstFailure 테스트")
    class FirstFailureTest {

        @Test
        @DisplayName("나머지 구성이 통과해도 먼저 실패한 구성의 종료 코드를 유지하고, 뒤의 구성만 실패하면 그 종료 코드로 끝난다")
        void firstFailure_anyVariantFails_isKept() {
            // When & Then
            assertThat(E2eRealCommand.firstFailure(1, 0)).isEqualTo(1);
            assertThat(E2eRealCommand.firstFailure(0, 2)).isEqualTo(2);
            assertThat(E2eRealCommand.firstFailure(1, 2)).isEqualTo(1);
            assertThat(E2eRealCommand.firstFailure(0, 0)).isZero();
        }
    }
}
