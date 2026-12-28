package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestAlerts;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 정보주체 요구의 운영 알림 메일: 홈페이지로 받은 새 요구와 답할 기한이 다가온 요구. 메일은 테스트용 발송기가 받는다(실제로 보내지 않는다).
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients="
        + PrivacyRequestAlertsTest.OPS_EMAIL)
class PrivacyRequestAlertsTest {

    /** 운영 알림 메일을 받는 지어낸 주소. */
    static final String OPS_EMAIL = "ops-0199@example.com";

    @Autowired
    private PrivacyRequestAlerts alerts;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    private void submit() {
        assertThat(admins.newBrowser()
                .postJson(PrivacyRequestOnlineTest.SUBMIT, PrivacyRequestOnlineTest.BODY)
                .getStatus()).as("제출 응답")
                .isEqualTo(201);
    }

    private List<MailMessage> delivered() {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL);
    }

    @Nested
    @DisplayName("alert 테스트")
    class AlertTest {

        @Test
        @DisplayName("홈페이지로 요구를 받으면 담당자에게 메일로 알리고, 요구한 사람과 내용은 넣지 않는다")
        void alert_newOnlineRequest_mailsWithoutPersonalData() {
            // Given
            submit();

            // When
            int sent = alerts.alert();

            // Then
            assertThat(sent).isEqualTo(1);
            assertThat(delivered()).singleElement()
                    .extracting(MailMessage::text)
                    .asString()
                    .contains("2026")
                    .doesNotContain("김방문", "visitor-0119", "문의 기록");
        }

        @Test
        @DisplayName("같은 요구는 3일 동안 다시 알리지 않고, 그 사이 새 요구를 받으면 바로 알린다")
        void alert_sameRequest_waitsButNewRequestDoesNot() {
            // Given
            submit();
            alerts.alert();
            clock.advance(Duration.ofHours(1));
            int again = alerts.alert();
            submit();

            // When
            int afterNew = alerts.alert();

            // Then
            assertThat(again + " " + afterNew).isEqualTo("0 1");
        }

        @Test
        @DisplayName("기한이 다가오면 하루에 한 번 기한 알림을 보낸다")
        void alert_dueSoon_mailsDaily() {
            // Given
            submit();
            alerts.alert();
            clock.advance(Duration.ofDays(9));

            // When
            alerts.alert();
            clock.advance(Duration.ofHours(2));
            alerts.alert();

            // Then
            assertThat(delivered()).extracting(MailMessage::subject)
                    .filteredOn(subject -> subject.contains("기한"))
                    .hasSize(1);
        }

        @Test
        @DisplayName("받은 요구가 없으면 보내지 않는다")
        void alert_noRequest_sendsNothing() {
            // When
            int sent = alerts.alert();

            // Then
            assertThat(sent).isZero();
        }
    }
}
