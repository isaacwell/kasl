package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.FakeSocialProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.RowLockRace;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 소셜 로그인의 흐름: 연결은 로그인한 회원이 직접, 연결된 계정만 로그인, state는 한 번만. 제공자는 테스트용 구현이다(카카오·네이버와 실제로 통신하지 않는다).
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberSocialLoginTest {

    private static final String PROVIDER = FakeSocialProvider.KEY;

    private static final String AUTH = "/api/member/auth/social/" + PROVIDER;

    private static final String ME = "/api/member/me/social";

    private static final String SOCIAL_ID = "social-user-0199";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        LogLeakMarkers.register(SOCIAL_ID);
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    /** 인가 주소에 실린 state. */
    private static String stateOf(AdminBrowser browser, MockHttpServletResponse startResponse) {
        assertThat(startResponse.getStatus()).as("시작의 상태 코드")
                .isEqualTo(200);
        String url = browser.json(startResponse)
                .get("authorizationUrl")
                .asString();
        String state = url.substring(url.indexOf("state=") + "state=".length(), url.indexOf("&redirect_uri="));
        LogLeakMarkers.register(state);
        return state;
    }

    private static String callbackBody(String socialId, String state) {
        return "{\"code\":\"code-" + socialId + "\",\"state\":\"" + state + "\"}";
    }

    private static String passwordBody(String password) {
        return "{\"currentPassword\":" + MemberFixtures.json(password) + "}";
    }

    private static MockHttpServletResponse startLink(AdminBrowser member) {
        return member.postJson(ME + "/" + PROVIDER + "/start", passwordBody(MemberFixtures.PASSWORD));
    }

    private static MockHttpServletResponse link(AdminBrowser member, String socialId) {
        String state = stateOf(member, startLink(member));
        return member.postJson(ME + "/" + PROVIDER + "/callback", callbackBody(socialId, state));
    }

    private static MockHttpServletResponse login(AdminBrowser browser, String socialId) {
        String state = stateOf(browser, browser.post(AUTH + "/start"));
        return browser.postJson(AUTH + "/callback", callbackBody(socialId, state));
    }

    @Nested
    @DisplayName("startLogin 테스트")
    class StartLoginTest {

        @Test
        @DisplayName("시작하면 제공자의 인가 주소가 오고 돌아올 주소는 이 사이트의 콜백 화면이다")
        void startLogin_knownProvider_returnsAuthorizationUrlWithCallback() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.post(AUTH + "/start");

            // Then
            assertThat(browser.json(response)
                    .get("authorizationUrl")
                    .asString()).startsWith("https://social.example.net/authorize?state=")
                    .endsWith("/member/social/callback/" + PROVIDER);
        }

        @Test
        @DisplayName("등록되지 않은 제공자는 404다")
        void startLogin_unknownProvider_isNotFound() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.post("/api/member/auth/social/nobody/start");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("이 사이트가 쓰는 제공자의 목록을 로그인 없이 받는다")
        void socialProviders_withoutLogin_listsProviders() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get("/api/member/auth/social/providers");

            // Then
            assertThat(browser.json(response)
                    .toString()).isEqualTo("[\"" + PROVIDER + "\"]");
        }
    }

    @Nested
    @DisplayName("finishLogin 테스트")
    class FinishLoginTest {

        @Test
        @DisplayName("연결되지 않은 소셜 계정으로는 로그인되지 않고 계정도 만들어지지 않는다(404 social-not-linked)")
        void finishLogin_unlinkedAccount_isNotLinkedAndCreatesNoMember() {
            // Given
            createMember("existing");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = login(browser, SOCIAL_ID);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString(),
                    Long.toString(MemberFixtures.superuser()
                            .sql("SELECT count(*) FROM kasl.member")
                            .query(Long.class)
                            .single())))
                    .containsExactly("404", "social-not-linked", "1");
        }

        @Test
        @DisplayName("본인이 연결해 둔 소셜 계정으로 로그인하면 회원 세션이 시작된다")
        void finishLogin_linkedAccount_startsMemberSession() {
            // Given
            link(createMember("linked"), SOCIAL_ID);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = login(browser, SOCIAL_ID);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Integer.toString(browser.get("/api/member/me")
                    .getStatus()))).containsExactly("200", "200");
        }

        @Test
        @DisplayName("소셜 계정을 확인한 뒤 세션을 열기 전에 연결이 해제되면 로그인되지 않는다")
        void finishLogin_unlinkedMeanwhile_doesNotStartSession() {
            // Given
            link(createMember("race"), SOCIAL_ID);
            long id = MemberFixtures.memberId(MemberFixtures.email("race"));
            AdminBrowser browser = admins.newBrowser();
            String removed = "WITH gone AS (DELETE FROM kasl.member_social WHERE member_id = " + id
                    + ") UPDATE kasl.member SET version = version + 1 WHERE id = " + id;

            // When
            MockHttpServletResponse response = RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                    .database()
                    .superuserDataSource(), removed, () -> login(browser, SOCIAL_ID));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Integer.toString(browser.get("/api/member/me")
                    .getStatus()))).containsExactly("401", "401");
        }

        @Test
        @DisplayName("남이 비밀번호를 여러 번 틀려 비밀번호 로그인이 잠겨도 연결한 소셜 계정으로는 로그인된다")
        void finishLogin_whilePasswordLocked_succeeds() {
            // Given
            link(createMember("locked"), SOCIAL_ID);
            for (int count = 0; count < 5; count++) {
                admins.newBrowser()
                        .postJson("/api/member/auth/login", MemberFixtures.loginBody(MemberFixtures.email("locked"),
                                MemberFixtures.OTHER_PASSWORD));
            }

            // When
            int password = admins.newBrowser()
                    .postJson("/api/member/auth/login", MemberFixtures.loginBody(MemberFixtures.email("locked"),
                            MemberFixtures.PASSWORD))
                    .getStatus();
            int other = login(admins.newBrowser(), SOCIAL_ID)
                    .getStatus();

            // Then
            assertThat(List.of(password, other)).containsExactly(401, 200);
        }

        @Test
        @DisplayName("state가 다르면 로그인되지 않는다(400, 필드 state)")
        void finishLogin_wrongState_isBadRequest() {
            // Given
            link(createMember("state"), SOCIAL_ID);
            AdminBrowser browser = admins.newBrowser();
            stateOf(browser, browser.post(AUTH + "/start"));

            // When
            MockHttpServletResponse response = browser.postJson(AUTH + "/callback", callbackBody(SOCIAL_ID,
                    "forged-state"));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString())).containsExactly("400", "state");
        }

        @Test
        @DisplayName("한 번 쓴 state로는 다시 로그인할 수 없다")
        void finishLogin_reusedState_isBadRequest() {
            // Given
            link(createMember("reuse"), SOCIAL_ID);
            AdminBrowser browser = admins.newBrowser();
            String state = stateOf(browser, browser.post(AUTH + "/start"));
            browser.postJson(AUTH + "/callback", callbackBody(SOCIAL_ID, state));

            // When
            MockHttpServletResponse response = browser.postJson(AUTH + "/callback", callbackBody(SOCIAL_ID, state));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("시작한 지 10분이 넘은 state로는 로그인할 수 없다")
        void finishLogin_expiredState_isBadRequest() {
            // Given
            link(createMember("expired"), SOCIAL_ID);
            AdminBrowser browser = admins.newBrowser();
            String state = stateOf(browser, browser.post(AUTH + "/start"));
            clock.advance(Duration.ofMinutes(11));

            // When
            MockHttpServletResponse response = browser.postJson(AUTH + "/callback", callbackBody(SOCIAL_ID, state));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("연결을 시작하며 받은 state를 로그인에 쓸 수 없다(용도가 다르다)")
        void finishLogin_stateIssuedForLink_isBadRequest() {
            // Given
            AdminBrowser member = createMember("purpose");
            String linkState = stateOf(member, startLink(member));

            // When
            MockHttpServletResponse response = member.postJson(AUTH + "/callback", callbackBody(SOCIAL_ID, linkState));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("제공자가 코드를 받아 주지 않으면 로그인되지 않는다(400, 필드 code)")
        void finishLogin_codeRejectedByProvider_isBadRequest() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String state = stateOf(browser, browser.post(AUTH + "/start"));

            // When
            MockHttpServletResponse response = browser.postJson(AUTH + "/callback", "{\"code\":\"bad\",\"state\":\""
                    + state + "\"}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), browser.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString())).containsExactly("400", "code");
        }
    }

    @Nested
    @DisplayName("finishLink 테스트")
    class FinishLinkTest {

        @Test
        @DisplayName("로그인한 회원이 연결을 마치면 연결 목록에 제공자가 나온다")
        void finishLink_asMember_listsLinkedProvider() {
            // Given
            AdminBrowser member = createMember("link");

            // When
            MockHttpServletResponse response = link(member, SOCIAL_ID);

            // Then
            JsonNode state = member.json(response);
            assertThat(List.of(Integer.toString(response.getStatus()), state.get("links")
                    .get(0)
                    .get("provider")
                    .asString())).containsExactly("200", PROVIDER);
        }

        @Test
        @DisplayName("다른 회원이 이미 연결한 소셜 계정은 연결할 수 없다(409 social-already-linked)")
        void finishLink_accountLinkedToOtherMember_isConflict() {
            // Given
            link(createMember("owner"), SOCIAL_ID);
            AdminBrowser other = createMember("other");

            // When
            MockHttpServletResponse response = link(other, SOCIAL_ID);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), other.json(response)
                    .get("code")
                    .asString())).containsExactly("409", "social-already-linked");
        }

        @Test
        @DisplayName("지금 비밀번호 없이는 연결을 시작할 수 없다(400): 켜 둔 세션만으로 소셜 계정을 붙이지 못한다")
        void startLink_withoutCurrentPassword_isBadRequest() {
            // Given
            AdminBrowser member = createMember("nopw");

            // When
            MockHttpServletResponse response = member.post(ME + "/" + PROVIDER + "/start");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("지금 비밀번호가 틀리면 연결을 시작할 수 없다(400, 필드 currentPassword)")
        void startLink_wrongCurrentPassword_isBadRequest() {
            // Given
            AdminBrowser member = createMember("wrongpw");

            // When
            MockHttpServletResponse response = member.postJson(ME + "/" + PROVIDER + "/start", passwordBody(
                    MemberFixtures.OTHER_PASSWORD));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString(""))).containsExactly("400", "currentPassword");
        }

        @Test
        @DisplayName("연결 시작에서 틀린 비밀번호는 그 세션의 본인 확인 시도로 세어 한도(5번)에 닿으면 세션이 끝난다")
        void startLink_repeatedWrongPassword_endsSession() {
            // Given
            AdminBrowser member = createMember("lock");
            for (int attempt = 0; attempt < 5; attempt++) {
                member.postJson(ME + "/" + PROVIDER + "/start", passwordBody(MemberFixtures.OTHER_PASSWORD));
            }

            // When
            MockHttpServletResponse response = member.get("/api/member/me");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("로그인하지 않으면 연결을 시작할 수 없다(401)")
        void startLink_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.post(ME + "/" + PROVIDER + "/start");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("연결 기록에는 제공자의 이름만 남고 소셜 계정의 식별자는 감사 로그에 남지 않는다")
        void finishLink_asMember_auditsProviderOnly() {
            // Given
            AdminBrowser member = createMember("audit");

            // When
            link(member, SOCIAL_ID);

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'member.social.link'")
                    .query(String.class)
                    .single()).contains(PROVIDER)
                    .doesNotContain(SOCIAL_ID);
        }
    }

    @Nested
    @DisplayName("unlink 테스트")
    class UnlinkTest {

        @Test
        @DisplayName("연결을 풀면 그 소셜 계정으로 로그인할 수 없다")
        void unlink_linkedProvider_disablesSocialLogin() {
            // Given
            AdminBrowser member = createMember("unlink");
            link(member, SOCIAL_ID);
            member.delete(ME + "/" + PROVIDER);

            // When
            MockHttpServletResponse response = login(admins.newBrowser(), SOCIAL_ID);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("돌아오는 화면의 첫 HTML 테스트")
    class CallbackPageTest {

        @Test
        @DisplayName("등록된 제공자의 돌아오는 화면은 내용 없는 HTML 템플릿으로 답한다(200)")
        void page_registeredProvider_answersShell() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get("/member/social/callback/" + PROVIDER
                    + "?code=abc&state=def");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("돌아오는 화면의 첫 HTML은 색인하지 않는다(noindex)")
        void page_registeredProvider_isNoindex() throws Exception {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get("/member/social/callback/" + PROVIDER);

            // Then
            assertThat(response.getContentAsString()).contains("noindex");
        }

        @Test
        @DisplayName("등록되지 않은 제공자의 돌아오는 화면은 404다")
        void page_unknownProvider_isNotFound() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get("/member/social/callback/unknown");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
