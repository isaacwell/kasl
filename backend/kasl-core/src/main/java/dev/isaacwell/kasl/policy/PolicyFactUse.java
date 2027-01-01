package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import dev.isaacwell.kasl.policy.internal.SiteProcessingFacts;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

/**
 * 달라진 사실 가운데 그 문서의 문장이 정말 달라지는 것을 고른다. 문서에 적지 않는 설정이 바뀌었을 때 "갱신 필요"를 띄우지 않으려고 쓴다.
 *
 * <p>
 * 값이 본문에 바로 들어가는 사실({@link #COMPARED})은 달라진 값 하나만 바꿔 초안을 다시 만들어 보고, 글이 그대로면 빼 준다. 그 밖의 사실은 달라지면 언제나 고른다: 사이트가 등록한 사실은
 * 초안이 모르고, 연락처·제공받는 자·국외 이전의 답은 본문에 들어갈 값이 사실에 없어서(요약값이나 버전만 있다) 초안으로 비교할 수 없다. 새로 생긴 사실을 여기에 적지 않으면 알림이 더 뜰 뿐 놓치지는
 * 않는다.
 */
final class PolicyFactUse {

    private static final String FORM = "form.";

    /** 초안을 다시 만들어 비교하는 사실: 초안이 이 값을 사실에서 읽거나, 어느 문서에도 적지 않는다. */
    private static final Set<String> COMPARED = Set.of("module.board", "module.comment", "module.comment_member",
            "module.moderation", "module.member", "module.ai",
            "retention.visitor-access-log", "retention.visitor-access-log-days", "retention.backup-days",
            "retention.replay-days", "retention.privacy-records", "retention.privacy-records-reason",
            "retention.review-records", "retention.review-records-reason", "retention.access-response-notice",
            "retention.access-response-notice-text",
            "review.account-max-interval", "review.dormant-account-notice", "auth.admin-session-idle-timeout",
            "analytics.cloudflare-web-analytics", "privacy.usage-notice",
            "legal.organization-type", "legal.sensitive-membership", "legal.telecom-business",
            "legal.preventive-measure-operator", "legal.child-protection",
            "ai.provider", "ai.tasks", "ai.admin-assistant", "ai.visitor-assistant", "ai.alt-text-images",
            "ai.transfer.recipient", "ai.transfer.contact", "ai.transfer.country", "ai.transfer.items",
            "ai.transfer.method", "ai.transfer.retention", "ai.transfer.training", "ai.transfer.training-note",
            "ai.transfer.basis",
            "comment.ip-hash-retention", "comment.block-max", "comment.guest", "comment.member",
            "report.targets", "report.illegal-filming-reporter", "report.rights-email", "report.records",
            "report.review-provision", "report.objections", "legal-request.documents", "legal-request.documents-reason",
            "member.upload", "member.upload-documents", "member.identity.providers", "member.identity.store",
            "member.social.providers",
            "member.signup-mode", "member.termination-opinion-days", "member.under-14", "member.under-14.guardian",
            "member.keep-login", "member.dormant-purge", "member.dormant-notice", "member.approval-retention",
            "member.invite-retention", "member.login-ip-retention", "member.consent.items",
            "member.extension.items", "member.extension.sensitive-items",
            "sales.kinds", "sales.buyers", "sales.recurring", "sales.records", "sales.items", "sales.escrow",
            "sales.contact");

    /** 폼마다 내는 사실의 끝 이름({@code form.<폼>.<이름>}). */
    private static final Set<String> COMPARED_FORM = Set.of("retention", "transfer-basis", "personal-data",
            "replyable", "label-key", "purpose-key", "contract-category", "items", "breach-notice");

    /** 사이트 기능의 처리 선언({@link PersonalDataProcessing})마다 내는 사실. 모두 초안이 읽는다. */
    private static final String PROCESSING = SiteProcessingFacts.PREFIX;

    private PolicyFactUse() {
    }

    /**
     * 달라진 사실 가운데 그 문서를 고쳐야 하는 것의 이름.
     *
     * @param kind
     *            문서 종류
     * @param stored
     *            버전에 저장한 사실
     * @param now
     *            지금의 사실
     * @param changed
     *            두 값이 다른 사실의 이름. 그 종류의 문서와 상관없는 것은 부르는 쪽이 뺀다
     * @param drafts
     *            사실로 초안을 만드는 방법들(저장한 답으로 만든 것, 답 없이 만든 것). 하나에서라도 글이 달라지면 고칠 것으로 본다: 시행한 뒤에 답을 바꿨어도 그 버전의 문장을 놓치지 않는다
     */
    static Set<String> affecting(PolicyKind kind, Map<String, String> stored, Map<String, String> now,
            Set<String> changed, List<Function<Map<String, String>, String>> drafts) {
        Set<String> affecting = new TreeSet<>();
        Set<String> compared = new TreeSet<>();
        for (String key : changed) {
            if (compared(key)) {
                compared.add(key);
            } else if (!same(key, kind, stored, now)) {
                affecting.add(key);
            }
        }
        if (compared.isEmpty()) {
            return affecting;
        }
        Map<String, String> after = new HashMap<>(stored);
        compared.forEach(key -> replace(after, key, now.get(key)));
        boolean differs = false;
        Set<String> found = new TreeSet<>();
        for (Function<Map<String, String>, String> draft : drafts) {
            String old = draft.apply(stored);
            String renewed = draft.apply(after);
            if (old.equals(renewed)) {
                continue;
            }
            differs = true;
            for (String key : compared) {
                // 앞의 값에서 하나만 바꿔 보고, 지금 값에서 하나만 되돌려 본다: 다른 사실과 함께 있어야 문장이 되는 값도 찾는다
                if (!found.contains(key) && (!old.equals(draft.apply(with(stored, key, now.get(key))))
                        || !renewed.equals(draft.apply(with(after, key, stored.get(key)))))) {
                    found.add(key);
                }
            }
        }
        // 글은 달라졌는데 어느 사실 때문인지 가리지 못하면 모두 알린다
        affecting.addAll(differs && found.isEmpty() ? compared : found);
        return affecting;
    }

    /** 초안으로 비교하지 않는 사실이 이름은 달라졌어도 문서에는 같은 글이 되는지. */
    private static boolean same(String key, PolicyKind kind, Map<String, String> stored, Map<String, String> now) {
        if (key.equals(PolicyImports.FACT_CISO)) {
            // 내부 관리계획은 침해사고 신고 대상인지만 적는다: 지정·신고와 지정만(신고 면제)은 같은 문장이다
            return Objects.equals(PolicyImports.intrusion(stored), PolicyImports.intrusion(now));
        }
        // 이용약관의 문의처는 담당부서가 있으면 성명을 적지 않는다
        return key.equals(PolicyContacts.FACT_OFFICER) && kind == PolicyKind.TERMS
                && stored.containsKey(PolicyContacts.FACT_OFFICER_DEPARTMENT)
                && now.containsKey(PolicyContacts.FACT_OFFICER_DEPARTMENT);
    }

    private static boolean compared(String key) {
        return COMPARED.contains(key) || key.startsWith(PROCESSING)
                || (key.startsWith(FORM) && COMPARED_FORM.contains(key.substring(key.lastIndexOf('.') + 1)));
    }

    private static Map<String, String> with(Map<String, String> facts, String key, @Nullable String value) {
        Map<String, String> changed = new HashMap<>(facts);
        replace(changed, key, value);
        return changed;
    }

    private static void replace(Map<String, String> facts, String key, @Nullable String value) {
        if (value == null) {
            facts.remove(key);
        } else {
            facts.put(key, value);
        }
    }
}
