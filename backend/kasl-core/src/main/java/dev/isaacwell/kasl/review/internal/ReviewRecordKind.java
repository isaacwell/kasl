package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import java.time.Period;

/**
 * 점검 기록의 종류와 보관 기간. 파기 함수 {@code kasl_audit.purge_review_records(종류, 기간)}가 종류마다 하한을 강제한다: 앱 계정을 빼앗겨도 하한 안의 기록은 지울 수 없다.
 * 하한({@link #floor()})은 DB 함수의 상수와 같게 둔다(테스트가 맞춰 본다).
 *
 * <ul>
 * <li>사이트가 고른 점검 기록의 보관 기간({@code kasl.legal.review-records-retention-years})을 따르는 일곱 종류. 정기 권한 점검은 안전성 확보조치 기준 제5조 ③에
 * 따라 3년보다 짧게 골라도 3년이다
 * <li>감사 로그에 사본이 있어 감사 로그와 같이 3년 두는 두 종류(감사 기록의 확인 결과, 장기 미사용 계정 유지 사유). 법이 아니라 감사 로그에 맞춘 선택이다
 * </ul>
 */
public enum ReviewRecordKind {

    /** 접속기록 점검({@code access_review}). */
    ACCESS_REVIEW(Period.ofYears(1), false),

    /** 정기 권한 점검과 그 항목({@code account_review}, {@code account_review_item}). 하한 3년(고시 제5조 ③). */
    ACCOUNT_REVIEW(ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION, false),

    /** 이행 점검과 항목·조치({@code plan_review}, {@code plan_review_item}, {@code plan_review_action}). */
    PLAN_REVIEW(Period.ofYears(1), false),

    /** 장기 미사용 계정의 유지 사유({@code dormant_account_keep}). 감사 로그를 따라 3년 고정. */
    DORMANT_KEEP(ComplianceDefaults.AUDIT_LOG_RETENTION, true),

    /** 악성프로그램 검사 요약({@code malware_scan_log}). */
    MALWARE_SCAN(Period.ofYears(1), false),

    /** 개인정보취급자 교육과 교육받은 관리자({@code privacy_training}, {@code privacy_training_attendee}). */
    PRIVACY_TRAINING(Period.ofYears(1), false),

    /** 감사 기록의 확인 결과·소명({@code audit_check}). 감사 로그를 따라 3년 고정. */
    AUDIT_CHECK(ComplianceDefaults.AUDIT_LOG_RETENTION, true),

    /** 이용·제공 내역 통지와 알릴 의무가 있는지의 답({@code usage_notice}, {@code usage_notice_target}). */
    USAGE_NOTICE(Period.ofYears(1), false),

    /** 규모에 따른 의무의 이행 기록({@code scale_duty_check}). */
    SCALE_DUTY(Period.ofYears(1), false);

    private final Period floor;

    private final boolean followsAuditLog;

    ReviewRecordKind(Period floor, boolean followsAuditLog) {
        this.floor = floor;
        this.followsAuditLog = followsAuditLog;
    }

    /** DB 함수가 강제하는 하한. 이보다 짧은 기간으로 부르면 함수가 거부한다(22023). */
    public Period floor() {
        return floor;
    }

    /** 감사 로그를 따라 3년 고정인지(사이트가 고른 값을 따르지 않는다). */
    public boolean followsAuditLog() {
        return followsAuditLog;
    }

    /**
     * 이 종류에 적용하는 보관 기간.
     *
     * @param chosen
     *            사이트가 고른 점검 기록의 보관 기간
     */
    public Period retention(Period chosen) {
        if (followsAuditLog) {
            return ComplianceDefaults.AUDIT_LOG_RETENTION;
        }
        if (this == ACCOUNT_REVIEW
                && chosen.getYears() < ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION.getYears()) {
            return ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION;
        }
        return chosen;
    }
}
