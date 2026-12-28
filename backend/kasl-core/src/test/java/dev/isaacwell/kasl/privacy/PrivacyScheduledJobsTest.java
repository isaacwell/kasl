package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.privacy.internal.PrivacyRequestAlerts;
import dev.isaacwell.kasl.privacy.internal.PrivacyScheduledJobs;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("개인정보 처리자 기록의 예약 작업 테스트")
class PrivacyScheduledJobsTest {

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("첫 파기가 실패해도 나머지 파기를 모두 하고, 실패는 끝에 던져 작업의 실패로 남긴다")
        void purgeExpired_firstFails_runsRestAndRethrows() {
            // Given
            List<String> ran = new ArrayList<>();
            IllegalStateException failure = new IllegalStateException("시험용 실패");
            PrivacyRequests requests = mock(PrivacyRequests.class);
            PrivacyIncidents incidents = mock(PrivacyIncidents.class);
            ProvisionLedger ledger = mock(ProvisionLedger.class);
            ProvisionRecipients recipients = mock(ProvisionRecipients.class);
            when(ledger.recipients()).thenReturn(recipients);
            when(requests.purgeExpired()).thenThrow(failure);
            when(incidents.purgeExpired()).thenAnswer(call -> {
                ran.add("사고");
                return 0L;
            });
            when(ledger.purgeExpired()).thenAnswer(call -> {
                ran.add("대장");
                return 0L;
            });
            when(recipients.purgeExpired()).thenAnswer(call -> {
                ran.add("제공받는 자");
                return 0;
            });
            when(ledger.purgeMissingSubjects()).thenAnswer(call -> {
                ran.add("대상 연결");
                return 0L;
            });

            // When
            Throwable thrown = catchThrowable(new PrivacyScheduledJobs(requests, mock(PrivacyRequestAlerts.class),
                    incidents, ledger)::purgeExpired);

            // Then
            assertThat(ran).containsExactly("사고", "대장", "제공받는 자", "대상 연결");
            assertThat(thrown).isSameAs(failure);
        }

        @Test
        @DisplayName("둘 이상 실패하면 첫 실패를 던지고 나머지는 그 안에 함께 담는다")
        void purgeExpired_twoFail_keepsBoth() {
            // Given
            IllegalStateException first = new IllegalStateException("첫 실패");
            IllegalStateException second = new IllegalStateException("둘째 실패");
            PrivacyRequests requests = mock(PrivacyRequests.class);
            PrivacyIncidents incidents = mock(PrivacyIncidents.class);
            ProvisionLedger ledger = mock(ProvisionLedger.class);
            when(ledger.recipients()).thenReturn(mock(ProvisionRecipients.class));
            when(incidents.purgeExpired()).thenThrow(first);
            when(ledger.purgeMissingSubjects()).thenThrow(second);

            // When
            Throwable thrown = catchThrowable(new PrivacyScheduledJobs(requests, mock(PrivacyRequestAlerts.class),
                    incidents, ledger)::purgeExpired);

            // Then
            assertThat(thrown).isSameAs(first)
                    .hasSuppressedException(second);
        }
    }
}
