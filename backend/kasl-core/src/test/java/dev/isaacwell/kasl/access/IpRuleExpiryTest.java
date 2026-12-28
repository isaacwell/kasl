package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpRuleExpiry;
import java.time.Instant;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * IP 규칙의 만료 시각을 정한 날짜로 읽히게 적는지.
 */
class IpRuleExpiryTest {

    @Nested
    @DisplayName("lastDayOrTime 테스트")
    class LastDayOrTimeTest {

        @Test
        @DisplayName("한국 시간 자정에 만료되면 다음 날이 아니라 정한 날짜를 적는다")
        void lastDayOrTime_koreanMidnight_returnsChosenDay() {
            // When
            String text = IpRuleExpiry.lastDayOrTime(Instant.parse("2027-01-05T15:00:00Z"), Locale.KOREAN);

            // Then
            assertThat(text).isEqualTo("2027. 1. 5.");
        }

        @Test
        @DisplayName("시각까지 정한 만료는 시각을 함께 적는다")
        void lastDayOrTime_otherTime_returnsDateAndTime() {
            // When
            String text = IpRuleExpiry.lastDayOrTime(Instant.parse("2027-01-05T05:30:00Z"), Locale.KOREAN);

            // Then
            assertThat(text).isEqualTo("2027. 1. 5. 오후 2:30");
        }
    }
}
