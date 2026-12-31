package dev.isaacwell.kasl.devtools.site.e2ereal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.site.SiteFixture;

/** 사이트 test e2e·start의 순수한 부분. 컨테이너와 앱은 띄우지 않는다. */
class SiteE2eRealTest {

    @Nested
    @DisplayName("playwrightArgs 테스트")
    class PlaywrightArgsTest {

        @Test
        @DisplayName("인자를 주어도 Chromium·Firefox를 앞에 붙인다")
        void playwrightArgs_args_prependsDefaults() {
            // When / Then
            assertThat(SiteE2eReal.playwrightArgs(List.of())).containsExactly("--project=chromium",
                    "--project=firefox");
            assertThat(SiteE2eReal.playwrightArgs(List.of("first-screen.spec.ts"))).containsExactly(
                    "--project=chromium",
                    "--project=firefox", "first-screen.spec.ts");
        }

        @Test
        @DisplayName("-- 뒤의 --project는 기본 두 엔진에 추가하는 뜻 그대로다")
        void playwrightArgs_projectAfterSeparator_addsToDefaults() {
            // When / Then
            assertThat(SiteE2eReal.playwrightArgs(List.of("--", "--project=webkit"))).containsExactly(
                    "--project=chromium", "--project=firefox", "--project=webkit");
        }

        @Test
        @DisplayName("--only-browser면 그 엔진만 앞에 두고 -- 뒤의 인자를 붙인다")
        void playwrightArgs_onlyBrowser_oneEngine() {
            // When / Then
            assertThat(SiteE2eReal.playwrightArgs(List.of("--only-browser=webkit", "--", "site.spec.ts")))
                    .containsExactly("--project=webkit", "site.spec.ts");
        }

        @ParameterizedTest
        @ValueSource(strings = {"--only-browser", "--only-browser=safari",
                "--only-browser=chromium --only-browser=webkit",
                "--only-browser=chromium -- --project=webkit"})
        @DisplayName("엔진이 없거나 모르는 이름이거나 두 번 지정했거나 --project와 함께 지정하면 사용법 오류다")
        void playwrightArgs_invalidOnlyBrowser_usageError(String args) {
            // When / Then
            assertThatThrownBy(() -> SiteE2eReal.playwrightArgs(List.of(args.split(" "))))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("--only-browser");
        }
    }

    @Nested
    @DisplayName("enginesNotRun 테스트")
    class EnginesNotRunTest {

        @Test
        @DisplayName("Playwright 인자에 없는 엔진을 돌려준다")
        void enginesNotRun_args_missingEngines() {
            // When / Then
            assertThat(SiteE2eReal.enginesNotRun(SiteE2eReal.playwrightArgs(List.of()))).containsExactly("webkit");
            assertThat(SiteE2eReal.enginesNotRun(SiteE2eReal.playwrightArgs(List.of("--only-browser=firefox"))))
                    .containsExactly("chromium", "webkit");
            assertThat(SiteE2eReal.enginesNotRun(SiteE2eReal.playwrightArgs(List.of("--", "--project", "webkit"))))
                    .isEmpty();
        }
    }

    @Nested
    @DisplayName("siteCode 테스트")
    class SiteCodeTest {

        @Test
        @DisplayName("개발용 컨테이너의 사이트 코드는 앞 13자 + e2e")
        void e2eSite_longCode_truncates() {
            // When, Then
            assertThat(SiteE2eReal.e2eSite("f2site")).isEqualTo("f2sitee2e");
            assertThat(SiteE2eReal.e2eSite("abcdefghijklmnop")).isEqualTo("abcdefghijklme2e");
        }

        @Test
        @DisplayName("application.yaml의 kasl.site.code를 읽고, 없거나 틀리면 멈춘다")
        void siteCode_applicationYaml_readsOrFails(@TempDir Path dir) throws IOException {
            // Given
            Path yaml = dir.resolve("backend/src/main/resources/application.yaml");
            String message = "backend/src/main/resources/application.yaml의 kasl.site.code를 읽을 수 없습니다";

            // When, Then
            assertThatThrownBy(() -> SiteE2eReal.siteCode(dir)).isInstanceOf(DevToolException.class)
                    .hasMessage(message);
            Files.createDirectories(yaml.getParent());
            Files.writeString(yaml, "kasl:\n  site:\n    code: f2site\n");
            assertThat(SiteE2eReal.siteCode(dir)).isEqualTo("f2site");
            Files.writeString(yaml, "kasl:\n  site:\n    code: F2\n");
            assertThatThrownBy(() -> SiteE2eReal.siteCode(dir)).hasMessage(message);
        }
    }

    @Nested
    @DisplayName("upNotice 테스트")
    class UpNoticeTest {

        @Test
        @DisplayName("설정 링크의 위치를 사이트 루트 기준의 build/e2e-real/setup-link로 알리고 링크 값은 넣지 않는다")
        void upNotice_siteRoot_relativePath(@TempDir Path dir) {
            // Given
            SiteE2eReal e2e = new SiteE2eReal(SiteFixture.createContext(dir, new ByteArrayOutputStream()), "f2sitee2e");

            // When
            String notice = e2e.upNotice("http://localhost:8080", false);

            // Then
            assertThat(notice)
                    .contains("    cat " + Path.of("build", "e2e-real", "setup-link") + "\n")
                    .contains("   http://localhost:8080/\n")
                    .doesNotContain(dir.toString())
                    .doesNotContain("#");
        }
    }

    @Nested
    @DisplayName("appEnv 테스트")
    class AppEnvTest {

        @Test
        @DisplayName("상태 파일의 대문자 KEY=VALUE 줄과 E2E 값 넷을 싣는다")
        void appEnv_stateLines_exportsVariables() {
            // Given
            List<String> lines = List.of("# 주석", "KASL_ENVIRONMENT=development",
                    "SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:1/x?currentSchema=site", "lower=no",
                    "SPRING_DATASOURCE_PASSWORD=a=b\r");

            // When
            Map<String, String> env = SiteE2eReal.appEnv(lines, "f2sitee2e", Path.of("/r/build/e2e-real"));

            // Then
            assertThat(env).containsEntry("KASL_ENVIRONMENT", "development")
                    .containsEntry("SPRING_DATASOURCE_URL", "jdbc:postgresql://127.0.0.1:1/x?currentSchema=site")
                    .containsEntry("SPRING_DATASOURCE_PASSWORD", "a=b")
                    .containsEntry("KASL_SITE_CODE", "f2sitee2e")
                    .containsEntry("KASL_FILES_DIR", Path.of("/r/build/e2e-real/uploads")
                            .toString())
                    .containsEntry("KASL_ADMIN_BOOTSTRAPUSERNAME", "e2e-owner")
                    .containsEntry("KASL_ADMIN_PATH", "/e2e-admin")
                    .doesNotContainKey("lower");
        }
    }

    @Nested
    @DisplayName("appArgs 테스트")
    class AppArgsTest {

        @Test
        @DisplayName("이 PC에는 media 도메인이 없으므로 media 주소를 비우고, 사이트 주소는 띄운 주소로 준다")
        void appArgs_localRun_clearsMediaBaseUrl() {
            // When
            List<String> args = SiteE2eReal.appArgs("http://localhost:18600", 18600);

            // Then
            assertThat(args).contains("--kasl.media.base-url=", "--kasl.site.base-url=http://localhost:18600",
                    "--server.port=18600");
        }
    }

    @Nested
    @DisplayName("jarIn 테스트")
    class JarInTest {

        @Test
        @DisplayName("실행 jar는 -plain.jar가 아닌 것 중 이름 순으로 첫째")
        void jarIn_libs_skipsPlain(@TempDir Path libs) throws IOException {
            // Given
            Files.createFile(libs.resolve("site-0.1.0-plain.jar"));
            Files.createFile(libs.resolve("site-0.1.0.jar"));
            Files.createFile(libs.resolve("notes.txt"));

            // When, Then
            assertThat(SiteE2eReal.jarIn(libs)).isEqualTo(libs.resolve("site-0.1.0.jar"));
            assertThat(SiteE2eReal.jarIn(libs.resolve("missing"))).isNull();
        }

        @Test
        @DisplayName("stack.env에 Playwright 설정이 읽는 키를 정해진 차례로 적는다")
        void stackLines_stack_writesKeysInOrder() {
            // Given: 경로는 이 OS의 표기로 적는다(Playwright가 읽는 Node는 Windows 경로도 받는다)
            Path state = Path.of("/r/build/e2e-real");

            // When, Then
            assertThat(SiteE2eReal.stackLines("http://localhost:18600", state, "http://127.0.0.1:18025"))
                    .containsExactly("# ./kasl test e2e가 만든 파일. Playwright가 읽습니다.",
                            "KASL_E2E_BASE_URL=http://localhost:18600", "KASL_E2E_ADMIN_PATH=/e2e-admin",
                            "KASL_E2E_ADMIN_USERNAME=e2e-owner", "KASL_E2E_STATE_DIR=" + state,
                            "KASL_E2E_MAIL_URL=http://127.0.0.1:18025");
        }

        @Test
        @DisplayName("앱 기록의 ERROR 줄은 앞에서 다섯 개까지")
        void errorLines_many_firstFive() {
            List<String> lines = List.of("a ERROR 1", "b", "c ERROR 2", "d ERROR 3", "e ERROR 4", "f ERROR 5",
                    "g ERROR 6", "ERROR at start");
            assertThat(SiteE2eReal.errorLines(lines, 5)).containsExactly("a ERROR 1", "c ERROR 2", "d ERROR 3",
                    "e ERROR 4", "f ERROR 5");
        }
    }
}
