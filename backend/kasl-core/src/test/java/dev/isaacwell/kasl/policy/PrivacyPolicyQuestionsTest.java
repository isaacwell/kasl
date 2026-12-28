package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Fill;
import dev.isaacwell.kasl.policy.internal.PrivacyPolicyQuestions;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 처리방침의 칸으로 나눈 질문의 생성기: 칸의 답 → 초안에 들어갈 문장. "없음", 그 밖에 직접 입력, 빈 필수 칸의 자리, 자리마다 다른 문장.
 */
class PrivacyPolicyQuestionsTest {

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

    @Nested
    @DisplayName("sensitiveItems 테스트")
    class SensitiveItemsTest {

        @Test
        @DisplayName("고른 민감정보를 법 제23조 ①의 말로 잇고, 그 밖에는 적은 글을 쓴다")
        void sensitiveItems_checked_joinsLawWords() {
            // When
            List<String> paragraphs = PrivacyPolicyQuestions.sensitiveItems(input("sensitive-items", Map.of("items",
                    List.of("belief", "union", "other"), "items-other", "장애 여부"), ""));

            // Then
            assertThat(paragraphs).containsExactly("사상·신념, 노동조합 가입, 장애 여부");
        }
    }

    @Nested
    @DisplayName("otherProcessing 테스트")
    class OtherProcessingTest {

        @Test
        @DisplayName("사이트 밖에서 받는 개인정보는 처리마다 근거·목적·항목·보유 기간의 표의 행이고, 법령상 의무는 근거 법령을 붙인다")
        void otherProcessing_rows_writesTableRows() {
            // Given
            Map<String, Object> fields = Map.of("choice", "rows", "rows", List.of(Map.of("purpose", "행사 신청 접수",
                    "items", "이름, 연락처", "basis", "consent", "retention", "행사 종료 후 1개월"),
                    Map.of("purpose",
                            "기부금 영수증 발급", "items", "이름, 주민등록번호", "basis", "law", "law", "「소득세법」 제160조의3",
                            "retention", "5년")));

            // When
            Fill rows = PrivacyPolicyQuestions.otherProcessingRows(input("other-processing", fields, ""));

            // Then
            assertThat(rows).isEqualTo(Fill.rows(List.of(
                    List.of("「개인정보 보호법」 제15조제1항제1호(동의)", "행사 신청 접수", "이름, 연락처", "행사 종료 후 1개월"),
                    List.of("「개인정보 보호법」 제15조제1항제2호(법령상 의무 준수: 「소득세법」 제160조의3)", "기부금 영수증 발급", "이름, 주민등록번호",
                            "5년"))));
        }

        @Test
        @DisplayName("없음이면 표의 그 행을 지우고, 고르지 않았으면 행이 자리로 남게 만들지 않으며, 행을 적지 않았으면 빈 칸의 자리를 둔다")
        void otherProcessing_withoutRows_dropsOrLeavesPlaceholder() {
            // When
            Fill none = PrivacyPolicyQuestions.otherProcessingRows(input("other-processing", Map.of("choice", "none"),
                    ""));
            Fill unanswered = PrivacyPolicyQuestions.otherProcessingRows(input("other-processing", Map.of(), ""));
            Fill empty = PrivacyPolicyQuestions.otherProcessingRows(input("other-processing", Map.of("choice", "rows"),
                    ""));

            // Then
            assertThat(none).isEqualTo(Fill.dropRow());
            assertThat(unanswered).isNull();
            assertThat(empty).isEqualTo(Fill.rows(List.of(List.of("[작성 필요: 사이트 밖에서 받는 개인정보(목적, 항목, 근거, 보유 기간)]", "", "",
                    ""))));
        }

        @Test
        @DisplayName("법령상 의무인데 근거 법령이 비면 작성할 자리로 남는다")
        void otherProcessing_lawWithoutName_leavesPlaceholder() {
            // Given
            Map<String, Object> fields = Map.of("choice", "rows", "rows", List.of(Map.of("purpose", "영수증", "items",
                    "이름", "basis", "law", "retention", "5년")));

            // When
            Fill rows = PrivacyPolicyQuestions.otherProcessingRows(input("other-processing", fields, ""));

            // Then
            assertThat(rows).isEqualTo(Fill.rows(List.of(List.of(
                    "「개인정보 보호법」 제15조제1항제2호(법령상 의무 준수: [작성 필요: 근거 법령])", "영수증", "이름", "5년"))));
        }
    }

    @Nested
    @DisplayName("subcontract 테스트")
    class SubcontractTest {

        private static final PolicyAnswer TRUSTEES = PolicyAnswer.of(Map.of("choice", "rows", "rows", List.of(
                Map.of("name", "가나클라우드", "task", "서버 운영"), Map.of("name", "작은유지보수", "task", "유지보수"))));

        private static PolicyAnswerWriter.Input subcontractInput(Map<String, Object> fields, String key,
                PolicyAnswer trustees) {
            return new PolicyAnswerWriter.Input("subcontract", PolicyAnswer.of(fields), Map.of("trustees", trustees),
                    Map.of(), MESSAGES, key);
        }

        private static final String LINKED = "수탁자가 다시 맡긴 업체(재수탁자)와 재위탁하는 업무는 다음과 같습니다. "
                + "재수탁자 목록을 공개한 수탁자는 링크한 페이지에서 확인할 수 있습니다.";

        private static final List<String> HEADERS = List.of("수탁자", "재수탁자", "재위탁하는 업무");

        private static final List<Fill.Cell> LINK_ROW = List.of(Fill.Cell.text("가나클라우드"), new Fill.Cell(
                "가나클라우드의 재수탁자 목록", "https://gana.example/subprocessors"), Fill.Cell.text("목록에 적힌 업무"));

        @Test
        @DisplayName("페이지로 공개한 수탁자의 행은 이름 있는 링크이고, 직접 적은 행은 같은 표의 그 뒤에 온다")
        void subcontract_linksAndRows_shareOneTable() {
            // Given
            Map<String, Object> fields = Map.of("choice", "rows", "links", List.of(Map.of("trustee", "가나클라우드",
                    "url", "https://gana.example/subprocessors")), "rows", List.of(
                            Map.of("trustee", "작은유지보수",
                                    "subcontractor", "다라호스팅", "task", "백업 보관")));

            // When
            Fill table = PrivacyPolicyQuestions.subcontractTable(subcontractInput(fields,
                    "privacy.entrustment.subcontract", TRUSTEES));

            // Then
            assertThat(table).isEqualTo(Fill.linkedTable(LINKED, "재수탁자와 재위탁하는 업무", HEADERS, List.of(LINK_ROW,
                    List.of(Fill.Cell.text("작은유지보수"), Fill.Cell.text("다라호스팅"), Fill.Cell.text("백업 보관")))));
        }

        @Test
        @DisplayName("내부 관리계획 16호에도 같은 표가 평서체의 문장과 함께 들어간다")
        void subcontract_plan_writesSameTable() {
            // Given
            Map<String, Object> fields = Map.of("choice", "rows", "links", List.of(Map.of("trustee", "가나클라우드",
                    "url", "https://gana.example/subprocessors")));

            // When
            Fill table = PrivacyPolicyQuestions.subcontractTable(subcontractInput(fields, "plan.16.subcontract",
                    TRUSTEES));

            // Then
            assertThat(table).isEqualTo(Fill.linkedTable("재수탁자와 재위탁하는 업무는 다음과 같다. 재수탁자 목록을 공개한 수탁자는 링크한 페이지에서 확인한다.",
                    "재수탁자와 재위탁하는 업무", HEADERS, List.of(LINK_ROW)));
        }

        @Test
        @DisplayName("있다고 답하고 두 목록을 모두 비우면 표를 만들지 않고 작성할 자리를 남긴다")
        void subcontract_bothEmpty_keepsPlaceholder() {
            // Given
            PolicyAnswerWriter.Input in = input("subcontract", Map.of("choice", "rows"),
                    "privacy.entrustment.subcontract");

            // When
            Fill table = PrivacyPolicyQuestions.subcontractTable(in);
            List<String> paragraphs = PrivacyPolicyQuestions.subcontract(in);

            // Then
            assertThat(table).isNull();
            assertThat(paragraphs).containsExactly("[작성 필요: 재수탁자를 공개한 페이지의 주소, 또는 재수탁자와 재위탁 업무]");
        }

        @Test
        @DisplayName("없음이면 문장이 없다(그 문단을 지운다)")
        void subcontract_none_writesNothing() {
            // When
            List<String> paragraphs = PrivacyPolicyQuestions.subcontract(input("subcontract", Map.of("choice",
                    "none"), "privacy.entrustment.subcontract"));

            // Then
            assertThat(paragraphs).isEmpty();
        }

        @Test
        @DisplayName("고른 뒤에 수탁자 목록에서 빠진 업체의 자리는 위탁 표에 없는 이름을 적지 않고 작성할 자리로 남긴다")
        void subcontract_removedTrustee_keepsPlaceholder() {
            // Given
            Map<String, Object> fields = Map.of("choice", "rows", "rows", List.of(Map.of("trustee", "없어진업체",
                    "subcontractor", "다라호스팅", "task", "백업 보관")));

            // When
            Fill table = PrivacyPolicyQuestions.subcontractTable(subcontractInput(fields,
                    "privacy.entrustment.subcontract", TRUSTEES));

            // Then
            assertThat(table).isInstanceOfSatisfying(Fill.Table.class, found -> assertThat(found.rows()
                    .getFirst()
                    .getFirst()
                    .text()).startsWith("[작성 필요: "));
        }

        @Test
        @DisplayName("수탁자가 없으면 앞서 적은 재위탁의 답이 남아 있어도 표와 문장을 만들지 않는다")
        void subcontract_noTrustees_writesNothing() {
            // Given
            PolicyAnswerWriter.Input in = subcontractInput(Map.of("choice", "rows", "rows", List.of(Map.of("trustee",
                    "가나클라우드", "subcontractor", "다라호스팅", "task", "백업 보관"))), "plan.16.subcontract",
                    PolicyAnswer.of(Map.of("choice", "none")));

            // When
            Fill table = PrivacyPolicyQuestions.subcontractTable(in);
            List<String> paragraphs = PrivacyPolicyQuestions.subcontract(in);

            // Then
            assertThat(table).isNull();
            assertThat(paragraphs).isEmpty();
        }
    }
}
