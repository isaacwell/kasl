package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 점검 중 확인 링크와 점검 일정이 감사 로그에 남기는 작업 종류.
 *
 * <p>
 * 상세({@code detail})에는 토큰이나 쿠키 값을 넣지 않는다. 링크를 받은 사람은 운영자가 붙인 표시({@code label})로만 가리킨다(개인정보를 넣지 않는다).
 */
public enum MaintenanceAuditAction implements AuditActionType {

    /** 확인 링크를 발급했다. {@code detail}에 기한과 표시가 있다. */
    PREVIEW_ISSUE("maintenance.preview.issue", AuditCategory.SECURITY),

    /** 확인 링크를 처음 썼다(쿠키를 받았다). 같은 링크의 두 번째 사용부터는 남기지 않는다. */
    PREVIEW_USE("maintenance.preview.use", AuditCategory.SECURITY),

    /** 점검이 끝났거나 회차가 바뀌었거나 운영자가 거둬, 그 회차의 확인 링크와 쿠키가 모두 무효가 됐다. */
    PREVIEW_INVALIDATE("maintenance.preview.invalidate", AuditCategory.SECURITY),

    /** 점검 일정을 새로 적었다. {@code detail}에 시작·끝 예정 시각과 내용이 있다. */
    SCHEDULE_CREATE("maintenance.schedule.create", AuditCategory.SETTING),

    /** 점검 일정을 고쳤다. {@code detail}에 바뀐 뒤와 앞의 값이 있다. */
    SCHEDULE_UPDATE("maintenance.schedule.update", AuditCategory.SETTING),

    /** 점검 일정을 지웠다. {@code detail}에 지운 값이 있다. */
    SCHEDULE_DELETE("maintenance.schedule.delete", AuditCategory.SETTING);

    private final String code;

    private final AuditCategory category;

    MaintenanceAuditAction(String code, AuditCategory category) {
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
