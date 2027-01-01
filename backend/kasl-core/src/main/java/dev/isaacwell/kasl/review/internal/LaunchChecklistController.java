package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.review.LaunchChecklist.Evaluated;
import dev.isaacwell.kasl.review.LaunchChecklist;
import dev.isaacwell.kasl.review.LaunchStep;
import dev.isaacwell.kasl.review.LaunchStepState;
import dev.isaacwell.kasl.review.LaunchStepStatus;
import dev.isaacwell.kasl.review.internal.LaunchViews.LaunchChecklistView;
import dev.isaacwell.kasl.review.internal.LaunchViews.LaunchStepDeferralView;
import dev.isaacwell.kasl.review.internal.LaunchViews.LaunchStepView;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 대시보드의 사이트 공개 준비: 단계 목록과 [나중에 하기]·[다시 할 일로]. 최고관리자만 부르고 재인증은 받지 않는다(갈 화면이 모두 최고관리자 화면이다).
 */
@RestController
@SuperAdminOnly
public class LaunchChecklistController {

    /** 공개 준비 목록을 받는 주소. */
    public static final String LAUNCH_CHECKLIST_PATH = "/api/admin/dashboard/launch-checklist";

    /** 단계 하나의 미루기({@code POST})·되돌리기({@code DELETE}) 주소. */
    public static final String DEFERRAL_PATH = "/api/admin/launch-checklist/steps/{code}/deferral";

    private final LaunchChecklist checklist;

    private final PolicyFacts facts;

    private final MessageSource messages;

    /**
     * @param checklist
     *            공개 준비
     * @param facts
     *            사이트 설정의 사실. 단계마다 묻는 것을 요청에 한 번만 모은다
     * @param messages
     *            문구 사전
     */
    public LaunchChecklistController(LaunchChecklist checklist, PolicyFacts facts, MessageSource messages) {
        this.checklist = checklist;
        this.facts = facts;
        this.messages = messages;
    }

    /**
     * 단계 목록. 조회는 아무것도 쓰지 않는다.
     */
    @GetMapping(LAUNCH_CHECKLIST_PATH)
    LaunchChecklistView checklist() {
        return facts.reusing(this::view);
    }

    /**
     * 단계 하나를 미룬다. 법정 단계와 없는 단계는 400, 이미 끝낸 단계는 바꾸지 않고 목록을 돌려준다.
     */
    @PostMapping(DEFERRAL_PATH)
    LaunchChecklistView defer(@CurrentAdmin AdminPrincipal admin, @PathVariable String code) {
        return facts.reusing(() -> {
            checklist.defer(admin, code);
            return view();
        });
    }

    /**
     * 미룬 단계를 할 일로 되돌린다.
     */
    @DeleteMapping(DEFERRAL_PATH)
    LaunchChecklistView resume(@CurrentAdmin AdminPrincipal admin, @PathVariable String code) {
        return facts.reusing(() -> {
            checklist.resume(admin, code);
            return view();
        });
    }

    private LaunchChecklistView view() {
        List<Evaluated> evaluated = checklist.current();
        int done = (int) evaluated.stream()
                .filter(item -> item.status()
                        .state() == LaunchStepState.DONE)
                .count();
        int deferred = (int) evaluated.stream()
                .filter(item -> item.deferral() != null)
                .count();
        Evaluated next = LaunchChecklist.next(evaluated);
        return new LaunchChecklistView(evaluated.size(), done, deferred, evaluated.stream()
                .map(this::toView)
                .toList(),
                next == null
                        ? null
                        : next.step()
                                .code());
    }

    private LaunchStepView toView(Evaluated item) {
        LaunchStep step = item.step();
        LaunchStepStatus status = item.status();
        String basisKey = step.basisKey();
        return new LaunchStepView(step.code(), step.order(), text(step.labelKey()), text(step.reasonKey()),
                step.duty(), basisKey == null ? null : text(basisKey), status.state(), note(status), step.link(),
                status.linkId(), step.deferrable(), item.deferral() == null
                        ? null
                        : new LaunchStepDeferralView(item.deferral()
                                .at(),
                                item.deferral()
                                        .byName()));
    }

    private @Nullable String note(LaunchStepStatus status) {
        String key = status.noteKey();
        if (key == null) {
            return null;
        }
        // 날짜 값은 화면과 같은 날짜 표기로 바꿔 넣는다(점검 알림과 같다)
        Object[] arguments = status.noteArguments()
                .stream()
                .map(value -> value instanceof LocalDate date
                        ? KstTime.formatDate(date, KaslLocales.ADMIN_LOCALE)
                        : value)
                .toArray();
        String value = messages.getMessage(key, arguments, key, KaslLocales.ADMIN_LOCALE);
        return value == null ? key : value;
    }

    private String text(String key) {
        String value = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return value == null ? key : value;
    }
}
