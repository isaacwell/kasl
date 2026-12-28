package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyEnforceAnswer;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceItem;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceProcessorName;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceQuestion;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceQuestionType;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceRecordAnswer;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforcementRecord;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyItemResult;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyFactView;
import dev.isaacwell.kasl.policy.internal.PolicyEnforceChecks.Review;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * 시행할 때 확인한 것의 저장 모양. 시스템이 확인한 것과 관리자가 확인한 것을 나눠, 버전의 시행 기록과 감사 로그에 같은 모양으로 남긴다. 항목과 답은 화면에 보인 차례를 지키게 목록으로 적는다.
 */
public final class PolicyEnforcementJson {

    private static final String SYSTEM = "system";

    private static final String HUMAN = "human";

    private static final String ITEMS = "items";

    private static final String ANSWERS = "answers";

    private static final String NAME_IN_BODY = "processorNameInBody";

    private static final String ID = "id";

    private static final String RESULT = "result";

    private static final String TYPE = "type";

    private static final String ANSWER = "answer";

    private static final String ITEM = "item";

    private static final String DETAILS = "details";

    private static final String FACTS = "facts";

    private PolicyEnforcementJson() {
    }

    /** 시스템이 확인한 것. 관리자에게 물은 항목은 여기에 넣지 않는다: 한 항목이 두 쪽에 있지 않게 한다. */
    public static Map<String, Object> system(Review review) {
        Map<String, Object> system = new LinkedHashMap<>();
        system.put(ITEMS, review.items()
                .stream()
                .filter(item -> item.result() != PolicyItemResult.ASK)
                .map(item -> Map.of(ID, item.id(), RESULT, item.result()
                        .name()))
                .toList());
        PolicyEnforceProcessorName name = review.processorName();
        if (name != null) {
            system.put(NAME_IN_BODY, name.inBody());
        }
        return system;
    }

    /**
     * 관리자가 확인한 것.
     *
     * @param review
     *            판정한 결과
     * @param answers
     *            물은 것마다의 답. 모두 답한 것이어야 한다
     */
    public static Map<String, Object> human(Review review, Map<String, PolicyEnforceAnswer> answers) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (PolicyEnforceQuestion question : review.questions()) {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put(ID, question.id());
            answer.put(TYPE, question.type()
                    .name());
            answer.put(ANSWER, Objects.requireNonNull(answers.get(question.id()))
                    .name());
            if (question.item() != null) {
                answer.put(ITEM, question.item());
            }
            if (!question.details()
                    .isEmpty()) {
                answer.put(DETAILS, question.details());
            }
            if (!question.facts()
                    .isEmpty()) {
                answer.put(FACTS, question.facts()
                        .stream()
                        .map(PolicyFactView::key)
                        .toList());
            }
            list.add(answer);
        }
        Map<String, Object> human = new LinkedHashMap<>();
        human.put("bodyConfirmed", true);
        human.put(ANSWERS, list);
        return human;
    }

    /**
     * 버전의 시행 기록을 읽는다.
     *
     * @param enforced
     *            {@link PolicyDocumentRepository#enforced}의 값
     * @param factLabel
     *            사실의 이름을 화면의 이름표로 바꾸는 것
     */
    public static PolicyEnforcementRecord record(Map<String, Object> enforced, UnaryOperator<String> factLabel) {
        Map<?, ?> review = map(enforced.get(PolicyDocumentRepository.REVIEW));
        Map<?, ?> system = map(review.get(SYSTEM));
        List<PolicyEnforceItem> items = maps(system.get(ITEMS)).stream()
                .map(item -> new PolicyEnforceItem(string(item, ID), PolicyItemResult.valueOf(string(item, RESULT))))
                .toList();
        List<PolicyEnforceRecordAnswer> answers = maps(map(review.get(HUMAN)).get(ANSWERS)).stream()
                .map(answer -> {
                    List<String> details = new ArrayList<>(strings(answer.get(DETAILS)));
                    strings(answer.get(FACTS)).forEach(key -> details.add(factLabel.apply(key)));
                    return new PolicyEnforceRecordAnswer(PolicyEnforceQuestionType.valueOf(string(answer, TYPE)),
                            PolicyEnforceAnswer.valueOf(string(answer, ANSWER)), answer.get(ITEM) instanceof String item
                                    ? item
                                    : null,
                            details);
                })
                .toList();
        PolicyEnforceProcessorName name = enforced.get(
                PolicyDocumentRepository.ENFORCED_PROCESSOR_NAME) instanceof String value
                        ? new PolicyEnforceProcessorName(value, Boolean.TRUE.equals(system.get(NAME_IN_BODY)))
                        : null;
        return new PolicyEnforcementRecord(items, name, answers);
    }

    private static Map<?, ?> map(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? map : Map.of();
    }

    private static List<Map<?, ?>> maps(@Nullable Object value) {
        List<Map<?, ?>> maps = new ArrayList<>();
        if (value instanceof List<?> list) {
            list.forEach(element -> maps.add(map(element)));
        }
        return maps;
    }

    private static List<String> strings(@Nullable Object value) {
        return value instanceof List<?> list
                ? list.stream()
                        .map(String::valueOf)
                        .toList()
                : List.of();
    }

    private static String string(Map<?, ?> map, String name) {
        return String.valueOf(map.get(name));
    }
}
