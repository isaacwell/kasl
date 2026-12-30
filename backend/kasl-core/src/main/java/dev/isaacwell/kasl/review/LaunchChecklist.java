package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.review.internal.LaunchStepDeferralRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사이트 공개 준비: 등록된 {@link LaunchStepProvider}의 단계를 차례대로 모으고 지금 상태를 센다.
 *
 * <p>
 * "다 했다"는 표시를 저장하지 않는다. 목록은 늘 실제 상태에서 세므로 뒤에 모듈을 더하거나 값이 비면 그 단계가 다시 할 일이 된다. 저장하는 것은 [나중에 하기]로 미룬 단계뿐이고
 * ({@code kasl.launch_step_deferral}), 미루기와 되돌리기는 감사 로그에 남는다.
 *
 * <p>
 * 제공자 하나가 실패하면 그 제공자의 단계는 빠지고 오류 로그가 남는다. 단계의 판정이 실패하면 그 단계는 {@link LaunchStepState#UNKNOWN}이다(완료로 세지 않는다).
 */
public class LaunchChecklist {

    private static final Logger log = LoggerFactory.getLogger(LaunchChecklist.class);

    /** 감사 기록의 대상 종류. */
    public static final String TARGET = "launch-step";

    private final List<LaunchStepProvider> providers;

    private final LaunchStepDeferralRepository deferrals;

    private final AuditLog auditLog;

    private final Clock clock;

    /**
     * 판정한 단계 하나.
     *
     * @param step
     *            단계
     * @param status
     *            지금 상태
     * @param deferral
     *            미룬 기록. 미루지 않았거나 이미 끝낸 단계면 {@code null}
     */
    public record Evaluated(LaunchStep step, LaunchStepStatus status, @Nullable LaunchStepDeferral deferral) {

        /** 할 일이고 미루지 않았는지. */
        public boolean openAndNotDeferred() {
            return status.state() == LaunchStepState.OPEN && deferral == null;
        }
    }

    /**
     * @param providers
     *            단계 제공자들
     * @param deferrals
     *            미룬 단계의 저장소
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     */
    public LaunchChecklist(List<LaunchStepProvider> providers, LaunchStepDeferralRepository deferrals,
            AuditLog auditLog, Clock clock) {
        this.providers = List.copyOf(providers);
        this.deferrals = deferrals;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /**
     * 이 사이트의 단계(차례대로). 이름이 겹치면 앞의 것만 쓴다.
     */
    public List<LaunchStep> steps() {
        List<LaunchStep> steps = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (LaunchStepProvider provider : providers) {
            List<LaunchStep> provided;
            try {
                provided = provider.launchSteps();
            } catch (RuntimeException e) {
                log.error("공개 준비 단계를 만들지 못했습니다: {}", provider.getClass()
                        .getName(), e);
                continue;
            }
            for (LaunchStep step : provided) {
                if (codes.add(step.code())) {
                    steps.add(step);
                } else {
                    log.error("공개 준비 단계의 이름이 겹칩니다(뒤의 것은 쓰지 않습니다): {}", step.code());
                }
            }
        }
        steps.sort(Comparator.comparingInt(LaunchStep::order));
        return List.copyOf(steps);
    }

    /**
     * 단계마다의 지금 상태(차례대로).
     */
    @Transactional(readOnly = true)
    public List<Evaluated> current() {
        return evaluate(steps());
    }

    private List<Evaluated> evaluate(List<LaunchStep> steps) {
        Map<String, LaunchStepDeferral> deferred = deferrals.all();
        List<Evaluated> result = new ArrayList<>();
        for (LaunchStep step : steps) {
            LaunchStepStatus status = evaluate(step);
            LaunchStepDeferral deferral = status.state() == LaunchStepState.DONE || !step.deferrable()
                    ? null
                    : deferred.get(step.code());
            result.add(new Evaluated(step, status, deferral));
        }
        return List.copyOf(result);
    }

    /**
     * 다음 할 일: 차례대로 첫 "할 일이고, 미루지 않았고, 갈 화면이 있는" 단계. 없으면 {@code null}.
     *
     * @param evaluated
     *            {@link #current()}의 결과
     */
    public static @Nullable Evaluated next(List<Evaluated> evaluated) {
        return evaluated.stream()
                .filter(item -> item.openAndNotDeferred() && item.step()
                        .link() != null)
                .findFirst()
                .orElse(null);
    }

    /**
     * 공개 준비 목록이 맡은 점검 알림의 종류({@link ReviewAlertType#code()}). 최고관리자의 할 일에서 이 종류를 뺀다(미룬 단계의 것도 뺀다). 다만
     * {@link LaunchStep#alertsOutsideList()}인 단계의 것은 그 단계가 목록에 할 일로 보이는 동안만 뺀다. 메뉴 담당자의 알림에서는 빼지 않는다.
     */
    @Transactional(readOnly = true)
    public Set<String> coveredAlertKinds() {
        List<LaunchStep> steps = steps();
        Set<String> released = new HashSet<>();
        if (steps.stream()
                .anyMatch(LaunchStep::alertsOutsideList)) {
            List<Evaluated> evaluated = evaluate(steps);
            // 화면은 미루지 않은 단계가 모두 끝나면 목록을 접는다
            boolean collapsed = evaluated.stream()
                    .allMatch(item -> item.status()
                            .state() == LaunchStepState.DONE || item.deferral() != null);
            evaluated.stream()
                    .filter(item -> item.step()
                            .alertsOutsideList()
                            && (collapsed || item.status()
                                    .state() == LaunchStepState.DONE))
                    .forEach(item -> released.add(item.step()
                            .code()));
        }
        Set<String> kinds = new LinkedHashSet<>();
        for (LaunchStep step : steps) {
            if (!released.contains(step.code())) {
                step.alertKinds()
                        .forEach(type -> kinds.add(type.code()));
            }
        }
        return Set.copyOf(kinds);
    }

    /**
     * 단계 하나를 [나중에 하기]로 미룬다. 사유는 묻지 않는다. 이미 끝냈거나 이미 미룬 단계면 아무것도 바꾸지 않는다.
     *
     * @throws InvalidInputException
     *             이 사이트에 없는 단계이거나, 미룰 수 없는(법정) 단계일 때
     */
    @Transactional
    public void defer(AdminPrincipal admin, String code) {
        Evaluated target = require(code);
        if (!target.step()
                .deferrable()) {
            throw InvalidInputException.of("code", "kasl.launch.error.cannot-defer");
        }
        if (target.status()
                .state() == LaunchStepState.DONE) {
            return;
        }
        if (deferrals.insert(code, admin.id(), admin.displayName(), clock.instant())) {
            auditLog.record(entry(LaunchAuditAction.STEP_DEFER, code).build());
        }
    }

    /**
     * 미룬 단계를 [다시 할 일로] 되돌린다. 미루지 않은 단계면 아무것도 바꾸지 않는다.
     *
     * @throws InvalidInputException
     *             이 사이트에 없는 단계일 때
     */
    @Transactional
    public void resume(AdminPrincipal admin, String code) {
        require(code);
        if (deferrals.delete(code)) {
            auditLog.record(entry(LaunchAuditAction.STEP_RESUME, code).build());
        }
    }

    /** 단계를 찾고, 끝낸 단계의 미룬 기록(뜻이 없어졌다)을 함께 지운다. */
    private Evaluated require(String code) {
        Evaluated found = null;
        for (Evaluated item : current()) {
            if (item.status()
                    .state() == LaunchStepState.DONE) {
                deferrals.delete(item.step()
                        .code());
            }
            if (item.step()
                    .code()
                    .equals(code)) {
                found = item;
            }
        }
        if (found == null) {
            throw InvalidInputException.of("code", "kasl.launch.error.unknown-step");
        }
        return found;
    }

    private static LaunchStepStatus evaluate(LaunchStep step) {
        try {
            return step.check()
                    .check();
        } catch (RuntimeException e) {
            log.error("공개 준비 단계를 판정하지 못했습니다: {}", step.code(), e);
            return new LaunchStepStatus(LaunchStepState.UNKNOWN, null, List.of(), null);
        }
    }

    private static AuditEntry.Builder entry(LaunchAuditAction action, String code) {
        return AuditEntry.builder(action)
                .target(TARGET, code, code);
    }
}
