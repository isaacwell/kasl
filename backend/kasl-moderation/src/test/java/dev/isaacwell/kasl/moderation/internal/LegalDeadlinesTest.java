package dev.isaacwell.kasl.moderation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 기관 등의 요청의 기한 계산: 첫날을 넣지 않고 세며(민법 제157조), 말일이 토요일·일요일·공휴일이면 다음 날로 늘린다(제161조). 계정 정지는 통지한 다음 날부터 7일을 센 다음 날 0시에 시작한다.
 */
class LegalDeadlinesTest {

    private static LegalDeadlines createDeadlines() {
        return new LegalDeadlines(day -> day.equals(LocalDate.of(2026, 4, 13)));
    }

    @Nested
    @DisplayName("of 테스트")
    class OfTest {

        @Test
        @DisplayName("말일이 평일이면 권장 처리일과 법정 기한이 같다")
        void of_weekday_sameDates() {
            // Given
            LegalDeadlines deadlines = createDeadlines();

            // When
            LegalDeadlines.Deadline deadline = deadlines.of(LocalDate.of(2026, 4, 6), 3);

            // Then
            assertThat(deadline.recommended()).isEqualTo(LocalDate.of(2026, 4, 9));
            assertThat(deadline.statutory()).isEqualTo(LocalDate.of(2026, 4, 9));
        }

        @Test
        @DisplayName("말일이 토요일이면 법정 기한은 주말과 공휴일을 넘긴 첫 평일이고 권장 처리일은 늘리지 않는다")
        void of_saturdayBeforeHoliday_extendsToFirstWorkday() {
            // Given
            LegalDeadlines deadlines = createDeadlines();

            // When
            LegalDeadlines.Deadline deadline = deadlines.of(LocalDate.of(2026, 4, 8), 3);

            // Then
            assertThat(deadline.recommended()).isEqualTo(LocalDate.of(2026, 4, 11));
            assertThat(deadline.statutory()).isEqualTo(LocalDate.of(2026, 4, 14));
        }
    }

    @Nested
    @DisplayName("suspensionStart 테스트")
    class SuspensionStartTest {

        @Test
        @DisplayName("12월 1일에 정지를 통지하면 휴일과 관계없이 12월 9일 0시에 정지한다")
        void suspensionStart_noticedDecemberFirst_startsNinth() {
            // Given
            LocalDate noticedOn = LocalDate.of(2026, 12, 1);

            // When
            LocalDate start = LegalRequests.suspensionStart(noticedOn);

            // Then
            assertThat(start).isEqualTo(LocalDate.of(2026, 12, 9));
        }
    }
}
