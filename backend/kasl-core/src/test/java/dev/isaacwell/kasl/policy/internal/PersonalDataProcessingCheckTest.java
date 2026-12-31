package dev.isaacwell.kasl.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.DataSubjectSearch;
import dev.isaacwell.kasl.privacy.SubjectCount;
import dev.isaacwell.kasl.privacy.SubjectExistence;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionSchedule;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.test.TestHoldSnapshots;
import java.time.Period;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.StaticMessageSource;

/** 사이트 기능이 개인정보를 저장하면서 처리 내용의 선언이나 문구를 빠뜨리면 시작할 때 이름으로 알린다. */
class PersonalDataProcessingCheckTest {

    private static final String PREFIX = "site.counsel.policy";

    private static StaticMessageSource createMessages(String... names) {
        StaticMessageSource messages = new StaticMessageSource();
        for (String name : names) {
            messages.addMessage(PREFIX + "." + name, KaslLocales.ADMIN_LOCALE, "글");
        }
        return messages;
    }

    private static StaticMessageSource createAdultMessages() {
        return createMessages("name", "purpose", "items", "retention");
    }

    private static PersonalDataProcessing createDeclaration() {
        return createDeclaration(ProcessingBasis.CONSENT, MemberNickname.NOT_SHOWN);
    }

    private static PersonalDataProcessing createDeclaration(ProcessingBasis basis, MemberNickname nickname) {
        return PersonalDataProcessing.of("counsel", basis, ProcessingSubjects.SITE_USERS, nickname, PREFIX);
    }

    private static RetentionTables createHeld(String table, String... more) {
        return RetentionTables.heldBy(RetentionHoldType.of("counsel", "site.counsel.name",
                HoldTargetReauth.NOT_REQUIRED, TestHoldSnapshots.noTargets(), TestHoldSnapshots.none()), table, more);
    }

    private static DataSubjectKind createKind(String type) {
        return DataSubjectKind.of(type, "site.counsel.name", mock(DataSubjectSearch.class), mock(
                SubjectExistence.class), mock(SubjectCount.class));
    }

    @Nested
    @DisplayName("findProblems 테스트")
    class FindProblemsTest {

        @Test
        @DisplayName("보류로 지키는 사이트 테이블과 정보주체의 종류를 모두 선언하고 문구가 있으면 문제가 없다")
        void findProblems_allDeclared_isEmpty() {
            // Given
            DataSubjectKind counsel = createKind("counsel");
            PersonalDataProcessing declaration = createDeclaration()
                    .withTables("site.counsel", "site.counsel_reply")
                    .withSubjects(counsel);

            // When
            List<String> problems = PersonalDataProcessingCheck.findProblems(List.of(declaration), List.of(createHeld(
                    "site.counsel", "site.counsel_reply")), List.of(counsel), createAdultMessages(), false);

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("보류 대상이 아닌 테이블, 모듈의 테이블, 코어와 모듈이 등록한 정보주체의 종류는 선언이 없어도 된다")
        void findProblems_notSiteData_isEmpty() {
            // When
            List<String> problems = PersonalDataProcessingCheck.findProblems(List.of(), List.of(createHeld(
                    "kasl.comment"), RetentionTables.notHeld("설정 값만 있다", "site.service_time")), List.of(
                            createKind(
                                    "member"),
                            createKind("form-submission"), createKind("comment")),
                    createAdultMessages(),
                    true);

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("선언하지 않은 테이블마다 그 이름과 등록할 빈, 읽을 문서를 알린다")
        void findProblems_undeclaredTable_namesTable() {
            // When
            List<String> problems = PersonalDataProcessingCheck.findProblems(List.of(createDeclaration().withTables(
                    "site.counsel")), List.of(createHeld("site.counsel", "site.counsel_reply")), List.of(),
                    createAdultMessages(), false);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("테이블 site.counsel_reply의 처리 내용이 선언되지 않았습니다", "PersonalDataProcessing.of(",
                            ".withTables(\"site.counsel_reply\")", "docs/recipes/README.md");
        }

        @Test
        @DisplayName("선언하지 않은 정보주체의 종류를 이름으로 알린다")
        void findProblems_undeclaredKind_namesKind() {
            // When
            List<String> problems = PersonalDataProcessingCheck.findProblems(List.of(), List.of(), List.of(createKind(
                    "counsel")), createAdultMessages(), false);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("정보주체의 종류 counsel의 처리 내용이 선언되지 않았습니다", ".withSubjects(");
        }

        @Test
        @DisplayName("이름이 같은 선언이 둘이면 알린다")
        void findProblems_duplicateKey_isReported() {
            // When
            List<String> problems = PersonalDataProcessingCheck.findProblems(List.of(createDeclaration(),
                    createDeclaration()), List.of(), List.of(), createAdultMessages(), false);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("이름이 counsel인 PersonalDataProcessing 빈이 둘 이상입니다");
        }

        @Test
        @DisplayName("없는 문구의 키를 한 번에 모두 알린다: 법령상 의무는 근거 법령, 닉네임이 보이는 기능은 볼 수 있는 사람과 함께 보이는 정보도 필요하다")
        void findProblems_missingTexts_listsEveryKey() {
            // When
            List<String> problems = PersonalDataProcessingCheck.findProblems(List.of(createDeclaration(
                    ProcessingBasis.LEGAL_OBLIGATION, MemberNickname.SHOWN_TO_OTHERS)), List.of(), List.of(),
                    createMessages("name", "items"), false);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("messages/site/<기능>.properties", PREFIX + ".purpose, " + PREFIX + ".retention, " + PREFIX
                            + ".law, " + PREFIX + ".nickname.audience, " + PREFIX + ".nickname.shown을(를)");
        }

        @Test
        @DisplayName("만 14세 미만의 가입을 받는 사이트는 어린이가 읽는 쉬운 말이 없으면 알린다")
        void findProblems_childrenWithoutPlainWords_listsKeys() {
            // When
            List<String> problems = PersonalDataProcessingCheck.findProblems(List.of(createDeclaration()), List.of(),
                    List.of(), createMessages("name", "purpose", "items", "retention", "child.items"), true);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("쉬운 말", PREFIX + ".child.purpose, " + PREFIX + ".child.retention을(를)");
        }
    }

    @Nested
    @DisplayName("acceptsChildren 테스트")
    class AcceptsChildrenTest {

        @ParameterizedTest
        @CsvSource({"guardian-consent, true", "GUARDIAN_CONSENT, true", "block, false", ", false"})
        @DisplayName("설정 값의 대소문자와 구분 기호를 가리지 않고 보호자 동의를 받는 가입인지 본다")
        void acceptsChildren_settingValue_ignoresFormat(String value, boolean expected) {
            // When
            boolean result = PersonalDataProcessingCheck.acceptsChildren(value);

            // Then
            assertThat(result).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("findRetentionProblems 테스트")
    class FindRetentionProblemsTest {

        private static RetentionSchedule createSchedule() {
            return RetentionSchedule.of("counsel-expiry", "site.counsel", "closed_at")
                    .keepFor(Period.ofYears(1), PREFIX + ".retention-reason")
                    .heldBy(RetentionHoldType.of("counsel", "site.counsel.name", HoldTargetReauth.NOT_REQUIRED,
                            TestHoldSnapshots.noTargets(), TestHoldSnapshots.none()));
        }

        private static StaticMessageSource createRetentionText(String text) {
            StaticMessageSource messages = new StaticMessageSource();
            messages.addMessage(PREFIX + ".retention", KaslLocales.ADMIN_LOCALE, text);
            return messages;
        }

        @Test
        @DisplayName("연결하고 기간의 자리를 적은 선언은 문제가 없다")
        void findRetentionProblems_linked_isEmpty() {
            // Given
            RetentionSchedule schedule = createSchedule();

            // When & Then
            assertThat(PersonalDataProcessingCheck.findRetentionProblems(List.of(createDeclaration().withRetention(
                    schedule)), List.of(schedule), createRetentionText("끝난 날부터 {0}"))).isEmpty();
        }

        @Test
        @DisplayName("기한 삭제 선언을 사용하지 않는 사이트의 문구는 확인하지 않는다")
        void findRetentionProblems_noSchedules_isEmpty() {
            // When & Then
            assertThat(PersonalDataProcessingCheck.findRetentionProblems(List.of(createDeclaration()), List.of(),
                    createRetentionText("끝난 날부터 {0}"))).isEmpty();
        }

        @Test
        @DisplayName("처리 선언에 연결하지 않은 기한 삭제와, 연결 없이 기간의 자리만 적은 문구를 알린다")
        void findRetentionProblems_notLinked_namesBoth() {
            // When
            List<String> problems = PersonalDataProcessingCheck.findRetentionProblems(List.of(createDeclaration()),
                    List.of(createSchedule()), createRetentionText("끝난 날부터 {0}"));

            // Then
            assertThat(problems).hasSize(2);
            assertThat(String.join("\n", problems)).contains("counsel-expiry이(가) 개인정보 처리 선언에 연결되지 않았습니다",
                    PREFIX + ".retention의 {0}에 넣을 기간이 없습니다");
        }

        @Test
        @DisplayName("연결했지만 기간을 직접 적은 문구와 빈으로 등록하지 않은 선언을 알린다")
        void findRetentionProblems_fixedTextOrUnregistered_namesBoth() {
            // Given
            PersonalDataProcessing declaration = createDeclaration().withRetention(createSchedule());

            // When
            List<String> problems = PersonalDataProcessingCheck.findRetentionProblems(List.of(declaration), List.of(),
                    createRetentionText("끝난 날부터 1년"));

            // Then
            assertThat(problems).hasSize(2);
            assertThat(String.join("\n", problems)).contains("빈으로 등록되지 않았습니다", PREFIX
                    + ".retention에 {0}이 없습니다");
        }
    }
}
