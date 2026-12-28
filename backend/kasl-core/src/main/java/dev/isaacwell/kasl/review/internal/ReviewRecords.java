package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.review.ReviewViews.ReviewRetentionChange;
import dev.isaacwell.kasl.review.ReviewViews.ReviewRetentionView;
import java.time.Period;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 점검 기록의 보관과 파기.
 *
 * <p>
 * 점검 기록(접속기록 점검, 권한 점검, 이행 점검, 유지 사유, 악성프로그램 검사 요약, 교육, 통지, 감사 기록의 확인 결과)에는 점검자와 계정의 이름이 들어 있다. 사이트가 고른 점검 기록의 보관
 * 기간({@code kasl.legal.review-records-retention-years}) 동안 두고 지운다. 정기 권한 점검은 3년보다 짧게 골라도 3년이고(고시 제5조 ③), 감사 로그에 사본이 있는
 * 두 종류는 감사 로그와 같이 3년이다({@link ReviewRecordKind}). 지우는 것은 {@code migrator} 소유의 {@code SECURITY DEFINER} 함수
 * {@code kasl_audit.purge_review_records(종류, 기간)}뿐이고 종류별 하한을 함수 안에서 강제한다. 앱은 이 테이블의 행을 고치거나 지울 수 없다.
 */
public class ReviewRecords {

    private final ReviewRecordRepository repository;

    private final AuditLog auditLog;

    private final Period chosen;

    private final @Nullable String reason;

    /**
     * @param repository
     *            점검 기록 저장소
     * @param auditLog
     *            파기를 기록할 감사 로그
     * @param chosen
     *            사이트가 고른 점검 기록의 보관 기간
     * @param reason
     *            그 기간을 고른 이유. 적지 않았으면 {@code null}
     */
    public ReviewRecords(ReviewRecordRepository repository, AuditLog auditLog, Period chosen,
            @Nullable String reason) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.chosen = chosen;
        this.reason = reason;
    }

    /**
     * 보관 기간이 지난 점검 기록을 종류마다 지운다. 지운 것이 있으면 종류마다 감사 로그({@code review.purge}: 종류, 적용한 기간, 지운 행 수)에 남긴다. 기준은 DB가 기록한 시각이다.
     *
     * @return 지운 행 수(모든 종류의 합)
     */
    @Transactional
    public long purgeExpired() {
        long total = 0;
        for (ReviewRecordKind kind : ReviewRecordKind.values()) {
            Period retention = kind.retention(chosen);
            long deleted = repository.purge(kind.name(), retention.toString());
            if (deleted > 0) {
                auditLog.record(AuditEntry.builder(ReviewAuditAction.PURGE)
                        .target("review-record", null)
                        .detail("kind", kind.name())
                        .detail("retention", retention.toString())
                        .detail("deleted_rows", deleted)
                        .build());
            }
            total += deleted;
        }
        return total;
    }

    /** 이 종류에 적용하는 보관 기간. */
    public Period retention(ReviewRecordKind kind) {
        return kind.retention(chosen);
    }

    /**
     * 정기 점검 탭과 점검 화면이 보이는 보관 기간: 고른 값, 정기 권한 점검에 적용하는 값, 이유, 감사 로그를 따르는 고정 기간, 설정 파일의 마지막 변경.
     */
    @Transactional(readOnly = true)
    public ReviewRetentionView retentionView() {
        ReviewRetentionChange change = repository.lastRetentionChange(List.of(RetentionChoices.SETTING_REVIEW_YEARS,
                RetentionChoices.SETTING_REVIEW_REASON, RetentionChoices.SETTING_REVIEW_APPLIED_ACCOUNT_REVIEW))
                .orElse(null);
        return new ReviewRetentionView(chosen.getYears(), retention(ReviewRecordKind.ACCOUNT_REVIEW).getYears(),
                ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION.getYears(), reason,
                ComplianceDefaults.AUDIT_LOG_RETENTION.getYears(), change);
    }
}
