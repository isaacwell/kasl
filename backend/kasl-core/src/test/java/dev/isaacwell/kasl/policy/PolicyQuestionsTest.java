package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.policy.internal.PolicyAnswersUpdateRequest;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyContactsView;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Fill;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.policy.internal.PrivacyPolicyQuestions;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 초안 작성 도우미의 질문: 법의 빈틈 질문의 사유, 처리 근거의 선택지, 공유·파생 질문, 질문의 버전, 답에서 자리 채움으로.
 */
class PolicyQuestionsTest {

    /** 처리 근거 5호의 조문 글(문구 사전). */
    private static final String VITAL_INTEREST = "「개인정보 보호법」 제15조제1항제5호(명백히 정보주체 또는 제3자의 급박한 생명, 신체, 재산의 이익을 위하여 필요하다고 인정되는 경우)";

    /** 처리 근거 7호의 조문 글(문구 사전). */
    private static final String PUBLIC_SAFETY = "「개인정보 보호법」 제15조제1항제7호(공중위생 등 공공의 안전과 안녕을 위하여 긴급히 필요한 경우)";

    private static ResourceBundleMessageSource createMessages() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    /** 회원과 본인확인 업체를 켠 사이트의 사실. 운영 주체의 종류는 주어진 값. */
    private static PolicyFacts createFacts(String organizationType) {
        return new PolicyFacts(List.of(() -> List.of(PolicyFact.of("module.member", "enabled"),
                PolicyFact.of("member.identity.providers", "nice"), PolicyFact.of("member.identity.store", "DI"),
                PolicyFact.of("legal.organization-type", organizationType))));
    }

    /** 정보보호 최고책임자 답(질문 6)이 주어진 값인 사이트의 사실(내부 관리계획 14호에 가져온다). */
    private static PolicyFacts createCisoFacts(String ciso) {
        return new PolicyFacts(List.of(() -> List.of(PolicyFact.of("legal.organization-type", "nonprofit"),
                PolicyFact.of(PolicyImports.FACT_CISO, ciso))));
    }

    private static PolicyContacts createContacts() {
        PolicyContacts contacts = mock(PolicyContacts.class);
        when(contacts.draftValues()).thenReturn(Map.of());
        when(contacts.view())
                .thenReturn(new PolicyContactsView("nonprofit", null, false, null, false, "", "", "", "", "",
                        "", "", false, List.of(), List.of(), "0"));
        return contacts;
    }

    private static PolicyQuestions createQuestions(Settings settings, String organizationType) {
        ResourceBundleMessageSource messages = createMessages();
        return new PolicyQuestions(settings, createFacts(organizationType), new PolicyTemplates(messages),
                createContacts(), messages, false, Clock.systemUTC(), () -> 1);
    }

    /** 만 14세 미만 회원을 받는 사이트의 사실(아동용 안내를 쓸 수 있다). */
    private static PolicyFacts createChildFacts() {
        return new PolicyFacts(List.of(() -> List.of(PolicyFact.of("module.member", "enabled"),
                PolicyFact.of("member.under-14", "guardian-consent"),
                PolicyFact.of("legal.organization-type", "nonprofit"))));
    }

    private static PolicyQuestionsView.PolicyQuestion question(PolicyQuestionsView view, String id) {
        return view.questions()
                .stream()
                .filter(question -> question.id()
                        .equals(id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("질문이 없습니다: " + id));
    }

    /** 그 질문의 버전과 바뀐 기록만 바꾼 정의(질문 목록이 바뀐 뒤를 흉내 낸다). */
    private static PolicyQuestions.Definition withHistory(String id, int rev, List<PolicyQuestions.Change> history) {
        return PolicyQuestions.definition(id)
                .withHistory(rev, history);
    }

    /** 선택지, 글, 사유, 수탁자 행으로 만든 답. */
    static PolicyAnswer legacy(@Nullable String choice, @Nullable String text, @Nullable String reason,
            @Nullable List<Map<String, String>> rows) {
        Map<String, Object> fields = new LinkedHashMap<>();
        if (choice != null) {
            fields.put("choice", choice);
        }
        if (text != null) {
            fields.put("text", text);
        }
        if (rows != null) {
            fields.put("rows", rows);
        }
        return new PolicyAnswer(fields, reason);
    }

    /** 수탁자 행 하나. */
    static Map<String, String> row(String name, String task) {
        return Map.of("name", name, "task", task);
    }

    private static PolicyQuestionsView.PolicyField field(PolicyQuestionsView.PolicyQuestion question, String id) {
        return question.fields()
                .stream()
                .filter(field -> field.id()
                        .equals(id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("입력란이 없습니다: " + id));
    }

    private static Map<String, PolicyQuestions.Stored> stored(Map<String, PolicyAnswer> answers) {
        Map<String, PolicyQuestions.Stored> stored = new LinkedHashMap<>();
        answers.forEach((id, answer) -> stored.put(id, new PolicyQuestions.Stored(answer, 1, 1)));
        return stored;
    }

    private static List<String> fields(InvalidInputException exception) {
        return exception.fieldMessages()
                .stream()
                .map(FieldMessage::field)
                .toList();
    }

    @Nested
    @DisplayName("missing(종류) 테스트")
    class MissingItemsTest {

        private static PolicyMissingItems missing(PolicyFacts facts, Map<String, PolicyAnswer> answers) {
            Settings settings = mock(Settings.class);
            when(settings.get(PolicyQuestions.ANSWERS)).thenReturn(stored(answers));
            ResourceBundleMessageSource messages = createMessages();
            return new PolicyQuestions(settings, facts, new PolicyTemplates(messages), createContacts(), messages,
                    false, Clock.systemUTC(), () -> 1)
                    .missing(PolicyKind.INTERNAL_PLAN);
        }

        private static List<String> ids(PolicyMissingItems missing) {
            return missing.questions()
                    .stream()
                    .map(PolicyMissingItems.PolicyMissingQuestion::id)
                    .toList();
        }

        @Test
        @DisplayName("칸이 없는 호는 초안에 문장이 들어가므로 채울 질문이 아니다: 운영 주체에 관한 다섯 질문과 공유 질문만 남는다")
        void missing_planWithoutAnswers_listsOnlyAskedQuestions() {
            // When
            List<String> missing = ids(missing(createCisoFacts("report"), Map.of()));

            // Then
            assertThat(missing).containsExactlyInAnyOrder("plan-solo", "plan-agency", "plan-2", "plan-7", "plan-11",
                    "trustees", "subcontract");
        }

        @Test
        @DisplayName("고른 이유를 남겨야 하는 질문에 사유 없이 저장한 답은 사유 칸이 빈 일부만 답한 답이고, 초안에 쓰지 않는다")
        void missing_lawGapWithoutReason_isIncompleteAndUnused() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(PolicyQuestions.ANSWERS))
                    .thenReturn(stored(Map.of("identity-basis", legacy("contract", null, null, null))));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            PolicyMissingItems missing = questions.missing(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(missing.questions()).contains(
                    new PolicyMissingItems.PolicyMissingQuestion("identity-basis", PolicyKind.PRIVACY_POLICY,
                            "incomplete", "reason"));
            assertThat(questions.fills()).doesNotContainKey("kasl.policy.template.privacy.processing.identity.basis");
            assertThat(questions.templateAnswers()).isEmpty();
            assertThat(questions.revisions(PolicyKind.PRIVACY_POLICY)).isEmpty();
        }

        @Test
        @DisplayName("뜻이 바뀌어 확인이 필요한 답도 채울 질문이고, 빈 칸 이름은 없다")
        void missing_confirmAnswer_isListedWithoutField() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(PolicyQuestions.ANSWERS)).thenReturn(Map.of("plan-11",
                    new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("server", "없어진 선택지")), 1, 1)));
            ResourceBundleMessageSource messages = createMessages();
            PolicyQuestions questions = new PolicyQuestions(settings, createFacts("nonprofit"),
                    new PolicyTemplates(messages), createContacts(), messages, false, Clock.systemUTC(), () -> 1);

            // When
            PolicyMissingItems missing = questions.missing(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(missing.questions())
                    .contains(new PolicyMissingItems.PolicyMissingQuestion("plan-11", PolicyKind.INTERNAL_PLAN,
                            "confirm", null));
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("칸이 없는 호의 답은 보내도 저장하지 않는다")
        void update_itemWithoutFields_isNotSaved() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            ResourceBundleMessageSource messages = createMessages();
            PolicyQuestions questions = new PolicyQuestions(settings, createCisoFacts("report"),
                    new PolicyTemplates(messages), createContacts(), messages, false, Clock.systemUTC(), () -> 1);
            PolicyAnswersUpdateRequest request = new PolicyAnswersUpdateRequest(PolicyKind.INTERNAL_PLAN,
                    Map.of("plan-14", PolicyAnswer.of(Map.of("intrusion", "not-provider")), "plan-11",
                            PolicyAnswer.of(Map.of("server", "cloud", "storage", "none"))),
                    0);
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Map<String, PolicyQuestions.Stored>> saved = ArgumentCaptor.forClass(Map.class);

            // When
            questions.update(request);

            // Then
            verify(settings).set(eq(PolicyQuestions.ANSWERS), isNull(), saved.capture(), any());
            assertThat(saved.getValue()).containsOnlyKeys("plan-11")
                    .extractingByKey("plan-11")
                    .extracting(stored -> stored.answer()
                            .fields())
                    .isEqualTo(Map.of("server", "cloud"));
        }

        @Test
        @DisplayName("법령에 정해진 기준이 없는 질문은 사유 없이 답해도 저장하되 일부만 답한 것이고, 초안을 만들기 전에 채울 질문으로 남는다")
        void update_lawGapWithoutReason_isSavedAsIncomplete() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");
            PolicyAnswersUpdateRequest request = new PolicyAnswersUpdateRequest(PolicyKind.PRIVACY_POLICY,
                    Map.of("identity-basis", legacy("contract", null, " ", null)), 0);
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Map<String, PolicyQuestions.Stored>> saved = ArgumentCaptor.forClass(Map.class);

            // When
            questions.update(request);

            // Then
            verify(settings).set(eq(PolicyQuestions.ANSWERS), isNull(), saved.capture(), any());
            assertThat(saved.getValue()).extractingByKey("identity-basis")
                    .satisfies(stored -> assertThat(stored.answer()
                            .reason()).isNull())
                    .satisfies(stored -> assertThat(
                            PolicyQuestions.state(PolicyQuestions.definition("identity-basis"), stored))
                            .isEqualTo("incomplete"));
            when(settings.get(PolicyQuestions.ANSWERS)).thenReturn(saved.getValue());
            assertThat(questions.missing(PolicyKind.PRIVACY_POLICY)
                    .questions()).contains(
                            new PolicyMissingItems.PolicyMissingQuestion("identity-basis", PolicyKind.PRIVACY_POLICY,
                                    "incomplete", "reason"));
        }

        @Test
        @DisplayName("사유에 쓸 수 없는 글자가 있으면 거부한다")
        void update_reasonWithForbiddenCharacter_isRejected() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");
            PolicyAnswersUpdateRequest request = new PolicyAnswersUpdateRequest(PolicyKind.PRIVACY_POLICY,
                    Map.of("identity-basis", legacy("contract", null, "<b>협의</b>", null)), 0);

            // When, Then
            assertThatThrownBy(() -> questions.update(request)).isInstanceOfSatisfying(InvalidInputException.class,
                    exception -> assertThat(fields(exception)).containsExactly("answers.identity-basis.reason"));
        }

        @Test
        @DisplayName("되풀이 목록의 선택 상자는 어느 선택지를 골라도 저장한다 (선택 상자가 있는 모든 목록)")
        void update_rowsWithSelect_acceptsEveryOption() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");
            Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
            for (PolicyQuestions.Definition definition : PrivacyPolicyQuestions.LIST) {
                // 한국어만 쓰는 사이트라 영어 칸은 묻지 않는다
                for (PolicyQuestions.Field field : definition.withoutEnglish()
                        .fields()) {
                    List<Map<String, String>> rows = rowsOfEveryOption(field);
                    PolicyQuestions.ShowWhen shown = field.showWhen();
                    if (!rows.isEmpty() && shown != null) {
                        answers.put(definition.id(), PolicyAnswer.of(Map.of(shown.field(), shown.values()
                                .getFirst(), field.id(), rows)));
                    }
                }
            }
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Map<String, PolicyQuestions.Stored>> saved = ArgumentCaptor.forClass(Map.class);

            // When
            questions.update(new PolicyAnswersUpdateRequest(PolicyKind.PRIVACY_POLICY, answers, 0));

            // Then
            verify(settings).set(eq(PolicyQuestions.ANSWERS), isNull(), saved.capture(), any());
            assertThat(answers).containsOnlyKeys("other-processing", "overseas-backup",
                    "overseas-hosting", "overseas-relay", "overseas-mail", "overseas-other");
            answers.forEach((id, answer) -> assertThat(saved.getValue()).extractingByKey(id)
                    .extracting(stored -> stored.answer().fields())
                    .isEqualTo(answer.fields()));
        }

        /** 고르는 칸이 있는 되풀이 목록이면 선택지마다 한 행. 그 행에 보이는 글 칸은 모두 채우고, 숨은 칸은 빈 글이다. */
        private static List<Map<String, String>> rowsOfEveryOption(PolicyQuestions.Field field) {
            List<Map<String, String>> rows = new ArrayList<>();
            for (PolicyQuestions.Field select : field.columns()) {
                for (String option : select.options()) {
                    Map<String, String> row = new LinkedHashMap<>();
                    for (PolicyQuestions.Field column : field.columns()) {
                        // 다른 선택 상자는 첫 선택지를 고른다
                        row.put(column.id(), column.equals(select)
                                ? option
                                : column.options()
                                        .isEmpty()
                                                ? "내용"
                                                : column.options()
                                                        .getFirst());
                    }
                    for (PolicyQuestions.Field column : field.columns()) {
                        PolicyQuestions.ShowWhen shown = column.showWhen();
                        if (shown != null && !shown.values()
                                .contains(row.get(shown.field()))) {
                            row.put(column.id(), "");
                        }
                    }
                    rows.add(row);
                }
            }
            return rows;
        }

        @Test
        @DisplayName("근거 법령은 근거가 법령상 의무인 행에서만 받고, 그 행에서 비면 일부만 답한 것이다")
        void update_lawOfOtherBasis_isDroppedAndRequiredOnlyForLaw() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");
            PolicyQuestions.Definition definition = PolicyQuestions.definition("other-processing");
            Map<String, String> contract = Map.of("purpose", "행사 신청", "items", "이름", "basis", "contract", "law",
                    "바꾸기 전에 적은 법령", "retention", "30일");
            Map<String, String> law = Map.of("purpose", "장부 보관", "items", "이름", "basis", "law", "law", "",
                    "retention", "5년");
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Map<String, PolicyQuestions.Stored>> saved = ArgumentCaptor.forClass(Map.class);

            // When
            questions.update(new PolicyAnswersUpdateRequest(PolicyKind.PRIVACY_POLICY, Map.of("other-processing",
                    PolicyAnswer.of(Map.of("choice", "rows", "rows", List.of(contract)))), 0));

            // Then
            verify(settings).set(eq(PolicyQuestions.ANSWERS), isNull(), saved.capture(), any());
            PolicyAnswer answer = Objects.requireNonNull(saved.getValue()
                    .get("other-processing"))
                    .answer();
            assertThat(answer.fields()
                    .toString()).doesNotContain("바꾸기 전에 적은 법령");
            assertThat(PolicyQuestions.missing(definition, answer, Map.of())).isEmpty();
            assertThat(PolicyQuestions.missing(definition, PolicyAnswer.of(Map.of("choice", "rows", "rows", List.of(
                    law))), Map.of())).containsExactly("rows");
        }

        @Test
        @DisplayName("긴 글 칸에 대괄호 자리가 남은 답은 자리를 채우라는 오류로 거부한다 (글 상자가 남은 질문으로 봄)")
        void update_placeholderLeft_isRejected() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");
            PolicyAnswersUpdateRequest request = new PolicyAnswersUpdateRequest(PolicyKind.PRIVACY_POLICY,
                    Map.of("identity-trustee", legacy("trustee", "[본인확인기관 이름]에서 위탁받아 처리한다.", "본인확인 위탁 계약", null)),
                    0);

            // When, Then
            assertThatThrownBy(() -> questions.update(request)).isInstanceOfSatisfying(InvalidInputException.class,
                    exception -> assertThat(exception.fieldMessages()).singleElement()
                            .satisfies(message -> {
                                assertThat(message.field()).isEqualTo("answers.identity-trustee.text");
                                assertThat(message.messageKey()).isEqualTo("kasl.policy.questions.error.placeholder");
                            }));
        }

        @Test
        @DisplayName("공공기관 사이트도 비영리처럼 처리 근거의 3호(공공기관의 소관 업무)를 고를 수 없다")
        void update_publicDutyOnPublicSite_isRejected() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "public");
            PolicyAnswersUpdateRequest request = new PolicyAnswersUpdateRequest(PolicyKind.PRIVACY_POLICY,
                    Map.of("identity-basis", legacy("public-duty", "「청소년 보호법」", "법령", null)), 0);

            // When, Then
            assertThatThrownBy(() -> questions.update(request)).isInstanceOfSatisfying(InvalidInputException.class,
                    exception -> assertThat(fields(exception)).containsExactly("answers.identity-basis.choice"));
        }
    }

    @Nested
    @DisplayName("view 테스트")
    class ViewTest {

        @Test
        @DisplayName("설정에서 정한 값은 질문에 섞지 않고 내부 관리계획의 이미 정한 항목으로 보낸다: 관리자 계정 수, 침해사고 신고 대상인지와 그 사유")
        void view_internalPlan_carriesPlanValues() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            ResourceBundleMessageSource messages = createMessages();
            PolicyQuestions questions = new PolicyQuestions(settings, createCisoFacts("not-provider"),
                    new PolicyTemplates(messages), createContacts(), messages, false, Clock.systemUTC(), () -> 3);

            // When
            PolicyQuestionsView.PlanValues plan = Objects.requireNonNull(questions.view(PolicyKind.INTERNAL_PLAN)
                    .known()
                    .plan());

            // Then
            assertThat(plan.adminAccounts()).isEqualTo(3);
            assertThat(plan.incidentReport()).isFalse();
            assertThat(plan.incidentReportReason()).isNotBlank();
            assertThat(questions.view(PolicyKind.PRIVACY_POLICY)
                    .known()
                    .plan()).isNull();
        }

        @ParameterizedTest
        @CsvSource({"0, false", "30, true"})
        @DisplayName("백업 파일을 암호화하는지는 백업을 두는 사이트에만 묻는다")
        void view_backupDays_decideEncryptionQuestion(String days, boolean asked) {
            // Given
            PolicyQuestions questions = createBackupQuestions(days, Map.of());

            // When
            PolicyQuestionsView view = questions.view(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(view.questions()
                    .stream()
                    .anyMatch(question -> question.id()
                            .equals("plan-7")))
                    .isEqualTo(asked);
        }

        @Test
        @DisplayName("백업 보관 날수를 아직 정하지 않은 개발용 구성에서도 암호화 방법을 물어 막히지 않는다")
        void view_unknownBackupDays_asksEncryption() {
            // Given
            PolicyQuestions questions = createBackupQuestions(null, Map.of("plan-7", PolicyAnswer.of(Map.of(
                    "backup", "plain"))));

            // When
            PolicyQuestionsView view = questions.view(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(question(view, "plan-7").state()).isEqualTo("answered");
        }

        @Test
        @DisplayName("운영 위탁의 저장한 답은 그 질문이 없는 처리방침의 도우미에도 보낸다(수탁자의 답과 비교한다)")
        void view_privacyPolicy_carriesPlanAgency() {
            // Given
            PolicyQuestions questions = createBackupQuestions("30", Map.of("plan-agency", PolicyAnswer.of(Map.of(
                    "choice", "agency"))));

            // When
            PolicyQuestionsView view = questions.view(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(view.planAgency()).isEqualTo("agency");
        }

        private static PolicyQuestions createBackupQuestions(@Nullable String days,
                Map<String, PolicyAnswer> answers) {
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(stored(answers), true, 1, null, null));
            List<PolicyFact> facts = new ArrayList<>();
            facts.add(PolicyFact.of("legal.organization-type", "nonprofit"));
            if (days != null) {
                facts.add(PolicyFact.of(RetentionChoices.FACT_BACKUP_DAYS, days));
            }
            ResourceBundleMessageSource messages = createMessages();
            return new PolicyQuestions(settings, new PolicyFacts(List.of(() -> facts)), new PolicyTemplates(messages),
                    createContacts(), messages, false, Clock.systemUTC(), () -> 1);
        }

        @Test
        @DisplayName("회원과 본인확인을 켠 사이트에는 처리 근거와 수탁자 질문을 법의 빈틈으로 묻는다")
        void view_identitySite_asksLawGapQuestions() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            PolicyQuestionsView view = questions.view(PolicyKind.PRIVACY_POLICY);

            // Then
            PolicyQuestionsView.PolicyQuestion basis = view.questions()
                    .stream()
                    .filter(question -> question.id()
                            .equals("identity-basis"))
                    .findFirst()
                    .orElseThrow();
            assertThat(basis.lawGap()).isTrue();
            assertThat(field(basis, "choice").options()).containsExactly("consent", "law", "contract",
                    "vital-interest", "legitimate-interest", "public-safety");
        }

        @Test
        @DisplayName("본인확인 업체는 처리방침에서는 답에 따라 정해지는 수탁자로, 그 질문이 없는 내부 관리계획에서는 저장한 답대로 정해 보낸다")
        void view_identityProvider_isTrusteeUnlessAnsweredNot() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(stored(Map.of("identity-trustee",
                            legacy("not-trustee", null, "본인확인 계약", null))), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            PolicyQuestionsView policy = questions.view(PolicyKind.PRIVACY_POLICY);
            PolicyQuestionsView plan = questions.view(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(policy.known()
                    .trustees()).filteredOn(trustee -> "identity-trustee".equals(trustee.question()))
                    .singleElement()
                    .satisfies(trustee -> assertThat(trustee.unless()).isEqualTo("not-trustee"));
            String identity = policy.known()
                    .trustees()
                    .stream()
                    .filter(trustee -> "identity-trustee".equals(trustee.question()))
                    .map(PolicyQuestionsView.PolicyKnownTrustee::name)
                    .findFirst()
                    .orElseThrow();
            assertThat(plan.known()
                    .trustees()).extracting(PolicyQuestionsView.PolicyKnownTrustee::name)
                    .doesNotContain(identity);
        }

        @Test
        @DisplayName("본인확인 업체를 수탁자로 적는다고 답하며 적은 법인 이름은 두 문서의 수탁자 목록에도 그대로 나온다")
        void view_identityProviderAnswered_showsWrittenName() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(stored(Map.of("identity-trustee",
                            legacy("trustee", "주식회사 가나인증", null, null))), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            PolicyQuestionsView policy = questions.view(PolicyKind.PRIVACY_POLICY);
            PolicyQuestionsView plan = questions.view(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(policy.known()
                    .trustees()).extracting(PolicyQuestionsView.PolicyKnownTrustee::name)
                    .containsExactly("주식회사 가나인증");
            assertThat(plan.known()
                    .trustees()).extracting(PolicyQuestionsView.PolicyKnownTrustee::name)
                    .containsExactly("주식회사 가나인증");
        }

        @Test
        @DisplayName("공공기관 사이트도 비영리와 같은 선택지를 본다: 처리 근거에 3호(공공기관의 소관 업무)가 없고, 보호책임자 지정 근거에 공공기관의 기준이 없다")
        void view_publicSite_showsSameOptionsAsNonprofit() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions publicSite = createQuestions(settings, "public");
            PolicyQuestions nonprofitSite = createQuestions(settings, "nonprofit");

            // When
            PolicyQuestionsView publicPrivacy = publicSite.view(PolicyKind.PRIVACY_POLICY);
            PolicyQuestionsView nonprofitPrivacy = nonprofitSite.view(PolicyKind.PRIVACY_POLICY);
            PolicyQuestionsView publicPlan = publicSite.view(PolicyKind.INTERNAL_PLAN);
            PolicyQuestionsView nonprofitPlan = nonprofitSite.view(PolicyKind.INTERNAL_PLAN);

            // Then
            List<String> basisOptions = List.of("consent", "law", "contract", "vital-interest", "legitimate-interest",
                    "public-safety");
            assertThat(field(question(publicPrivacy, "identity-basis"), "choice").options())
                    .containsExactlyElementsOf(basisOptions);
            assertThat(field(question(nonprofitPrivacy, "identity-basis"), "choice").options())
                    .containsExactlyElementsOf(basisOptions);
            // 그 밖의 처리의 근거는 흔한 것부터 늘어놓는다
            List<String> columnOptions = List.of("contract", "consent", "legitimate-interest", "law", "vital-interest",
                    "public-safety");
            assertThat(basisColumn(publicPrivacy).options()).containsExactlyElementsOf(columnOptions);
            assertThat(basisColumn(nonprofitPrivacy).options()).containsExactlyElementsOf(columnOptions);
            assertThat(field(question(publicPlan, "plan-2"), "basis").options()).containsExactly("small-business",
                    "representative", "executive", "department-head");
            assertThat(question(publicPlan, "plan-2").fields()
                    .stream()
                    .map(PolicyQuestionsView.PolicyField::id)
                    .toList()).isEqualTo(question(nonprofitPlan, "plan-2").fields()
                            .stream()
                            .map(PolicyQuestionsView.PolicyField::id)
                            .toList());
        }

        private PolicyQuestionsView.PolicyFieldColumn basisColumn(PolicyQuestionsView view) {
            return field(question(view, "other-processing"), "rows").columns()
                    .stream()
                    .filter(column -> column.id()
                            .equals("basis"))
                    .findFirst()
                    .orElseThrow();
        }

        @Test
        @DisplayName("수탁자 질문은 처리방침과 내부 관리계획이 함께 쓰는 공유 질문으로 보인다")
        void view_trustees_isShared() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            PolicyQuestionsView view = questions.view(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(question(view, "trustees").kinds()).containsExactly(PolicyKind.PRIVACY_POLICY,
                    PolicyKind.INTERNAL_PLAN);
        }

        @Test
        @DisplayName("내부 관리계획에서 묻는 것은 운영 주체에 관한 다섯 질문과 처리방침과 함께 쓰는 질문뿐이고, 질문마다 칸은 하나다")
        void view_internalPlan_asksPlanQuestions() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(Map.of(), false, 0, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            PolicyQuestionsView view = questions.view(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(view.questions()).extracting(PolicyQuestionsView.PolicyQuestion::id)
                    .containsExactly("plan-solo", "plan-agency", "plan-2", "plan-7", "plan-11", "trustees",
                            "subcontract");
            assertThat(view.questions()).filteredOn(question -> question.id()
                    .startsWith("plan-"))
                    .allSatisfy(question -> assertThat(question.fields()).hasSize(1));
        }

        @Test
        @DisplayName("답을 저장한 뒤에 새로 생긴 질문은 답하지 않은 새 질문으로 보인다")
        void view_questionAddedAfterAnswers_isAdded() {
            // Given
            Settings settings = mock(Settings.class);
            // 질문 목록 버전 0에서 저장한 답: 지금 목록의 질문은 모두 그 뒤에 생긴 것이다
            Map<String, PolicyQuestions.Stored> answers = Map.of("subcontract",
                    new PolicyQuestions.Stored(legacy("none", null, null, null), 1, 0));
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull()))
                    .thenReturn(new SettingValue<>(answers, true, 1, null, null));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            PolicyQuestionsView view = questions.view(PolicyKind.PRIVACY_POLICY);

            // Then
            assertThat(List.of(question(view, "trustees").added(),
                    question(view, "trustees").state(), question(view, "subcontract").added()))
                    .containsExactly(true, PolicyQuestions.UNANSWERED, false);
        }

        @Test
        @DisplayName("아동용 안내의 파생 질문은 처리방침의 답을 미리 채울 답으로 준다")
        void view_childDerived_carriesPrivacyAnswer() {
            // Given
            Settings settings = mock(Settings.class);
            PolicyAnswer trustees = legacy("rows", null, null,
                    List.of(row("가나클라우드", "서버 운영")));
            when(settings.find(eq(PolicyQuestions.ANSWERS), isNull())).thenReturn(new SettingValue<>(
                    Map.of("trustees", new PolicyQuestions.Stored(trustees, 1, 1)), true, 1, null, null));
            ResourceBundleMessageSource messages = createMessages();
            PolicyQuestions questions = new PolicyQuestions(settings, createChildFacts(),
                    new PolicyTemplates(messages), createContacts(), messages, false, Clock.systemUTC(), () -> 1);

            // When
            PolicyQuestionsView view = questions.view(PolicyKind.CHILD_PRIVACY);

            // Then
            PolicyQuestionsView.PolicyQuestion child = question(view, "child-trustees");
            assertThat(List.of(String.valueOf(child.derivedFrom()), String.valueOf(child.derivedAnswer()),
                    String.valueOf(field(child, "rows").columns()
                            .getFirst()
                            .required()),
                    child.state()))
                    .containsExactly("trustees", trustees.toString(), "false", PolicyQuestions.UNANSWERED);
        }
    }

    @Nested
    @DisplayName("state 테스트")
    class StateTest {

        @Test
        @DisplayName("답을 저장한 뒤 질문의 뜻이 바뀌면 옛 답은 확인 필요다")
        void state_storedBeforeConfirmChange_isConfirm() {
            // Given
            PolicyQuestions.Definition changed = withHistory("sensitive-items", 2,
                    List.of(new PolicyQuestions.Change(2, PolicyQuestions.Carry.CONFIRM)));
            PolicyQuestions.Stored stored = new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("items", List.of(
                    "belief"))), 1, 1);

            // When
            String state = PolicyQuestions.state(changed, stored);

            // Then
            assertThat(state).isEqualTo(PolicyQuestions.CONFIRM);
        }
        @Test
        @DisplayName("선택지를 더하기만 한 변경이면 옛 답을 그대로 쓴다")
        void state_storedBeforeKeepChange_isAnswered() {
            // Given
            PolicyQuestions.Definition changed = withHistory("sensitive-items", 2,
                    List.of(new PolicyQuestions.Change(2, PolicyQuestions.Carry.KEEP)));
            PolicyQuestions.Stored stored = new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("items", List.of(
                    "belief"))), 1, 1);

            // When
            String state = PolicyQuestions.state(changed, stored);

            // Then
            assertThat(state).isEqualTo(PolicyQuestions.ANSWERED);
        }

        @Test
        @DisplayName("고른 선택지가 없어졌으면 버전이 같아도 확인 필요다")
        void state_removedChoice_isConfirm() {
            // Given
            PolicyQuestions.Stored stored = new PolicyQuestions.Stored(
                    legacy("removed-option", null, "사유", null), 1, 1);

            // When
            String state = PolicyQuestions.state(PolicyQuestions.definition("identity-basis"), stored);

            // Then
            assertThat(state).isEqualTo(PolicyQuestions.CONFIRM);
        }
    }

    @Nested
    @DisplayName("fromJson 테스트")
    class FromJsonTest {

        @Test
        @DisplayName("답과 저장한 시각은 JSON으로 적었다가 그대로 읽는다")
        void fromJson_savedAt_roundTrips() {
            // Given
            Map<String, PolicyQuestions.Stored> answers = Map.of("plan-11", new PolicyQuestions.Stored(
                    PolicyAnswer.of(Map.of("server", "cloud")), 1, 1,
                    Instant.parse("2026-12-24T01:02:03.456Z")));

            // When
            Map<String, PolicyQuestions.Stored> read = PolicyQuestions.ANSWERS.type()
                    .fromJson(PolicyQuestions.ANSWERS.type()
                            .toJson(answers));

            // Then
            assertThat(read).isEqualTo(answers);
        }

        @Test
        @DisplayName("칸(fields)이 없는 항목은 답하지 않은 것으로 읽고, 칸이 있는 답은 그대로 읽는다")
        void fromJson_oldShape_isUnanswered() {
            // Given
            Map<String, Object> json = Map.of("other-processing", Map.of("text", "백신", "rev", 1, "catalog", 1),
                    "overseas-other", Map.of("fields", Map.of("text", "없음"), "rev", 1, "catalog", 1));

            // When
            Map<String, PolicyQuestions.Stored> answers = PolicyQuestions.ANSWERS.type()
                    .fromJson(json);

            // Then
            assertThat(answers).containsOnlyKeys("overseas-other");
        }
    }

    @Nested
    @DisplayName("revisions 테스트")
    class RevisionsTest {

        @Test
        @DisplayName("그 문서에 쓰는 질문마다 저장한 답의 질문 버전을 돌려주고 답의 값은 담지 않는다")
        void revisions_returnsStoredRevs() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(Map.of("plan-11",
                    new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("server", "cloud")), 1, 1),
                    "other-processing", new PolicyQuestions.Stored(legacy("none", null, null, null), 1, 1)));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Integer> revisions = questions.revisions(PolicyKind.INTERNAL_PLAN);

            // Then
            assertThat(revisions).containsExactly(Map.entry("plan-11", 1));
        }
    }

    @Nested
    @DisplayName("fills 테스트")
    class FillsTest {

        @Test
        @DisplayName("처리 근거의 답은 다른 행과 같은 모양의 조문 글로, 수탁자가 아니라는 답은 행 지우기로 바뀐다")
        void fills_storedAnswers_becomeTemplateFills() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of("identity-basis",
                    legacy("law", "「청소년 보호법」 제16조", "성인 확인 의무", null), "identity-trustee",
                    legacy("not-trustee", null, "업체가 자기 지위로 처리", null))));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Fill> fills = questions.fills();

            // Then
            assertThat(fills).containsEntry("privacy.processing.identity.basis",
                    Fill.text("「개인정보 보호법」 제15조제1항제2호(법령상 의무 준수: 「청소년 보호법」 제16조)"))
                    .containsEntry("privacy.entrustment.identity.trustee", Fill.dropRow());
        }

        @Test
        @DisplayName("급박한 생명·신체·재산의 이익(5호)과 공공의 안전(7호)도 조문 글로 바뀐다")
        void fills_urgentBases_becomeArticleText() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of("identity-basis",
                    legacy("vital-interest", null, "사유", null), "invite-basis",
                    legacy("public-safety", null, "사유", null))));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Fill> fills = questions.fills();

            // Then
            assertThat(fills).containsEntry("privacy.processing.identity.basis", Fill.text(VITAL_INTEREST))
                    .containsEntry("privacy.processing.invite.basis", Fill.text(PUBLIC_SAFETY));
        }

        @Test
        @DisplayName("공유 질문의 답 하나가 처리방침의 표와 내부 관리계획의 줄을 함께 채운다")
        void fills_sharedTrustees_fillBothDocuments() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of("trustees", legacy("rows", null, null,
                    List.of(row("가나클라우드", "서버 운영"))))));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Fill> fills = questions.fills();

            // Then
            assertThat(fills).containsEntry("privacy.entrustment.other.trustee",
                    Fill.rows(List.of(List.of("가나클라우드", "서버 운영"))))
                    .containsEntry("plan.16.trustees", Fill.text("가나클라우드(서버 운영)"));
        }

        @Test
        @DisplayName("수탁자 없음을 고르면 처리방침의 행과 아동용 안내의 줄을 지우고 내부 관리계획에는 없음을 적는다")
        void fills_noTrustees_dropsRowAndWritesNone() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of("trustees", legacy("none", null, null,
                    null))));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Fill> fills = questions.fills();

            // Then
            assertThat(fills).containsEntry("privacy.entrustment.other.trustee", Fill.dropRow())
                    .containsEntry("plan.16.trustees", Fill.text("없음"));
        }

        @Test
        @DisplayName("칸으로 나눈 처리방침 질문의 \"없음\"은 그 문단을 지운다")
        void fills_noneOfStructuredPrivacyAnswers_dropsParagraph() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(
                    stored(Map.of("subcontract", PolicyAnswer.of(Map.of("choice", "none")))));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Fill> fills = questions.fills();

            // Then
            assertThat(fills).containsEntry("privacy.entrustment.subcontract", Fill.dropParagraph())
                    .containsEntry("plan.16.subcontract", Fill.dropParagraph());
        }

        @Test
        @DisplayName("재위탁이 있으면 주소의 목록과 직접 적은 목록 가운데 하나만 채워도 모두 답한 것이고, 둘 다 비면 첫 목록이 빠진 칸이다")
        void missing_subcontract_needsEitherList() {
            // Given
            PolicyQuestions.Definition definition = PolicyQuestions.definition("subcontract");
            List<Map<String, String>> links = List.of(Map.of("trustee", "가나클라우드", "url",
                    "https://gana.example/subprocessors"));
            List<Map<String, String>> rows = List.of(Map.of("trustee", "가나클라우드", "subcontractor", "다라호스팅",
                    "task", "백업 보관"));

            // When
            List<List<String>> missing = Stream.of(Map.<String, Object>of("choice", "rows"), Map.<String, Object>of(
                    "choice", "rows", "links", links), Map.<String, Object>of("choice", "rows", "rows", rows),
                    Map.<String, Object>of("choice", "none"))
                    .map(fields -> PolicyQuestions.missing(definition, PolicyAnswer.of(fields), Map.of()))
                    .toList();

            // Then
            assertThat(missing).containsExactly(List.of("links"), List.of(), List.of(), List.of());
        }

        @Test
        @DisplayName("재수탁자의 행은 처리방침과 내부 관리계획에 같은 표로 들어가고, 표 앞의 문장은 문서의 문체를 따른다")
        void fills_subcontractRows_differByPlace() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of("subcontract", PolicyAnswer.of(Map.of("choice",
                    "rows", "rows", List.of(Map.of("trustee", "가나클라우드", "subcontractor", "다라호스팅", "task",
                            "백업 보관")))),
                    "trustees", PolicyAnswer.of(Map.of("choice", "rows", "rows", List.of(Map.of(
                            "name", "가나클라우드", "task", "서버 운영")))))));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Fill> fills = questions.fills();

            // Then
            List<String> headers = List.of("수탁자", "재수탁자", "재위탁하는 업무");
            List<List<String>> rows = List.of(List.of("가나클라우드", "다라호스팅", "백업 보관"));
            assertThat(fills).containsEntry("privacy.entrustment.subcontract",
                    Fill.table("수탁자가 다시 맡긴 업체(재수탁자)와 재위탁하는 업무는 다음과 같습니다.", "재수탁자와 재위탁하는 업무", headers, rows))
                    .containsEntry("plan.16.subcontract",
                            Fill.table("재수탁자와 재위탁하는 업무는 다음과 같다.", "재수탁자와 재위탁하는 업무", headers, rows));
        }

        @Test
        @DisplayName("칸이 없는 호는 답하지 않아도 문단으로 채우고, 다른 질문의 답에 따라 문장을 고른다")
        void fills_itemWithoutFields_becomesParagraphs() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(Map.of("plan-solo",
                    PolicyAnswer.of(Map.of("choice", "solo")), "plan-agency",
                    PolicyAnswer.of(Map.of("choice", "agency")))));
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Fill> fills = questions.fills();

            // Then
            assertThat(fills).containsEntry("plan.1.blank",
                    Fill.paragraphs(List.of("대표자 한 사람이 개인정보 보호책임자와 개인정보취급자를 겸한다. 따로 보호 조직을 두지 않는다.",
                            "운영 업체(수탁자)가 맡는 일과 그 범위는 위탁 계약서에 따른다.")));
        }

        @Test
        @DisplayName("확인 필요인 답과 없어진 질문의 답은 초안에 쓰지 않는다: 답 없이도 문장이 있는 내부 관리계획의 호와, 처리방침에 답하지 않은 자리로 남는 아동용 안내의 국외 이전만 있다")
        void fills_confirmAndRetiredAnswers_areNotUsed() {
            // Given
            Settings settings = mock(Settings.class);
            Map<String, PolicyQuestions.Stored> answers = new LinkedHashMap<>();
            // 처리 근거에 없는 선택지를 고른 답은 확인 필요다
            answers.put("identity-basis",
                    new PolicyQuestions.Stored(legacy("removed-option", null, "사유", null), 1, 1));
            answers.put("ai-provider-terms",
                    new PolicyQuestions.Stored(legacy("used", null, "사유", null), 1, 1));
            when(settings.get(any())).thenReturn(answers);
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            Map<String, Fill> fills = questions.fills();

            // Then
            assertThat(fills).containsKeys("child.overseas.other", "child.overseas.other-ai")
                    .doesNotContainKey("privacy.processing.identity.basis");
            // 나머지는 묻지 않고 문장을 넣는 내부 관리계획의 호뿐이다
            assertThat(fills.keySet()).allMatch(key -> key.startsWith("plan.") || key.startsWith("child.overseas."));
        }
    }

    @Nested
    @DisplayName("pendingChanges 테스트")
    class PendingChangesTest {

        @Test
        @DisplayName("답을 저장한 적이 없으면 알릴 변경이 없다")
        void pendingChanges_noAnswers_isZero() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(Map.of());
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            int pending = questions.pendingChanges();

            // Then
            assertThat(pending).isZero();
        }

        @Test
        @DisplayName("확인 필요인 답을 센다")
        void pendingChanges_confirmAnswer_isCounted() {
            // Given
            Settings settings = mock(Settings.class);
            Map<String, PolicyQuestions.Stored> answers = new LinkedHashMap<>();
            answers.put("identity-basis",
                    new PolicyQuestions.Stored(legacy("removed-option", null, "사유", null), 1, 1));
            when(settings.get(any())).thenReturn(answers);
            PolicyQuestions questions = createQuestions(settings, "nonprofit");

            // When
            int pending = questions.pendingChanges();

            // Then
            assertThat(pending).isEqualTo(1);
        }

        @Test
        @DisplayName("내부 관리계획에만 쓰는 질문은 내부 관리계획의 수로만 세고, 처리방침도 쓰는 질문은 처리방침의 수로만 센다")
        void pendingPlanChanges_planOnlyAndSharedAnswers_areCountedOnce() {
            // Given
            Settings settings = mock(Settings.class);
            Map<String, PolicyQuestions.Stored> answers = new LinkedHashMap<>();
            // 지금 버전보다 뒤의 버전에서 저장한 답은 확인 필요다. 운영 위탁은 내부 관리계획만, 수탁자는 처리방침과 함께 묻는다
            answers.put("plan-agency", new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("choice", "none")), 99, 1));
            answers.put("trustees", new PolicyQuestions.Stored(PolicyAnswer.of(Map.of("choice", "none")), 99, 1));
            when(settings.get(any())).thenReturn(answers);
            PolicyQuestions questions = createQuestions(settings, "nonprofit");
            when(settings.get(any())).thenReturn(Map.of("trustees", answers.get("trustees")));
            int sharedOnly = questions.pendingPlanChanges();
            int sharedInOthers = questions.pendingChanges();
            when(settings.get(any())).thenReturn(answers);

            // When
            int plan = questions.pendingPlanChanges();
            int others = questions.pendingChanges();

            // Then
            assertThat(List.of(sharedOnly, sharedInOthers, plan - sharedOnly, others - sharedInOthers))
                    .containsExactly(0, 1, 1, 0);
        }

        @Test
        @DisplayName("이용약관에만 쓰는 질문은 이용약관의 수로만 세고, 이용약관이 없는 사이트에서는 세지 않는다")
        void pendingTermsChanges_termsAnswer_isCountedOnlyForTerms() {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(Map.of("terms-automated-signup", new PolicyQuestions.Stored(
                    PolicyAnswer.of(Map.of("choice", "disallow")), 99, PolicyQuestions.CATALOG)));
            ResourceBundleMessageSource messages = createMessages();
            PolicyQuestions withTerms = new PolicyQuestions(settings, new PolicyFacts(List.of(() -> List.of(
                    PolicyFact.of("module.member", "enabled"), PolicyFact.of("member.signup-mode", "open"),
                    PolicyFact.of("legal.organization-type", "nonprofit")))), new PolicyTemplates(messages),
                    createContacts(), messages, false, Clock.systemUTC(), () -> 1);
            PolicyQuestions withoutTerms = createQuestions(settings, "nonprofit");

            // When
            List<Integer> counts = List.of(withTerms.pendingTermsChanges(), withTerms.pendingChanges(),
                    withTerms.pendingPlanChanges(), withoutTerms.pendingTermsChanges());

            // Then
            assertThat(counts).containsExactly(1, 0, 0, 0);
        }
    }
}
