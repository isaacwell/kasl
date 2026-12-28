package dev.isaacwell.kasl.core.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * DB에서 읽은 값 하나를 짧은 시간 쓰는 캐시. 이 인스턴스에서 바꾸면 비우고, 다른 인스턴스·서버 명령이 바꾼 값은 늦어도 정한 시간 뒤에 보인다.
 *
 * <p>
 * 비운 뒤에는 비우기 전에 읽기 시작한 값을 넣지 않는다. 다른 요청이 커밋 직전에 DB를 읽기 시작해 비운 뒤에 옛 값을 넣으면, 방금 커밋한 값이 정한 시간 동안 보이지 않는다(저장한 직후에 다시 읽은 화면이
 * 옛 상태를 보인다). 그래서 읽기 전에 본 칸과 넣을 때의 칸이 같을 때만 넣는다(비우기는 늘 새 칸을 만든다).
 *
 * @param <T>
 *            캐시하는 값
 */
public final class ShortCache<T> {

    private final Duration ttl;

    private final AtomicReference<Slot<T>> slot = new AtomicReference<>(Slot.empty());

    /**
     * @param ttl
     *            읽은 값을 쓰는 시간. 0이면 늘 새로 읽는다
     */
    public ShortCache(Duration ttl) {
        this.ttl = ttl;
    }

    /**
     * 정한 시간 안에 읽은 값이 있으면 그 값을, 없으면 새로 읽어 돌려준다.
     *
     * @param now
     *            지금 시각(읽은 때로 적는다)
     * @param loader
     *            DB에서 읽는다
     */
    public T get(Instant now, Supplier<T> loader) {
        Slot<T> current = slot.get();
        T cached = current.value();
        if (cached != null && !now.isBefore(current.loadedAt()) && now.isBefore(current.loadedAt()
                .plus(ttl))) {
            return cached;
        }
        T loaded = loader.get();
        if (!ttl.isZero()) {
            // 읽는 사이에 비웠거나 다른 요청이 넣었으면 넣지 않는다
            slot.compareAndSet(current, new Slot<>(loaded, now));
        }
        return loaded;
    }

    /** 바로 비운다. 지금 읽고 있는 요청의 값도 넣지 않는다. */
    public void invalidate() {
        slot.set(Slot.empty());
    }

    /** 트랜잭션 안이면 끝난 뒤에(커밋이든 롤백이든) 비우고, 밖이면 바로 비운다. 커밋 전의 값이 새지 않고 커밋된 값이 바로 보인다. */
    public void invalidateAfterCompletion() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            invalidate();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                invalidate();
            }
        });
    }

    private record Slot<T>(@Nullable T value, Instant loadedAt) {

        static <T> Slot<T> empty() {
            return new Slot<>(null, Instant.EPOCH);
        }
    }
}
