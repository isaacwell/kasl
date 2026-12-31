package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.MemoryPosts;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 불법촬영물등 신고를 차단하지 않고 알리기로 한 종류가 있는데 운영 알림을 받는 사람이 없는 사이트. */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationTargetPolicyTest.Targets.class})
class ModerationAlertRecipientTest extends MeasureTestSupport {

    @Autowired
    private ModerationTargetPolicyTest.Customers customers;

    @Autowired
    private Reports reports;

    @Override
    MemoryPosts posts() {
        return customers;
    }

    @Nested
    @DisplayName("report 테스트")
    class ReportTest {

        @Test
        @DisplayName("알릴 사람이 없으면 선언과 관계없이 접수하면서 바로 차단하고 점검 알림에 표시한다")
        void report_noRecipient_blocksAtOnce() {
            // Given
            long customer = customers.create();

            // When
            long id = report(customer, "ILLEGAL_FILMING");

            // Then
            assertThat(customers.blocked(customer)).isTrue();
            assertThat(view(id).get("autoBlockSkipped")
                    .isNull()).isTrue();
            assertThat(reports.alertRecipientUnset()).isTrue();
        }
    }
}
