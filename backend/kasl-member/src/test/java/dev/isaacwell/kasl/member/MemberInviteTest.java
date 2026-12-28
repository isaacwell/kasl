package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PrivacyPolicyRequiredException;
import dev.isaacwell.kasl.policy.TermsRequiredException;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RowLockRace;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 가입 방식 {@code invite}: 관리자가 보낸 초대 메일로만 가입한다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.signup-mode=invite")
class MemberInviteTest {

    private static final String INVITES = "/api/admin/members/invites";

    private static final String ACCEPT = "/api/member/auth/invite/accept";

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
    }

    private String invite(String email) {
        AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(INVITES, "{\"email\":" + MemberFixtures.json(email) + "}");
        assertThat(response.getStatus()).isEqualTo(204);
        return MemberFixtures.tokenOf(mails, email);
    }

    private static String acceptBody(String token) {
        return "{\"token\":" + MemberFixtures.json(token) + ",\"password\":" + MemberFixtures.json(
                MemberFixtures.PASSWORD) + ",\"nickname\":\"초대받은 회원\",\"ageOver14\":true,\"termsVersion\":1}";
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("초대 방식의 사이트에서는 가입 코드를 보내지 않는다(가입 신청을 받지 않는다)")
        void signUp_inInviteMode_isClosed() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson("/api/member/auth/signup/code", "{\"email\":"
                    + MemberFixtures.json(MemberFixtures.email("walkin")) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("signup-closed");
        }
    }

    @Nested
    @DisplayName("첫 HTML 테스트")
    class FirstHtmlTest {

        @Test
        @DisplayName("초대 방식의 사이트는 공개 화면에 회원 가입 링크를 빼라고 알린다")
        void page_inInviteMode_hasNoSignupMeta() throws Exception {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get(MemberTestApplication.NOTES_PAGE + "/1");

            // Then
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains(
                    "<meta name=\"kasl-no-signup\" content=\"true\" />");
        }
    }

    @Nested
    @DisplayName("acceptInvite 테스트")
    class AcceptInviteTest {

        @Test
        @DisplayName("초대 링크로 가입하면 이메일 확인 없이 바로 로그인할 수 있다")
        void acceptInvite_validToken_createsActiveMember() {
            // Given
            String email = MemberFixtures.email("guest");
            String token = invite(email);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ACCEPT, acceptBody(token));

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(browser.postJson("/api/member/auth/login", MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD))
                    .getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("처리방침을 시행하기 전에는 초대 링크로도 가입할 수 없다(409 privacy-policy-required)")
        void acceptInvite_withoutPolicy_rejects() {
            // Given
            KaslPostgres.shared()
                    .database()
                    .truncateAll();
            String token = invite(MemberFixtures.email("early"));
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ACCEPT, acceptBody(token));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("409 " + PrivacyPolicyRequiredException.CODE);
        }

        @Test
        @DisplayName("이용약관을 시행하기 전에는 초대 링크로도 가입할 수 없다(409 terms-required)")
        void acceptInvite_withoutTerms_rejects() {
            // Given
            KaslPostgres.shared()
                    .database()
                    .truncateAll();
            admins.enforceDocument(PolicyKind.PRIVACY_POLICY);
            String token = invite(MemberFixtures.email("no-terms"));
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ACCEPT, acceptBody(token));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("409 " + TermsRequiredException.CODE);
        }

        @Test
        @DisplayName("화면을 연 뒤에 이용약관이 바뀌었으면 409 terms-changed이고 초대 링크는 그대로 쓸 수 있다")
        void acceptInvite_afterTermsChanged_keepsInvite() {
            // Given
            String token = invite(MemberFixtures.email("changed-terms"));
            admins.enforceDocument(PolicyKind.TERMS);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse old = browser.postJson(ACCEPT, acceptBody(token));

            // Then
            String code = browser.json(old)
                    .get("code")
                    .asString();
            int retried = browser.postJson(ACCEPT, acceptBody(token).replace("\"termsVersion\":1",
                    "\"termsVersion\":2"))
                    .getStatus();
            assertThat(old.getStatus() + " " + code + " " + retried).isEqualTo("409 terms-changed 204");
        }

        @Test
        @DisplayName("다른 회원이 사용하는 닉네임이면 400이고 초대 링크는 그대로 쓸 수 있다")
        void acceptInvite_nicknameTaken_keepsInvite() {
            // Given
            String first = invite(MemberFixtures.email("first-guest"));
            admins.newBrowser()
                    .postJson(ACCEPT, acceptBody(first));
            String token = invite(MemberFixtures.email("second-guest"));
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse taken = browser.postJson(ACCEPT, acceptBody(token));

            // Then
            String field = browser.json(taken)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString();
            int retried = browser.postJson(ACCEPT, acceptBody(token).replace("초대받은 회원", "둘째 회원"))
                    .getStatus();
            assertThat(taken.getStatus() + " " + field + " " + retried).isEqualTo("400 nickname 204");
        }

        @Test
        @DisplayName("동시에 다른 회원이 그 닉네임으로 먼저 가입하면 400이고 초대 링크는 그대로 쓸 수 있다")
        void acceptInvite_concurrentSameNickname_keepsInvite() {
            // Given
            String token = invite(MemberFixtures.email("late-guest"));
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse taken = RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                    .database()
                    .superuserDataSource(), """
                            INSERT INTO kasl.member (email, nickname, nickname_key, locale, status, email_verified_at,
                                                     status_changed_at, terms_version, terms_agreed_at, created_at,
                                                     updated_at)
                            VALUES ('nickname-race@example.com', '초대받은 회원', '초대받은회원', 'ko', 'ACTIVE', now(),
                                    now(), 1, now(), now(), now())
                            """, () -> browser.postJson(ACCEPT, acceptBody(token)));

            // Then
            int retried = browser.postJson(ACCEPT, acceptBody(token).replace("초대받은 회원", "늦은 회원"))
                    .getStatus();
            assertThat(taken.getStatus() + " " + retried).isEqualTo("400 204");
        }

        @Test
        @DisplayName("초대 링크는 한 번만 쓸 수 있다")
        void acceptInvite_tokenUsedTwice_isNotFound() {
            // Given
            String token = invite(MemberFixtures.email("once"));
            AdminBrowser browser = admins.newBrowser();
            browser.postJson(ACCEPT, acceptBody(token));

            // When
            MockHttpServletResponse second = browser.postJson(ACCEPT, acceptBody(token));

            // Then
            assertThat(second.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("초대 링크의 내용에는 초대받은 주소가 있고, 초대 목록은 주소를 가려서 낸다")
        void inviteViews_showAddressOnlyToInvitee() {
            // Given
            String email = MemberFixtures.email("peek");
            String token = invite(email);
            AdminBrowser browser = admins.newBrowser();
            AdminBrowser admin = admins.loginWith("members:VIEW");

            // When
            String toInvitee = browser.json(browser.postJson("/api/member/auth/invite/check", "{\"token\":"
                    + MemberFixtures.json(token) + "}"))
                    .get("email")
                    .asString();
            String toAdmin = admin.json(admin.get(INVITES))
                    .get(0)
                    .get("maskedEmail")
                    .asString();

            // Then
            assertThat(List.of(toInvitee, toAdmin)).containsExactly(email, "me***@example.org");
        }
    }

    @Nested
    @DisplayName("cancelInvite 테스트")
    class CancelInviteTest {

        @Test
        @DisplayName("초대를 취소하면 목록에서 사라지고 이미 보낸 초대 링크로 가입할 수 없다")
        void cancelInvite_pendingInvite_invalidatesLink() {
            // Given
            String token = invite(MemberFixtures.email("cancelled"));
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            long id = admin.json(admin.get(INVITES))
                    .at("/0/id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.delete(INVITES + "/" + id);

            // Then
            int accepted = admins.newBrowser()
                    .postJson(ACCEPT, acceptBody(token))
                    .getStatus();
            assertThat(response.getStatus() + " " + admin.json(admin.get(INVITES))
                    .size() + " " + accepted).isEqualTo("204 0 404");
        }
    }
}
