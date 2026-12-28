package dev.isaacwell.kasl.accessibility.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 인증마크가 감사 로그에 남기는 작업 종류.
 */
public enum AccessibilityMarkAuditAction implements AuditActionType {

    /** 인증마크 정보를 새로 적었다. {@code detail}에 인증기관·인증일·만료일·범위와 파일 id가 있다. */
    CREATE("accessibility.mark.create", AuditCategory.SETTING),

    /** 인증마크 정보를 고쳤다. {@code detail}에 바뀐 뒤와 앞({@code *_before})의 값이 있다. */
    UPDATE("accessibility.mark.update", AuditCategory.SETTING),

    /** 인증마크 정보와 그림을 지웠다. {@code detail}에 지운 값이 있다. */
    DELETE("accessibility.mark.delete", AuditCategory.SETTING),

    /** 만료가 다가왔거나 지났다고 운영 알림 메일로 알렸다. 만료일만 남긴다. */
    EXPIRY_ALERT("accessibility.mark.expiry-alert", AuditCategory.SYSTEM),

    /** 만료일이 지나 마크 그림을 공개에서 내렸다(공개 media 주소로 열 수 없다). 예약 작업이 남기고 만료일만 남긴다. */
    EXPIRE("accessibility.mark.expire", AuditCategory.SYSTEM);

    private final String code;

    private final AuditCategory category;

    AccessibilityMarkAuditAction(String code, AuditCategory category) {
        this.code = code;
        this.category = category;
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
        return category;
    }
}
