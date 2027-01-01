package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.forms.internal.FormPurgeAlerts.PurgeSoon;
import dev.isaacwell.kasl.forms.internal.FormPurgeAlerts;
import dev.isaacwell.kasl.forms.internal.FormScheduledJobs;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 처리하지 않은 폼 제출의 파기 전 알림: 파기가 7일 안으로 다가온 접수·처리 중 제출이 있으면 점검 알림이 뜨고 3일마다 운영 알림 메일을 보낸다. 파기는 미루지 않는다. 메일은 테스트용 발송기가
 * 받는다(실제로 보내지 않는다).
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients="
        + FormPurgeAlertsTest.OPS_EMAIL)
class FormPurgeAlertsTest {

    /** 운영 알림 메일을 받는 지어낸 주소. */
    static final String OPS_EMAIL = "ops-0199@example.com";

    private static final String INQUIRY = "/api/public/forms/" + TestForms.INQUIRY;

    private static final String ADMIN_INQUIRY = "/api/admin/forms/" + TestForms.INQUIRY + "/submissions";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private FormPurgeAlerts alerts;

    @Autowired
    private FormSubmissionService submissions;

    @Autowired
    private FormReplies replies;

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
        // 처리방침을 시행하기 전에는 개인정보를 받는 폼을 받지 않는다
        admins.enforceRequiredDocuments();
    }

    /** 보유 기간이 1년인 문의 폼에 제출 하나를 넣는다. 제출의 id를 돌려준다. */
    private long createSubmission() {
        MockHttpServletResponse response = admins.newBrowser()
                .postJson(INQUIRY + "/submissions", "{\"values\":{\"name\":\"김가상\",\"email\":\"visitor@example.com\","
                        + "\"message\":\"견학 일정을 문의합니다.\"},\"consent\":{\"fourteenOrOlder\":true,\"collection\":true,\"transfer\":true,\"policyVersion\":\"1\"}}");
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        return TestArticles.db()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private void changeStatus(long id, String status) {
        AdminBrowser browser = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:UPDATE");
        long version = TestArticles.db()
                .sql("SELECT version FROM kasl.form_submission WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .single();
        int code = browser.postJson(ADMIN_INQUIRY + "/" + id + "/status", "{\"status\":\"" + status
                + "\",\"version\":" + version + "}")
                .getStatus();
        assertThat(code).as("상태 변경 응답")
                .isEqualTo(200);
    }

    /** 야간 작업. 테스트에서는 스케줄러가 꺼져 있어 직접 만든다(운영과 같은 부품으로). */
    private FormScheduledJobs createJobs() {
        return new FormScheduledJobs(submissions, replies, alerts);
    }

    private long opsMails() {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL)
                .stream()
                .map(MailMessage::subject)
                .filter(subject -> subject.contains("처리하지 않은 문의의 삭제 예정"))
                .count();
    }

    private String alertMessage() {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
            if ("form-purge-soon".equals(alert.get("kind")
                    .asString())) {
                return alert.get("link")
                        .asString() + " "
                        + alert.get("message")
                                .asString();
            }
        }
        return "";
    }

    /** 보유 기간이 1년인 견적 상담 폼(계약 체결 과정)에 제출 하나를 넣는다. */
    private void createConsultSubmission() {
        MockHttpServletResponse response = admins.newBrowser()
                .postJson("/api/public/forms/" + TestForms.CONSULT + "/submissions",
                        "{\"values\":{\"name\":\"박가상\",\"request\":\"대관 견적을 받고 싶습니다.\"}}");
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
    }

    /** 그 관리자의 대시보드에 뜬 "처리하지 않은 문의의 삭제 예정" 알림의 글. */
    private static List<String> menuAlertMessages(AdminBrowser admin) {
        List<String> found = new ArrayList<>();
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/menu-alerts"))) {
            if ("form-purge-soon".equals(alert.get("kind")
                    .asString())) {
                found.add(alert.get("message")
                        .asString());
            }
        }
        return found;
    }

    @Nested
    @DisplayName("menuAlerts 테스트")
    class MenuAlertsTest {

        @Test
        @DisplayName("폼 A의 메뉴를 볼 수 있는 관리자는 A의 파기 전 알림만 보고 B의 알림은 보지 않는다")
        void menuAlerts_formManager_seesOnlyOwnFormAlert() {
            // Given
            createSubmission();
            createConsultSubmission();
            clock.advance(Duration.ofDays(360));
            AdminBrowser manager = admins.loginWith("form-test-inquiry:VIEW");

            // When
            List<String> messages = menuAlertMessages(manager);

            // Then
            assertThat(messages).singleElement()
                    .asString()
                    .contains("\"시험 문의\" 폼")
                    .contains("1건")
                    .doesNotContain("시험 견적 상담");
        }

        @Test
        @DisplayName("폼 메뉴 권한이 없는 관리자에게는 파기 전 알림이 보이지 않는다")
        void menuAlerts_noFormPermission_seesNothing() {
            // Given
            createSubmission();
            clock.advance(Duration.ofDays(360));
            AdminBrowser other = admins.loginWith("form-test-consult:VIEW");

            // When
            List<String> messages = menuAlertMessages(other);

            // Then
            assertThat(messages).isEmpty();
        }

        @Test
        @DisplayName("최고관리자의 점검 알림에는 폼마다 하나씩 뜬다")
        void reviewAlerts_superAdmin_seesOnePerForm() {
            // Given
            createSubmission();
            createConsultSubmission();
            clock.advance(Duration.ofDays(360));
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            long count = 0;
            for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
                if ("form-purge-soon".equals(alert.get("kind")
                        .asString())) {
                    count++;
                }
            }

            // Then
            assertThat(count).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("purgeSoon 테스트")
    class PurgeSoonTest {

        @Test
        @DisplayName("파기까지 7일보다 많이 남은 처리하지 않은 제출은 세지 않는다")
        void purgeSoon_moreThanSevenDaysLeft_isEmpty() {
            // Given
            createSubmission();

            // When
            clock.advance(Duration.ofDays(350));

            // Then
            assertThat(alerts.purgeSoon() + " " + alertMessage()).isEqualTo(new PurgeSoon(0, null) + " ");
        }

        @Test
        @DisplayName("파기가 7일 안으로 다가온 처리하지 않은 제출이 있으면 건수와 파기 예정일을 담은 점검 알림이 폼 목록을 가리키며 뜬다")
        void purgeSoon_withinSevenDays_showsReviewAlert() {
            // Given
            createSubmission();
            long inProgress = createSubmission();
            changeStatus(inProgress, "IN_PROGRESS");

            // When
            clock.advance(Duration.ofDays(360));

            // Then
            assertThat(alerts.purgeSoon()
                    .count() + " " + alertMessage()).startsWith("2 forms ")
                    .contains("2건");
        }

        @Test
        @DisplayName("처리를 마친(종료) 제출은 파기가 다가와도 세지 않는다")
        void purgeSoon_closedSubmission_isNotCounted() {
            // Given
            long id = createSubmission();
            changeStatus(id, "CLOSED");

            // When
            clock.advance(Duration.ofDays(360));

            // Then
            assertThat(alerts.purgeSoon()
                    .count()).isZero();
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("야간 작업은 파기가 다가온 처리하지 않은 제출을 운영 알림 메일로 알리고 남아 있는 동안 3일에 한 번 다시 보낸다")
        void purgeExpired_unprocessedDueSoon_alertsEveryThreeDays() {
            // Given
            createSubmission();
            clock.advance(Duration.ofDays(359));
            createJobs().purgeExpired();
            clock.advance(Duration.ofDays(1));
            createJobs().purgeExpired();
            long first = opsMails();
            clock.advance(Duration.ofDays(2));

            // When
            createJobs().purgeExpired();

            // Then
            assertThat(first + " " + opsMails() + " " + mails.lastTo(OPS_EMAIL)
                    .text()
                    .contains("김가상")).isEqualTo("1 2 false");
        }

        @Test
        @DisplayName("알림은 파기를 미루지 않는다: 보유 기간이 지나면 처리하지 않은 제출도 지운다")
        void purgeExpired_afterRetention_stillPurgesUnprocessed() {
            // Given
            createSubmission();
            clock.advance(Duration.ofDays(366));

            // When
            createJobs().purgeExpired();

            // Then
            Long left = TestArticles.db()
                    .sql("SELECT count(*) FROM kasl.form_submission")
                    .query(Long.class)
                    .single();
            assertThat(left).isZero();
        }

        @Test
        @DisplayName("파기가 다가온 처리하지 않은 제출이 없으면 보내지 않는다")
        void purgeExpired_nothingDue_sendsNothing() {
            // Given
            createSubmission();
            clock.advance(Duration.ofDays(100));

            // When
            createJobs().purgeExpired();

            // Then
            assertThat(opsMails()).isZero();
        }
    }
}
