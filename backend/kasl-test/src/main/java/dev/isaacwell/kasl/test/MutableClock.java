package dev.isaacwell.kasl.test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 테스트가 시간을 옮길 수 있는 {@link Clock}. 스스로 흐르지 않고 테스트가 정한 시각에 멈춰 있다.
 *
 * <p>
 * 15분 비활동 만료나 3년 보관 같은 동작을 {@code sleep} 없이 검사한다({@code docs/site-guide/testing.md} "단위·통합 테스트").
 * {@code @KaslIntegrationTest}가 이 시계를 {@code Clock} 빈으로 등록한다.
 */
public final class MutableClock extends Clock {

    /** 처음 시각. 실제 날짜와 상관없이 테스트 결과가 같도록 고정했다. */
    public static final Instant INITIAL = Instant.parse("2026-01-01T00:00:00Z");

    private final AtomicReference<Instant> now;

    private final ZoneId zone;

    /**
     * {@link #INITIAL}에 멈춘 UTC 시계를 만든다.
     */
    public MutableClock() {
        this(new AtomicReference<>(INITIAL), ZoneOffset.UTC);
    }

    private MutableClock(AtomicReference<Instant> now, ZoneId zone) {
        this.now = now;
        this.zone = zone;
    }

    /**
     * 시각을 정한다.
     */
    public void set(Instant instant) {
        now.set(instant);
    }

    /**
     * 시각을 주어진 만큼 앞으로(음수면 뒤로) 옮긴다.
     */
    public void advance(Duration duration) {
        now.updateAndGet(current -> current.plus(duration));
    }

    /**
     * 시각을 {@link #INITIAL}로 되돌린다. 테스트 앞에서 부른다.
     */
    public void reset() {
        now.set(INITIAL);
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    /**
     * 시간대만 다른 시계를 돌려준다. 시각은 원래 시계와 함께 움직인다.
     */
    @Override
    public Clock withZone(ZoneId newZone) {
        return new MutableClock(now, newZone);
    }

    @Override
    public Instant instant() {
        return now.get();
    }
}
