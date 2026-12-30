package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewViews.ScaleDutyRecord;
import dev.isaacwell.kasl.review.ReviewViews.ScaleDutyView;
import dev.isaacwell.kasl.review.ScaleDuty;
import dev.isaacwell.kasl.review.ScaleDutyStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 규모에 따른 의무의 이행 기록: 손해배상책임 보장(개인정보 보호법 제39조의7)과 정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3). 운영 주체의 법적 성격 질문 5·6의 답이 대상일 때만 "운영
 * 주체의 법적 성격" 화면에서 묻고 알린다. 기록({@code kasl_audit.scale_duty_check})은 덧붙이기만 한다.
 *
 * <p>
 * 답한 적이 없거나 마지막 답이 "아직 하지 않음"이면 알린다. 손해배상책임 보장은 "했음"으로 답한 뒤
 * 1년({@link ComplianceDefaults#DAMAGE_GUARANTEE_CHECK_INTERVAL})이 지나면 다시 알린다. 최고책임자는 한 번 지정·신고하면 되는 의무라 다시 묻지 않는다.
 */
public class ScaleDuties {

    private final ReviewRecordRepository repository;

    private final AuditLog auditLog;

    private final Predicate<ScaleDuty> subject;

    private final Clock clock;

    /**
     * @param repository
     *            점검 기록 저장소
     * @param auditLog
     *            감사 로그
     * @param subject
     *            그 의무의 대상인지(운영 주체의 법적 성격 질문 5·6)
     * @param clock
     *            현재 시각의 출처
     */
    public ScaleDuties(ReviewRecordRepository repository, AuditLog auditLog, Predicate<ScaleDuty> subject,
            Clock clock) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.subject = subject;
        this.clock = clock;
    }

    /** 대상인 의무와 마지막 답. 대상이 아닌 의무는 없다. */
    @Transactional(readOnly = true)
    public List<ScaleDutyView> list() {
        return Arrays.stream(ScaleDuty.values())
                .filter(subject)
                .map(duty -> new ScaleDutyView(duty, repository.lastScaleDuty(duty)
                        .orElse(null)))
                .toList();
    }

    /**
     * 의무 하나의 답을 오늘 날짜로 적는다.
     *
     * @throws InvalidInputException
     *             의무나 답을 고르지 않았을 때
     * @throws ConflictException
     *             운영 주체의 법적 성격에서 그 의무의 대상이 아닐 때
     */
    @Transactional
    public ScaleDutyRecord save(AdminPrincipal admin, ScaleDutyRequest request) {
        ScaleDuty duty = request.duty();
        if (duty == null) {
            throw InvalidInputException.of("duty", "kasl.review.error.required");
        }
        ScaleDutyStatus status = request.status();
        if (status == null) {
            throw InvalidInputException.of("status", "kasl.review.error.required");
        }
        if (!subject.test(duty)) {
            throw new ConflictException("kasl.review.error.scale-duty-not-subject");
        }
        LocalDate today = KstTime.today(clock);
        long id = repository.insertScaleDuty(Reviewer.of(admin), duty, status, today);
        auditLog.record(AuditEntry.builder(ReviewAuditAction.SCALE_DUTY_SAVE)
                .target("scale-duty-check", id)
                .detail("duty", duty.name())
                .detail("status", status.name())
                .detail("checked_on", today.toString())
                .build());
        return repository.lastScaleDuty(duty)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 이행 기록이 없습니다: " + id));
    }

    /**
     * 점검 알림: 답한 적이 없으면 {@code never-recorded}, 마지막 답이 "아직 하지 않음"이면 {@code not-yet}, 1년이 지나면 {@code interval-passed}.
     */
    public List<ReviewAlert> alerts() {
        List<ReviewAlert> alerts = new ArrayList<>();
        for (ScaleDuty duty : ScaleDuty.values()) {
            if (!subject.test(duty)) {
                continue;
            }
            CoreReviewAlertType type = duty == ScaleDuty.CISO
                    ? CoreReviewAlertType.CISO_REPORT_DUE
                    : CoreReviewAlertType.DAMAGE_GUARANTEE_DUE;
            Optional<ScaleDutyRecord> last = repository.lastScaleDuty(duty);
            if (last.isEmpty()) {
                alerts.add(ReviewAlert.of(type, "never-recorded"));
            } else if (last.get()
                    .status() == ScaleDutyStatus.NOT_YET) {
                alerts.add(ReviewAlert.of(type, "not-yet"));
            } else if (duty == ScaleDuty.DAMAGE_GUARANTEE) {
                LocalDate dueOn = last.get()
                        .checkedOn()
                        .plus(ComplianceDefaults.DAMAGE_GUARANTEE_CHECK_INTERVAL);
                if (dueOn.isBefore(KstTime.today(clock))) {
                    alerts.add(ReviewAlert.dated(type, "interval-passed", dueOn));
                }
            }
        }
        return alerts;
    }
}
