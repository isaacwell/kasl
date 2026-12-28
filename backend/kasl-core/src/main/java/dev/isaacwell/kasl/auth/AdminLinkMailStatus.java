package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 초대·재설정 링크 메일의 발송 결과 ({@code kasl.admin_user.link_mail_status}).
 *
 * <p>
 * 링크가 든 메일은 요청 처리 밖에서 보내므로 결과가 응답보다 늦게 정해진다. 계정 관리 화면은 이 값으로 "보내는 중", "발송 실패"와 [다시 보내기]를 보여 준다.
 */
@ModuleApi
public enum AdminLinkMailStatus {

    /** 보내는 중이다. */
    SENDING,

    /** 보냈다. */
    SENT,

    /** 보내지 못했다. 링크의 토큰은 버려졌다. 다시 보내야 한다. */
    FAILED
}
