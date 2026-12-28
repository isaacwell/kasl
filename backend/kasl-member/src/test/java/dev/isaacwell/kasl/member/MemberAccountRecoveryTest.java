package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.FakeSocialProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAuthenticator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 계정을 넘겨받으려는 사람이 남겨 둔 것을 본인이 걷어 낼 수 있는지: 켜 둔 세션이나 비밀번호를 얻은 사람이 소셜 계정·패스키를 붙이거나 이메일 변경을 걸어 두어도, 본인은 알림 메일로 알아채고 비밀번호
 * 재설정으로 계정을 되찾는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberAccountRecoveryTest {

    private static final String PROVIDER = FakeSocialProvider.KEY;

    private static final String SOCIAL = "/api/member/me/social/" + PROVIDER;

    private static final String PASSKEYS = "/api/member/me/passkeys";

    private static final String SOCIAL_ID = "social-user-0299";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        LogLeakMarkers.register(SOCIAL_ID);
    }

    private static String passwordBody(String password) {
        return "{\"currentPassword\":" + MemberFixtures.json(password) + "}";
    }

    private static MockHttpServletResponse linkSocial(AdminBrowser member) {
        MockHttpServletResponse start = member.postJson(SOCIAL + "/start", passwordBody(MemberFixtures.PASSWORD));
        assertThat(start.getStatus()).as("연결 시작의 상태 코드")
                .isEqualTo(200);
        String url = member.json(start)
                .get("authorizationUrl")
                .asString();
        String state = url.substring(url.indexOf("state=") + "state=".length(), url.indexOf("&redirect_uri="));
        LogLeakMarkers.register(state);
        return member.postJson(SOCIAL + "/callback", "{\"code\":\"code-" + SOCIAL_ID + "\",\"state\":\"" + state
                + "\"}");
    }

    private static MockHttpServletResponse registerPasskey(AdminBrowser member, TestAuthenticator authenticator) {
        MockHttpServletResponse options = member.postJson(PASSKEYS + "/options", passwordBody(
                MemberFixtures.PASSWORD));
        assertThat(options.getStatus()).as("등록 옵션의 상태 코드")
                .isEqualTo(200);
        return member.postJson(PASSKEYS, "{\"credential\":" + authenticator.create(member.publicKey(options))
                + ",\"name\":\"시험 인증기\"}");
    }

    /** 재설정 링크를 받아 새 비밀번호로 재설정한다(로그인 없이, 다른 브라우저에서). */
    private void resetPassword(String email) {
        AdminBrowser browser = admins.newBrowser();
        assertThat(browser.postJson("/api/member/auth/password-reset/request", "{\"email\":" + MemberFixtures.json(
                email) + "}")
                .getStatus()).isEqualTo(204);
        String token = MemberFixtures.tokenOf(mails, email);
        assertThat(browser.postJson("/api/member/auth/password-reset/confirm", "{\"token\":" + MemberFixtures.json(
                token) + ",\"password\":" + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}")
                .getStatus()).isEqualTo(204);
    }

    /** 그 주소로 간 알림 메일의 제목들(발송 대기를 내보낸 뒤). */
    private List<String> subjects(String email) {
        outbox.deliverPending();
        return mails.to(email)
                .stream()
                .map(MailMessage::subject)
                .toList();
    }

    private static long count(String table) {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl." + table)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("securityNotice 테스트")
    class SecurityNoticeTest {

        @Test
        @DisplayName("소셜 계정을 연결하면 본인에게 알림 메일이 간다")
        void finishLink_asMember_notifiesMember() {
            // Given
            String email = MemberFixtures.email("notice-social");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "소셜 알림");
            mails.clear();

            // When
            linkSocial(member);

            // Then
            assertThat(subjects(email)).containsExactly("[www.example.org] 소셜 계정이 연결되었습니다");
        }

        @Test
        @DisplayName("소셜 계정의 연결을 풀면 본인에게 알림 메일이 간다")
        void unlink_linkedProvider_notifiesMember() {
            // Given
            String email = MemberFixtures.email("notice-unlink");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "해제 알림");
            linkSocial(member);
            outbox.deliverPending();
            mails.clear();

            // When
            member.delete(SOCIAL);

            // Then
            assertThat(subjects(email)).containsExactly("[www.example.org] 소셜 계정의 연결이 해제되었습니다");
        }

        @Test
        @DisplayName("패스키를 등록하면 본인에게 알림 메일이 간다")
        void register_passkey_notifiesMember() {
            // Given
            String email = MemberFixtures.email("notice-passkey");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "패스키 알림");
            mails.clear();

            // When
            registerPasskey(member, new TestAuthenticator());

            // Then
            assertThat(subjects(email)).containsExactly("[www.example.org] 패스키가 등록되었습니다");
        }

        @Test
        @DisplayName("패스키를 지우면 본인에게 알림 메일이 간다")
        void delete_passkey_notifiesMember() {
            // Given
            String email = MemberFixtures.email("notice-passkey-del");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "패스키 삭제 알림");
            long passkeyId = member.json(registerPasskey(member, new TestAuthenticator()))
                    .get(0)
                    .get("id")
                    .asLong();
            outbox.deliverPending();
            mails.clear();

            // When
            member.delete(PASSKEYS + "/" + passkeyId);

            // Then
            assertThat(subjects(email)).containsExactly("[www.example.org] 패스키가 삭제되었습니다");
        }

        @Test
        @DisplayName("알림 메일에는 링크가 없고 소셜 계정의 식별자도 없다")
        void finishLink_asMember_noticeHasNoLinkOrIdentifier() {
            // Given
            String email = MemberFixtures.email("notice-body");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "본문 확인");
            mails.clear();

            // When
            linkSocial(member);

            // Then
            outbox.deliverPending();
            assertThat(mails.lastTo(email)
                    .text()).doesNotContain("http://", "https://", SOCIAL_ID)
                    .contains(PROVIDER);
        }
    }

    @Nested
    @DisplayName("resetPassword 테스트")
    class ResetPasswordTest {

        @Test
        @DisplayName("메일 링크로 비밀번호를 재설정하면 연결된 소셜 계정과 패스키가 모두 해제된다")
        void resetPassword_withLinkedLoginMethods_removesSocialAndPasskeys() {
            // Given
            String email = MemberFixtures.email("recover");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "되찾기");
            linkSocial(member);
            registerPasskey(member, new TestAuthenticator());

            // When
            resetPassword(email);

            // Then
            assertThat(List.of(count("member_social"), count("member_credential"))).containsExactly(0L, 0L);
        }

        @Test
        @DisplayName("재설정 뒤에는 공격자가 붙여 둔 소셜 계정으로 로그인할 수 없다(404 social-not-linked)")
        void resetPassword_afterAttackerLinkedSocial_blocksSocialLogin() {
            // Given
            String email = MemberFixtures.email("recover-social");
            AdminBrowser stolenSession = MemberFixtures.activeMember(admins, mails, email, "소셜 되찾기");
            linkSocial(stolenSession);
            resetPassword(email);
            AdminBrowser attacker = admins.newBrowser();
            String url = attacker.json(attacker.post("/api/member/auth/social/" + PROVIDER + "/start"))
                    .get("authorizationUrl")
                    .asString();
            String state = url.substring(url.indexOf("state=") + "state=".length(), url.indexOf("&redirect_uri="));
            LogLeakMarkers.register(state);

            // When
            MockHttpServletResponse response = attacker.postJson("/api/member/auth/social/" + PROVIDER + "/callback",
                    "{\"code\":\"code-" + SOCIAL_ID + "\",\"state\":\"" + state + "\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("재설정 안내 메일에 소셜 계정과 패스키를 해제했다는 사실이 적힌다")
        void resetPassword_withLinkedLoginMethods_mailStatesRemoval() {
            // Given
            String email = MemberFixtures.email("recover-mail");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "안내 확인");
            linkSocial(member);
            outbox.deliverPending();

            // When
            resetPassword(email);

            // Then
            outbox.deliverPending();
            assertThat(mails.lastTo(email)
                    .text()).contains("소셜 계정과 패스키를 모두 해제했습니다");
        }

        @Test
        @DisplayName("연결된 것이 없던 회원의 재설정 안내 메일에는 해제 문구가 없다")
        void resetPassword_withoutLinkedLoginMethods_mailOmitsRemoval() {
            // Given
            String email = MemberFixtures.email("recover-plain");
            MemberFixtures.activeMember(admins, mails, email, "연결 없음");

            // When
            resetPassword(email);

            // Then
            outbox.deliverPending();
            assertThat(mails.lastTo(email)
                    .text()).doesNotContain("해제했습니다");
        }

        @Test
        @DisplayName("재설정 안내 메일은 본인이 한 일이 아닐 때 이메일 계정의 비밀번호도 변경하라고 안내한다")
        void resetPassword_mailGuidesToSecureMailbox() {
            // Given
            String email = MemberFixtures.email("recover-mailbox");
            MemberFixtures.activeMember(admins, mails, email, "메일함 안내");

            // When
            resetPassword(email);

            // Then
            outbox.deliverPending();
            assertThat(mails.lastTo(email)
                    .text()).contains("이메일 계정의 비밀번호도 변경해 주세요", "\"비밀번호 찾기\"에서");
        }

        @Test
        @DisplayName("재설정의 감사 기록에 해제한 소셜 계정과 패스키의 수가 남는다")
        void resetPassword_withLinkedLoginMethods_auditsRemovedCounts() {
            // Given
            String email = MemberFixtures.email("recover-audit");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "기록 확인");
            linkSocial(member);

            // When
            resetPassword(email);

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'member.password.reset'")
                    .query(String.class)
                    .single()).contains("\"removedSocialLinks\": 1", "\"removedPasskeys\": 0");
        }
    }

    @Nested
    @DisplayName("changePassword 테스트")
    class ChangePasswordTest {

        @Test
        @DisplayName("로그인한 상태에서 비밀번호를 바꿀 때는 소셜 계정과 패스키를 해제하지 않는다")
        void changePassword_withLinkedLoginMethods_keepsSocialAndPasskeys() {
            // Given
            String email = MemberFixtures.email("change-keep");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "그대로");
            linkSocial(member);
            registerPasskey(member, new TestAuthenticator());

            // When
            MockHttpServletResponse response = member.postJson("/api/member/me/password", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"newPassword\":" + MemberFixtures.json(
                            MemberFixtures.OTHER_PASSWORD)
                    + "}");

            // Then
            assertThat(List.of((long) response.getStatus(), count("member_social"), count("member_credential")))
                    .containsExactly(204L, 1L, 1L);
        }
    }
}
