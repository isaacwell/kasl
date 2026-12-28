package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.forms.ContractCategory;
import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.policy.PolicyKind;
import java.time.Duration;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 코어가 아는 사실: 켠 선택 모듈, 공개 폼(보유 기간, 국외 이전 근거, 개인정보를 받는지), 기록 보관 기간과 점검 주기, 내부 관리계획 초안에 적는 실제 설정값(관리자 비활동 만료, 장기 미사용 안내
 * 일수, 권한 점검의 최대 간격), 내부 관리계획을 생략한다고 기록했는지.
 *
 * <p>
 * 위탁사 목록은 코어에 출처가 없어 넣지 않는다. 사이트나 선택 모듈이 {@link PolicyFactProvider} 빈으로 더한다.
 */
public class CorePolicyFacts implements PolicyFactProvider {

    private final List<String> modules;

    private final @Nullable PublicForms forms;

    private final Settings settings;

    /**
     * 내부 관리계획 초안에 적는 설정값. 기본값과 다르게 설정해도 초안이 실제로 쓰는 값을 적게 한다.
     *
     * @param adminSessionIdleTimeout
     *            관리자 세션의 비활동 만료({@code kasl.auth.session-idle-timeout})
     * @param dormantAccountNotice
     *            장기 미사용 계정으로 안내하는 기간({@code kasl.admin.dormant-days})
     * @param accountReviewMaxInterval
     *            정기 권한 점검의 최대 간격({@code kasl.account-review.max-interval})
     * @param cloudflareWebAnalytics
     *            Cloudflare Web Analytics를 쓰는지({@code kasl.analytics.cloudflare-web-analytics}). 처리방침의 자동 수집 항목에 적는다
     * @param replayKeepDays
     *            다시 적용 기록을 두는 날수({@code kasl.replay.keep-days}). 처리방침·아동용 안내·내부 관리계획의 파기 항목에 적는다
     */
    public record Settings(Duration adminSessionIdleTimeout, Period dormantAccountNotice,
            Period accountReviewMaxInterval, boolean cloudflareWebAnalytics, int replayKeepDays) {
    }

    /**
     * @param modules
     *            켠 선택 모듈의 이름
     * @param forms
     *            등록된 공개 폼. 공개 폼 기능이 꺼져 있으면 {@code null}
     * @param settings
     *            내부 관리계획 초안에 적는 설정값
     */
    public CorePolicyFacts(List<String> modules, @Nullable PublicForms forms, Settings settings) {
        this.modules = List.copyOf(modules);
        this.forms = forms;
        this.settings = settings;
    }

    @Override
    public List<PolicyFact> facts() {
        List<PolicyFact> facts = new ArrayList<>();
        for (String module : modules) {
            facts.add(PolicyFact.of("module." + module, "enabled"));
        }
        if (forms != null) {
            for (PublicForm form : forms.all()) {
                String prefix = "form." + form.key() + ".";
                facts.add(PolicyFact.of(prefix + "retention", form.retention()
                        .toString()));
                facts.add(PolicyFact.of(prefix + "transfer-basis", form.transferBasis()
                        .name()
                        .toLowerCase(Locale.ROOT)));
                facts.add(PolicyFact.of(prefix + "personal-data", Boolean.toString(form.collectsPersonalData())));
                facts.add(PolicyFact.of(prefix + "replyable", Boolean.toString(form.replyable())));
                // 처리방침 초안의 폼 행(근거, 목적, 항목)을 정의로 채운다. 문구는 초안을 만들 때 메시지 키로 찾는다
                facts.add(PolicyFact.of(prefix + "label-key", form.labelKey()));
                facts.add(PolicyFact.of(prefix + "purpose-key", form.purposeKey()));
                ContractCategory category = form.contractCategory();
                if (category != null) {
                    facts.add(PolicyFact.of(prefix + "contract-category", category.name()));
                }
                List<String> items = new ArrayList<>();
                for (FormField field : form.fields()) {
                    if (field.personalData()) {
                        items.add(field.labelKey() + ":" + (field.required() ? "required" : "optional"));
                    }
                }
                if (!items.isEmpty()) {
                    facts.add(PolicyFact.of(prefix + "items", String.join(",", items)));
                }
                if (FormSubmissionService.hasEmailField(form)) {
                    facts.add(PolicyFact.of(prefix + "breach-notice", "true"));
                }
            }
        }
        facts.add(PolicyFact.of("retention.audit-log", ComplianceDefaults.AUDIT_LOG_RETENTION.toString()));
        facts.add(PolicyFact.of("retention.visitor-access-log",
                ComplianceDefaults.VISITOR_ACCESS_LOG_RETENTION.toString()));
        facts.add(PolicyFact.of("retention.backup-max", ComplianceDefaults.BACKUP_RETENTION_MAX.toString()));
        facts.add(PolicyFact.of(PolicyTemplates.RETENTION_REPLAY_DAYS, Integer.toString(settings.replayKeepDays())));
        facts.add(PolicyFact.of("review.access-log-interval", ComplianceDefaults.ACCESS_REVIEW_INTERVAL.toString()));
        facts.add(PolicyFact.of("review.internal-plan-interval",
                ComplianceDefaults.INTERNAL_PLAN_REVIEW_INTERVAL.toString()));
        facts.add(PolicyFact.of(PolicyTemplates.REVIEW_ACCOUNT_MAX_INTERVAL, settings.accountReviewMaxInterval()
                .toString()));
        facts.add(PolicyFact.of(PolicyTemplates.REVIEW_DORMANT_ACCOUNT_NOTICE, settings.dormantAccountNotice()
                .toString()));
        facts.add(PolicyFact.of(PolicyTemplates.AUTH_ADMIN_IDLE_TIMEOUT, settings.adminSessionIdleTimeout()
                .toString()));
        facts.add(PolicyFact.of(PolicyTemplates.ANALYTICS_CLOUDFLARE, Boolean.toString(settings
                .cloudflareWebAnalytics())));
        // 법 문구 개정 버전: 오르면 그 종류의 문서에만 "갱신 필요"가 뜬다(PolicyDocuments가 다른 종류의 버전은 비교하지 않는다)
        for (PolicyKind kind : PolicyKind.values()) {
            facts.add(PolicyFact.of(PolicyTemplates.wordingFact(kind), String.valueOf(PolicyTemplates.WORDING_REVISION
                    .get(kind))));
        }
        return facts;
    }
}
