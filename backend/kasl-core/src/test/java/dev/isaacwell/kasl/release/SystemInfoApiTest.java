package dev.isaacwell.kasl.release;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 화면의 버전 정보 API: KASL 버전과 릴리스 정보, 오픈소스 고지. 전체 목록(SBOM)은 내지 않고 최고관리자만 부른다. 테스트용 jar 파일은 테스트 자원의
 * {@code META-INF/kasl/release.properties}, {@code META-INF/THIRD-PARTY-NOTICES.txt},
 * {@code META-INF/kasl/third-party-notices.json}과 프론트 견본의 {@code assets/licenses.txt}, {@code kasl-notices.json}이다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en"})
class SystemInfoApiTest {

    private static final String INFO = "/api/admin/system/info";

    private static final String NOTICES = "/api/admin/system/notices";

    private static final String NOTICE_DATA = "/api/admin/system/notices/data";

    @Autowired
    private AdminTestClient admins;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    @Nested
    @DisplayName("info 테스트")
    class InfoTest {

        @Test
        @DisplayName("최고관리자는 재인증 없이 KASL 버전과 릴리스 정보만 받는다(오픈소스 목록은 없다)")
        void info_superAdmin_returnsVersionsOnly() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode info = browser.json(browser.get(INFO));

            // Then
            assertThat(info.propertyNames()).containsExactlyInAnyOrder("kaslVersion", "siteVersion", "releaseTag",
                    "releaseCommit", "noticesAvailable");
            assertThat(info.get("kaslVersion")
                    .asString() + " "
                    + info.get("releaseTag")
                            .asString()
                    + " " + info.get("releaseCommit")
                            .asString()
                    + " " + info.get("noticesAvailable")
                            .asBoolean())
                    .isEqualTo("9.9.9-test v1.4.0 abc1234 true");
        }

        @Test
        @DisplayName("최고관리자가 아니면 버전 정보와 고지를 볼 수 없다")
        void info_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            int info = browser.get(INFO)
                    .getStatus();
            int notices = browser.get(NOTICES)
                    .getStatus();

            // Then
            assertThat(info + " " + notices).isEqualTo("403 403");
        }
    }

    @Nested
    @DisplayName("notices 테스트")
    class NoticesTest {

        @Test
        @DisplayName("평문 고지는 서버의 고지 파일만 UTF-8 글로 낸다(화면 고지 파일은 공개 주소로 받는다)")
        void notices_superAdmin_returnsBackendText() throws Exception {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(NOTICES);

            // Then
            String text = response.getContentAsString(StandardCharsets.UTF_8);
            assertThat(response.getStatus() + " " + response.getContentType())
                    .isEqualTo("200 text/plain;charset=UTF-8");
            assertThat(text).contains("(서버) — 시험용")
                    .doesNotContain("(화면) — 시험용");
        }
    }

    @Nested
    @DisplayName("noticeData 테스트")
    class NoticeDataTest {

        @Test
        @DisplayName("고지의 구조는 서버와 화면의 JSON을 함께 낸다: 구성 요소, 데이터 출처, 원문")
        void noticeData_superAdmin_returnsServerAndBrowser() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode data = browser.json(browser.get(NOTICE_DATA));

            // Then
            assertThat(data.at("/server/components/0/name")
                    .asString() + " "
                    + data.at("/server/dataSources/0/name")
                            .asString()
                    + " " + data.at("/server/texts/0/kind")
                            .asString()
                    + " " + data.at("/browser/components/0/name")
                            .asString())
                    .isEqualTo("org.example:sample 시험용 목록 Apache-2.0 react");
        }

        @Test
        @DisplayName("최고관리자가 아니면 고지의 구조를 볼 수 없다")
        void noticeData_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            int status = browser.get(NOTICE_DATA)
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }
    }
}
