package dev.isaacwell.kasl.core.internal;

import dev.isaacwell.kasl.core.BaseEntity;
import org.jspecify.annotations.Nullable;

/**
 * 지금 작업하는 계정의 id를 알려 준다. {@link BaseEntity}의 생성·수정자를 채우는 데 쓴다.
 *
 * <p>
 * 인증 영역({@code auth})이 빈으로 등록한다. 등록된 빈이 없으면 생성·수정자는 비어 있다.
 */
@FunctionalInterface
public interface CurrentActorIdProvider {

    /**
     * 로그인한 계정의 id. 로그인한 계정이 없으면(예약 작업, 서버 명령) {@code null}.
     */
    @Nullable
    Long currentActorId();
}
