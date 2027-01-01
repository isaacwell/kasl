package dev.isaacwell.kasl.intrusion.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.privacy.PrivacyHoldLinks;
import java.time.Clock;
import java.time.Period;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

class IntrusionIncidentsPurgePauseTest {

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("백업에서 복원한 뒤 자동 파기를 쉬는 동안에는 아무것도 지우지 않는다")
        void purgeExpired_autoDeletionPaused_deletesNothing() {
            // Given
            IntrusionIncidentRepository repository = mock(IntrusionIncidentRepository.class);
            PrivacyHoldLinks holds = mock(PrivacyHoldLinks.class);
            when(holds.autoDeletionPaused()).thenReturn(true);
            IntrusionIncidents incidents = new IntrusionIncidents(repository, mock(PrivacyIncidentLinks.class),
                    mock(AuditLog.class), mock(AuditContextProvider.class), mock(TransactionTemplate.class),
                    () -> holds,
                    null, Period.ofYears(3), Clock.systemUTC());

            // When
            long purged = incidents.purgeExpired();

            // Then
            assertThat(purged).isZero();
            verifyNoInteractions(repository);
        }
    }
}
