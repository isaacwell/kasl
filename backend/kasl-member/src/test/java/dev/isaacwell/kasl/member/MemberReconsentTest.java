package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 동의 항목의 버전이 바뀌었을 때: 바뀐 항목만 다시 동의받고, 예전 버전에만 동의한 회원의 그 항목은 처리를 멈춘다. 로그인은 막지 않는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberReconsentTest {

    private static final String ME = "/api/member/me";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberConsentCheck consentCheck;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    /** 예전 버전(0)에 동의한 기록을 넣는다: 사이트가 문구를 고쳐 버전을 1로 올린 상황이다. */
    private static void agreeToOldVersion(long memberId) {
        MemberFixtures.superuser()
                .sql("""
                        INSERT INTO kasl.member_consent (member_id, item, version, agreed_at)
                        VALUES (:memberId, :item, '0', now())
                        """)
                .param("memberId", memberId)
                .param("item", MemberTestApplication.CONSENT)
                .update();
    }

    private static JsonNode consentOf(AdminBrowser member) {
        return member.json(member.get(ME))
                .get("consents")
                .get(0);
    }

    @Nested
    @DisplayName("agreedToCurrent 테스트")
    class AgreedToCurrentTest {

        @Test
        @DisplayName("예전 버전에만 동의한 회원은 지금 버전에 동의하지 않은 것으로 보고, 내 정보에 다시 동의할 항목으로 나온다")
        void agreedToCurrent_oldVersionOnly_isFalseAndReconsentRequired() {
            // Given
            String email = MemberFixtures.email("reconsent-old");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "다시 동의");
            long memberId = MemberFixtures.memberId(email);
            agreeToOldVersion(memberId);

            // When
            boolean current = consentCheck.agreedToCurrent(memberId, MemberTestApplication.CONSENT);

            // Then
            JsonNode consent = consentOf(member);
            assertThat(current + " " + consent.get("agreed")
                    .asBoolean() + " "
                    + consent.get("reconsentRequired")
                            .asBoolean())
                    .isEqualTo("false true true");
        }

        @Test
        @DisplayName("새 버전에 다시 동의하면 그 항목의 처리를 다시 시작한다")
        void agreedToCurrent_afterAgreeingAgain_isTrue() {
            // Given
            String email = MemberFixtures.email("reconsent-again");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "다시 동의함");
            long memberId = MemberFixtures.memberId(email);
            agreeToOldVersion(memberId);

            // When
            member.perform(MockMvcRequestBuilders.put(ME + "/consents/" + MemberTestApplication.CONSENT));

            // Then
            assertThat(consentCheck.agreedToCurrent(memberId, MemberTestApplication.CONSENT) + " " + consentOf(member)
                    .get("reconsentRequired")
                    .asBoolean()).isEqualTo("true false");
        }
    }

    @Nested
    @DisplayName("acknowledgePolicy 테스트")
    class AcknowledgePolicyTest {

        @Test
        @DisplayName("시행 중인 처리방침이 없으면 확인했던 버전을 그대로 두고 감사 기록도 남기지 않는다")
        void acknowledgePolicy_withoutCurrentPolicy_changesNothing() {
            // Given
            String email = MemberFixtures.email("ack-no-policy");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "확인한 회원");
            String before = policyVersion(email);
            MemberFixtures.superuser()
                    .sql("TRUNCATE kasl.policy_document CASCADE")
                    .update();

            // When
            MockHttpServletResponse response = member.postJson(ME + "/policy-acknowledgement", "{}");

            // Then
            assertThat(before).isNotEqualTo("null");
            assertThat(response.getStatus() + " " + policyVersion(email)).isEqualTo("200 " + before);
            assertThat(MemberFixtures.auditActions()).doesNotContain("member.policy.acknowledge");
        }

        private static String policyVersion(String email) {
            return MemberFixtures.superuser()
                    .sql("SELECT policy_version FROM kasl.member WHERE email = :email")
                    .param("email", email)
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .single();
        }
    }

    @Nested
    @DisplayName("requireCurrent 테스트")
    class RequireCurrentTest {

        @Test
        @DisplayName("지금 버전에 동의하지 않았으면 그 기능만 403 consent-required로 막는다")
        void requireCurrent_oldVersionOnly_throwsConsentRequired() {
            // Given
            String email = MemberFixtures.email("reconsent-require");
            MemberFixtures.activeMember(admins, mails, email, "기능 제한");
            long memberId = MemberFixtures.memberId(email);
            agreeToOldVersion(memberId);

            // When, Then
            assertThatThrownBy(() -> consentCheck.requireCurrent(memberId, MemberTestApplication.CONSENT))
                    .isInstanceOf(MemberConsentRequiredException.class)
                    .hasFieldOrPropertyWithValue("code", MemberConsentRequiredException.CODE);
        }

        @Test
        @DisplayName("동의를 다시 받지 않은 회원도 로그인하고 내 정보를 볼 수 있다")
        void requireCurrent_oldVersionOnly_doesNotBlockLogin() {
            // Given
            String email = MemberFixtures.email("reconsent-login");
            MemberFixtures.activeMember(admins, mails, email, "로그인 유지");
            agreeToOldVersion(MemberFixtures.memberId(email));
            AdminBrowser browser = admins.newBrowser();

            // When
            int login = browser.postJson("/api/member/auth/login", MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD))
                    .getStatus();

            // Then
            assertThat(login + " " + browser.get(ME)
                    .getStatus()).isEqualTo("200 200");
        }
    }
}
