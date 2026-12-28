package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditLog;
import org.jspecify.annotations.Nullable;

/**
 * 지금 실행 중인 작업의 행위자와 요청 정보. {@link AuditContextProvider}가 내놓고 {@link AuditLog}가 기록에 채운다.
 *
 * @param actor
 *            행위자
 * @param channel
 *            작업이 들어온 경로
 * @param ip
 *            방문자 IP(신뢰하는 프록시를 거쳐 판정한 값). 요청이 아니면 {@code null}. PostgreSQL {@code inet}으로 읽을 수 있는 글자여야 한다. 회원·비회원이 한 일이면
 *            {@link AuditLog}가 저장하지 않는다({@code userAgent}도 같다)
 * @param userAgent
 *            브라우저의 User-Agent. 요청이 아니면 {@code null}
 */
public record AuditContext(AuditActor actor, AuditChannel channel, @Nullable String ip, @Nullable String userAgent) {

    /**
     * 요청 밖의 실행(예약 작업, 서버 명령): 시스템 행위자, {@code SYSTEM} 경로, 요청 정보 없음.
     */
    public static AuditContext system() {
        return new AuditContext(AuditActor.system(), AuditChannel.SYSTEM, null, null);
    }
}
