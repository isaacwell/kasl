package dev.isaacwell.kasl.compliance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Period;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ComplianceCheckTest {

    @Nested
    @DisplayName("atMost 테스트")
    class AtMostTest {

        @Test
        @DisplayName("로그인 실패 허용 횟수가 기준과 같으면 기준을 지킨 것으로 본다")
        void atMost_countEqualToLimit_satisfied() {
            // Given
            long configured = SecurityBaseline.LOGIN_FAILURE_LIMIT;

            // When
            ComplianceCheck check = ComplianceCheck.atMost("kasl.auth.login-failure-limit", "R-SAFE 제5조 ⑥", configured,
                    SecurityBaseline.LOGIN_FAILURE_LIMIT);

            // Then
            assertThat(check.satisfied()).isTrue();
        }

        @Test
        @DisplayName("로그인 실패 허용 횟수가 기준보다 크면 기준을 어긴 것으로 본다")
        void atMost_countAboveLimit_violated() {
            // Given
            long configured = SecurityBaseline.LOGIN_FAILURE_LIMIT + 1L;

            // When
            ComplianceCheck check = ComplianceCheck.atMost("kasl.auth.login-failure-limit", "R-SAFE 제5조 ⑥", configured,
                    SecurityBaseline.LOGIN_FAILURE_LIMIT);

            // Then
            assertThat(check.satisfied()).isFalse();
        }

        @Test
        @DisplayName("비활동 만료 시간이 기준보다 길면 기준을 어긴 것으로 본다")
        void atMost_durationAboveLimit_violated() {
            // Given
            Duration configured = Duration.ofMinutes(16);

            // When
            ComplianceCheck check = ComplianceCheck.atMost("kasl.auth.session-idle-timeout", "R-SAFE 제6조 ④", configured,
                    SecurityBaseline.SESSION_IDLE_TIMEOUT);

            // Then
            assertThat(check.satisfied()).isFalse();
        }

        @Test
        @DisplayName("백업 보관 기간을 단위가 다른 더 긴 기간(3개월)으로 정하면 기준(60일)을 어긴 것으로 본다")
        void atMost_periodInDifferentUnitAboveLimit_violated() {
            // Given
            Period configured = Period.ofMonths(3);

            // When
            ComplianceCheck check = ComplianceCheck.atMost("kasl.backup.retention", "R-PIPA 제21조", configured,
                    ComplianceDefaults.BACKUP_RETENTION_MAX);

            // Then
            assertThat(check.satisfied()).isFalse();
        }
    }

    @Nested
    @DisplayName("atLeast 테스트")
    class AtLeastTest {

        @Test
        @DisplayName("잠금 시간이 기준보다 짧으면 기준을 어긴 것으로 본다")
        void atLeast_durationBelowLimit_violated() {
            // Given
            Duration configured = Duration.ofMinutes(10);

            // When
            ComplianceCheck check = ComplianceCheck.atLeast("kasl.auth.login-lock-duration", "R-SAFE 제5조 ⑥", configured,
                    SecurityBaseline.LOGIN_LOCK_DURATION);

            // Then
            assertThat(check.satisfied()).isFalse();
        }

        @Test
        @DisplayName("감사 로그 보관 기간을 단위가 다른 같은 길이(36개월)로 정하면 기준(3년)을 지킨 것으로 본다")
        void atLeast_periodInDifferentUnitEqualToLimit_satisfied() {
            // Given
            Period configured = Period.ofMonths(36);

            // When
            ComplianceCheck check = ComplianceCheck.atLeast("kasl.audit.retention", "R-SAFE 제8조 ①", configured,
                    ComplianceDefaults.AUDIT_LOG_RETENTION);

            // Then
            assertThat(check.satisfied()).isTrue();
        }

        @Test
        @DisplayName("감사 로그 보관 기간이 기준보다 짧으면 기준을 어긴 것으로 본다")
        void atLeast_periodBelowLimit_violated() {
            // Given
            Period configured = Period.ofYears(1);

            // When
            ComplianceCheck check = ComplianceCheck.atLeast("kasl.audit.retention", "R-SAFE 제8조 ①", configured,
                    ComplianceDefaults.AUDIT_LOG_RETENTION);

            // Then
            assertThat(check.satisfied()).isFalse();
        }
    }

    @Nested
    @DisplayName("describe 테스트")
    class DescribeTest {

        @Test
        @DisplayName("위반 설명에 설정 이름, 설정한 값, 기준 값, 근거 조항이 모두 들어간다")
        void describe_violatedCheck_containsPropertyValuesAndBasis() {
            // Given
            ComplianceCheck check = ComplianceCheck.atMost("kasl.auth.login-failure-limit", "R-SAFE 제5조 ⑥", 10, 5);

            // When
            String description = check.describe();

            // Then
            assertThat(description).contains("kasl.auth.login-failure-limit", "10", "5 이하", "R-SAFE 제5조 ⑥");
        }
    }
}
