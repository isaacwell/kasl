package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.forms.OverseasTransfer.English;
import dev.isaacwell.kasl.forms.OverseasTransfer.Purpose;
import dev.isaacwell.kasl.forms.OverseasTransfer.Scope;
import dev.isaacwell.kasl.forms.OverseasTransfer;
import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyOverseas;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Fill;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 국외 이전의 다섯 질문: 처리방침의 표에 적는 행, 이전이 닿는 곳, 버전에 고정하는 목록, 관리자에게 보이는 글.
 */
class PolicyOverseasTest {

    private static final ResourceBundleMessageSource MESSAGES = createMessages();

    private static final String CONTRACT = "「개인정보 보호법」 제28조의8제1항제3호(정보주체와의 계약의 체결 및 이행을 위한 처리위탁·보관)";

    private static final String REFUSAL = "이 사이트를 이용하면 위와 같이 이전됩니다. 이전을 원하지 않으면 사이트 이용을 멈추고 개인정보 보호책임자에게 삭제를 요청할 수 있습니다.";

    private static ResourceBundleMessageSource createMessages() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    private static PolicyAnswerWriter.Input input(String question, Map<String, Object> fields,
            Map<String, String> facts, String key) {
        return new PolicyAnswerWriter.Input(question, PolicyAnswer.of(fields), Map.of(), facts, MESSAGES, key);
    }

    /** 자동으로 적는 칸을 비운 행. */
    private static Map<String, String> row() {
        return Map.of("recipient", "Example Inc.", "contact", "privacy@example.com", "country", "us", "retention",
                "60일");
    }

    /** 그 밖의 국외 이전 한 행. */
    private static Map<String, String> otherRow(String scope) {
        Map<String, String> row = new HashMap<>(row());
        row.put("scope", scope);
        row.put("purpose", "상담");
        row.put("basis", "consent");
        return row;
    }

    /** 근거를 계약의 이행을 위한 처리위탁·보관(제28조의8 ① 3호)으로 고른 "그 밖의 이전". */
    private static Map<String, String> contractRow(String scope) {
        Map<String, String> row = otherRow(scope);
        row.put("basis", "contract");
        return row;
    }

    private static Map<String, Object> rows(Map<String, String> row) {
        return Map.of("choice", "rows", "rows", List.of(row));
    }

    /** 개인정보를 받는 공개 폼 하나의 사실. */
    private static Map<String, String> formFacts(String basis, boolean replyable) {
        return Map.of("form.contact.personal-data", "true", "form.contact.transfer-basis", basis,
                "form.contact.replyable", String.valueOf(replyable));
    }

    private static List<String> firstRow(@Nullable Fill fill) {
        assertThat(fill).isInstanceOf(Fill.Rows.class);
        return ((Fill.Rows) Objects.requireNonNull(fill)).rows()
                .getFirst();
    }

    @Nested
    @DisplayName("fill 테스트")
    class FillTest {

        @Test
        @DisplayName("업체의 이름·연락처·국가·보관 기간만 답하면 항목·목적·시기와 방법·근거·거부 방법은 용도의 문장으로 적는다")
        void fill_minimalRow_writesAutomaticSentences() {
            // When
            Fill fill = PolicyOverseas.fill(input("overseas-backup", rows(row()), Map.of(),
                    "privacy.overseas.backup"));

            // Then
            assertThat(firstRow(fill)).containsExactly("Example Inc. (연락처: privacy@example.com)",
                    "미국. 이전 시기와 방법: 정기 백업 때 네트워크로 전송", "이 처리방침에 적은 개인정보 항목 전체",
                    "재해나 사고에 대비한 백업 파일의 보관, 보유·이용 기간: 60일", CONTRACT, REFUSAL);
        }

        @Test
        @DisplayName("관리자가 고쳐 적은 칸은 자동 문장 대신 그 글을 쓰고, 국가를 직접 입력하면 그 글을 쓴다")
        void fill_customRow_writesGivenText() {
            // Given
            Map<String, String> row = new HashMap<>(row());
            row.putAll(Map.of("country", "other", "country-text", "미국과 유럽", "items", "주문 정보", "purpose", "주문 보관",
                    "when-how", "주문할 때 전송", "refusal", "전화로 주문할 수 있습니다."));

            // When
            Fill fill = PolicyOverseas.fill(input("overseas-hosting", rows(row), Map.of(),
                    "privacy.overseas.hosting"));

            // Then
            assertThat(firstRow(fill)).containsExactly("Example Inc. (연락처: privacy@example.com)",
                    "미국과 유럽. 이전 시기와 방법: 주문할 때 전송", "주문 정보", "주문 보관, 보유·이용 기간: 60일", CONTRACT,
                    "전화로 주문할 수 있습니다.");
        }

        @Test
        @DisplayName("거부 방법은 보호책임자의 연락처를 적고, 회원이 있는 사이트이면 탈퇴를 더하고, 접속기록이면 거부할 수 없다고 적는다")
        void fill_refusal_dependsOnSiteAndPurpose() {
            // Given
            Map<String, String> facts = Map.of("module.member", "enabled", PolicyContacts.DRAFT_OFFICER_PHONE,
                    "02-0000-0000", PolicyContacts.DRAFT_OFFICER_EMAIL, "privacy@example.org");
            Map<String, Object> records = Map.of("choice", "none", "records", "rows", "record-rows", List.of(row()));

            // When
            Fill relay = PolicyOverseas.fill(input("overseas-relay", rows(row()), facts, "privacy.overseas.relay"));
            Fill record = PolicyOverseas.fill(input("overseas-backup", records, facts, "privacy.overseas.records"));

            // Then
            assertThat(firstRow(relay)).last()
                    .isEqualTo("이 사이트를 이용하면 위와 같이 이전됩니다. 이전을 원하지 않으면 사이트 이용을 멈추고 "
                            + "개인정보 보호책임자(02-0000-0000, privacy@example.org)에게 삭제를 요청할 수 있습니다. "
                            + "회원은 내 정보에서 탈퇴할 수 있습니다.");
            assertThat(firstRow(record)).last()
                    .isEqualTo("법령에 따라 보관하는 기록이어서 관리자 계정을 사용하는 동안에는 이전을 거부할 수 없습니다.");
        }

        @Test
        @DisplayName("이전이 별도 동의를 받는 양식에 닿으면 그 양식의 정보는 제1호(별도 동의)라고 함께 적고, 계약 근거의 양식이나 이메일이 닿지 않는 양식이면 적지 않는다")
        void fill_consentForm_addsConsentBasis() {
            // When
            Fill backup = PolicyOverseas.fill(input("overseas-backup", rows(row()), formFacts("consent", false),
                    "privacy.overseas.backup"));
            Fill contract = PolicyOverseas.fill(input("overseas-backup", rows(row()), formFacts("contract", false),
                    "privacy.overseas.backup"));
            Fill mail = PolicyOverseas.fill(input("overseas-mail", rows(row()), formFacts("consent", false),
                    "privacy.overseas.mail"));

            // Then
            assertThat(firstRow(backup).get(4)).isEqualTo(CONTRACT
                    + ". 다만 별도 동의를 받는 양식으로 받은 정보는 같은 항 제1호(정보주체의 국외 이전에 관한 별도의 동의)");
            assertThat(List.of(firstRow(contract).get(4), firstRow(mail).get(4))).containsOnly(CONTRACT);
        }

        @Test
        @DisplayName("그 밖의 국외 이전은 고른 정보의 범위와 목적, 근거를 적고, 비운 필수 칸은 작성할 자리로 남긴다")
        void fill_other_writesScopePurposeAndBasis() {
            // Given
            Map<String, String> incomplete = new HashMap<>(otherRow("members"));
            incomplete.remove("purpose");

            // When
            Fill fill = PolicyOverseas.fill(input("overseas-other", rows(otherRow("members")), Map.of(),
                    "privacy.overseas.other"));
            Fill missing = PolicyOverseas.fill(input("overseas-other", rows(incomplete), Map.of(),
                    "privacy.overseas.other"));

            // Then
            assertThat(firstRow(fill)).contains("회원 정보", "상담, 보유·이용 기간: 60일",
                    "「개인정보 보호법」 제28조의8제1항제1호(정보주체의 국외 이전에 관한 별도의 동의)");
            assertThat(firstRow(missing).get(3)).startsWith("[작성 필요: 그 밖에 개인정보를 받는 해외 업체(");
        }

        @Test
        @DisplayName("\"아니요\"이면 그 행을 지우고, 답하지 않았으면 작성할 자리로 남긴다")
        void fill_noneOrUnanswered_dropsRowOrLeavesPlaceholder() {
            // When
            Fill none = PolicyOverseas.fill(input("overseas-relay", Map.of("choice", "none"), Map.of(),
                    "privacy.overseas.relay"));
            Fill unanswered = PolicyOverseas.fill(input("overseas-relay", Map.of(), Map.of(),
                    "privacy.overseas.relay"));
            List<String> paragraphs = PolicyOverseas.paragraphs(input("overseas-relay", Map.of(), Map.of(),
                    "privacy.overseas.relay"));

            // Then
            assertThat(none).isEqualTo(Fill.dropRow());
            assertThat(unanswered).isNull();
            assertThat(paragraphs).containsExactly("[작성 필요: 접속을 중계하는 서비스가 해외 업체의 것인지]");
        }

        @Test
        @DisplayName("기관이 보낸 서류를 받아 두는 사이트는 그 서류를 저장하는 이전의 근거 칸에 계약의 근거를 적용하지 않는다고 적고, 받아 두지 않거나 이메일이면 적지 않는다")
        void fill_agencyDocuments_excludedFromContractBasis() {
            // Given
            String excluded = "기관이 보낸 요청서·명령서에 적힌 정보에는 이 근거를 적용하지 않으며, 그 내용은 표 아래에 따로 적습니다";
            Map<String, String> documents = Map.of("legal-request.documents", "P12M");

            // When
            Fill backup = PolicyOverseas.fill(input("overseas-backup", rows(row()), documents,
                    "privacy.overseas.backup"));
            Fill mail = PolicyOverseas.fill(input("overseas-mail", rows(row()), documents, "privacy.overseas.mail"));
            Fill withoutDocuments = PolicyOverseas.fill(input("overseas-backup", rows(row()), Map.of(),
                    "privacy.overseas.backup"));

            // Then
            assertThat(String.valueOf(backup)).contains("이 처리방침에 적은 개인정보 항목 전체", "제3호", excluded);
            assertThat(String.valueOf(mail)).doesNotContain(excluded);
            assertThat(String.valueOf(withoutDocuments)).doesNotContain(excluded);
        }

        @Test
        @DisplayName("사이트 기능이 처리하지만 직접 내지 않은 사람의 정보는 근거 칸에서 빼고, 이용하는 사람이 낸 정보의 처리는 빼지 않는다")
        void fill_otherPeopleFeature_excludedFromContractBasis() {
            // Given
            Map<String, String> facts = Map.of("processing.staff.name", "직원 명부", "processing.staff.basis", "consent",
                    "processing.staff.subjects", "other-people", "processing.counsel.name", "상담 신청",
                    "processing.counsel.basis", "contract", "processing.counsel.subjects", "site-users");

            // When
            Fill backup = PolicyOverseas.fill(input("overseas-backup", rows(row()), facts, "privacy.overseas.backup"));
            Fill mail = PolicyOverseas.fill(input("overseas-mail", rows(row()), facts, "privacy.overseas.mail"));

            // Then
            assertThat(String.valueOf(backup)).contains("\"직원 명부\"에서 처리하는 개인정보에는 이 근거를 적용하지 않으며")
                    .doesNotContain("상담 신청");
            assertThat(String.valueOf(mail)).doesNotContain("이 근거를 적용하지 않으며");
        }

        @Test
        @DisplayName("초대받은 사람은 이메일의 근거 칸에서도 빼고, 상품을 받는 사람은 정보를 저장하는 이전의 근거 칸에서만 뺀다")
        void fill_inviteeAndRecipient_excludedFromContractBasis() {
            // Given
            Map<String, String> facts = Map.of("member.signup-mode", "invite", "sales.kinds", "goods");

            // When
            Fill backup = PolicyOverseas.fill(input("overseas-backup", rows(row()), facts, "privacy.overseas.backup"));
            Fill mail = PolicyOverseas.fill(input("overseas-mail", rows(row()), facts, "privacy.overseas.mail"));

            // Then
            assertThat(String.valueOf(backup)).contains("회원 가입을 초대받은 사람의 이메일 주소, 구매자가 적은 받는 사람의 정보에는 이 근거를 적용하지 않으며");
            assertThat(String.valueOf(mail)).contains("회원 가입을 초대받은 사람의 이메일 주소에는 이 근거를 적용하지 않으며")
                    .doesNotContain("받는 사람의 정보");
        }

        @Test
        @DisplayName("서버가 해외에 있으면 그 국가를 개인정보가 수집·처리되는 국가로 한 번씩만 적고, 국내이면 그 문단을 지운다")
        void fill_hostingCountries_listsEachOnce() {
            // Given
            Map<String, String> japan = new HashMap<>(row());
            japan.put("country", "jp");
            Map<String, Object> fields = Map.of("choice", "rows", "rows", List.of(row(), japan, row()));

            // When
            Fill countries = PolicyOverseas.fill(input("overseas-hosting", fields, Map.of(),
                    PolicyOverseas.HOSTING_COUNTRIES));
            Fill domestic = PolicyOverseas.fill(input("overseas-hosting", Map.of("choice", "none"), Map.of(),
                    PolicyOverseas.HOSTING_COUNTRIES));

            // Then
            assertThat(countries).isEqualTo(Fill.paragraphs(List.of("개인정보가 수집·처리되는 국가: 미국, 일본")));
            assertThat(domestic).isEqualTo(Fill.dropParagraph());
        }
    }

    @Nested
    @DisplayName("reach 테스트")
    class ReachTest {

        static Stream<Arguments> reaches() {
            return Stream.of(Arguments.of("백업", "overseas-backup", rows(row()), "all", true, "all", true),
                    Arguments.of("접속기록만", "overseas-backup",
                            Map.of("choice", "none", "records", "rows", "record-rows", List.of(row())), null, false,
                            null, false),
                    Arguments.of("서버", "overseas-hosting", rows(row()), "all", true, "all", true),
                    Arguments.of("접속 중계", "overseas-relay", rows(row()), "all", true, "all", true),
                    Arguments.of("이메일", "overseas-mail", rows(row()), "replyable", true, "email",
                            false),
                    Arguments.of("그 밖: 모든 정보", "overseas-other", rows(otherRow("all")), "all", false,
                            null, false),
                    Arguments.of("그 밖: 계약의 이행으로 보내는 모든 정보", "overseas-other", rows(contractRow("all")), "all", true,
                            "all", true),
                    Arguments.of("그 밖: 회원 정보", "overseas-other", rows(otherRow("members")), null, false,
                            null, false),
                    Arguments.of("그 밖: 계약의 이행으로 보내는 회원 정보", "overseas-other", rows(contractRow("members")), null, true,
                            null, false),
                    Arguments.of("그 밖: 양식", "overseas-other", rows(otherRow("forms")), "all", false, null,
                            false),
                    Arguments.of("그 밖: 방문자", "overseas-other", rows(otherRow("visitors")), null, false,
                            null, false),
                    Arguments.of("그 밖: 계약의 이행으로 보내는 방문자 정보", "overseas-other", rows(contractRow("visitors")), null,
                            false, null, true),
                    Arguments.of("그 밖: 직접 입력", "overseas-other", rows(otherRow("other")), null, false,
                            null, false),
                    Arguments.of("없음", "overseas-relay", Map.of("choice", "none"), null, false, null,
                            false));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("reaches")
        @DisplayName("용도마다 이전이 닿는 정보를 정한다: 이메일은 답변하는 양식과 통지용 주소만, 접속기록은 어디에도 닿지 않는다. 회원·비회원 댓글·방문자는 계약의 이행을 위한 이전만 센다")
        void reach_purpose_decidesReachedInformation(String name, String question, Map<String, Object> fields,
                @Nullable String forms, boolean members, @Nullable String posts, boolean visitors) {
            // When
            Map<String, String> reach = PolicyOverseas.reach(Map.of(question, PolicyAnswer.of(fields)));

            // Then
            Map<String, String> expected = new HashMap<>();
            if (forms != null) {
                expected.put(PolicyTemplates.ANSWER_OVERSEAS_FORMS, forms);
            }
            if (members) {
                expected.put(PolicyTemplates.ANSWER_OVERSEAS_MEMBERS, "true");
            }
            if (posts != null) {
                expected.put(PolicyTemplates.ANSWER_OVERSEAS_POSTS, posts);
            }
            if (visitors) {
                expected.put(PolicyTemplates.ANSWER_OVERSEAS_VISITORS, "true");
            }
            assertThat(reach).containsAllEntriesOf(expected)
                    .doesNotContainKeys(Stream.of(PolicyTemplates.ANSWER_OVERSEAS_FORMS,
                            PolicyTemplates.ANSWER_OVERSEAS_MEMBERS, PolicyTemplates.ANSWER_OVERSEAS_POSTS,
                            PolicyTemplates.ANSWER_OVERSEAS_VISITORS)
                            .filter(key -> !expected.containsKey(key))
                            .toArray(String[]::new));
        }

        @Test
        @DisplayName("사이트를 이용하지 않은 사람의 정보에는 저장하거나 중계하는 이전과 계약이나 동의로 모든 정보를 보내는 이전이 닿고, 이메일은 그 사람에게 보내는 것만 닿으며, 다른 근거를 고른 이전은 그렇다고 알린다")
        void reach_otherPeople_decidedByPurposeAndBasis() {
            // When
            Map<String, String> backup = reach("overseas-backup", row());
            Map<String, String> mail = reach("overseas-mail", row());
            Map<String, String> contract = reach("overseas-other", contractRow("all"));
            Map<String, String> consent = reach("overseas-other", otherRow("all"));
            Map<String, String> law = reach("overseas-other", withBasis("all", "law"));

            // Then
            assertThat(List.of(backup, contract, consent)).allSatisfy(reach -> assertThat(reach).containsEntry(
                    PolicyTemplates.ANSWER_OVERSEAS_OTHERS, "all"));
            assertThat(mail).containsEntry(PolicyTemplates.ANSWER_OVERSEAS_OTHERS, "email");
            assertThat(law).doesNotContainKey(PolicyTemplates.ANSWER_OVERSEAS_OTHERS);
            assertThat(List.of(consent, law)).allSatisfy(reach -> assertThat(reach).containsEntry(
                    PolicyTemplates.ANSWER_OVERSEAS_OTHER_BASIS, "true"));
            assertThat(List.of(backup, mail, contract)).allSatisfy(reach -> assertThat(reach).doesNotContainKey(
                    PolicyTemplates.ANSWER_OVERSEAS_OTHER_BASIS));
        }

        private static Map<String, String> reach(String question, Map<String, String> row) {
            return PolicyOverseas.reach(Map.of(question, PolicyAnswer.of(rows(row))));
        }

        private static Map<String, String> withBasis(String scope, String basis) {
            Map<String, String> row = new HashMap<>(otherRow(scope));
            row.put("basis", basis);
            return row;
        }
    }

    @Nested
    @DisplayName("transfers 테스트")
    class TransfersTest {

        @Test
        @DisplayName("시행 기록에 적었다가 읽은 목록은 답으로 만든 목록과 같다: 고친 칸과 영어 글을 담고, 자동으로 적는 칸은 비워 둔다")
        void transfers_storedAndRead_keepsValues() {
            // Given
            Map<String, String> relay = new HashMap<>(row());
            relay.putAll(Map.of("country", "other", "country-text", "미국과 유럽", "country-text-en",
                    "United States and Europe", "retention-en", "60 days", "when-how", "접속할 때", "when-how-en",
                    "On every visit"));
            Map<String, PolicyAnswer> answers = Map.of("overseas-relay", PolicyAnswer.of(rows(relay)),
                    "overseas-other", PolicyAnswer.of(rows(otherRow("forms"))));

            // When
            List<OverseasTransfer> transfers = PolicyOverseas.transfers(answers, true);

            // Then
            assertThat(transfers).containsExactly(
                    new OverseasTransfer(Purpose.RELAY, null, "Example Inc.", "privacy@example.com", "other", "미국과 유럽",
                            "60일", null, null, "접속할 때", null,
                            new English("United States and Europe", "60 days", null, "On every visit", null)),
                    new OverseasTransfer(Purpose.OTHER, Scope.FORMS, "Example Inc.", "privacy@example.com", "us", null,
                            "60일", null, "상담", null, null, null));
            assertThat(PolicyOverseas.fromJson(PolicyOverseas.toJson(transfers))).isEqualTo(transfers);
        }

        @Test
        @DisplayName("이전이 없다고 답하면 목록이 비고, 앞서 적었다가 숨은 행은 담지 않는다")
        void transfers_none_isEmpty() {
            // Given
            Map<String, PolicyAnswer> answers = Map.of("overseas-relay", PolicyAnswer.of(Map.of("choice", "none",
                    "rows", List.of(row()))));

            // When
            List<OverseasTransfer> transfers = PolicyOverseas.transfers(answers, false);

            // Then
            assertThat(transfers).isEmpty();
        }
    }

    @Nested
    @DisplayName("summary 테스트")
    class SummaryTest {

        @Test
        @DisplayName("용도마다 답을 글로 정리하고, 어느 칸이든 바뀌거나 영어 화면을 켜면 글이 달라진다")
        void summary_anyChange_differs() {
            // Given
            Map<String, String> changed = new HashMap<>(row());
            changed.put("retention", "90일");
            Map<String, PolicyAnswer> before = Map.of("overseas-relay", PolicyAnswer.of(rows(row())));
            Map<String, PolicyAnswer> after = Map.of("overseas-relay", PolicyAnswer.of(rows(changed)));

            // When
            String summary = PolicyOverseas.summary(before, false, MESSAGES);

            // Then
            assertThat(summary).contains("접속 중계: Example Inc., privacy@example.com, 미국, 60일", "백업: 답하지 않음");
            assertThat(summary).isNotEqualTo(PolicyOverseas.summary(after, false, MESSAGES))
                    .isNotEqualTo(PolicyOverseas.summary(before, true, MESSAGES));
            assertThat(PolicyOverseas.summary(Map.of(), true, MESSAGES)).isEqualTo("답하지 않음");
        }
    }

    @Nested
    @DisplayName("view 테스트")
    class ViewTest {

        @Test
        @DisplayName("시행 화면에는 이전 목록과, 그 이전이 닿는 양식마다 방문자에게 동의를 받는지를 보인다")
        void view_mailTransfer_listsReplyableForms() {
            // Given
            List<OverseasTransfer> transfers = PolicyOverseas.transfers(Map.of("overseas-mail", PolicyAnswer.of(rows(
                    row()))), false);

            // When
            PolicyOverseasView replyable = PolicyOverseas.view(transfers, formFacts("consent", true), MESSAGES);
            PolicyOverseasView notReplyable = PolicyOverseas.view(transfers, formFacts("consent", false), MESSAGES);

            // Then
            assertThat(replyable.forms()).containsExactly(new PolicyOverseasView.PolicyOverseasForm("contact", true));
            assertThat(notReplyable.forms()).isEmpty();
            assertThat(replyable.transfers()).singleElement()
                    .satisfies(transfer -> assertThat(List.of(transfer.recipient(), transfer.country(), transfer
                            .whenHow(), transfer.purpose(), transfer.retention())).containsExactly("Example Inc.", "미국",
                                    "이메일을 보낼 때마다 네트워크로 전송", "이메일 발송", "60일"));
        }

        @Test
        @DisplayName("답하지 않은 질문이 있으면 답하지 않았다고 알린다")
        void view_unanswered_isNotAnswered() {
            // When
            PolicyOverseasView view = PolicyOverseas.view(null, Map.of(), MESSAGES);

            // Then
            assertThat(view).isEqualTo(new PolicyOverseasView(false, List.of(), List.of()));
        }
    }
}
