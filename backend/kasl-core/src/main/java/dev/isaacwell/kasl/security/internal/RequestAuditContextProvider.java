package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorProvider;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.internal.AuditContext;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 웹 요청 안에서 감사 기록의 요청 정보를 채운다: 방문자 IP(신뢰하는 프록시를 거쳐 판정한 값), User-Agent, 경로({@code UI}).
 *
 * <p>
 * 행위자는 인증 영역이 등록한 {@link AuditActorProvider}에 묻는다. 요청 밖(예약 작업, 서버 명령)에서는 {@link AuditContext#system()}이다.
 */
public final class RequestAuditContextProvider implements AuditContextProvider {

    /** User-Agent는 방문자가 정하는 값이라 길이를 제한해 저장한다. */
    static final int MAX_USER_AGENT_LENGTH = 512;

    private final ClientIpResolver clientIpResolver;

    private final ObjectProvider<AuditActorProvider> actorProvider;

    /**
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param actorProvider
     *            로그인한 계정을 알려 주는 빈(인증 영역). 없을 수 있다
     */
    public RequestAuditContextProvider(ClientIpResolver clientIpResolver,
            ObjectProvider<AuditActorProvider> actorProvider) {
        this.clientIpResolver = clientIpResolver;
        this.actorProvider = actorProvider;
    }

    @Override
    public AuditContext current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            return AuditContext.system();
        }
        HttpServletRequest request = servletAttributes.getRequest();
        return new AuditContext(currentActor(), AuditChannel.UI, clientIpResolver.resolve(request)
                .ip(), userAgent(request));
    }

    private AuditActor currentActor() {
        // 제공자는 여럿일 수 있다(관리자 인증, 회원 모듈). 순서대로 물어 처음 나온 계정을 쓴다.
        for (AuditActorProvider provider : actorProvider.orderedStream()
                .toList()) {
            AuditActor actor = provider.currentActor();
            if (actor != null) {
                return actor;
            }
        }
        return AuditActor.system();
    }

    private static @Nullable String userAgent(HttpServletRequest request) {
        String value = request.getHeader(HttpHeaders.USER_AGENT);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() > MAX_USER_AGENT_LENGTH ? value.substring(0, MAX_USER_AGENT_LENGTH) : value;
    }
}
