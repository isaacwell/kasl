package dev.isaacwell.kasl.auth.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 보안 알림 메일을 보낼 만한 일이 일어났음을 알리는 이벤트.
 *
 * <p>
 * {@code AdminMails}가 {@code @EventListener}로 바로 받아 알림 메일을 발송 대기에 넣는다. 받는 사람은 본인이고, 종류에 따라 최고관리자 전체도 받는다. 대부분 업무 트랜잭션
 * 안에서 내므로, 그 트랜잭션이 롤백되면 메일도 나가지 않는다. 로그인 성공, 계정 잠금, 패스키의 복제 의심은 트랜잭션 밖에서 낸다. 토큰이나 링크는 담지 않는다.
 *
 * @param type
 *            종류
 * @param adminUserId
 *            대상 계정
 * @param at
 *            일어난 시각
 * @param ip
 *            요청의 방문자 IP. 요청 밖(서버 명령)이면 {@code null}
 */
public record AdminSecurityEvent(Type type, long adminUserId, Instant at, @Nullable String ip) {

    /**
     * 이벤트의 종류.
     */
    public enum Type {

        /** 로그인 성공. 처음 보는 IP인지 판정해 알리는 데 쓴다. */
        LOGIN,

        /** 실패가 쌓여 계정이 잠겼다. */
        ACCOUNT_LOCKED,

        /** 패스키를 등록했다. */
        PASSKEY_REGISTERED,

        /** 패스키를 지웠다. */
        PASSKEY_DELETED,

        /** 패스키를 일시 중지했다. */
        PASSKEY_SUSPENDED,

        /** 서명 횟수가 되감긴 패스키(복제 의심)의 로그인이나 재인증을 막았다. 패스키는 지우지 않는다. */
        PASSKEY_ANOMALY,

        /** 재설정 링크를 발급했다(기존 패스키와 세션 무효). 최고관리자 전체에도 알린다. */
        RESET_LINK_ISSUED,

        /** 역할이 바뀌었다. */
        ROLE_CHANGED,

        /** 계정이 중지됐다. 최고관리자 전체에도 알린다. */
        ACCOUNT_SUSPENDED,

        /** 복구 확인 링크를 열어 복구 코드 하나를 썼다. */
        RECOVERY_CODE_USED,

        /**
         * 복구로 새 패스키를 등록해 복구를 마쳤다. 기존 패스키와 세션, 복구 코드가 모두 무효가 됐다. 메일함과 복구 코드를 손에 넣은 다른 사람이 한 일일 수 있으므로 최고관리자 전체에도 알린다.
         */
        RECOVERY_COMPLETED,

        /** 복구 코드를 다시 발급했다. 이전 코드는 모두 무효다. */
        RECOVERY_CODES_REGENERATED
    }
}
