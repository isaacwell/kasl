package org.example.demo.sociallogin;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 제공자의 구현을 등록한 사이트에서 연결과 로그인이 이어지는지 본다. 실제 제공자를 붙일 때는 {@link FakeSocialLoginProvider} 대신 그 구현을 등록하고, 업체의 서버만 가짜로 둔다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
@Import(FakeSocialLoginProvider.class)
class SocialLoginTest {

    private static final String AUTH = "/api/member/auth/social/" + FakeSocialLoginProvider.KEY;

    private static final String LINK = "/api/member/me/social/" + FakeSocialLoginProvider.KEY;

    private static final String SOCIAL_ID = "demo-social-0199";

    private static final String EMAIL_ID = "demo-social-member-0199";

    private static final String EMAIL = EMAIL_ID + "@example.org";

    /** 실행할 때마다 만든다: 소스에 비밀번호처럼 보이는 값을 두지 않는다. */
    private static final String PASSWORD = "demo-" + UUID.randomUUID();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        // 처리방침과 이용약관을 시행하기 전에는 가입을 받지 않는다
        admins.enforceRequiredDocuments();
        LogLeakMarkers.register(EMAIL_ID, PASSWORD, SOCIAL_ID);
    }

    private AdminBrowser createLoggedInMember() {
        AdminBrowser browser = admins.newBrowser();
        browser.postJson("/api/member/auth/signup/code", "{\"email\":\"" + EMAIL + "\"}");
        String code = mails.codeOf(mails.lastTo(EMAIL));
        browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":\"" + code + "\"}");
        browser.postJson("/api/member/auth/signup", "{\"password\":\"" + PASSWORD
                + "\",\"nickname\":\"소셜 회원\",\"ageOver14\":true,\"termsVersion\":1}");
        browser.postJson("/api/member/auth/login", "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}");
        return browser;
    }

    /** 제공자로 보내는 주소. */
    private static URI authorizationUri(AdminBrowser browser, MockHttpServletResponse start) {
        assertThat(start.getStatus()).as("시작의 상태 코드")
                .isEqualTo(200);
        return URI.create(browser.json(start)
                .get("authorizationUrl")
                .asString());
    }

    /** 제공자가 방문자를 돌려보낼 때의 본문: 인가 코드와, 보낸 그대로의 state. */
    private static String callbackBody(URI authorizationUri) {
        String state = UriComponentsBuilder.fromUri(authorizationUri)
                .build()
                .getQueryParams()
                .getFirst("state");
        LogLeakMarkers.register(String.valueOf(state));
        return "{\"code\":\"" + FakeSocialLoginProvider.codeOf(SOCIAL_ID) + "\",\"state\":\"" + state + "\"}";
    }

    private static MockHttpServletResponse link(AdminBrowser member) {
        URI uri = authorizationUri(member, member.postJson(LINK + "/start", "{\"currentPassword\":\"" + PASSWORD
                + "\"}"));
        return member.postJson(LINK + "/callback", callbackBody(uri));
    }

    private static MockHttpServletResponse login(AdminBrowser visitor) {
        URI uri = authorizationUri(visitor, visitor.post(AUTH + "/start"));
        return visitor.postJson(AUTH + "/callback", callbackBody(uri));
    }

    @Test
    @DisplayName("빈으로 등록한 제공자가 로그인 화면의 제공자 목록에 나온다")
    void providers_registeredBean_isListed() {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        MockHttpServletResponse response = visitor.get("/api/member/auth/social/providers");

        // Then
        assertThat(visitor.json(response)
                .toString()).isEqualTo("[\"" + FakeSocialLoginProvider.KEY + "\"]");
    }

    @Test
    @DisplayName("회원이 내 정보에서 연결한 소셜 계정으로 로그인된다")
    void login_linkedAccount_startsMemberSession() {
        // Given
        int linked = link(createLoggedInMember()).getStatus();
        AdminBrowser visitor = admins.newBrowser();

        // When
        int login = login(visitor).getStatus();

        // Then
        assertThat(List.of(linked, login, visitor.get("/api/member/me")
                .getStatus())).containsExactly(200, 200, 200);
    }

    @Test
    @DisplayName("연결하지 않은 소셜 계정으로는 로그인되지 않고 회원도 만들어지지 않는다")
    void login_unlinkedAccount_isNotFound() {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        MockHttpServletResponse response = login(visitor);

        // Then
        assertThat(List.of(Integer.toString(response.getStatus()), visitor.json(response)
                .get("code")
                .asString())).containsExactly("404", "social-not-linked");
        assertThat(visitor.get("/api/member/me")
                .getStatus()).isEqualTo(401);
    }
}
