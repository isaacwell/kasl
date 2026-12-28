package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.review.internal.ReviewSettings;
import java.time.MonthDay;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * 점검 설정: 기본값, 날짜 규칙(2월 29일 불가), 법정 기준보다 느슨한 값의 검사.
 */
class ReviewSettingsTest {

    private static KaslProperties createProperties(String... pairs) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("kasl.site.code", "demo");
        for (int i = 0; i < pairs.length; i += 2) {
            values.put(pairs[i], pairs[i + 1]);
        }
        return new Binder(new MapConfigurationPropertySource(values)).bind("kasl", KaslProperties.class)
                .get();
    }

    private static List<String> violations(ReviewSettings settings) {
        return ComplianceValidator.looseRecommendations(settings.complianceChecks())
                .stream()
                .map(ComplianceCheck::property)
                .toList();
    }

    @Nested
    @DisplayName("from 테스트")
    class FromTest {

        @Test
        @DisplayName("적지 않으면 권한 점검 날짜는 3월 1일과 9월 1일이다")
        void from_defaults_hasTwoReviewDates() {
            // Given
            KaslProperties properties = createProperties();

            // When
            ReviewSettings settings = ReviewSettings.from(properties);

            // Then
            assertThat(settings.accountReviewDates()).containsExactly(MonthDay.of(3, 1), MonthDay.of(9, 1));
        }

        @Test
        @DisplayName("적지 않으면 자동 중지는 꺼져 있다")
        void from_defaults_autoSuspendIsOff() {
            // Given
            KaslProperties properties = createProperties();

            // When
            ReviewSettings settings = ReviewSettings.from(properties);

            // Then
            assertThat(settings.dormantAutoSuspend()).isFalse();
        }

        @Test
        @DisplayName("kasl.admin.dormant-auto-suspend를 켜면 자동 중지가 켜진다")
        void from_autoSuspendOn_isOn() {
            // Given
            KaslProperties properties = createProperties("kasl.admin.dormant-auto-suspend", "true");

            // When
            ReviewSettings settings = ReviewSettings.from(properties);

            // Then
            assertThat(settings.dormantAutoSuspend()).isTrue();
        }

        @Test
        @DisplayName("권한 점검 날짜에 2월 29일을 적으면 시작하지 않는다")
        void from_leapDay_fails() {
            // Given
            KaslProperties properties = createProperties("kasl.account-review.dates[0]", "02-29");

            // When
            ThrowingCallable from = () -> ReviewSettings.from(properties);

            // Then
            assertThatThrownBy(from).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.account-review.dates");
        }

        @Test
        @DisplayName("근무 시간의 시작이 끝보다 늦으면 시작하지 않는다")
        void from_workStartAfterEnd_fails() {
            // Given
            KaslProperties properties = createProperties("kasl.review.anomaly.work-start-hour", "19");

            // When
            ThrowingCallable from = () -> ReviewSettings.from(properties);

            // Then
            assertThatThrownBy(from).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("work-start-hour");
        }
    }

    @Nested
    @DisplayName("parseDates 테스트")
    class ParseDatesTest {

        @Test
        @DisplayName("날짜를 순서대로 맞추고 겹친 것은 하나로 한다")
        void parseDates_unorderedWithDuplicates_areSortedAndDistinct() {
            // Given
            List<String> values = List.of("09-01", "03-01", "09-01");

            // When
            List<MonthDay> dates = ReviewSettings.parseDates(values);

            // Then
            assertThat(dates).containsExactly(MonthDay.of(3, 1), MonthDay.of(9, 1));
        }

        @Test
        @DisplayName("달력에 없는 날짜는 거부한다")
        void parseDates_impossibleDate_isRejected() {
            // Given
            List<String> values = List.of("02-30");

            // When
            ThrowingCallable parse = () -> ReviewSettings.parseDates(values);

            // Then
            assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("complianceChecks 테스트")
    class ComplianceChecksTest {

        @Test
        @DisplayName("기본값은 권장 값을 모두 지킨다")
        void complianceChecks_defaults_areSatisfied() {
            // Given
            ReviewSettings settings = ReviewSettings.from(createProperties());

            // When
            List<String> violations = violations(settings);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("권한 점검의 최대 간격을 6개월보다 길게 두면 권장 값보다 느슨한 설정이다(시작은 막지 않는다)")
        void complianceChecks_longerMaxInterval_isViolation() {
            // Given
            ReviewSettings settings = ReviewSettings.from(createProperties("kasl.account-review.max-interval", "7m"));

            // When
            List<String> violations = violations(settings);

            // Then
            assertThat(violations).containsExactly("kasl.account-review.max-interval");
        }

        @Test
        @DisplayName("장기 미사용 안내 기간을 90일보다 길게 두면 권장 값보다 느슨한 설정이다(시작은 막지 않는다)")
        void complianceChecks_longerDormantDays_isViolation() {
            // Given
            ReviewSettings settings = ReviewSettings.from(createProperties("kasl.admin.dormant-days", "120"));

            // When
            List<String> violations = violations(settings);

            // Then
            assertThat(violations).containsExactly("kasl.admin.dormant-days");
        }

        @Test
        @DisplayName("더 엄격한 값(짧은 간격)은 권장 값을 지킨 것이다")
        void complianceChecks_stricterValues_areSatisfied() {
            // Given
            ReviewSettings settings = ReviewSettings.from(createProperties("kasl.account-review.max-interval", "3m",
                    "kasl.admin.dormant-days", "30"));

            // When
            List<String> violations = violations(settings);

            // Then
            assertThat(violations).isEmpty();
        }
    }
}
