package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.internal.MemberConsents;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원이라는 사실만으로 민감정보가 드러나는 사이트: 가입할 때 별도 동의를 꼭 받고, 그 동의는 철회 대신 탈퇴로 안내한다. 답은 설정 파일에만 있으므로 이 테스트는 "예"로 답한 설정으로 따로 띄운다(그런
 * 사이트이 아닌 동작은 다른 회원 테스트가 본다).
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.legal.sensitive-membership=yes")
class MemberSensitiveMembershipTest {

    private static final String SIGNUP = "/api/member/auth/signup";

    private static final String ITEM = "sensitive-membership";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MemberConsents consents;

    @BeforeEach
    void cleanUp() {
        MemberFixtures.cleanUp(mails, admins);
    }

    private static String signUpBody(String nickname, boolean consent) {
        return "{\"password\":" + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"nickname\":" + MemberFixtures
                .json(nickname) + ",\"ageOver14\":true,\"termsVersion\":1,\"consents\":"
                + (consent ? "[\"" + ITEM + "\"]" : "[]")
                + "}";
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("회원 사실이 민감정보인 사이트이면 별도 동의 없이 가입할 수 없다")
        void signUp_sensitiveWithoutConsent_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email("sensitive-none"));

            // When
            int status = browser.postJson(SIGNUP, signUpBody("동의없음", false))
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(400);
        }

        @Test
        @DisplayName("별도 동의와 함께 가입하면 동의 기록이 남는다")
        void signUp_sensitiveWithConsent_recordsConsent() {
            // Given
            String email = MemberFixtures.email("sensitive-yes");
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, email);

            // When
            int status = browser.postJson(SIGNUP, signUpBody("동의함", true))
                    .getStatus();

            // Then
            long agreed = MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_consent WHERE member_id = :id AND item = :item "
                            + "AND withdrawn_at IS NULL")
                    .param("id", MemberFixtures.memberId(email))
                    .param("item", ITEM)
                    .query(Long.class)
                    .single();
            assertThat(List.of((long) status, agreed)).containsExactly(200L, 1L);
        }

        @Test
        @DisplayName("별도 동의가 없는 회원(법적 성격이 바뀌기 전에 가입한 회원)이 있으면 점검 알림에 센다")
        void missingMembershipConsentCount_withoutConsent_isCounted() {
            // Given
            String email = MemberFixtures.email("sensitive-missing");
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, email);
            browser.postJson(SIGNUP, signUpBody("옛회원", true));
            MemberFixtures.superuser()
                    .sql("DELETE FROM kasl.member_consent WHERE item = :item")
                    .param("item", ITEM)
                    .update();

            // When
            long missing = consents.missingMembershipConsentCount();

            // Then
            assertThat(missing).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("withdrawConsent 테스트")
    class WithdrawConsentTest {

        @Test
        @DisplayName("별도 동의는 철회할 수 없고 409로 탈퇴를 안내한다")
        void withdrawConsent_sensitiveMembership_isConflict() {
            // Given
            String email = MemberFixtures.email("sensitive-withdraw");
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, email);
            browser.postJson(SIGNUP, signUpBody("철회", true));
            browser.postJson("/api/member/auth/login", MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));

            // When
            MockHttpServletResponse response = browser.delete("/api/member/me/consents/" + ITEM);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }
}
