package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.policy.internal.ChildPrivacyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter;
import dev.isaacwell.kasl.policy.internal.PolicyOverseas;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Fill;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 아동용 안내의 칸으로 나눈 질문의 생성기: 쉬운 말의 문장(개인정보 보호법 제22조의2 ③), 처리방침과 같은 칸 이름, 자리마다 다른 "없음".
 */
class ChildPrivacyQuestionsTest {

    private static final ResourceBundleMessageSource MESSAGES = createMessages();

    private static ResourceBundleMessageSource createMessages() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    private static PolicyAnswerWriter.Input input(String question, Map<String, Object> fields, String key) {
        return new PolicyAnswerWriter.Input(question, PolicyAnswer.of(fields), Map.of(), Map.of(), MESSAGES, key);
    }

    private static PolicyAnswerWriter.Input input(String question, Map<String, Object> fields,
            Map<String, String> facts) {
        return new PolicyAnswerWriter.Input(question, PolicyAnswer.of(fields), Map.of(), facts, MESSAGES, "");
    }

    /** 처리방침의 국외 이전 질문에 모두 "아니요"로 답한 것. */
    private static Map<String, PolicyAnswer> noOverseas() {
        Map<String, PolicyAnswer> answers = new HashMap<>();
        PolicyOverseas.QUESTIONS.forEach(id -> answers.put(id, PolicyTestSupport.noOverseas(id)));
        return answers;
    }

    private static PolicyAnswerWriter.Input overseas(Map<String, Object> fields, Map<String, PolicyAnswer> answers,
            String key) {
        return new PolicyAnswerWriter.Input("child-overseas-other", PolicyAnswer.of(fields), answers, Map.of(),
                MESSAGES, key);
    }

    @Nested
    @DisplayName("overseasOther 테스트")
    class OverseasOtherTest {

        @Test
        @DisplayName("처리방침에서 해외로 보내는 정보가 없다고 답했으면 AI가 없는 사이트의 자리에 보내지 않는다고 쓴다")
        void overseasOther_noneWithoutAi_writesNotSent() {
            // When
            List<String> paragraphs = ChildPrivacyQuestions.overseasOther(overseas(Map.of(), noOverseas(),
                    "child.overseas.other"));

            // Then
            assertThat(paragraphs).containsExactly("여러분의 정보를 다른 나라로 보내지 않아요.");
        }

        @Test
        @DisplayName("방문자 AI가 있는 사이트의 \"AI 말고도\" 자리는 처리방침에서 없다고 답했으면 문장이 없다(문단을 지운다)")
        void overseasOther_noneBesidesAi_writesNothing() {
            // When
            List<String> paragraphs = ChildPrivacyQuestions.overseasOther(overseas(Map.of(), noOverseas(),
                    "child.overseas.other-ai"));

            // Then
            assertThat(paragraphs).isEmpty();
        }

        @Test
        @DisplayName("처리방침의 국외 이전 질문 하나라도 답하지 않았으면 보내지 않는다고 쓰지 않고 작성할 자리로 남긴다")
        void overseasOther_privacyUnanswered_leavesPlaceholder() {
            // Given
            Map<String, PolicyAnswer> answers = noOverseas();
            answers.remove(PolicyOverseas.MAIL);

            // When
            List<String> paragraphs = ChildPrivacyQuestions.overseasOther(overseas(Map.of(), answers,
                    "child.overseas.other"));

            // Then
            assertThat(paragraphs).singleElement()
                    .asString()
                    .startsWith("[작성 필요: 다른 나라로 가는 정보가 있는지");
        }

        @Test
        @DisplayName("그 밖의 국외 이전은 관리자가 고친 나라, 받는 곳, 정보를 쉬운 말의 목록으로 쓰고, 앞에 자리마다 다른 한 문장을 둔다")
        void overseasOther_rowsBesidesAi_writesLeadAndRows() {
            // Given
            Map<String, Object> fields = Map.of("rows", List.of(Map.of("country", "미국", "recipient", "메일 보내는 회사",
                    "items", "이메일 주소")));
            Map<String, PolicyAnswer> answers = noOverseas();
            answers.put(PolicyOverseas.OTHERS, PolicyAnswer.of(Map.of("choice", "rows")));

            // When
            Fill besidesAi = ChildPrivacyQuestions.overseasOtherList(overseas(fields, answers,
                    "child.overseas.other-ai"));
            Fill withoutAi = ChildPrivacyQuestions.overseasOtherList(overseas(fields, answers,
                    "child.overseas.other"));

            // Then
            List<String> items = List.of("미국에 있는 메일 보내는 회사에 보내는 정보: 이메일 주소.");
            assertThat(besidesAi).isEqualTo(Fill.list("AI 말고도 다른 나라로 보내는 정보가 있어요.", items));
            assertThat(withoutAi).isEqualTo(Fill.list("다른 나라로 보내는 정보가 있어요.", items));
        }

        @Test
        @DisplayName("백업·서버·접속 중계·이메일은 관리자에게 다시 묻지 않고 쉬운 문장으로 쓰고, 관리자의 기록인 접속기록은 쓰지 않는다")
        void overseasOther_purposes_writesEasySentences() {
            // Given
            Map<String, PolicyAnswer> answers = noOverseas();
            List<Map<String, String>> us = List.of(Map.of("recipient", "Example Inc.", "contact",
                    "privacy@example.com", "country", "us", "retention", "60일"));
            answers.put(PolicyOverseas.BACKUP, PolicyAnswer.of(Map.of("choice", "rows", "rows", us, "records", "rows",
                    "record-rows", List.of(Map.of("recipient", "기록 보관 회사", "contact", "a@example.com", "country",
                            "jp", "retention", "1년")))));
            answers.put(PolicyOverseas.MAIL, PolicyAnswer.of(Map.of("choice", "rows", "rows", us)));

            // When
            Fill list = ChildPrivacyQuestions.overseasOtherList(overseas(Map.of(), answers, "child.overseas.other"));

            // Then
            assertThat(list).isEqualTo(Fill.list("다른 나라로 보내는 정보가 있어요.", List.of(
                    "여러분의 정보를 잃어버리지 않게 다른 나라의 회사인 Example Inc.에 복사본을 보관해요. 나라: 미국",
                    "여러분에게 이메일을 보낼 때 이메일 주소와 이메일 내용을 다른 나라의 회사인 Example Inc.에 보내요. 나라: 미국")));
        }
    }

    @Nested
    @DisplayName("adminAi 테스트")
    class AdminAiTest {

        @Test
        @DisplayName("관리자가 AI에 어린이의 정보를 넣으면 무엇이 어느 나라로 가는지 쓴다. 나라는 묻지 않고 시스템 설정의 값을 쓴다")
        void adminAi_yes_writesWhatAndWhere() {
            // Given
            Map<String, Object> fields = Map.of("choice", "yes", "items", "행사 사진 설명에 적힌 이름");

            // When
            List<String> paragraphs = ChildPrivacyQuestions.adminAi(input("child-admin-ai", fields, Map.of(
                    "ai.transfer.country", "미국")));

            // Then
            assertThat(paragraphs).containsExactly(
                    "홈페이지를 관리하는 사람이 글을 쓸 때 AI의 도움을 받아요. 이때 미국에 있는 AI 회사로 보내는 여러분의 정보: 행사 사진 설명에 적힌 이름.");
        }

        @Test
        @DisplayName("시스템 설정에 나라가 없으면 그 자리를 작성할 자리로 남긴다")
        void adminAi_countryNotConfigured_leavesPlaceholder() {
            // Given
            Map<String, Object> fields = Map.of("choice", "yes", "items", "글에 적힌 이름");

            // When
            List<String> paragraphs = ChildPrivacyQuestions.adminAi(input("child-admin-ai", fields, ""));

            // Then
            assertThat(paragraphs).singleElement()
                    .asString()
                    .contains("[작성 필요: AI 회사가 있는 나라]");
        }

        @Test
        @DisplayName("넣지 않으면 넣지 않는다고 쓴다")
        void adminAi_none_writesNotPut() {
            // Given
            Map<String, Object> fields = Map.of("choice", "none");

            // When
            List<String> paragraphs = ChildPrivacyQuestions.adminAi(input("child-admin-ai", fields, ""));

            // Then
            assertThat(paragraphs).containsExactly(
                    "홈페이지를 관리하는 사람이 글을 쓸 때 AI의 도움을 받지만, 이때 여러분의 정보는 넣지 않아요.");
        }
    }
}
