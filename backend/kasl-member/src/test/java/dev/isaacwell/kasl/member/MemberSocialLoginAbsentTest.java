package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberMails;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 소셜 로그인 제공자가 없는 사이트: 회원에게 보내는 메일이 이 사이트에 없는 소셜 계정을 말하지 않는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = MemberTestApplication.FAKE_SOCIAL_PROPERTY
        + "=false")
class MemberSocialLoginAbsentTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void resetSharedTestState() {
        MemberFixtures.cleanUp(mails, admins);
    }

    @Nested
    @DisplayName("passwordChanged 테스트")
    class PasswordChangedTest {

        @Test
        @DisplayName("비밀번호를 바꿨다는 메일은 패스키만 말하고 소셜 계정은 말하지 않는다")
        void passwordChanged_withoutSocialProvider_mentionsPasskeysOnly() {
            // Given
            String email = MemberFixtures.email("no-social");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "소셜 없음");

            // When
            int status = member.postJson("/api/member/me/password", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"newPassword\":"
                    + MemberFixtures.json(
                            MemberFixtures.OTHER_PASSWORD)
                    + "}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(204);
            outbox.deliverPending();
            assertThat(mails.lastTo(email)
                    .text()).contains("등록된 패스키가 모두 해제됩니다")
                    .doesNotContain("소셜");
        }
    }

    @Nested
    @DisplayName("twoStepDisabledByAdmin 테스트")
    class TwoStepDisabledByAdminTest {

        @Autowired
        private MemberMails memberMails;

        @Test
        @DisplayName("관리자가 2단계 로그인을 껐다는 메일은 연락할 곳을 알리고 소셜 계정은 말하지 않는다")
        void twoStepDisabledByAdmin_withoutSocialProvider_mentionsPasskeysOnly() {
            // Given
            String email = MemberFixtures.email("no-social-two-step");

            // When
            memberMails.twoStepDisabledByAdmin(email, "ko", Instant.now());
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .text()).contains("관리자에게 요청한 적이 없다면", "등록된 패스키가 모두 해제되고", "개인정보 보호책임자 연락처")
                    .doesNotContain("소셜", "본인이 한 일이 아니면");
        }
    }
}
