package dev.isaacwell.kasl.audit.internal;

/**
 * 지금 작업하는 행위자와 요청 정보를 알려 주는 자리.
 *
 * <p>
 * 감사 기록 코드가 인증·웹 계층을 직접 알지 않게 한다. 인증과 웹 계층이 이 빈을 등록해 로그인한 계정, 경로(UI/AI 도우미), 방문자 IP, User-Agent를 채운다. 등록된 빈이 없으면 코어의 기본
 * 구현이 {@link AuditContext#system()}을 돌려준다.
 */
@FunctionalInterface
public interface AuditContextProvider {

    /**
     * 지금의 행위자와 요청 정보. 요청 밖(예약 작업, 서버 명령)에서는 {@link AuditContext#system()}.
     */
    AuditContext current();
}
