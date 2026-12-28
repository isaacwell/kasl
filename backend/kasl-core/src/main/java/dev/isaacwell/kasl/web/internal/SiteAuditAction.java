package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 사이트 설정과 주소 관리의 감사 로그 작업 종류. 설정 값의 변경 자체는 코어의 {@code setting.change}로 남는다.
 */
public enum SiteAuditAction implements AuditActionType {

    /** AI 크롤러 설정을 앞단(CDN·WAF)에 반영했다고 확인했다([반영 완료]). {@code detail}에 맞춘 값이 있다. */
    AI_CRAWLERS_CONFIRM("site.ai-crawlers.confirm"),

    /** 옛 주소 리다이렉트 규칙을 더했다. {@code detail}에 옛 경로, 새 경로, 종류, 출처가 있다. */
    REDIRECT_ADD("site.redirect.add"),

    /** 옛 주소 리다이렉트 규칙을 지웠다. */
    REDIRECT_REMOVE("site.redirect.remove"),

    /** 관리자 화면의 로고를 붙이거나 바꿨다. {@code detail}에 파일 id와 대체 텍스트가 있다. */
    ADMIN_LOGO_UPDATE("site.admin-logo.update"),

    /** 관리자 화면의 로고를 지웠다. */
    ADMIN_LOGO_REMOVE("site.admin-logo.remove");

    private final String code;

    SiteAuditAction(String code) {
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
        return AuditCategory.SETTING;
    }
}
