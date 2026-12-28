package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.i18n.internal.KaslMessageSource;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.policy.internal.PolicyTrustees;
import dev.isaacwell.kasl.policy.internal.SalesFacts;
import dev.isaacwell.kasl.sales.internal.SalesPolicyFacts;
import dev.isaacwell.kasl.settings.Settings;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * 물건이나 유료 서비스를 파는 사이트의 개인정보 처리방침과 내부 관리계획: 주문의 처리, 법령에 따라 보존하는 거래 기록, 결제대행 업체를 실제 설정과 답대로만 적는지 본다.
 */
class SalesPrivacyDraftTest {

    private static final String PROCESSOR = "데모재단";

    private static final String PAYMENT = "payment-agent-trustee";

    private static KaslMessageSource createMessages() {
        KaslMessageSource messages = new KaslMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    private static Map<String, String> createFacts(boolean member) {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("legal.organization-type", "commercial");
        facts.put("retention.visitor-access-log", "P3M");
        facts.put("retention.backup-days", "30");
        if (member) {
            facts.put("module.member", "enabled");
            facts.put("member.signup-mode", "open");
            facts.put("member.under-14", "block");
        }
        return facts;
    }

    private static Map<String, String> createSalesFacts(boolean member, String kinds, String buyers, String records) {
        Map<String, String> facts = createFacts(member);
        facts.put("sales.kinds", kinds);
        facts.put("sales.buyers", buyers);
        facts.put("sales.recurring", "none");
        facts.put("sales.records", records);
        facts.put("sales.items", "kasl.sales.record.field.name:required,kasl.sales.record.field.address:required,"
                + "kasl.sales.record.field.phone:optional");
        return facts;
    }

    private static Map<String, PolicyQuestions.Stored> stored(Map<String, Map<String, Object>> answers) {
        Map<String, PolicyQuestions.Stored> stored = new LinkedHashMap<>();
        answers.forEach((id, fields) -> stored.put(id, new PolicyQuestions.Stored(
                new PolicyAnswer(fields, id.equals(PAYMENT) ? "계약서에 따라 판단" : null),
                PolicyQuestions.definition(id)
                        .rev(),
                PolicyQuestions.CATALOG)));
        return stored;
    }

    private static PolicyQuestions createQuestions(Settings settings, Map<String, String> facts) {
        KaslMessageSource messages = createMessages();
        PolicyFacts policyFacts = new PolicyFacts(List.of(() -> facts.entrySet()
                .stream()
                .map(entry -> PolicyFact.of(entry.getKey(), entry.getValue()))
                .toList()));
        PolicyContacts contacts = mock(PolicyContacts.class);
        when(contacts.draftValues()).thenReturn(Map.of());
        return new PolicyQuestions(settings, policyFacts, new PolicyTemplates(messages), contacts, messages, false,
                Clock.systemUTC(), () -> 1);
    }

    /** 사실과 답으로 만든 초안. */
    private static String draft(PolicyKind kind, Map<String, String> facts, PolicyQuestions questions) {
        Map<String, String> input = new LinkedHashMap<>(facts);
        input.putAll(questions.templateAnswers());
        return new PolicyTemplates(createMessages()).draft(kind, input, PROCESSOR, questions.fills());
    }

    @Nested
    @DisplayName("draft 테스트")
    class DraftTest {

        @Test
        @DisplayName("주문의 처리는 계약의 이행을 근거로, 사이트가 등록한 항목을 필수와 선택으로 나눠 적는다")
        void draft_sellingGoods_addsOrderRow() {
            // Given
            Map<String, String> facts = createSalesFacts(true, "goods", "members", "contract,payment-and-supply");
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(Map.of());

            // When
            String html = draft(PolicyKind.PRIVACY_POLICY, facts, createQuestions(settings, facts));

            // Then
            assertThat(html).contains("<tr><td>구매자의 정보는 「개인정보 보호법」 제15조제1항제4호(구매자와 체결한 계약의 체결·이행). 구매자가 적은 받는 사람의 정보는 "
                    + "같은 항 제6호(구매자가 주문한 상품을 받는 사람에게 전달하기 위한 데모재단의 정당한 이익). 아래 &quot;법령에 따라 보존하는 거래 기록&quot;은 "
                    + "같은 항 제2호(법령상 의무 준수)</td><td>상품·서비스의 주문 접수와 제공(배송 포함), 대금의 결제와 환급, 구매에 관한 문의와 불만의 처리, "
                    + "회원에게 주문 내역 제공</td><td>이름(필수), 주소(필수), 전화번호(선택)</td>",
                    "받는 사람이 요구하면 데모재단은 그 정보를 구매자에게서 받았다는 사실");
        }

        @Test
        @DisplayName("법령에 따라 보존하는 거래 기록은 사이트가 등록한 종류만 법이 정한 기간과 조문으로 적는다")
        void draft_registeredKinds_listsOnlyThem() {
            // Given
            Map<String, String> facts = createSalesFacts(true, "digital", "members",
                    "contract,payment-and-supply,complaint");
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(Map.of());

            // When
            String html = draft(PolicyKind.PRIVACY_POLICY, facts, createQuestions(settings, facts));

            // Then
            assertThat(html).contains("<li><p>계약 또는 청약철회 등에 관한 기록: 5년(같은 법 시행령 제6조제1항제2호)</p></li>"
                    + "<li><p>대금결제 및 재화 등의 공급에 관한 기록: 5년(같은 법 시행령 제6조제1항제3호)</p></li>"
                    + "<li><p>소비자의 불만 또는 분쟁처리에 관한 기록: 3년(같은 법 시행령 제6조제1항제4호)</p></li></ul>")
                    .doesNotContain("표시·광고에 관한 기록:", "배송 포함", "구매자가 상품을 받는 사람을 따로 적으면");
        }

        @ParameterizedTest
        @CsvSource({"true, members, true, false", "true, anyone, true, true", "false, anyone, false, true"})
        @DisplayName("탈퇴한 구매자의 분리 보관은 회원이 있는 사이트에만, 가입하지 않은 구매자의 끝난 거래의 분리 보관은 그런 주문을 받는 사이트에만 적는다")
        void draft_buyers_describesSeparationOnlyForMembers(boolean member, String buyers, boolean separated,
                boolean guests) {
            // Given
            Map<String, String> facts = createSalesFacts(member, "goods", buyers, "contract,payment-and-supply");
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(Map.of());

            // When
            String html = draft(PolicyKind.PRIVACY_POLICY, facts, createQuestions(settings, facts));

            // Then
            assertThat(html.contains("회원에서 탈퇴한 구매자의 거래 기록을")).isEqualTo(separated);
            assertThat(html.contains("가입하지 않고 주문한 구매자의 거래 기록도") || html.contains("환급의 처리가 끝난 구매자의 거래 기록을"))
                    .isEqualTo(guests);
            assertThat(html).contains("삭제나 처리정지를 요구하거나 동의를 철회하더라도");
        }

        @Test
        @DisplayName("결제대행 업체를 수탁자로 적으면 위탁 표에 그 이름의 행이 있다")
        void draft_paymentAgentTrustee_addsRow() {
            // Given
            Map<String, String> facts = createSalesFacts(true, "goods", "members", "contract,payment-and-supply");
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of(PAYMENT, Map.of("choice", "trustee", "text",
                    "주식회사 가나페이먼츠"), "trustees", Map.of("choice", "none"))));

            // When
            String html = draft(PolicyKind.PRIVACY_POLICY, facts, createQuestions(settings, facts));

            // Then
            assertThat(html).contains("<td>주식회사 가나페이먼츠</td><td>상품·서비스 대금의 결제 처리</td>")
                    .doesNotContain("위탁하지 않습니다", "결제대행 업체에 직접 입력하는", "결제대행 업체에 구매자의");
        }

        @ParameterizedTest
        @CsvSource({"not-trustee, true", "not-used, false"})
        @DisplayName("수탁자로 적지 않으면 행이 없고, 결제대행 업체를 쓰는 사이트에만 직접 입력하는 정보의 안내를 적는다")
        void draft_paymentAgentNotTrustee_removesRow(String choice, boolean direct) {
            // Given
            Map<String, String> facts = createSalesFacts(true, "goods", "members", "contract,payment-and-supply");
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of(PAYMENT, choice.equals("not-trustee")
                    ? Map.of("choice", choice, "provides", "no")
                    : Map.of("choice", choice), "trustees", Map.of("choice", "none"))));

            // When
            String html = draft(PolicyKind.PRIVACY_POLICY, facts, createQuestions(settings, facts));

            // Then
            assertThat(html).contains("데모재단은 개인정보 처리업무를 위탁하지 않습니다.")
                    .doesNotContain("상품·서비스 대금의 결제 처리");
            assertThat(html.contains("결제대행 업체에 직접 입력하는 정보는")).isEqualTo(direct);
        }

        @ParameterizedTest
        @CsvSource({", , , true, '[작성 필요: 결제대행 업체의 법인 이름'", "yes, 주식회사 가나페이먼츠, , true, 결제대행 업체(주식회사 가나페이먼츠)에 제공하는",
                "yes, '주식회사 가나페이먼츠, 다라페이', 주식회사 가나페이먼츠, true, 결제대행 업체(다라페이)에 제공하는",
                "yes, 주식회사 가나페이먼츠, 주식회사 가나페이먼츠, false, 결제를 위해 그 업체에 넘기는 구매자의 정보는",
                "no, , , false, '구매자의 정보를 그 업체에 넘기지 않습니다'"})
        @DisplayName("수탁자가 아닌 결제대행 업체에 정보를 넘기면 제공받는 자 목록에 그 업체를 등록할 때까지 제3자 제공 항목에 작성할 자리가 남는다")
        void draft_paymentAgentProvides_leavesBlankUntilRegistered(@Nullable String provides,
                @Nullable String recipient, @Nullable String registered, boolean blank, String expected) {
            // Given
            Map<String, String> facts = createSalesFacts(true, "goods", "members", "contract,payment-and-supply");
            Map<String, Object> answer = new LinkedHashMap<>(Map.of("choice", "not-trustee"));
            if (provides != null) {
                answer.put("provides", provides);
            }
            if (recipient != null) {
                answer.put("recipient", recipient);
            }
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of(PAYMENT, answer, "trustees", Map.of("choice",
                    "none"))));
            PolicyQuestions questions = createQuestions(settings, facts);
            Map<String, String> input = new LinkedHashMap<>(facts);
            input.putAll(questions.templateAnswers());
            if (registered != null) {
                input.putAll(
                        new PolicyRecipient(1, registered, null, "대금의 결제 처리", "이름, 연락처", "5년", "A17_1_1", null, null,
                                true,
                                true, false, Map.of()).draftValues());
            }

            // When
            String html = new PolicyTemplates(createMessages()).draft(PolicyKind.PRIVACY_POLICY, input, PROCESSOR,
                    questions.fills());

            // Then
            assertThat(html).contains(expected);
            assertThat(html.contains("[작성 필요: 결제대행 업체")).isEqualTo(blank);
        }

        @Test
        @DisplayName("내부 관리계획은 분리 보관한 거래 기록의 열람, 접속기록, 파기와 결제대행 업체의 감독을 적는다")
        void draft_plan_addsTradeRecordSentences() {
            // Given
            Map<String, String> facts = createSalesFacts(true, "goods", "members", "contract,complaint");
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of(PAYMENT, Map.of("choice", "trustee", "text",
                    "주식회사 가나페이먼츠"))));

            // When
            String html = draft(PolicyKind.INTERNAL_PLAN, facts, createQuestions(settings, facts));

            // Then
            assertThat(html).contains("분리해 보관하고 최고관리자만 열람한다", "검색하거나 열람한 사실은 접속기록에 남기고",
                    "기간(계약 또는 청약철회 등에 관한 기록 5년, 소비자의 불만 또는 분쟁처리에 관한 기록 3년)이 지나면",
                    "결제대행 업체(주식회사 가나페이먼츠)도 수탁자로서");
        }

        @ParameterizedTest
        @EnumSource(value = PolicyKind.class, names = {"PRIVACY_POLICY", "INTERNAL_PLAN"})
        @DisplayName("팔지 않는 사이트의 문서에는 거래 기록, 주문, 결제대행 업체의 문장이 없다")
        void draft_notSelling_hasNoSalesSentence(PolicyKind kind) {
            // Given
            Map<String, String> facts = createFacts(true);
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(Map.of());

            // When
            String html = draft(kind, facts, createQuestions(settings, facts));

            // Then
            assertThat(html).doesNotContain("거래 기록", "주문", "결제대행", "구매자", "전자상거래");
        }
    }

    @Nested
    @DisplayName("names 테스트")
    class NamesTest {

        @Test
        @DisplayName("수탁자로 적은 결제대행 업체는 재수탁자를 고르는 수탁자 목록에 있다")
        void names_paymentAgentTrustee_isIncluded() {
            // Given
            Map<String, String> facts = createSalesFacts(true, "goods", "members", "contract");
            Map<String, PolicyAnswer> answers = Map.of(PAYMENT,
                    new PolicyAnswer(Map.of("choice", "trustee", "text", "주식회사 가나페이먼츠"), "계약서"));

            // When & Then
            assertThat(PolicyTrustees.names(answers, facts, createMessages())).containsExactly("주식회사 가나페이먼츠");
        }

        @Test
        @DisplayName("판매를 그만둔 사이트의 옛 답에 있는 결제대행 업체는 수탁자가 아니다")
        void names_notSelling_ignoresOldAnswer() {
            // Given
            Map<String, PolicyAnswer> answers = Map.of(PAYMENT,
                    new PolicyAnswer(Map.of("choice", "trustee", "text", "주식회사 가나페이먼츠"), "계약서"));

            // When & Then
            assertThat(PolicyTrustees.names(answers, createFacts(true), createMessages())).isEmpty();
        }
    }

    @Test
    @DisplayName("문서가 읽는 판매의 사실은 판매 영역이 내는 사실과 이름이 같다")
    void factNames_matchSalesPolicyFacts() {
        assertThat(Stream.of(SalesFacts.KINDS, SalesFacts.BUYERS, SalesFacts.RECURRING, SalesFacts.ESCROW,
                SalesFacts.BUYER_CONTACT, SalesFacts.RECORDS, SalesFacts.ITEMS)).containsExactly(SalesPolicyFacts.KINDS,
                        SalesPolicyFacts.BUYERS, SalesPolicyFacts.RECURRING, SalesPolicyFacts.ESCROW,
                        SalesPolicyFacts.BUYER_CONTACT, SalesPolicyFacts.RECORDS, SalesPolicyFacts.ITEMS);
    }
}
