package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * IP 접근 제어에 막힌 요청에 관리자 화면 주소가 "없는 주소"와 똑같이 답하는지.
 */
// 관리자 화면의 HTML 템플릿이 있는 설정이 필요하다. 앱을 하나 더 띄우지 않게 첫 HTML 테스트와 같은 설정(같은 앱 컨텍스트)을 쓴다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class AdminPageConcealmentTest {

    private static final String ADMIN_PAGE = "/mgr-test01";

    private static final String BLOCKED = "203.0.113.5";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private Settings settings;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    @AfterEach
    void cleanUpAfter() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    private void createAdminBlock() {
        ipAccess.addRule(new IpRuleDraft(IpRuleKind.BLOCK, BLOCKED, IpRuleScope.ADMIN, null), "시험", null);
    }

    private MockHttpServletResponse request(String remoteAddress, String path) {
        return admins.newBrowser()
                .remoteAddress(remoteAddress)
                .get(path);
    }

    /** 응답에서 방문자가 볼 수 있는 것: 상태 코드, 본문, 주소에 따라 달라지는 헤더. */
    private static List<@Nullable Object> visibleParts(MockHttpServletResponse response) {
        String body;
        try {
            body = response.getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        return Arrays.asList(response.getStatus(), body, response.getContentType(),
                response.getHeader("Content-Security-Policy"), response.getHeader("Cache-Control"),
                response.getHeader("X-Robots-Tag"), response.getHeader("Set-Cookie"));
    }

    @Nested
    @DisplayName("관리자 화면 주소 테스트")
    class AdminPageTest {

        @Test
        @DisplayName("막히지 않은 IP에는 관리자 화면의 HTML 템플릿이 나간다")
        void adminPage_allowedAddress_returnsTemplate() {
            // Given
            createAdminBlock();

            // When
            MockHttpServletResponse response = request("203.0.113.6", ADMIN_PAGE);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("막힌 IP에는 관리자 화면 주소가 404다")
        void adminPage_blockedAddress_notFound() {
            // Given
            createAdminBlock();

            // When
            MockHttpServletResponse response = request(BLOCKED, ADMIN_PAGE);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("막힌 IP가 받는 응답은 없는 주소의 응답과 상태 코드, 본문, 헤더가 모두 같다")
        void adminPage_blockedAddress_sameAsUnknownAddress() {
            // Given
            createAdminBlock();
            MockHttpServletResponse unknown = request(BLOCKED, "/no-such-page-01");

            // When
            MockHttpServletResponse response = request(BLOCKED, ADMIN_PAGE);

            // Then
            assertThat(visibleParts(response)).isEqualTo(visibleParts(unknown));
        }

        @Test
        @DisplayName("관리자 화면 주소 아래의 주소도 없는 주소와 같은 응답이다")
        void adminSubPage_blockedAddress_sameAsUnknownAddress() {
            // Given
            createAdminBlock();
            MockHttpServletResponse unknown = request(BLOCKED, "/no-such-page-01/accounts/12");

            // When
            MockHttpServletResponse response = request(BLOCKED, ADMIN_PAGE + "/accounts/12");

            // Then
            assertThat(visibleParts(response)).isEqualTo(visibleParts(unknown));
        }

        @Test
        @DisplayName("막힌 응답의 본문에 관리자 주소가 들어가지 않는다")
        void adminPage_blockedAddress_doesNotLeakPath() throws UnsupportedEncodingException {
            // Given
            createAdminBlock();

            // When
            MockHttpServletResponse response = request(BLOCKED, ADMIN_PAGE);

            // Then
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain("mgr-test01");
        }
    }
}
