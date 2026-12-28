package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyKnownTrustee;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 위탁 항목의 수탁자: 수탁자 질문에 적은 업체와 시스템이 아는 업체(AI, 본인확인), 결제대행 질문에 적은 업체. 재수탁자 질문이 이 가운데서 고르게 해, 위탁 표에 없는 수탁자의 재수탁자가 처리방침에 적히지
 * 않게 한다.
 */
public final class PolicyTrustees {

    private static final String QUESTION = "trustees";

    /** 결제대행 업체를 수탁자로 적는지의 질문(파는 사이트만). 업체의 이름은 그 답의 글이다. */
    static final String PAYMENT_AGENT = "payment-agent-trustee";

    private static final String NAME = "name";

    private PolicyTrustees() {
    }

    /** 본인확인 업체를 수탁자로 적는지의 질문. 업체의 법인 이름은 그 답의 글이다. */
    private static final String IDENTITY = "identity-trustee";

    /** 사실로 아는 수탁자와, 어떤 답이면 수탁자가 아닌지. 본인확인 업체는 답에 적은 법인 이름을 쓰고, 적지 않았으면 연동의 이름이다. */
    static List<PolicyKnownTrustee> known(Map<String, String> facts, Map<String, PolicyAnswer> answers,
            MessageSource messages) {
        List<PolicyKnownTrustee> known = new ArrayList<>();
        String ai = PolicyTemplates.aiTrusteeName(facts, messages);
        if (ai != null) {
            // 입력을 학습에 쓰지 않는 업체는 묻지 않고 수탁자로 적는다
            known.add(PolicyTemplates.aiTrainingUsed(facts)
                    ? new PolicyKnownTrustee(ai, "ai-training-role", "third-party")
                    : new PolicyKnownTrustee(ai, null, null));
        }
        List<String> providers = PolicyTemplates.identityProviders(facts);
        String identity = providers.isEmpty() ? null : writtenName(answers, IDENTITY);
        for (String name : identity == null ? providers : List.of(identity)) {
            known.add(new PolicyKnownTrustee(name, IDENTITY, "not-trustee"));
        }
        return known;
    }

    /**
     * 화면이 재수탁자 질문에서 고르게 할, 사실로 아는 수탁자. 그 화면에 없는 질문이 정하는 업체(내부 관리계획의 본인확인 업체)는 저장한 답으로 여기서 정한다.
     *
     * @param asked
     *            그 화면이 묻는 질문의 이름
     */
    static List<PolicyKnownTrustee> known(Map<String, String> facts, Map<String, PolicyAnswer> answers,
            Set<String> asked, MessageSource messages) {
        List<PolicyKnownTrustee> known = new ArrayList<>();
        for (PolicyKnownTrustee trustee : known(facts, answers, messages)) {
            String question = trustee.question();
            if (question == null || asked.contains(question)) {
                known.add(trustee);
            } else if (applies(trustee, answers)) {
                known.add(new PolicyKnownTrustee(trustee.name(), null, null));
            }
        }
        String agent = paymentAgent(answers, facts);
        if (agent != null && !asked.contains(PAYMENT_AGENT)) {
            // 그 질문이 있는 화면은 지금 적고 있는 이름을 스스로 읽는다
            known.add(new PolicyKnownTrustee(agent, null, null));
        }
        return known;
    }

    /** 수탁자로 적은 결제대행 업체의 이름. 팔지 않거나 수탁자로 적지 않았으면 {@code null}. */
    private static @Nullable String paymentAgent(Map<String, PolicyAnswer> answers, Map<String, String> facts) {
        return SalesFacts.sells(facts) ? writtenName(answers, PAYMENT_AGENT) : null;
    }

    /** 수탁자로 적는다고 답한 질문에 함께 적은 업체의 이름. 수탁자로 적지 않거나 이름이 비었으면 {@code null}. */
    private static @Nullable String writtenName(Map<String, PolicyAnswer> answers, String question) {
        PolicyAnswer answer = answers.get(question);
        if (answer == null || !"trustee".equals(answer.fields()
                .get(PolicyQuestionParts.CHOICE))) {
            return null;
        }
        return answer.fields()
                .get(PolicyQuestionParts.TEXT) instanceof String name && !name.isBlank() ? name.strip() : null;
    }

    private static boolean applies(PolicyKnownTrustee trustee, Map<String, PolicyAnswer> answers) {
        String question = trustee.question();
        PolicyAnswer decided = question == null ? null : answers.get(question);
        return decided == null || !decided.fields()
                .getOrDefault(PolicyQuestionParts.CHOICE, "")
                .equals(trustee.unless());
    }

    /** 지금 답대로의 수탁자 이름. 수탁자 질문의 행, 사실로 아는 수탁자 차례다. */
    public static Set<String> names(Map<String, PolicyAnswer> answers, Map<String, String> facts,
            MessageSource messages) {
        Set<String> names = new LinkedHashSet<>();
        PolicyAnswer written = answers.get(QUESTION);
        if (written != null && written.fields()
                .get(PolicyQuestionParts.ROWS) instanceof List<?> rows) {
            for (Object row : rows) {
                if (row instanceof Map<?, ?> cells && cells.get(NAME) instanceof String name && !name.isBlank()) {
                    names.add(name);
                }
            }
        }
        for (PolicyKnownTrustee trustee : known(facts, answers, messages)) {
            if (applies(trustee, answers)) {
                names.add(trustee.name());
            }
        }
        String agent = paymentAgent(answers, facts);
        if (agent != null) {
            names.add(agent);
        }
        return names;
    }

    /** 수탁자가 없다고 답했고 사실로 아는 수탁자도 없는지. 답하지 않았으면 없다고 보지 않는다. */
    static boolean none(Map<String, PolicyAnswer> answers, Map<String, String> facts, MessageSource messages) {
        PolicyAnswer written = answers.get(QUESTION);
        return written != null && PolicyQuestionParts.NONE.equals(written.fields()
                .get(PolicyQuestionParts.CHOICE)) && names(answers, facts, messages).isEmpty();
    }
}
