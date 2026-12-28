package dev.isaacwell.kasl.core.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 짧은 시간 쓰는 캐시: 정한 시간, 비우기, 비우기 전에 읽기 시작한 옛 값을 넣지 않음.
 */
class ShortCacheTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("정한 시간 안에는 다시 읽지 않고, 시간이 지나면 다시 읽는다")
        void get_withinAndAfterTtl_loadsOnlyAfterExpiry() {
            // Given
            ShortCache<Integer> cache = new ShortCache<>(Duration.ofSeconds(5));
            AtomicInteger loads = new AtomicInteger();
            cache.get(NOW, loads::incrementAndGet);

            // When
            int within = cache.get(NOW.plusSeconds(4), loads::incrementAndGet);
            int after = cache.get(NOW.plusSeconds(5), loads::incrementAndGet);

            // Then
            assertThat(within).isEqualTo(1);
            assertThat(after).isEqualTo(2);
        }

        @Test
        @DisplayName("시간이 0이면 늘 새로 읽는다")
        void get_zeroTtl_alwaysLoads() {
            // Given
            ShortCache<Integer> cache = new ShortCache<>(Duration.ZERO);
            AtomicInteger loads = new AtomicInteger();
            cache.get(NOW, loads::incrementAndGet);

            // When
            int second = cache.get(NOW, loads::incrementAndGet);

            // Then
            assertThat(second).isEqualTo(2);
        }

        @Test
        @DisplayName("읽는 사이에 비우면(저장한 요청이 커밋하고 비움) 그 전에 읽기 시작한 옛 값을 넣지 않아 다음 읽기가 새 값을 본다")
        void get_invalidatedWhileLoading_doesNotKeepStaleValue() {
            // Given
            ShortCache<String> cache = new ShortCache<>(Duration.ofSeconds(5));
            cache.get(NOW, () -> {
                cache.invalidate();
                return "옛 값";
            });

            // When
            String next = cache.get(NOW, () -> "새 값");

            // Then
            assertThat(next).isEqualTo("새 값");
        }
    }

    @Nested
    @DisplayName("invalidate 테스트")
    class InvalidateTest {

        @Test
        @DisplayName("비우면 정한 시간 안이라도 다음에 다시 읽는다")
        void invalidate_withinTtl_nextGetLoads() {
            // Given
            ShortCache<Integer> cache = new ShortCache<>(Duration.ofSeconds(5));
            AtomicInteger loads = new AtomicInteger();
            cache.get(NOW, loads::incrementAndGet);

            // When
            cache.invalidate();

            // Then
            assertThat(cache.get(NOW, loads::incrementAndGet)).isEqualTo(2);
        }
    }
}
