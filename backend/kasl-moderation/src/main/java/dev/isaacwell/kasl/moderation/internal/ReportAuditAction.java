package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 신고 기능의 감사 기록 종류. 신고인과 게시자의 정보는 넣지 않는다.
 */
public enum ReportAuditAction implements AuditActionType {

    /** 신고 접수(불법촬영물 등의 즉시 차단, 기관 요청 등록 포함). */
    CREATE("report.create", AuditCategory.CONTENT),

    /** 신고 처리(임시조치, 삭제, 조치하지 않음, 차단 해제, 심의 요청과 결과). */
    HANDLE("report.handle", AuditCategory.CONTENT),

    /** 불법촬영물 정식 신고·삭제요청서 접수. 신고인의 정보는 남기지 않는다. */
    FORMAL("report.formal", AuditCategory.PERSONAL_DATA),

    /** 조치에 대한 게시자의 의견 접수. 의견의 내용은 남기지 않는다. */
    OBJECTION_SUBMIT("report.objection.submit", AuditCategory.CONTENT),

    /** 게시자의 의견에 회신했다. 결과와 회신을 남긴다. */
    OBJECTION_ANSWER("report.objection.answer", AuditCategory.CONTENT),

    /** 정식 신고의 처리 결과 통지 기한 연장. */
    NOTICE_EXTEND("report.notice-extend", AuditCategory.CONTENT),

    /** 보유 기간이 지난 신고인 연락처의 파기. 건수만 남긴다. */
    CONTACT_PURGE("report.contact-purge", AuditCategory.PERSONAL_DATA),

    /** 처리 완료일부터 보관 기간({@code Reports.purgeRecords})이 지난 신고 기록의 파기. 건수만 남긴다. */
    PURGE("report.purge", AuditCategory.PERSONAL_DATA),

    /** 복원 뒤 다시 적용으로 신고 조치(차단·삭제)를 다시 걸었다. */
    REPLAY("report.replay", AuditCategory.CONTENT),

    /** 신고 처리 중의 삭제 요청: 내용을 비우지 않고 잠가 뒀다. 내용 없이 대상·신고 id·까닭만 남긴다. */
    DELETE_HOLD("report.delete-hold", AuditCategory.CONTENT),

    /** 삭제 요청 뒤 오래 처리하지 않아 내용을 보존 중인 신고가 있다고 운영 알림 메일로 알렸다. 건수만 남긴다. */
    DELETE_HOLD_ALERT("report.delete-hold-alert", AuditCategory.CONTENT),

    /** 판단을 기다린 지 오래된 신고가 있다고 운영 알림 메일로 알렸다. 건수만 남긴다. */
    OVERDUE_ALERT("report.overdue-alert", AuditCategory.CONTENT),

    /** 자동 차단 상한을 넘어 막지 않은 불법촬영물 등 신고가 있다고 운영 알림 메일로 알렸다. 건수만 남긴다. */
    NOT_BLOCKED_ALERT("report.not-blocked-alert", AuditCategory.CONTENT),

    /** 불법촬영물 등 신고를 접수하면서 바로 차단했다고 운영 알림 메일로 묶어 알렸다. 건수만 남긴다. */
    AUTO_BLOCKED_ALERT("report.auto-blocked-alert", AuditCategory.CONTENT),

    /** 결과 통지 기한이 닥친 정식 신고가 있다고 운영 알림 메일로 알렸다. 건수와 가장 이른 기한만 남긴다. */
    NOTICE_DUE_ALERT("report.notice-due-alert", AuditCategory.CONTENT),

    /** 백업에서 복원한 저작권 게시중단의 소송 제기 통보를 확인하라는 운영 알림 메일 발송(건수와 가장 이른 재개할 날만). */
    RESUME_RESTORED_ALERT("report.resume-restored-alert", AuditCategory.CONTENT),

    /** 신고 처리가 끝났는데 마무리되지 않고 남아 있던 잠가 둔 삭제를 매일 작업이 마무리했다. 종류별 건수만 남긴다. */
    DELETE_HOLD_SWEEP("report.delete-hold-sweep", AuditCategory.CONTENT),

    /**
     * 신고 상세에서 접어 둔 본문 미리보기를 열었다: 불법촬영물 등 신고의 글이나 사이트 설정으로 제목을 숨긴 막은 글. 본문은 넣지 않고 신고·대상과 접어 둔 까닭만 남긴다.
     */
    PREVIEW_OPEN("report.preview-open", AuditCategory.PERSONAL_DATA);

    private final String code;

    private final AuditCategory category;

    ReportAuditAction(String code, AuditCategory category) {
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
