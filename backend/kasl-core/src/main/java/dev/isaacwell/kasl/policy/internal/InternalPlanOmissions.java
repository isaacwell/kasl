package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.legal.OrganizationType;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import java.time.Clock;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내부 관리계획의 생략 기록: 안전성 확보조치 기준 제4조 ① 단서("1만명 미만의 정보주체에 관하여 개인정보를 처리하는 소상공인ㆍ개인ㆍ단체의 경우에는 생략할 수 있다")로 내부 관리계획을 세우지 않는 사이트가
 * [생략함]을 고르면 고른 사람과 날짜를 남긴다.
 *
 * <p>
 * 이 값을 읽는 곳은 여기 한 곳이다: 사이트 공개 준비의 내부 관리계획 단계(생략했으면 완료), 점검 알림 "시행 중인 내부 관리계획 없음"(생략했으면 내지 않는다), 초안 작성 도우미의 단서 안내. 단서에
 * 해당하는지는 KASL이 판정하지 않는다: 최고관리자가 두 조건을 확인하고 고른 것을 기록하고, 기록과 취소는 감사 로그에 남는다.
 *
 */
public class InternalPlanOmissions {

    private final InternalPlanOmissionRepository repository;

    private final AuditLog auditLog;

    private final Clock clock;

    private final OrganizationType organizationType;

    private final BooleanSupplier planExists;

    /**
     * @param repository
     *            저장소
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     * @param organizationType
     *            운영 주체의 종류. 화면이 고른 구분과 맞지 않을 때의 안내를 고른다
     * @param planExists
     *            시행 중이거나 시행을 예약한 내부 관리계획이 있는지
     */
    public InternalPlanOmissions(InternalPlanOmissionRepository repository, AuditLog auditLog, Clock clock,
            OrganizationType organizationType, BooleanSupplier planExists) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.clock = clock;
        this.organizationType = organizationType;
        this.planExists = planExists;
    }

    /** 운영 주체의 종류. 화면이 고른 구분과 맞지 않을 때의 안내를 고른다. */
    public OrganizationType organizationType() {
        return organizationType;
    }

    /** 시행 중이거나 시행을 예약한 내부 관리계획이 있는지. 있으면 생략 기록이 있어도 그 계획이 적용된다. */
    @Transactional(readOnly = true)
    public boolean planExists() {
        return planExists.getAsBoolean();
    }

    /**
     * 지금의 생략 기록. 생략하지 않았으면 빈 값.
     */
    @Transactional(readOnly = true)
    public Optional<InternalPlanOmission> current() {
        return repository.find();
    }

    /**
     * 지금 적용되는 생략 기록. 생략하지 않았거나, 시행 중이거나 시행을 예약한 계획이 있으면 빈 값.
     */
    @Transactional(readOnly = true)
    public Optional<InternalPlanOmission> inEffect() {
        return planExists.getAsBoolean() ? Optional.empty() : repository.find();
    }

    /**
     * 내부 관리계획을 단서로 생략한다고 기록했는지.
     */
    @Transactional(readOnly = true)
    public boolean omitted() {
        return repository.find()
                .isPresent();
    }

    /**
     * 생략한다고 기록한다. 이미 기록했으면 고른 구분과 고른 사람·날짜를 새로 적는다.
     *
     * @throws InvalidInputException
     *             구분을 고르지 않았거나 1만 명 미만임을 확인하지 않았을 때, 시행 중이거나 시행을 예약한 계획이 있을 때
     */
    @Transactional
    public InternalPlanOmission record(AdminPrincipal admin, InternalPlanOmissionRequest request) {
        InternalPlanOmissionGround entity = request.entity();
        if (entity == null) {
            throw InvalidInputException.of("entity", "kasl.policy.error.omission-entity");
        }
        if (!request.underTenThousand()) {
            throw InvalidInputException.of("underTenThousand", "kasl.policy.error.omission-under-ten-thousand");
        }
        if (planExists.getAsBoolean()) {
            throw InvalidInputException.of("entity", "kasl.policy.error.omission-plan-exists");
        }
        InternalPlanOmission omission = new InternalPlanOmission(entity, clock.instant(), admin.displayName());
        repository.save(omission, admin.id());
        auditLog.record(AuditEntry.builder(PolicyAuditAction.INTERNAL_PLAN_OMIT)
                .target(PolicyDocuments.TARGET, null, PolicyKind.INTERNAL_PLAN.name())
                .detail("entity", entity.name())
                .detail("underTenThousand", true)
                .build());
        return omission;
    }

    /**
     * 생략 기록을 취소한다(사이트가 커졌거나 내부 관리계획을 세우기로 했다). 기록이 없으면 아무것도 바꾸지 않는다.
     */
    @Transactional
    public void cancel() {
        Optional<InternalPlanOmission> before = repository.find();
        if (before.isEmpty()) {
            return;
        }
        repository.delete();
        auditLog.record(AuditEntry.builder(PolicyAuditAction.INTERNAL_PLAN_OMIT_CANCEL)
                .target(PolicyDocuments.TARGET, null, PolicyKind.INTERNAL_PLAN.name())
                .detail("entity", before.get()
                        .entity()
                        .name())
                .build());
    }
}
