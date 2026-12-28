package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyMissingSetting;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 칸으로 받은 답에서 초안의 문단을 만드는 생성기. 질문마다 하나이고 서버에서만 만든다: 미리보기와 초안이 같은 문장을 쓰게 하려고 화면에는 두지 않는다.
 *
 * <p>
 * 문장 틀은 {@code kasl.policy.template.<문서>.<호>.s.<문장>}, 선택지마다 들어갈 말은 {@code kasl.policy.template.answer.<질문>.<칸>.<선택지>},
 * 빈 필수 칸의 이름은 {@code kasl.policy.template.missing.<질문>.<칸>}이다(문구 사전 {@code policy.properties}). 숨은 칸은 답에 없다(저장할 때 걷어
 * 낸다).
 */
@FunctionalInterface
public interface PolicyAnswerWriter {

    /** 답에서 문단을 만든다. 빈 목록이면 그 자리의 문단을 지운다. */
    List<String> write(Input input);

    /**
     * 생성기가 읽는 것: 이 질문의 답, 다른 질문의 답, 사실(사이트 설정의 값 포함), 문구 사전.
     */
    final class Input {

        private static final String TEMPLATE = "kasl.policy.template.";

        private final String question;

        private final PolicyAnswer answer;

        private final Map<String, PolicyAnswer> answers;

        private final Map<String, String> facts;

        private final MessageSource messages;

        private final String key;

        private final Set<PolicyMissingSetting> needs = new LinkedHashSet<>();

        /**
         * @param question
         *            질문 이름
         * @param answer
         *            이 질문의 답(다듬은 것)
         * @param answers
         *            질문 이름마다의 답(다른 질문의 답을 보는 문장)
         * @param facts
         *            지금의 사실과 사이트 설정의 값({@code PolicyContacts#draftValues()})
         * @param messages
         *            문구 사전
         */
        public Input(String question, PolicyAnswer answer, Map<String, PolicyAnswer> answers, Map<String, String> facts,
                MessageSource messages) {
            this(question, answer, answers, facts, messages, "");
        }

        /**
         * 채울 자리를 아는 입력. 자리가 여럿인 질문(공유 질문, 아동용 안내의 국외 이전)이 자리마다 다른 문장을 만들 때 쓴다.
         *
         * @param key
         *            채울 자리의 메시지 키({@code kasl.policy.template.} 뒤). 모르면 빈 글
         */
        public Input(String question, PolicyAnswer answer, Map<String, PolicyAnswer> answers, Map<String, String> facts,
                MessageSource messages, String key) {
            this.question = question;
            this.answer = answer;
            this.answers = answers;
            this.facts = facts;
            this.messages = messages;
            this.key = key;
        }

        /** 질문 이름. */
        String question() {
            return question;
        }

        /** 채울 자리의 메시지 키({@code kasl.policy.template.} 뒤). 모르면 빈 글. */
        String key() {
            return key;
        }

        /** 글과 고른 것 칸의 값. 없으면 {@code null}. */
        @Nullable
        String string(String field) {
            return answer.fields()
                    .get(field) instanceof String value ? value : null;
        }

        /** 여러 개 고른 칸의 값. 없으면 빈 목록. */
        List<String> list(String field) {
            List<String> values = new ArrayList<>();
            if (answer.fields()
                    .get(field) instanceof List<?> list) {
                for (Object item : list) {
                    values.add(String.valueOf(item));
                }
            }
            return values;
        }

        /** 되풀이 목록의 행들(칸 이름 → 글). 없으면 빈 목록. */
        List<Map<String, String>> rows(String field) {
            List<Map<String, String>> rows = new ArrayList<>();
            if (answer.fields()
                    .get(field) instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> row) {
                        Map<String, String> cells = new LinkedHashMap<>();
                        row.forEach((name, value) -> cells.put(String.valueOf(name), String.valueOf(value)));
                        rows.add(cells);
                    }
                }
            }
            return rows;
        }

        /** 다른 질문의 칸 값(고른 것). 답하지 않았으면 {@code null}. */
        @Nullable
        String other(String otherQuestion, String field) {
            PolicyAnswer other = answers.get(otherQuestion);
            return other != null && other.fields()
                    .get(field) instanceof String value ? value : null;
        }

        /** 이 질문의 답과 다른 질문의 답 전부(질문 이름 → 답). */
        Map<String, PolicyAnswer> answers() {
            return answers;
        }

        /** 문구 사전. 초안의 문구가 아닌 글(양식의 안내와 함께 쓰는 문장)을 찾을 때 쓴다. */
        MessageSource messages() {
            return messages;
        }

        /** 위탁 항목의 수탁자 이름({@link PolicyTrustees#names}). */
        Set<String> trustees() {
            return PolicyTrustees.names(answers, facts, messages);
        }

        /** 수탁자가 없다고 정해졌는지({@link PolicyTrustees#none}). */
        boolean noTrustees() {
            return PolicyTrustees.none(answers, facts, messages);
        }

        /** 사실이나 사이트 설정의 값. 없으면 {@code null}. */
        @Nullable
        String fact(String name) {
            return facts.get(name);
        }

        /** 지금의 사실과 사이트 설정의 값 전부(사실을 함께 보는 판단에 넘길 때). */
        Map<String, String> facts() {
            return facts;
        }

        /** 문구 사전의 글({@code kasl.policy.template.} 뒤의 키). */
        String text(String key, Object... arguments) {
            return messages.getMessage(TEMPLATE + key, arguments, KaslLocales.ADMIN_LOCALE);
        }

        /** 선택지마다 들어갈 말. {@code other}이면 그 칸에 적은 글. */
        String option(String field, String option) {
            if (PolicyQuestionParts.OTHER.equals(option)) {
                String written = string(field + PolicyQuestionParts.OTHER_SUFFIX);
                return written == null ? missing(field + PolicyQuestionParts.OTHER_SUFFIX) : written;
            }
            return text("answer." + question + "." + field + "." + option);
        }

        /** 여러 개 고른 칸의 말을 쉼표로 잇는다. 고른 것이 없으면 빈 칸의 자리. */
        String options(String field) {
            List<String> values = list(field);
            if (values.isEmpty()) {
                return missing(field);
            }
            return String.join(", ", values.stream()
                    .map(value -> option(field, value))
                    .toList());
        }

        /** 글 칸의 값, 비었으면 빈 칸의 자리. */
        String stringOrMissing(String field) {
            String value = string(field);
            return value == null ? missing(field) : value;
        }

        /** 다른 관리 화면에서 채워야 이 문장이 완성된다고 적는다. 문장의 자리는 {@link #missing(String)}으로 남긴다. */
        void need(PolicyMissingSetting setting) {
            needs.add(setting);
        }

        /** 문장을 만드는 동안 적은 {@link #need}. */
        Set<PolicyMissingSetting> needs() {
            return needs;
        }

        /**
         * 빈 필수 칸의 자리 {@code [작성 필요: 칸 이름]}. 이 표시가 남으면 시행할 수 없다({@link PolicyDocuments#PLACEHOLDER_MARK}).
         * {@code -other} 칸의 이름이 따로 없으면 그 칸의 이름을 쓴다.
         */
        String missing(String field) {
            String key = TEMPLATE + "missing." + question + "." + field;
            String name = messages.getMessage(key, null, null, KaslLocales.ADMIN_LOCALE);
            if (name == null && field.endsWith(PolicyQuestionParts.OTHER_SUFFIX)) {
                name = messages.getMessage(TEMPLATE + "missing." + question + "." + field.substring(0,
                        field.length() - PolicyQuestionParts.OTHER_SUFFIX.length()), null, field,
                        KaslLocales.ADMIN_LOCALE);
            }
            return text("placeholder", name == null ? field : name);
        }
    }
}
