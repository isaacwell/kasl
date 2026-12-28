package dev.isaacwell.kasl.core;

import dev.isaacwell.kasl.core.internal.CurrentActorIdProvider;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.Clock;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

/**
 * {@link BaseEntity}의 시각과 저장한 계정을 저장 직전에 채운다.
 *
 * <p>
 * Hibernate가 Spring의 빈 팩토리로 이 클래스를 만들기 때문에 생성자로 빈을 주입받는다. 사이트 코드가 직접 쓰지 않는다.
 */
class BaseEntityListener {

    private final Clock clock;

    private final ObjectProvider<CurrentActorIdProvider> actorIdProvider;

    /**
     * @param clock
     *            현재 시각의 출처
     * @param actorIdProvider
     *            로그인한 계정을 알려 주는 빈. 없으면 저장한 계정을 비워 둔다
     */
    public BaseEntityListener(Clock clock, ObjectProvider<CurrentActorIdProvider> actorIdProvider) {
        this.clock = clock;
        this.actorIdProvider = actorIdProvider;
    }

    @PrePersist
    void onPersist(BaseEntity entity) {
        entity.markCreated(clock.instant(), currentActorId());
    }

    @PreUpdate
    void onUpdate(BaseEntity entity) {
        entity.markUpdated(clock.instant(), currentActorId());
    }

    private @Nullable Long currentActorId() {
        CurrentActorIdProvider provider = actorIdProvider.getIfAvailable();
        if (provider == null) {
            return null;
        }
        return provider.currentActorId();
    }
}
