package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.isaacwell.kasl.newsite.SiteQuestion.Choice;
import dev.isaacwell.kasl.newsite.SiteQuestion.Input;
import dev.isaacwell.kasl.newsite.SiteQuestion.Paragraph;
import dev.isaacwell.kasl.newsite.SiteQuestion.ReasonExample;
import dev.isaacwell.kasl.newsite.SiteQuestion.Section;
import dev.isaacwell.kasl.newsite.SiteQuestion.SkipRule;

/** 질문의 구조와, 웹 생성기가 쓰는 길({@code asked}, {@code validate}, {@code check}, 메모리에서 만들기). */
class SiteQuestionTest {

    /** 명령줄에만 맞는 말. 질문의 글에 있으면 웹 화면에 그대로 보인다. */
    private static final List<String> COMMAND_LINE_WORDS = List.of("Enter", "대화형", "이 PC", "명령줄", "터미널", "답변 파일",
            "묻지 않는 실행", "쉼표", "다시 실행", "--yes", "--set", "--answers");

    static Stream<SiteQuestion> questions() {
        return SiteQuestions.all()
                .stream();
    }

    static Stream<SiteQuestion> prompts() {
        return SiteQuestions.prompts()
                .stream();
    }

    private static List<String> names(List<SiteQuestion> questions) {
        return questions.stream()
                .map(SiteQuestion::name)
                .toList();
    }

    /** 질문의 글 전부(이름, 기본 답, 선택지의 값은 뺀다). */
    private static List<String> texts(SiteQuestion question) {
        List<@Nullable String> texts = new ArrayList<>();
        texts.add(question.label());
        texts.add(question.title());
        texts.add(question.hint());
        for (Section section : question.sections()) {
            texts.add(section.heading());
            section.paragraphs()
                    .forEach(paragraph -> texts.add(paragraph.text()));
        }
        for (Choice choice : question.input()
                .choices()) {
            texts.add(choice.label());
            texts.add(choice.description());
        }
        if (question.input() instanceof Input.Text text) {
            texts.add(text.format());
        }
        SkipRule skip = question.skipRule();
        if (skip != null) {
            texts.add(skip.condition());
            texts.add(skip.notice());
        }
        Section notice = question.notice();
        if (notice != null) {
            texts.add(notice.heading());
            notice.paragraphs()
                    .forEach(paragraph -> texts.add(paragraph.text()));
        }
        question.reasonExamples()
                .forEach(example -> texts.addAll(List.of(example.basis(), example.reason())));
        question.titleRules()
                .forEach(rule -> texts.add(rule.title()));
        List<String> present = new ArrayList<>();
        for (String text : texts) {
            if (text != null) {
                present.add(text);
            }
        }
        return present;
    }

    /** 꼭 답할 것을 모두 답한 답. */
    private static Map<String, String> createAnswers() {
        Map<String, String> answers = new LinkedHashMap<>(SiteRequest.SAMPLE_CHOICES);
        answers.put("site_code", "church");
        answers.put("site_domain", "church.or.kr");
        answers.put("legal_organization_type", "nonprofit");
        answers.put("legal_processor_name", "재단법인 데모교회");
        return answers;
    }

    @Nested
    @DisplayName("all 테스트")
    class AllTest {

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#questions")
        @DisplayName("질문마다 제목과 설명이 있고, 번호가 붙은 질문에는 묻는 이유가 있다(이유 질문은 앞의 질문이 이유를 보인다)")
        void all_everyQuestion_hasTitleAndExplanation(SiteQuestion question) {
            // Given
            boolean reason = question.name()
                    .endsWith("_reason");

            // When, Then
            assertThat(question.title()).isNotBlank();
            if (question.label() != null && !reason) {
                assertThat(question.sections()).anyMatch(section -> section.kind() == Section.Kind.WHY);
            } else if (!reason) {
                assertThat(!question.sections()
                        .isEmpty()
                        || question.input()
                                .choices()
                                .stream()
                                .allMatch(choice -> choice.description() != null))
                        .as("설명")
                        .isTrue();
            } else {
                assertThat(question.hint()).as("이유가 적히는 곳")
                        .contains("기재됩니다");
            }
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#questions")
        @DisplayName("글에는 빈 문단, 줄 바꿈, 남은 표시(#, -)가 없다")
        void all_everyText_isClean(SiteQuestion question) {
            // When, Then
            assertThat(texts(question)).allSatisfy(text -> assertThat(text).isNotBlank()
                    .doesNotContain("\n")
                    .doesNotStartWith("- ")
                    .doesNotStartWith("#")
                    .isEqualTo(text.strip()));
            assertThat(question.sections()).allSatisfy(section -> assertThat(section.paragraphs()).isNotEmpty());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#questions")
        @DisplayName("질문의 글에 명령줄에만 맞는 말이 없다")
        void all_everyText_hasNoCommandLineWords(SiteQuestion question) {
            // When, Then
            assertThat(texts(question)).allSatisfy(text -> assertThat(text).doesNotContain(COMMAND_LINE_WORDS));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#questions")
        @DisplayName("웹에 주는 글에는 자리 표시, 질문의 번호, 선택지의 값이 남지 않는다")
        void all_everyText_pointsByName(SiteQuestion question) {
            // When, Then
            assertThat(texts(question)).allSatisfy(text -> assertThat(text).doesNotContain("{question:", "{choice:")
                    .doesNotContainPattern("(?<!성격\" )질문 [0-9]")
                    .doesNotContainPattern(
                            "\\b(yes|no|later|none|commercial|nonprofit|public|required|exempt|below|report"
                                    + "|designate|not-provider|members|anyone|prorated-refund|period-end-or-refund)\\b"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#prompts")
        @DisplayName("명령줄의 글에도 자리 표시가 남지 않는다")
        void prompts_everyText_hasNoReference(SiteQuestion question) {
            // When, Then
            assertThat(texts(question)).allSatisfy(text -> assertThat(text).doesNotContain("{question:", "{choice:"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#questions")
        @DisplayName("알릴 것이 없다는 구역은 두지 않는다")
        void all_everySection_hasContent(SiteQuestion question) {
            // When, Then
            assertThat(question.sections()).allSatisfy(section -> assertThat(section.paragraphs()
                    .getFirst()
                    .text()).doesNotStartWith("없습니다"));
        }

        @Test
        @DisplayName("기간의 단위는 숫자 뒤에 그대로 붙일 수 있는 년·개월·일이다")
        void all_amounts_useSuffixUnits() {
            // When
            Map<String, String> units = new TreeMap<>();
            questions().forEach(question -> {
                if (question.input() instanceof Input.Amount amount) {
                    units.put(question.name(), amount.unit());
                }
            });

            // Then
            assertThat(units).isEqualTo(Map.of("legal_records_retention_years", "년",
                    "legal_review_records_retention_years", "년", "legal_request_documents_retention_months", "개월",
                    "legal_access_log_keep_days", "일", "legal_backup_retention_days", "일"));
        }

        @Test
        @DisplayName("공공기관은 선택지에 없고, 지원하지 않는 까닭을 질문의 안내로 보인다. 안내는 이 질문에만 있다")
        void all_organizationType_explainsPublicInNotice() {
            // When
            SiteQuestion question = Objects.requireNonNull(SiteQuestions.find("legal_organization_type"));

            // Then
            assertThat(question.input()
                    .choices()).extracting(Choice::value)
                    .containsExactly("commercial", "nonprofit");
            Section notice = Objects.requireNonNull(question.notice());
            assertThat(notice.heading()).contains("지원하지 않습니다");
            assertThat(notice.paragraphs()
                    .toString()).contains("전자정부 표준프레임워크", "KRDS", "제27조 ①");
            assertThat(questions().filter(other -> other.notice() != null)).hasSize(1);
        }

        @Test
        @DisplayName("이유의 예시는 서류의 이유 질문에만 있고, 근거 조문을 담으며, 그대로 답으로 쓸 수 있다")
        void all_reasonExamples_areUsableAnswers() {
            // When
            Map<String, List<ReasonExample>> examples = new TreeMap<>();
            questions().filter(question -> !question.reasonExamples()
                    .isEmpty())
                    .forEach(question -> examples.put(question.name(), question.reasonExamples()));

            // Then
            assertThat(examples).containsOnlyKeys("legal_request_documents_retention_reason");
            assertThat(examples.get("legal_request_documents_retention_reason")).hasSize(7)
                    .allSatisfy(example -> {
                        assertThat(example.months()).isBetween(1, SiteQuestions.DOCUMENTS_MAX_MONTHS);
                        assertThat(example.reason()).contains(example.basis());
                        assertThat(SiteQuestions.validate("legal_request_documents_retention_reason",
                                example.reason())).isNull();
                    })
                    .extracting(ReasonExample::months)
                    .containsExactly(60, 60, 36, 12, 12, 4, 2);
        }

        @ParameterizedTest(name = "{0}년 → 제안 {1}")
        @CsvSource({"3, true", "1, false", "5, false"})
        @DisplayName("점검 기록의 이유는 3년을 골랐을 때만 제안한다")
        void defaultValue_reviewReason_onlyForThreeYears(String years, boolean suggested) {
            // Given
            SiteQuestion question = Objects.requireNonNull(SiteQuestions.find("legal_review_records_retention_reason"));

            // When
            String value = question.defaultValue(Map.of("legal_review_records_retention_years", years));

            // Then
            assertThat(value).isEqualTo(suggested ? SiteQuestions.SUGGESTED_REVIEW_RECORDS_REASON : null);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#questions")
        @DisplayName("선택지의 값은 모두 검증을 통과하고 겹치지 않으며, 읽는 이름이 있다")
        void all_everyChoice_isValidAndNamed(SiteQuestion question) {
            // Given
            List<Choice> choices = question.input()
                    .choices();
            Set<String> values = new HashSet<>();

            // When, Then
            assertThat(choices).allSatisfy(choice -> {
                assertThat(SiteQuestions.validate(question.name(), choice.value())).isNull();
                assertThat(choice.label()).isNotBlank();
                assertThat(values.add(choice.value())).isTrue();
            });
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#questions")
        @DisplayName("답의 형식에 적은 범위와 길이는 값의 검증과 같다")
        void all_everyInput_matchesValidation(SiteQuestion question) {
            // Given
            String name = question.name();
            Input input = question.input();

            // When, Then
            assertThat(SiteQuestions.validate(name, "a".repeat(input.maxLength() + 1))).isNotNull();
            if (input instanceof Input.Amount number) {
                assertThat(SiteQuestions.validate(name, String.valueOf(number.min()))).isNull();
                assertThat(SiteQuestions.validate(name, String.valueOf(number.max()))).isNull();
                assertThat(SiteQuestions.validate(name, String.valueOf(number.min() - 1))).isNotNull();
                assertThat(SiteQuestions.validate(name, String.valueOf(number.max() + 1))).isNotNull();
                assertThat(question.hint()).contains(number.min() + "~" + number.max());
            }
        }

        @Test
        @DisplayName("선택지는 값의 목록과 같은 값을 빠짐없이 담는다")
        void all_choices_coverValueLists() {
            // Given
            Map<String, List<String>> expected = new TreeMap<>(Map.of("infra", SiteQuestions.INFRA_VALUES, "ci",
                    SiteCi.names(), "site_locales", SiteQuestions.LOCALES_VALUES, "theme_dark",
                    SiteQuestions.THEME_DARK_VALUES, "legal_organization_type", SiteQuestions.ORGANIZATION_TYPES,
                    "legal_damage_guarantee", SiteQuestions.DAMAGE_GUARANTEE_VALUES, "legal_ciso",
                    SiteQuestions.CISO_VALUES, "legal_sales_buyers", SiteQuestions.SALES_BUYERS_VALUES,
                    "legal_sales_recurring", SiteQuestions.SALES_RECURRING_VALUES));
            for (String name : List.of("legal_sensitive_membership", "legal_telecom_business",
                    "legal_preventive_measure_operator")) {
                expected.put(name, SiteQuestions.YES_NO);
            }
            expected.put("legal_child_protection", Stream.concat(Stream.of("none"),
                    SiteQuestions.CHILD_PROTECTION_FACILITIES.stream())
                    .toList());
            expected.put("legal_sales_kinds", Stream.concat(Stream.of("none"), SiteQuestions.SALES_KIND_VALUES
                    .stream())
                    .toList());

            // When
            Map<String, List<String>> actual = new TreeMap<>();
            questions().filter(question -> question.input() instanceof Input.Choose)
                    .forEach(question -> actual.put(question.name(), question.input()
                            .choices()
                            .stream()
                            .map(Choice::value)
                            .toList()));

            // Then
            assertThat(actual).isEqualTo(expected);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionTest#questions")
        @DisplayName("답하지 않아도 되는 질문에는 기본 답이 있거나 무작위로 만든다. 기본 답은 검증을 통과한다")
        void all_everyDefault_isUsable(SiteQuestion question) {
            // Given
            Map<String, String> answers = Map.of("site_code", "church", "site_domain", "church.or.kr");

            // When
            String value = question.defaultValue(answers);

            // Then
            if (!question.required()) {
                assertThat(question.secret()).isEqualTo(value == null);
            }
            if (value != null) {
                assertThat(SiteQuestions.validate(question.name(), value)).isNull();
            }
        }

        @Test
        @DisplayName("여럿을 고르는 질문은 둘이고, 해당 없음만 홀로 고른다")
        void all_multipleChoice_noneIsExclusive() {
            // When
            Map<String, List<String>> exclusive = new TreeMap<>();
            questions().forEach(question -> {
                if (question.input() instanceof Input.Choose choose && choose.multiple()) {
                    exclusive.put(question.name(), choose.choices()
                            .stream()
                            .filter(Choice::exclusive)
                            .map(Choice::value)
                            .toList());
                }
            });

            // Then
            assertThat(exclusive).isEqualTo(Map.of("legal_child_protection", List.of("none"), "legal_sales_kinds",
                    List.of("none")));
        }

        @Test
        @DisplayName("건너뛰는 규칙과 제목의 규칙은 앞에 있는 질문의 답만 본다")
        void all_rules_referToEarlierQuestions() {
            // Given
            List<String> order = names(SiteQuestions.all());

            // When, Then
            assertThat(SiteQuestions.all()).allSatisfy(question -> {
                int index = order.indexOf(question.name());
                SkipRule skip = question.skipRule();
                if (skip != null) {
                    assertThat(order.indexOf(skip.question())).isBetween(0, index - 1);
                    assertThat(SiteQuestions.validate(skip.question(), skip.answer())).isNull();
                }
                assertThat(question.titleRules()).allSatisfy(rule -> {
                    assertThat(order.indexOf(rule.question())).isBetween(0, index - 1);
                    assertThat(SiteQuestions.validate(rule.question(), rule.answer())).isNull();
                });
            });
        }
    }

    @Nested
    @DisplayName("Section.parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("#으로 절을, -로 문단을 나누고 이어진 줄은 빈칸 하나로 잇는다")
        void parse_headingsAndItems_splits() {
            // When
            List<Section> sections = Section.parse("""
                    # 왜 묻나요?
                    첫 줄이
                    이어집니다.
                      - ① 항목이
                        이어집니다.
                    - 새 문단입니다.
                    #
                    제목이 없습니다.
                    # 개발에 미치는 것
                    없습니다.
                    """);

            // Then
            assertThat(sections).containsExactly(
                    new Section(Section.Kind.WHY, "왜 묻나요?", List.of(new Paragraph(0, "첫 줄이 이어집니다."),
                            new Paragraph(1, "① 항목이 이어집니다."), new Paragraph(0, "새 문단입니다."))),
                    new Section(Section.Kind.GUIDE, null, List.of(new Paragraph(0, "제목이 없습니다."))),
                    new Section(Section.Kind.EFFECT, "개발에 미치는 것", List.of(new Paragraph(0, "없습니다."))));
        }
    }

    @Nested
    @DisplayName("asked 테스트")
    class AskedTest {

        @ParameterizedTest(name = "{0}={1} → {2}")
        @CsvSource({"legal_telecom_business, no, legal_preventive_measure_operator, no",
                "legal_telecom_business, yes, legal_access_log_keep_days, 93",
                "legal_sales_kinds, none, legal_sales_buyers,", "legal_sales_kinds, none, legal_sales_recurring,",
                "legal_sales_kinds, none, legal_sales_hosting_provider,",
                "legal_request_documents_retention_months, later, legal_request_documents_retention_reason,",
                "infra, recommended, legal_backup_retention_days, 60"})
        @DisplayName("규칙에 맞는 답이면 묻지 않고, 전체 검증이 정해진 값을 채우거나 비워 둔다")
        void asked_ruleMatches_skipsAndFixesValue(String question, String answer, String skipped,
                @Nullable String value) {
            // Given
            Map<String, String> answers = createAnswers();
            answers.put("legal_preventive_measure_operator", "yes");
            answers.put(question, answer);
            answers.remove(skipped);

            // When
            List<String> asked = names(SiteQuestions.asked(answers));
            SiteQuestions.Checked checked = SiteQuestions.check(answers);

            // Then
            assertThat(asked).doesNotContain(skipped);
            assertThat(checked.errors()).doesNotContainKey(skipped);
            assertThat(checked.answers()
                    .get(skipped)).isEqualTo(value);
        }

        @ParameterizedTest(name = "{0}={1} → {2}")
        @CsvSource({"legal_telecom_business, yes, legal_preventive_measure_operator",
                "legal_telecom_business, no, legal_access_log_keep_days",
                "legal_sales_kinds, goods, legal_sales_buyers", "legal_sales_kinds, goods, legal_sales_recurring",
                "legal_sales_kinds, 'goods,service', legal_sales_hosting_provider",
                "legal_request_documents_retention_months, 12, legal_request_documents_retention_reason",
                "infra, none, legal_backup_retention_days"})
        @DisplayName("규칙에 맞지 않는 답이면 묻는다")
        void asked_ruleDoesNotMatch_asks(String question, String answer, String expected) {
            // When
            List<String> asked = names(SiteQuestions.asked(Map.of(question, answer)));

            // Then
            assertThat(asked).contains(expected);
        }

        @Test
        @DisplayName("보는 질문에 아직 답하지 않았으면 그 질문의 기본 답으로 정한다: 권장 인프라와 판매하지 않음")
        void asked_noAnswers_usesDefaults() {
            // When
            List<String> asked = names(SiteQuestions.asked(Map.of()));

            // Then
            assertThat(asked).doesNotContain("legal_backup_retention_days", "legal_sales_buyers",
                    "legal_sales_recurring", "legal_sales_hosting_provider")
                    .contains("legal_preventive_measure_operator", "legal_access_log_keep_days");
        }

        @Test
        @DisplayName("처리자 이름의 제목은 운영 주체의 종류에 맞춘다")
        void asked_organizationType_titlesProcessorName() {
            // When
            List<SiteQuestion> asked = SiteQuestions.asked(Map.of("legal_organization_type", "commercial"));

            // Then
            assertThat(asked).filteredOn(question -> question.name()
                    .equals("legal_processor_name"))
                    .singleElement()
                    .extracting(SiteQuestion::title)
                    .isEqualTo("상호");
        }
    }

    @Nested
    @DisplayName("validate 테스트")
    class ValidateTest {

        @ParameterizedTest(name = "{0}={1}, {2}={3}")
        @CsvSource({"legal_access_log_keep_days, 30, legal_telecom_business, yes, 93일로 고정",
                "legal_preventive_measure_operator, yes, legal_telecom_business, no, 묻지 않고 \"아니요\"입니다",
                "legal_ciso, not-provider, legal_telecom_business, yes, 두 질문의 답변을 다시 확인하세요",
                "legal_sales_buyers, members, legal_sales_kinds, none, 받지 않습니다",
                "legal_request_documents_retention_months, 13, legal_records_retention_years, 1, 길 수 없습니다",
                "legal_request_documents_retention_reason, 이유, legal_request_documents_retention_months, later, 받지 않습니다",
                "legal_backup_retention_days, 30, infra, recommended, '\"권장 인프라를 사용하나요?\" 질문에서 \"사용함\"라고 답하면 60이어야'",
                "legal_organization_type, public, site_code, church, 지원 대상이 아니어서",
                "site_domain, 192.0.2.1, site_code, church, IP 주소 모양", "site_code, no, infra, none, 설정 파일에서"})
        @DisplayName("답 하나를 앞의 답과 함께 검증한다. 오류는 다른 질문을 제목으로 가리키고 명령줄에만 맞는 말이 없다")
        void validate_conflictsWithAnswers_returnsError(String name, String value, String other, String answer,
                String expected) {
            // When
            String error = SiteQuestions.validate(name, value, Map.of(other, answer));

            // Then
            assertThat(error).contains(expected)
                    .doesNotContain(name, other + "에서", "{")
                    .doesNotContain(COMMAND_LINE_WORDS);
        }

        @Test
        @DisplayName("앞의 답과 맞으면 받는다")
        void validate_consistent_returnsNull() {
            // When, Then
            assertThat(SiteQuestions.validate("legal_request_documents_retention_months", "12",
                    Map.of("legal_records_retention_years", "1"))).isNull();
            assertThat(SiteQuestions.validate("legal_sales_buyers", "members", Map.of("legal_sales_kinds", "goods")))
                    .isNull();
            assertThat(SiteQuestions.validate("legal_backup_retention_days", "30", Map.of("infra", "none"))).isNull();
        }
    }

    @Nested
    @DisplayName("notices 테스트")
    class NoticesTest {

        @Test
        @DisplayName("도메인에는 만든 패키지를, 하한보다 짧은 기간에는 적용되는 기간을 알리고 명령줄에만 맞는 말은 넣지 않는다")
        void notices_domainAndShortRetention_explains() {
            // When
            List<String> domain = SiteQuestions.notices("site_domain", "example.or.kr", Map.of("site_code", "church"));
            List<String> review = SiteQuestions.notices("legal_review_records_retention_years", "1", Map.of());

            // Then
            assertThat(domain).hasSize(2)
                    .first()
                    .asString()
                    .contains("kr.or.example.church");
            assertThat(review).singleElement()
                    .asString()
                    .contains("정기 권한 점검 기록은 법에 따라 3년");
            assertThat(domain).allSatisfy(notice -> assertThat(notice).doesNotContain(COMMAND_LINE_WORDS));
        }
    }

    @Nested
    @DisplayName("QuestionReferences.replace 테스트")
    class ReplaceTest {

        @ParameterizedTest(name = "{0}")
        @CsvSource(delimiter = '|', textBlock = """
                PROMPT  | 질문 4에서 yes, 자기 선택지 no, 질문 [백업], infra
                SETTING | legal_telecom_business에서 yes, 자기 선택지 no, legal_backup_retention_days, infra
                SCREEN  | "부가통신사업자인가요?" 질문에서 "예", 자기 선택지 "아니요", "삭제한 개인정보가 백업에 최대 며칠 남나요?" 질문, "권장 인프라를 사용하나요?" 질문
                """)
        @DisplayName("보이는 곳마다 질문과 선택지를 그곳에서 보이는 이름으로 바꾼다")
        void replace_references_byPlace(QuestionReferences references, String expected) {
            // When
            String text = references.replace("{question:legal_telecom_business}에서 {choice:legal_telecom_business:yes}, "
                    + "자기 선택지 {choice:no}, {question:legal_backup_retention_days}, {question:infra}",
                    "legal_sensitive_membership", SiteQuestions.all());

            // Then
            assertThat(text).isEqualTo(expected);
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"{question:legal_telecom}", "{choice:maybe}", "{choice:infra:yes}",
                "{choice:nope:yes}"})
        @DisplayName("없는 질문이나 선택지를 가리키면 실패한다")
        void replace_unknownTarget_throws(String text) {
            // When, Then
            assertThatThrownBy(() -> QuestionReferences.SCREEN.replace(text, "legal_telecom_business",
                    SiteQuestions.all())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("자리 표시가 없는");
        }
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("명령줄의 묻지 않는 실행과 같은 답을 낸다")
        void check_validAnswers_sameAsResolve() {
            // Given
            Map<String, String> selling = createAnswers();
            selling.putAll(Map.of("infra", "none", "legal_backup_retention_days", "0", "legal_sales_kinds", "goods",
                    "legal_sales_buyers", "anyone", "legal_sales_recurring", "none", "legal_sales_hosting_provider",
                    "호스팅 업체", "legal_telecom_business", "yes", "legal_preventive_measure_operator", "yes"));

            // When, Then
            for (Map<String, String> given : List.of(createAnswers(), selling)) {
                SiteQuestions.Checked checked = SiteQuestions.check(given);
                assertThat(checked.errors()).isEmpty();
                assertThat(checked.answers()).isEqualTo(SiteQuestions.resolve(given, null));
            }
        }

        @Test
        @DisplayName("부가통신사업자가 제공자가 아니라고 답하면 그 질문의 오류로 알리고 요청도 만들 수 없다")
        void check_telecomYesWithNotProvider_rejected() {
            // Given
            Map<String, String> given = createAnswers();
            given.putAll(Map.of("legal_telecom_business", "yes", "legal_preventive_measure_operator", "no",
                    "legal_ciso", "not-provider"));
            Map<String, String> answers = new LinkedHashMap<>(SiteQuestions.check(createAnswers())
                    .answers());
            answers.putAll(given);
            answers.put("legal_access_log_keep_days", "93");

            // When
            SiteQuestions.Checked checked = SiteQuestions.check(given);

            // Then
            assertThat(checked.errors()).containsOnlyKeys("legal_ciso");
            assertThatThrownBy(() -> SiteRequest.of(answers, "1.2.3", null)).isInstanceOf(NewSiteException.class)
                    .hasMessageContaining("legal_ciso: legal_telecom_business에서 yes");
        }

        @Test
        @DisplayName("영리 사업자가 제공자가 아니라고 답하면 오류 없이 안내로 알리고, 만든 뒤의 안내에도 알린다")
        void check_commercialNotProvider_notices() {
            // Given
            Map<String, String> given = createAnswers();
            given.putAll(Map.of("legal_organization_type", "commercial", "legal_ciso", "not-provider"));

            // When
            SiteQuestions.Checked checked = SiteQuestions.check(given);

            // Then
            assertThat(checked.errors()).isEmpty();
            assertThat(checked.notices()
                    .get("legal_ciso")).singleElement()
                    .asString()
                    .contains("\"영리 사업자\"", "\"해당 없음(정보통신서비스 제공자가 아님)\"", "두 답변을 다시 확인하세요");
            assertThat(String.join("", LegalQuestionTexts.nextSteps(SiteRequest.of(checked.answers(), "1.2.3", null))))
                    .contains("알림: 질문 1에서 commercial");
        }

        @Test
        @DisplayName("답이 없으면 명령줄이 알리는 빠진 값과 같은 질문을 모두 알린다")
        void check_empty_reportsEveryRequiredQuestion() {
            // When
            SiteQuestions.Checked checked = SiteQuestions.check(Map.of("site_code", ""));

            // Then
            assertThat(checked.errors()).hasSize(17)
                    .allSatisfy((name, error) -> assertThat(error).isEqualTo("값이 필요합니다"));
            assertThatThrownBy(() -> SiteQuestions.resolve(Map.of(), null)).hasMessageContainingAll(checked.errors()
                    .keySet()
                    .toArray(String[]::new));
        }

        @Test
        @DisplayName("틀린 답이 여럿이면 질문마다 오류를 모은다. 모르는 이름과 npm 폴더는 받지 않는다")
        void check_severalErrors_collectsAll() {
            // Given
            Map<String, String> given = createAnswers();
            given.put("site_code", "Bad");
            given.put("legal_organization_type", "public");
            given.put("legal_access_log_keep_days", "0");
            given.put("kasl_npm_dir", "/npm");
            given.put("nope", "1");

            // When
            SiteQuestions.Checked checked = SiteQuestions.check(given);

            // Then
            assertThat(checked.errors()).containsOnlyKeys("kasl_npm_dir", "nope", "site_code",
                    "legal_organization_type", "legal_access_log_keep_days");
        }

        @Test
        @DisplayName("결과와 요청을 글자로 바꿔도 관리자 주소와 첫 관리자 아이디가 나오지 않는다")
        void check_secrets_notInToString() {
            // Given
            Map<String, String> given = createAnswers();
            given.put("admin_path", "/mgr-secret");
            given.put("admin_username", "owner-secret");

            // When
            SiteQuestions.Checked checked = SiteQuestions.check(given);
            SiteRequest request = SiteRequest.of(checked.answers(), "1.2.3", null);

            // Then
            assertThat(checked.toString()).doesNotContain("secret");
            assertThat(request.toString()).doesNotContain("secret")
                    .contains("church");
        }

        @Test
        @DisplayName("지원하지 않는 운영 주체의 답으로는 요청을 만들 수 없다")
        void check_publicOrganization_requestRejected() {
            // Given
            Map<String, String> answers = new LinkedHashMap<>(SiteQuestions.check(createAnswers())
                    .answers());
            answers.put("legal_organization_type", "public");

            // When, Then
            assertThatThrownBy(() -> SiteRequest.of(answers, "1.2.3", null)).isInstanceOf(NewSiteException.class)
                    .hasMessageContaining("지원 대상이 아니어서");
        }

        @Test
        @DisplayName("서버에서 만든 두 값을 답에 넣으면 메모리에서 만든 파일이 명령줄로 만들어 채운 폴더와 같다")
        void check_generatedSecrets_filesMatchCommandLine(@TempDir Path dir) throws Exception {
            // Given
            SiteQuestions.Checked checked = SiteQuestions.check(createAnswers());
            String adminPath = SiteInit.randomAdminPath();
            String adminUsername = SiteInit.randomAdminUsername();
            Map<String, String> answers = new LinkedHashMap<>(checked.answers());
            answers.put("admin_path", adminPath);
            answers.put("admin_username", adminUsername);
            SiteWriter.write(dir, SiteGenerator.generate(SiteRequest.of(checked.answers(), "1.2.3", null)));
            SiteInit.apply(dir, adminPath, adminUsername);

            // When
            List<SiteFile> files = SiteGenerator.generate(SiteRequest.of(answers, "1.2.3", null));

            // Then
            assertThat(files).allSatisfy(file -> {
                assertThat(file.text()).doesNotContain("KASL-INIT-admin");
                assertThat(file.content()).isEqualTo(Files.readAllBytes(dir.resolve(file.path())));
            });
            assertThat(files).anyMatch(file -> file.text()
                    .contains("path: " + adminPath + "\n")
                    && file.text()
                            .contains("\"" + adminUsername + "\""));
        }
    }
}
