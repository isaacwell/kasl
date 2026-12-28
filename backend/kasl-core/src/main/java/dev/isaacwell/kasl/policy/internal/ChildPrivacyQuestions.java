package dev.isaacwell.kasl.policy.internal;

import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHILD;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHOICE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.NONE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.ROWS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.child;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.choice;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.rows;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.text;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.trusteeRows;
import static dev.isaacwell.kasl.policy.internal.PrivacyPolicyQuestions.cell;

import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter.Input;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Definition;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Fill;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * 아동용 안내의 질문: 처리방침의 답으로 미리 채우고 쉬운 말로 고쳐 쓴다(개인정보 보호법 제22조의2 ③, 작성지침 부록 2). 파생 질문은 처리방침의 질문과 칸 이름이 같아 처리방침의 답이 그대로 처음 값이
 * 되고, 관리자는 행마다의 말만 쉬운 말로 고친다. 문장은 생성기가 쉬운 말의 틀로 만든다.
 */
public final class ChildPrivacyQuestions {

    /** 관리자가 AI에 어린이의 정보를 넣는 경우. */
    static final String YES = "yes";

    /** 아동용 안내의 수탁자. 처리방침의 답으로 미리 채우지만 답은 따로 저장한다. */
    static final String TRUSTEES = "child-trustees";

    /** 처리방침에서 "그 밖의 국외 이전"으로 답한 행을 쉬운 말로 고치는 질문. */
    static final String OVERSEAS = "child-overseas-other";

    static final List<Definition> LIST = List.of(
            child("child-other-processing",
                    List.of(choice(CHOICE, NONE, ROWS), rows(ROWS, text("purpose")).when(CHOICE, ROWS)),
                    "other-processing", CHILD + "purpose.other").withWriter(ChildPrivacyQuestions::otherProcessing)
                    .withShape(ChildPrivacyQuestions::otherProcessingList),
            child(TRUSTEES, trusteeRows(false), "trustees", CHILD + "sharing.trustees"),
            // 처리방침의 "그 밖의 국외 이전"이 있을 때만 그 행을 쉬운 말로 고친다. 나머지 국외 이전은 묻지 않고 정해 둔 쉬운 문장으로 적는다
            child(OVERSEAS, List.of(rows(ROWS, text("country", 300), text("recipient"), text("items", 300))),
                    PolicyOverseas.OTHERS, CHILD + "overseas.other", CHILD + "overseas.other-ai")
                    .withWriter(ChildPrivacyQuestions::overseasOther)
                    .withShape(ChildPrivacyQuestions::overseasOtherList),
            child("child-admin-ai",
                    List.of(choice(CHOICE, NONE, YES), text("items").when(CHOICE, YES)),
                    null, CHILD + "overseas.admin-ai").withWriter(ChildPrivacyQuestions::adminAi));

    private ChildPrivacyQuestions() {
    }

    /** 위에 없는 이용이 목록이 아닌 답. "없음"이면 그 문단을 지운다. */
    static List<String> otherProcessing(Input in) {
        return in.string(CHOICE) == null ? List.of(in.missing(CHOICE)) : List.of();
    }

    /** 위에 없는 이용: 문장과 목록. */
    static @Nullable Fill otherProcessingList(Input in) {
        return ROWS.equals(in.string(CHOICE))
                ? Fill.list(in.text("child.s.other-processing"), items(in, row -> cell(in, row, ROWS, "purpose")))
                : null;
    }

    /** 처리방침에 "그 밖의 국외 이전"이 없어 쉬운 말로 고칠 행이 없는지. */
    static boolean overseasNotApplicable(Map<String, PolicyAnswer> answers) {
        PolicyAnswer other = answers.get(PolicyOverseas.OTHERS);
        return other == null || !ROWS.equals(other.fields()
                .get(CHOICE));
    }

    /**
     * 다른 나라로 가는 정보가 목록이 아닌 답. 처리방침의 국외 이전 질문에 답하지 않았으면 그 자리다. 가는 정보가 없으면, AI가 없거나 관리자만 AI를 쓰는 사이트의 자리는 "보내지 않아요" 문장이고,
     * 방문자 AI가 있는 사이트의 자리("AI 말고도")는 문단을 지운다.
     */
    public static List<String> overseasOther(Input in) {
        if (!PolicyOverseas.answered(in.answers())) {
            return List.of(in.missing("privacy"));
        }
        return besidesAi(in) ? List.of() : List.of(in.text("answer.child-overseas-none"));
    }

    /** 다른 나라로 가는 정보: 문장과 목록. 처리방침의 답으로 만든 쉬운 문장 뒤에 관리자가 고친 줄을 잇는다. */
    public static @Nullable Fill overseasOtherList(Input in) {
        List<String> items = new ArrayList<>(PolicyOverseas.childItems(in));
        if (!overseasNotApplicable(in.answers())) {
            items.addAll(items(in, row -> in.text("child.s.overseas-row", cell(in, row, ROWS, "country"),
                    cell(in, row, ROWS, "recipient"), cell(in, row, ROWS, "items"))));
        }
        if (items.isEmpty()) {
            return null;
        }
        if (!PolicyOverseas.answered(in.answers())) {
            items.add(in.missing("privacy"));
        }
        return Fill.list(in.text(besidesAi(in) ? "child.s.overseas-besides-ai" : "child.s.overseas-rows"), items);
    }

    private static boolean besidesAi(Input in) {
        return in.key()
                .equals(CHILD + "overseas.other-ai");
    }

    /**
     * 관리자만 AI를 쓰는 사이트에서 관리자가 AI에 어린이의 정보를 넣는지. 나라는 묻지 않는다: 관리자와 방문자의 AI가 같은 공급자라 처리방침의 국외 이전과 같은 시스템 설정의 값이다(운영 환경은 그
     * 값이 없으면 시작하지 않는다).
     */
    public static List<String> adminAi(Input in) {
        String choice = in.string(CHOICE);
        if (choice == null) {
            return List.of(in.missing(CHOICE));
        }
        if (NONE.equals(choice)) {
            return List.of(in.text("answer.child-admin-ai-none"));
        }
        String country = in.fact(PolicyTemplates.AI_TRANSFER_COUNTRY);
        return List.of(in.text("child.s.admin-ai", in.stringOrMissing("items"),
                country == null ? in.missing("country") : country));
    }

    /** 되풀이 목록의 행마다 한 항목. 행이 없으면 빈 칸의 자리. */
    private static List<String> items(Input in, Function<Map<String, String>, String> item) {
        List<String> items = in.rows(ROWS)
                .stream()
                .map(item)
                .toList();
        return items.isEmpty() ? List.of(in.missing(ROWS)) : items;
    }
}
