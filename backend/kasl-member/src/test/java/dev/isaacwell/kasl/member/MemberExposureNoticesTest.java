package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.exposure.ExposureAuthorNotifier;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 노출 점검 화면에서 지운 글의 알림 메일.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberExposureNoticesTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ExposureAuthorNotifier notifier;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    @Nested
    @DisplayName("deleted 테스트")
    class DeletedTest {

        /** 이름의 끝소리만 다른 두 문구를 글의 종류 이름으로 빌려 쓴다. */
        @ParameterizedTest
        @CsvSource({"kasl.member.retention-type, 회원이, 회원을, 회원은", "kasl.type.privacy-incident, 유출 사고가, 유출 사고를, 유출 사고는"})
        @DisplayName("메일은 종류 이름의 끝소리에 맞는 조사 하나만 쓴다")
        void deleted_kindName_usesMatchingParticle(String kindNameKey, String subject, String object, String topic) {
            // Given
            String email = MemberFixtures.email("exposed");
            MemberFixtures.activeMember(admins, mails, email, "글쓴 회원");
            mails.clear();

            // When
            notifier.deleted(MemberFixtures.memberId(email), kindNameKey, clock.instant());
            outbox.deliverPending();

            // Then
            MailMessage mail = mails.lastTo(email);
            assertThat(mail.subject()).endsWith(subject + " 삭제되었습니다");
            assertThat(mail.text()).contains("에 작성하신 " + object + " 운영자가 삭제했습니다.", "삭제한 " + topic + " 복구할 수 없습니다.")
                    .doesNotContain("이(가)", "을(를)", "은(는)");
        }
    }
}
