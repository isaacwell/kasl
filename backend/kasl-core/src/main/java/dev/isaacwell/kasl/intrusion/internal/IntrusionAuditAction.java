package dev.isaacwell.kasl.intrusion.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 침해사고 기록의 감사 기록 종류.
 */
public enum IntrusionAuditAction implements AuditActionType {

    /** 침해사고를 등록했다. */
    OPEN("intrusion.incident.open"),

    /** 침해사고의 기록을 수정했다. */
    UPDATE("intrusion.incident.update"),

    /** 신고 기록이 변경되었다. */
    REPORT("intrusion.incident.report"),

    /** 이용자 통지 기록이 변경되었다. */
    NOTICE("intrusion.incident.notice"),

    /** 피해구제 사항 제출 기록이 변경되었다. */
    RELIEF("intrusion.incident.relief"),

    /** 유출 사고와 연결했다. 옮긴 신고 값이나 옮기지 않은 유출 사고 쪽 신고 값을 함께 남긴다. */
    LINK("intrusion.incident.link"),

    /** 침해사고를 종결했다. */
    CLOSE("intrusion.incident.close"),

    /** 종결한 침해사고를 다시 열었다. */
    REOPEN("intrusion.incident.reopen"),

    /** 종결 뒤 사이트가 선택한 보관 기간이 지난 기록을 지웠다. */
    PURGE("intrusion.incident.purge"),

    /** 신고하지 않은 침해사고가 있다고 운영 알림 메일로 알렸다. */
    REPORT_ALERT("intrusion.incident.report-alert");

    private final String code;

    IntrusionAuditAction(String code) {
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
        return AuditCategory.SECURITY;
    }
}
