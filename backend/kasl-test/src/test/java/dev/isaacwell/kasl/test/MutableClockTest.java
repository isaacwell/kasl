package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class MutableClockTest {

    @Nested
    @DisplayName("instant 테스트")
    class InstantTest {

        @Test
        @DisplayName("새 시계는 스스로 흐르지 않고 정해진 처음 시각에 멈춰 있다")
        void instant_newClock_returnsInitial() {
            // Given
            MutableClock clock = new MutableClock();

            // When
            Instant now = clock.instant();

            // Then
            assertThat(now).isEqualTo(MutableClock.INITIAL);
        }
    }

    @Nested
    @DisplayName("advance 테스트")
    class AdvanceTest {

        @Test
        @DisplayName("시간을 옮기면 그만큼 지난 시각을 돌려준다")
        void advance_fifteenMinutes_movesInstantForward() {
            // Given
            MutableClock clock = new MutableClock();

            // When
            clock.advance(Duration.ofMinutes(15));

            // Then
            assertThat(clock.instant()).isEqualTo(MutableClock.INITIAL.plus(Duration.ofMinutes(15)));
        }
    }

    @Nested
    @DisplayName("reset 테스트")
    class ResetTest {

        @Test
        @DisplayName("되돌리면 처음 시각으로 돌아간다")
        void reset_afterSet_returnsToInitial() {
            // Given
            MutableClock clock = new MutableClock();
            clock.set(Instant.parse("2031-01-01T00:00:00Z"));

            // When
            clock.reset();

            // Then
            assertThat(clock.instant()).isEqualTo(MutableClock.INITIAL);
        }
    }

    @Nested
    @DisplayName("withZone 테스트")
    class WithZoneTest {

        @Test
        @DisplayName("시간대를 바꾼 시계도 원래 시계와 함께 움직인다")
        void withZone_originalAdvanced_zonedClockFollows() {
            // Given
            MutableClock clock = new MutableClock();
            Clock seoul = clock.withZone(ZoneId.of("Asia/Seoul"));

            // When
            clock.advance(Duration.ofHours(1));

            // Then
            assertThat(seoul.instant()).isEqualTo(MutableClock.INITIAL.plus(Duration.ofHours(1)));
        }
    }
}
