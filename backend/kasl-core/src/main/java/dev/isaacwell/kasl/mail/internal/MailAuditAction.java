package dev.isaacwell.kasl.mail.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 메일 영역이 감사 로그에 남기는 작업 종류. 상세에는 메일의 종류와 발송 대기 행의 id만 넣고 본문, 링크, 받는 사람은 넣지 않는다.
 */
public enum MailAuditAction implements AuditActionType {

    /** 메일을 끝내 보내지 못했다(알림 메일은 24시간, 여러 사람에게 보낸 묶음은 5일 재시도 뒤, 링크 메일은 짧은 재시도 뒤). */
    SEND_FAILURE("mail.send.failure"),

    /** 연속 실패로 메일 장애 상태가 됐다. */
    OUTAGE("mail.outage");

    private final String code;

    MailAuditAction(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return AuditCategory.SYSTEM;
    }
}
