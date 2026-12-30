package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.policy.internal.InternalPlanQuestionsA;
import dev.isaacwell.kasl.policy.internal.InternalPlanQuestionsB;
import dev.isaacwell.kasl.policy.internal.PolicyAnswerWriter;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingInterval;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingMethod;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingStart;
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
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 내부 관리계획의 생성기: 다섯 질문의 답과 설정의 값 → 호마다의 문단. 어느 답이든 법정 항목(고시 제4조 ①)의 문장이 모두 나오고 작성할 자리가 남지 않는지, 답과 설정에 따라 달라지는 문장이 맞는지.
 */
class InternalPlanQuestionsTest {

    private static final ResourceBundleMessageSource MESSAGES = createMessages();

    private static final String TO_FILL = "[작성 필요";

    private static ResourceBundleMessageSource createMessages() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    /** 보호책임자를 적고 백업을 두는 비영리 사이트의 값. */
    private static Map<String, String> createFacts() {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put(PolicyContacts.DRAFT_OFFICER_NAME, "윤정호");
        facts.put(PolicyContacts.DRAFT_OFFICER_TITLE, "사무국장");
        facts.put(PolicyContacts.DRAFT_OFFICER_PHONE, "02-0000-0000");
        facts.put(RetentionChoices.FACT_BACKUP_DAYS, "60");
        facts.put(PolicyImports.FACT_CISO, "report");
        facts.put(PolicyImports.FACT_TRAINING_INTERVAL, "YEARLY");
        facts.put(PolicyImports.FACT_TRAINING_START, "BEFORE_ACCESS");
        facts.put(PolicyImports.FACT_TRAINING_METHODS, "ONLINE");
        return facts;
    }

    private static Map<String, PolicyAnswer> createAnswers(String solo, String agency) {
        return createAnswers(solo, agency, "representative", "server", "cloud");
    }

    private static Map<String, PolicyAnswer> createAnswers(String solo, String agency, String basis,
            @Nullable String backup, String server) {
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        answers.put("plan-solo", PolicyAnswer.of(Map.of("choice", solo)));
        answers.put("plan-agency", PolicyAnswer.of(Map.of("choice", agency)));
        answers.put("plan-2", PolicyAnswer.of(Map.of("basis", basis)));
        if (backup != null) {
            answers.put("plan-7", PolicyAnswer.of(Map.of("backup", backup)));
        }
        answers.put("plan-11", PolicyAnswer.of(Map.of("server", server)));
        return answers;
    }

    private static List<String> write(String id, Map<String, PolicyAnswer> answers, Map<String, String> facts) {
        PolicyAnswerWriter writer = Objects.requireNonNull(PolicyQuestions.definition(id)
                .writer());
        return writer.write(new PolicyAnswerWriter.Input(id, answers.getOrDefault(id, PolicyAnswer.of(Map.of())),
                answers, facts, MESSAGES));
    }

    /** 교육 일정에서 선택할 수 있는 값의 모든 조합(방법은 하나씩과 모두). */
    static Stream<Arguments> trainingSchedules() {
        List<String> methods = new ArrayList<>(Stream.of(PrivacyTrainingMethod.values())
                .map(Enum::name)
                .toList());
        methods.add(String.join(",", methods));
        return Stream.of(PrivacyTrainingInterval.values())
                .flatMap(interval -> Stream.of(PrivacyTrainingStart.values())
                        .flatMap(start -> methods.stream()
                                .map(method -> Arguments.of(interval.name(), start.name(), method))));
    }

    private static List<PolicyQuestions.Definition> planItems() {
        return Stream.concat(InternalPlanQuestionsA.LIST.stream(), InternalPlanQuestionsB.LIST.stream())
                .filter(definition -> definition.writer() != null)
                .toList();
    }

    @Nested
    @DisplayName("모든 호 테스트")
    class EveryItemTest {

        /** 다섯 질문의 모든 조합. 백업의 넷째는 백업을 두지 않는 사이트다. */
        static Stream<Arguments> combinations() {
            List<Arguments> cases = new ArrayList<>();
            for (String solo : List.of("solo", "team")) {
                for (String agency : List.of("agency", "none")) {
                    for (String basis : List.of("small-business", "representative", "executive", "department-head")) {
                        for (String backup : List.of("server", "storage", "plain", "not-kept")) {
                            for (String server : List.of("cloud", "own-room")) {
                                cases.add(Arguments.of(solo, agency, basis, backup, server));
                            }
                        }
                    }
                }
            }
            return cases.stream();
        }

        @ParameterizedTest
        @MethodSource("combinations")
        @DisplayName("다섯 질문에 답하면 어느 조합이든 모든 호에 문장이 있고 작성할 자리가 남지 않는다")
        void write_everyCombination_fillsEveryItem(String solo, String agency, String basis, String backup,
                String server) {
            // Given
            Map<String, String> facts = createFacts();
            boolean kept = !"not-kept".equals(backup);
            if (!kept) {
                facts.put(RetentionChoices.FACT_BACKUP_DAYS, "0");
            }
            Map<String, PolicyAnswer> answers = createAnswers(solo, agency, basis, kept ? backup : null, server);

            // When
            Map<String, List<String>> written = new LinkedHashMap<>();
            for (PolicyQuestions.Definition item : planItems()) {
                written.put(item.id(), write(item.id(), answers, facts));
            }

            // Then
            assertThat(written).hasSize(19)
                    .allSatisfy((id, paragraphs) -> assertThat(paragraphs).isNotEmpty()
                            .allSatisfy(paragraph -> assertThat(paragraph).isNotBlank()
                                    .doesNotContain(TO_FILL, "kasl.policy", "{0}", "KASL", "권장 인프라")));
            assertThat(written.toString()
                    .contains("운영 업체(수탁자)")).isEqualTo("agency".equals(agency));
        }

        @Test
        @DisplayName("혼자 운영하면 자기 자신에게 승인받거나 보고한다는 문장을 쓰지 않는다")
        void write_solo_hasNoReportToSelf() {
            // Given
            Map<String, PolicyAnswer> answers = createAnswers("solo", "none", "small-business", "server", "cloud");

            // When
            List<String> paragraphs = planItems().stream()
                    .flatMap(item -> write(item.id(), answers, createFacts()).stream())
                    .toList();

            // Then
            assertThat(paragraphs).noneMatch(paragraph -> paragraph.contains("보호책임자의 승인")
                    || paragraph.contains("보호책임자에게 보고"));
        }

        @Test
        @DisplayName("운영을 맡겼는지 답하지 않으면 그 업체의 문장이 들어갈 호마다 작성할 자리가 남는다")
        void write_agencyUnanswered_leavesPlaceholder() {
            // Given
            Map<String, PolicyAnswer> answers = createAnswers("team", "none");
            answers.remove("plan-agency");

            // When
            List<String> unfilled = planItems().stream()
                    .map(PolicyQuestions.Definition::id)
                    .filter(id -> write(id, answers, createFacts()).toString()
                            .contains(TO_FILL))
                    .toList();

            // Then
            assertThat(unfilled).containsExactly("plan-1", "plan-3", "plan-6", "plan-8", "plan-14", "plan-16");
        }
    }

    @Nested
    @DisplayName("1~9호 테스트")
    class FirstItemsTest {

        @Test
        @DisplayName("보호책임자의 성명과 직위는 처리방침 연락처의 값이고, 직위는 비어도 자리를 남기지 않는다")
        void plan1_officer_comesFromContacts() {
            // Given
            Map<String, String> withoutTitle = createFacts();
            withoutTitle.remove(PolicyContacts.DRAFT_OFFICER_TITLE);

            // When
            List<String> full = write("plan-1", createAnswers("team", "none"), createFacts());
            List<String> partial = write("plan-1", createAnswers("team", "none"), withoutTitle);

            // Then
            assertThat(full).first()
                    .isEqualTo("개인정보 보호책임자는 윤정호(사무국장)이며, 개인정보 처리 업무를 총괄한다.");
            assertThat(partial).first()
                    .isEqualTo("개인정보 보호책임자는 윤정호이며, 개인정보 처리 업무를 총괄한다.");
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.policy.InternalPlanQuestionsTest#trainingSchedules")
        @DisplayName("교육 일정에서 선택할 수 있는 모든 값에 문장이 있고, 교육 시기·방법·새 관리자의 첫 교육이 그 값으로 적힌다")
        void plan4_everySchedule_becomesSentences(String interval, String start, String methods) {
            // Given
            Map<String, String> facts = createFacts();
            facts.put(PolicyImports.FACT_TRAINING_INTERVAL, interval);
            facts.put(PolicyImports.FACT_TRAINING_START, start);
            facts.put(PolicyImports.FACT_TRAINING_METHODS, methods);

            // When
            List<String> paragraphs = write("plan-4-schedule", createAnswers("team", "none"), facts);

            // Then
            assertThat(paragraphs).hasSize(4)
                    .noneMatch(paragraph -> paragraph.contains("kasl.policy"));
            assertThat(paragraphs.get(0)).contains("YEARLY".equals(interval) ? "1년 안에" : "6개월 안에");
            assertThat(paragraphs.get(2)).contains(switch (start) {
                case "WITHIN_7_DAYS" -> "7일 안에";
                case "WITHIN_30_DAYS" -> "30일 안에";
                default -> "개인정보를 다루기 전에";
            });
        }

        @Test
        @DisplayName("교육 방법이 여럿이면 가운데 알맞은 방법으로 적고, 개인정보배움터의 강의를 선택하지 않았으면 교육 자료에도 적지 않는다")
        void plan4_methods_decideMaterials() {
            // Given
            Map<String, String> several = createFacts();
            several.put(PolicyImports.FACT_TRAINING_METHODS, "ONLINE,HANDOUT");
            Map<String, String> offline = createFacts();
            offline.put(PolicyImports.FACT_TRAINING_METHODS, "IN_PERSON");
            Map<String, PolicyAnswer> answers = createAnswers("team", "none");

            // When, Then
            assertThat(write("plan-4-schedule", answers, several)).contains(
                    "교육은 온라인 강의 수강, 교육 자료 회람 가운데 알맞은 방법으로 한다.");
            assertThat(write("plan-4-schedule", answers, offline)).contains("교육은 모여서 하는 교육으로 한다.");
            assertThat(write("plan-4-content", answers, several)).last()
                    .asString()
                    .contains("개인정보배움터", "자체로 마련한 자료");
            assertThat(write("plan-4-content", answers, offline)).last()
                    .asString()
                    .doesNotContain("개인정보배움터");
        }

        @Test
        @DisplayName("혼자 운영하면 새 관리자의 첫 교육을 적지 않는다")
        void plan4_solo_hasNoNewcomers() {
            // When
            List<String> paragraphs = write("plan-4-schedule",
                    createAnswers("solo", "none", "small-business", "server", "cloud"), createFacts());

            // Then
            assertThat(paragraphs).hasSize(3)
                    .noneMatch(paragraph -> paragraph.contains("새로 관리자 계정"));
        }

        @Test
        @DisplayName("비상 연락망의 보호책임자 연락처는 처리방침과 같이 전화번호나 이메일 가운데 하나면 된다")
        void plan14_withoutPhone_usesEmail() {
            // Given
            Map<String, String> facts = createFacts();
            facts.remove(PolicyContacts.DRAFT_OFFICER_PHONE);
            facts.put(PolicyContacts.DRAFT_OFFICER_EMAIL, "privacy@example.com");

            // When
            List<String> lines = write("plan-14", createAnswers("team", "none"), facts);

            // Then
            assertThat(lines).contains("연락망: 개인정보 보호책임자 윤정호(privacy@example.com).");
        }

        @Test
        @DisplayName("개인정보취급자는 역할의 이름을 늘어놓지 않고 관리자 화면의 역할과 권한을 가리킨다")
        void plan1_handlers_pointToRoleScreen() {
            // When
            List<String> paragraphs = write("plan-1", createAnswers("team", "none"), createFacts());

            // Then
            assertThat(paragraphs).anySatisfy(paragraph -> assertThat(paragraph)
                    .contains("\"개인정보 처리\" 표시가 있는 메뉴", "역할과 권한에 정한 대로"));
        }

        @ParameterizedTest
        @CsvSource({"representative, 제32조", "executive, 제32조", "department-head, 제32조"})
        @DisplayName("보호책임자를 지정했으면 지위와 근거 조문, 바꾸는 절차를 적고, 지정 신고의 기준은 해당하게 되면으로 적는다")
        void plan2_designated_writesBasisAndProcedure(String basis, String article) {
            // When
            List<String> paragraphs = write("plan-2", createAnswers("team", "none", basis, "server", "cloud"),
                    createFacts());

            // Then
            assertThat(paragraphs).hasSize(3);
            assertThat(paragraphs.getFirst()).startsWith("개인정보 보호책임자를 지정했다.")
                    .contains(article);
            assertThat(paragraphs.get(1)).contains("제32조제3항의 기준에 해당하게 되면", "6개월 안에");
        }

        @Test
        @DisplayName("소상공인이라 따로 지정하지 않았으면 대표자가 보호책임자라는 문장만 쓴다 (법 제31조 ②)")
        void plan2_smallBusiness_writesRepresentative() {
            // When
            List<String> paragraphs = write("plan-2", createAnswers("solo", "none", "small-business", "server",
                    "cloud"), createFacts());

            // Then
            assertThat(paragraphs).singleElement()
                    .asString()
                    .contains("대표자", "제31조");
        }

        @Test
        @DisplayName("접속 제한은 IP 접근 제어의 지금 설정을 적고, 값을 모르면 그 화면을 가리키기만 한다")
        void plan6_accessLimits_followSettings() {
            // Given
            Map<String, String> facts = createFacts();
            facts.put(PolicyImports.FACT_ADMIN_DOMESTIC_ONLY, "true");
            facts.put(PolicyImports.FACT_ADMIN_ALLOW_ONLY, "false");

            // When
            String known = write("plan-6", createAnswers("team", "none"), facts).getFirst();
            String unknown = write("plan-6", createAnswers("team", "none"), createFacts()).getFirst();

            // Then
            assertThat(known).contains("지금의 설정은 다음과 같다", "국내");
            assertThat(unknown).contains("IP 접근 제어")
                    .doesNotContain("지금의 설정은 다음과 같다");
        }

        @ParameterizedTest
        @CsvSource({"server, 60, 서버가 암호화해", "storage, 60, 보관하는 서비스의 암호화 기능", "plain, 60, 암호화하지 않고 둔다",
                "server, 0, 백업을 따로 두지 않"})
        @DisplayName("백업의 암호화는 답대로 적고, 백업 보관 날수가 0이면 앞서 답한 것이 있어도 백업을 두지 않는다고 적는다")
        void plan7_backup_followsAnswerAndSetting(String backup, String days, String expected) {
            // Given
            Map<String, String> facts = createFacts();
            facts.put(RetentionChoices.FACT_BACKUP_DAYS, days);

            // When
            List<String> paragraphs = write("plan-7", createAnswers("team", "none", "executive", backup, "cloud"),
                    facts);

            // Then
            assertThat(paragraphs).last()
                    .asString()
                    .contains(expected);
        }
    }

    @Nested
    @DisplayName("10~18호 테스트")
    class LastItemsTest {

        @Test
        @DisplayName("서버가 내부에 있으면 출입통제 절차를 적는다 (고시 제10조 ①)")
        void plan11_ownRoom_writesAccessControl() {
            // When
            List<String> paragraphs = write("plan-11", createAnswers("team", "none", "executive", "server",
                    "own-room"), createFacts());

            // Then
            assertThat(paragraphs).first()
                    .asString()
                    .contains("전산실", "잠금장치", "출입 기록");
        }

        @Test
        @DisplayName("백업 날수를 모르는 사이트는 13호에 백업 보관 기간의 자리를 남긴다")
        void plan13_unknownBackupDays_leavesPlaceholder() {
            // Given
            Map<String, String> facts = createFacts();
            facts.remove(RetentionChoices.FACT_BACKUP_DAYS);

            // When
            List<String> paragraphs = write("plan-13", createAnswers("team", "none"), facts);

            // Then
            assertThat(paragraphs).last()
                    .isEqualTo("[작성 필요: 백업의 보관 기간]");
        }

        @Test
        @DisplayName("침해사고 신고 대상이면 신고 기한과 담당, 이용자 통지를 적는다 (정보통신망법 제48조의3 ①·④)")
        void plan14_provider_writesReport() {
            // When
            String text = write("plan-14", createAnswers("team", "agency"), createFacts()).toString();

            // Then
            assertThat(text).contains("윤정호", "02-0000-0000", "24시간", "이용자에게", "제48조의3", "운영 업체 연락");
        }

        @Test
        @DisplayName("침해사고 신고 대상인지는 운영 주체의 법적 성격만 따른다: 대상이 아니면 그 사유를 적고 15호의 해당 없음에도 모은다")
        void plan14_notProvider_writesReason() {
            // Given
            Map<String, String> facts = createFacts();
            facts.put(PolicyImports.FACT_CISO, PolicyImports.NOT_PROVIDER);

            // When
            String incident = write("plan-14", createAnswers("team", "none"), facts).toString();
            String excluded = write("plan-15", createAnswers("team", "none"), facts).getLast();

            // Then
            assertThat(incident).doesNotContain("24시간", "운영 업체 연락");
            assertThat(excluded).contains("11호", "14호");
        }

        @Test
        @DisplayName("15호는 서버를 업체 시설에 둔 것, 신고 대상이 아닌 것, 수탁자가 없는 것만 모으고 하나도 없으면 없다고 적는다")
        void plan15_exclusions_collectsThreeRules() {
            // Given
            Map<String, PolicyAnswer> none = createAnswers("team", "none");
            none.put("trustees", PolicyAnswer.of(Map.of("choice", "none")));
            Map<String, PolicyAnswer> roomKept = createAnswers("team", "agency", "executive", "server", "own-room");

            // When
            String collected = write("plan-15", none, createFacts()).getLast();
            String nothing = write("plan-15", roomKept, createFacts()).getLast();

            // Then
            assertThat(collected).contains("11호", "16호")
                    .doesNotContain("14호", "12호", "13호");
            assertThat(nothing).doesNotContain("11호", "16호");
        }

        @Test
        @DisplayName("16호: 수탁자가 없고 운영도 맡기지 않았으면 해당 없음이고, 있으면 교육·점검·기록을 적는다 (법 제26조 ④)")
        void plan16_trustees_selectSentences() {
            // Given
            Map<String, PolicyAnswer> none = createAnswers("team", "none");
            none.put("trustees", PolicyAnswer.of(Map.of("choice", "none")));

            // When
            List<String> without = write("plan-16", none, createFacts());
            List<String> with = write("plan-16", createAnswers("team", "agency"), createFacts());

            // Then
            assertThat(without).singleElement()
                    .asString()
                    .contains("해당 없음");
            assertThat(with).hasSize(4);
        }
    }
}
