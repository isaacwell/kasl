package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.core.ModuleApi;
import org.jspecify.annotations.Nullable;

/**
 * 지금 요청을 보낸 계정을 감사 기록의 행위자로 알려 주는 자리. 인증 영역({@code auth})과 회원 모듈이 빈으로 등록한다.
 *
 * <p>
 * 코어의 웹용 {@link AuditContextProvider}가 방문자 IP와 User-Agent는 스스로 채우고, 행위자만 이 빈에 묻는다. 빈이 없거나 로그인한 계정이 없으면 행위자는 이름 없는
 * 시스템이다(로그인 전의 요청, 공개 폼 제출).
 */
@FunctionalInterface
@ModuleApi
public interface AuditActorProvider {

    /**
     * 로그인한 계정. 없으면 {@code null}.
     */
    @Nullable
    AuditActor currentActor();
}
