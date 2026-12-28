package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 정기 점검이 감사 로그에 남기는 작업 종류.
 */
public enum ReviewAuditAction implements AuditActionType {

    /** 접속기록 점검 화면을 조회했다(이상 징후와 IP별 현황). 접속지가 들어 있어 조회도 남긴다. */
    ACCESS_VIEW("review.access.view", AuditCategory.PERSONAL_DATA),

    /** 접속기록 점검을 저장했다. {@code detail}에 점검 기간, 이상 징후 건수, 조치 건수가 있다. */
    ACCESS_SAVE("review.access.save", AuditCategory.SECURITY),

    /** 정기 권한 점검을 저장했다. {@code detail}에 유지·변경·중지 건수가 있다. 계정별 변경은 계정 관리의 기록으로 따로 남는다. */
    ACCOUNT_SAVE("review.account.save", AuditCategory.ACCOUNT),

    /** 장기 미사용 계정을 유지하기로 했다. {@code detail}에 사유와 다음 안내 시각이 있다. */
    DORMANT_KEEP("review.dormant.keep", AuditCategory.ACCOUNT),

    /** 내부 관리계획 이행 점검을 저장했다. */
    PLAN_SAVE("review.plan.save", AuditCategory.SYSTEM),

    /**
     * 이행 점검의 미흡 항목에 조치 기록(조치 완료, 기한 변경, 완료 취소)을 덧붙였다. {@code detail}에 점검 id, 호 번호, 종류, 완료일·새 기한이 있다. 글은 넣지 않는다.
     */
    PLAN_ACTION_RECORD("review.plan.action.record", AuditCategory.SYSTEM),

    /**
     * 이행 점검 미흡 항목의 조치 기한을 최고관리자에게 이메일로 알렸다 (시스템 행위자 {@code plan-action-alert}). {@code detail}에 기한 지남·다가옴 개수, 가장 이른 기한,
     * 받는 사람 수, 발송 시각({@code sent_at})이 있다. 다시 알릴 때를 이 기록으로 판단한다.
     */
    PLAN_ACTION_ALERT("review.plan.action-alert", AuditCategory.SYSTEM),

    /** 개인정보취급자 교육 기록을 적었다. {@code detail}에 실시일이 있다. */
    TRAINING_SAVE("review.training.save", AuditCategory.SYSTEM),

    /**
     * 개인정보 이용·제공 내역 통지 기록을 적었다. {@code detail}에 통지일, 방법, 경로(KASL이 보냈으면), 정보주체 수가 있다. 받은 사람은 보낸 경로의 감사 기록에 있다.
     */
    USAGE_NOTICE_SAVE("review.usage-notice.save", AuditCategory.PERSONAL_DATA),

    /** 올해 개인정보 이용·제공 내역을 알릴 의무가 있는지 답했다. {@code detail}에 해, 답, 그때 이 사이트가 개인정보를 보관하던 수의 합계가 있다. */
    USAGE_NOTICE_TARGET_SAVE("review.usage-notice-target.save", AuditCategory.SYSTEM),

    /** 규모에 따른 의무(손해배상책임 보장, 정보보호 최고책임자)를 이행했는지 답했다. {@code detail}에 의무, 답, 답한 날이 있다. */
    SCALE_DUTY_SAVE("review.scale-duty.save", AuditCategory.SYSTEM),

    /** 점검 기록을 내려받았다. {@code detail}에 종류, 기간, 사유가 있다. */
    EXPORT("review.export", AuditCategory.PERSONAL_DATA),

    /** 종류마다 정한 보관 기간이 지난 점검 기록을 파기했다. {@code detail}에 지운 행 수가 있다. */
    PURGE("review.purge", AuditCategory.SYSTEM),

    /**
     * 감사 기록 하나에 확인 결과를 적었다. 대상은 그 감사 기록이고 {@code detail}에 확인 결과의 내용 전부(판단, 확인한 내용, 후속 조치)가 있어 일별 봉인이 덮는다.
     */
    AUDIT_CHECK_RECORD("audit.check.record", AuditCategory.SECURITY),

    /** 감사 기록의 당사자 관리자에게 사유 확인(소명)을 요청했다. {@code detail}에 요청받은 관리자와 요청 내용이 있다. */
    AUDIT_CHECK_REQUEST("audit.check.request", AuditCategory.SECURITY),

    /** 사유 확인(소명)을 요청받은 관리자가 소명을 적었다. {@code detail}에 답한 요청과 소명이 있다. */
    AUDIT_CHECK_EXPLAIN("audit.check.explain", AuditCategory.SECURITY),

    /**
     * 근무 시간 외 판정에 쓰는 휴일을 더했다. 최고관리자가 더했거나, 예약 작업이 규칙으로 계산해 넣었다(행위자 {@code holiday-rules}). {@code detail}에 날짜, 종류, 넣은
     * 곳, 이름이 있다.
     */
    HOLIDAY_ADD("review.holiday.add", AuditCategory.SYSTEM),

    /**
     * 예약 작업이 KASL 업데이트로 바뀐 규칙에 맞춰 오늘 이후의 공휴일 하나의 종류나 이름을 고쳤다. {@code detail}에 날짜와 전후의 종류·이름이 있다.
     */
    HOLIDAY_CHANGE("review.holiday.change", AuditCategory.SYSTEM),

    /**
     * 휴일을 지웠다. 최고관리자가 화면에서 더한 날(오늘 이후의 날, 지난 날은 더한 그날에만)을 지웠거나, 예약 작업이 바뀐 규칙에 없는 오늘 이후의 공휴일을 지웠다. {@code detail}에 날짜,
     * 종류, 넣은 곳, 이름이 있다.
     */
    HOLIDAY_REMOVE("review.holiday.remove", AuditCategory.SYSTEM),

    /** 최고관리자가 그 해의 공휴일(선거일·임시공휴일)을 확인했다고 적었다. {@code detail}에 해가 있다. */
    HOLIDAY_CHECK("review.holiday.check", AuditCategory.SYSTEM),

    /**
     * 근무 시간 외 판정의 기관 근무 시간에 새 기준을 더했다. 최고관리자가 화면에서 더했거나, 앱이 처음 뜰 때 설정 파일의 처음 값을 넣었다(행위자 {@code work-hours-config}).
     * {@code detail}에 적용 시작, 판정 여부와 끈 사유, 휴일 여부, 요일별 근무 시간이 있다.
     */
    WORK_HOURS_CHANGE("review.work-hours.change", AuditCategory.SYSTEM),

    /** 아직 적용되지 않은 기관 근무 시간 기준을 지웠다. {@code detail}은 {@link #WORK_HOURS_CHANGE}와 같다. */
    WORK_HOURS_CANCEL("review.work-hours.cancel", AuditCategory.SYSTEM),

    /** 관리자 계정 하나를 근무 시간 외 판정에서 뺐다. 대상은 그 계정이고 {@code detail}에 표시 이름과 사유가 있다. */
    WORK_HOURS_EXEMPT("review.work-hours.exempt", AuditCategory.SECURITY),

    /** 판정에서 뺀 계정을 다시 판정하게 했다. 대상은 그 계정이고 {@code detail}에 표시 이름과 뺐을 때의 사유가 있다. */
    WORK_HOURS_EXEMPT_END("review.work-hours.exempt-end", AuditCategory.SECURITY);

    private final String code;

    private final AuditCategory category;

    ReviewAuditAction(String code, AuditCategory category) {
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
