package dev.isaacwell.kasl.compliance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.compliance.internal.ComplianceViolationException;
import java.time.Duration;
import java.time.Period;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ComplianceValidatorTest {

    private ComplianceCheck createFailureLimitCheck(long configured) {
        return ComplianceCheck.atMost("kasl.auth.login-failure-limit", "KASL 보안 기준", configured,
                SecurityBaseline.LOGIN_FAILURE_LIMIT)
                .securityBaseline();
    }

    private ComplianceCheck createRecommendedCheck(int configuredDays) {
        return ComplianceCheck.atMost("kasl.admin.dormant-days", "KASL 권장 값", Period.ofDays(configuredDays),
                Period.ofDays(90))
                .recommended();
    }

    private ComplianceCheck createLockDurationCheck(Duration configured) {
        return ComplianceCheck.atLeast("kasl.auth.login-lock-duration", "KASL 보안 기준", configured,
                SecurityBaseline.LOGIN_LOCK_DURATION)
                .securityBaseline();
    }

    @Nested
    @DisplayName("validate 테스트")
    class ValidateTest {

        @Test
        @DisplayName("모든 설정이 법정 기준을 지키면 예외 없이 통과한다")
        void validate_allChecksSatisfied_passes() {
            // Given
            ComplianceCheckProvider provider = () -> List.of(createFailureLimitCheck(5),
                    createLockDurationCheck(Duration.ofMinutes(30)));
            ComplianceValidator validator = new ComplianceValidator(List.of(provider));

            // When & Then
            assertThatCode(validator::validate).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("사이트가 기준보다 엄격하게 정한 설정은 통과한다")
        void validate_stricterThanDefaults_passes() {
            // Given
            ComplianceCheckProvider provider = () -> List.of(createFailureLimitCheck(3),
                    createLockDurationCheck(Duration.ofHours(1)));
            ComplianceValidator validator = new ComplianceValidator(List.of(provider));

            // When & Then
            assertThatCode(validator::validate).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("법정 기준보다 느슨한 설정이 하나라도 있으면 시작을 거부한다")
        void validate_oneCheckViolated_throws() {
            // Given
            ComplianceCheckProvider provider = () -> List.of(createFailureLimitCheck(10),
                    createLockDurationCheck(Duration.ofMinutes(30)));
            ComplianceValidator validator = new ComplianceValidator(List.of(provider));

            // When
            ComplianceViolationException exception = catchThrowableOfType(ComplianceViolationException.class,
                    validator::validate);

            // Then
            assertThat(exception).hasMessageContaining("kasl.auth.login-failure-limit=10");
        }

        @Test
        @DisplayName("여러 기능이 낸 위반을 처음 하나가 아니라 모두 모아 알린다")
        void validate_violationsFromSeveralProviders_reportsAll() {
            // Given
            ComplianceCheckProvider auth = () -> List.of(createFailureLimitCheck(10));
            ComplianceCheckProvider lock = () -> List.of(createLockDurationCheck(Duration.ofMinutes(5)));
            ComplianceValidator validator = new ComplianceValidator(List.of(auth, lock));

            // When
            ComplianceViolationException exception = catchThrowableOfType(ComplianceViolationException.class,
                    validator::validate);

            // Then
            assertThat(exception.violations()).extracting(ComplianceCheck::property)
                    .containsExactly("kasl.auth.login-failure-limit", "kasl.auth.login-lock-duration");
        }

        @Test
        @DisplayName("권장 값보다 느슨한 설정만 있으면 시작을 막지 않는다")
        void validate_onlyLooseRecommendation_passes() {
            // Given
            ComplianceCheckProvider provider = () -> List.of(createFailureLimitCheck(5), createRecommendedCheck(365));
            ComplianceValidator validator = new ComplianceValidator(List.of(provider));

            // When & Then
            assertThatCode(validator::validate).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("검사를 내놓는 기능이 하나도 없으면 통과한다")
        void validate_noProviders_passes() {
            // Given
            ComplianceValidator validator = new ComplianceValidator(List.of());

            // When & Then
            assertThatCode(validator::validate).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("검사 목록에서 기준을 어긴 것만 골라 준다")
        void violations_mixedChecks_returnsOnlyViolated() {
            // Given
            List<ComplianceCheck> checks = List.of(createFailureLimitCheck(5), createFailureLimitCheck(6));

            // When
            List<ComplianceCheck> violations = ComplianceValidator.violations(checks);

            // Then
            assertThat(violations).extracting(ComplianceCheck::configured)
                    .containsExactly("6");
        }
    }

    @Nested
    @DisplayName("looseRecommendations 테스트")
    class LooseRecommendationsTest {

        @Test
        @DisplayName("권장 값보다 느슨한 검사만 골라 주고, 보안 기준 위반과 지킨 권장 값은 넣지 않는다")
        void looseRecommendations_mixedChecks_returnsOnlyLooseRecommended() {
            // Given
            ComplianceCheckProvider provider = () -> List.of(createFailureLimitCheck(10), createRecommendedCheck(30),
                    createRecommendedCheck(365));
            ComplianceValidator validator = new ComplianceValidator(List.of(provider));

            // When
            List<ComplianceCheck> loose = validator.looseRecommendations();

            // Then
            assertThat(loose).extracting(ComplianceCheck::configured)
                    .containsExactly("P365D");
        }
    }
}
