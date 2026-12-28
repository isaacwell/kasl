package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.compliance.internal.InternalPlanItem;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import dev.isaacwell.kasl.policy.internal.PolicyOverseas;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionParts;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import dev.isaacwell.kasl.i18n.internal.KaslMessageSource;

/**
 * 초안 작성 도우미의 골든 테스트: 모든 칸을 채운 답 몇 벌로 만든 문서 전체를 파일로 고정한다. 칸 정의·생성기·문장 틀을 고치면 바뀐 문서 전체가 실패 메시지와 파일로 드러나, 사람이 법적 내용을 함께 읽고
 * 받아들이게 한다.
 *
 * <p>
 * 함께 보는 것: 작성할 자리({@code [작성 필요})가 하나도 남지 않고, 처음 초안의 제목이 그 차례로 모두 남는다(처리방침의 기재 사항은 {@code PolicyDraftCoverageTest}가 처음
 * 초안에서 본다). 내부 관리계획은 고시 제4조 ①의 18개 호 제목이 그 차례로 있다.
 *
 * <p>
 * 문서가 뜻대로 바뀌었으면 {@code build/policy-golden/<이름>.html}을 {@code src/test/resources/dev/isaacwell/kasl/policy/golden/}에
 * 옮긴다.
 */
class PolicyDraftGoldenTest {

    static final String PROCESSOR = "데모재단";

    private static final Pattern H2 = Pattern.compile("<h2[^>]*>(.*?)</h2>");

    /** 항목의 첫머리(제목 앞). */
    private static final Pattern SECTION = Pattern.compile("(?=<h2)");

    /** 원문자 번호로 시작하는 문단. */
    private static final Pattern NUMBERED = Pattern.compile("<p[^>]*>([①-⑳])");

    static KaslMessageSource createMessages() {
        KaslMessageSource messages = new KaslMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    /** 회원 모듈을 켠 민간 비영리 사이트의 사실. 백업 날수, 보관 기간을 고른 이유, 열람 요구에 답변할 때 넣는 안내 문구도 설정에 있다. */
    static Map<String, String> createFacts() {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("legal.organization-type", "nonprofit");
        facts.put("retention.visitor-access-log", "P3M");
        facts.put("legal.sensitive-membership", "false");
        facts.put("legal.telecom-business", "no");
        facts.put("analytics.cloudflare-web-analytics", "false");
        facts.put("module.member", "enabled");
        facts.put("member.signup-mode", "open");
        facts.put("member.under-14", "block");
        facts.put("member.keep-login", "PT720H");
        facts.put("member.dormant-purge", "P1Y");
        facts.put("member.login-ip-retention", "PT4320H");
        facts.put("member.upload", "on");
        facts.put("retention.backup-days", "30");
        facts.put(PolicyImports.FACT_CISO, "not-provider");
        facts.put(PolicyImports.FACT_WORK_HOURS,
                "mon=09:00-18:00,tue=09:00-18:00,wed=09:00-18:00,thu=09:00-18:00,fri=09:00-18:00;holidays-off");
        facts.put(PolicyImports.FACT_TRAINING_INTERVAL, "YEARLY");
        facts.put(PolicyImports.FACT_TRAINING_START, "BEFORE_ACCESS");
        facts.put(PolicyImports.FACT_TRAINING_METHODS, "ONLINE");
        facts.put("retention.privacy-records-reason", "요구에 답한 뒤 다툼이 생기면 처리 경위를 확인하기 위해");
        facts.put("retention.review-records-reason", "다음 점검과 감독기관의 확인에 쓰기 위해");
        facts.put("retention.access-response-notice", "INCLUDE");
        return facts;
    }

    /** 보호책임자와 열람 청구 접수 부서를 적은 사이트 설정의 값({@link PolicyContacts#draftValues()}). */
    static Map<String, String> createContactValues() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(PolicyContacts.DRAFT_OFFICER_NAME, "윤정호");
        values.put(PolicyContacts.DRAFT_OFFICER_TITLE, "사무국장");
        values.put(PolicyContacts.DRAFT_OFFICER_PHONE, "02-0000-0000");
        values.put(PolicyContacts.DRAFT_OFFICER_EMAIL, "privacy@example.org");
        values.put(PolicyContacts.DRAFT_OFFICER_DEPARTMENT, "사무국");
        values.put(PolicyContacts.DRAFT_ACCESS_DEPARTMENT, "사무국");
        values.put(PolicyContacts.DRAFT_ACCESS_CONTACT, "02-0000-0001");
        return values;
    }

    static PolicyFacts createPolicyFacts(Map<String, String> facts) {
        return new PolicyFacts(List.of(() -> facts.entrySet()
                .stream()
                .map(entry -> PolicyFact.of(entry.getKey(), entry.getValue()))
                .toList()));
    }

    private static PolicyAnswer answer(Object... pairs) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            fields.put((String) pairs[i], pairs[i + 1]);
        }
        return PolicyAnswer.of(fields);
    }

    /** 처리방침의 답(모든 칸을 채움). 수탁자는 운영을 맡겼으면 운영 업체도 있다. */
    private static Map<String, PolicyAnswer> privacyAnswers(boolean agency) {
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        answers.put("other-processing", answer("choice", "none"));
        List<Map<String, String>> trustees = new ArrayList<>();
        trustees.add(Map.of("name", "가나메일", "task", "이메일 발송"));
        if (agency) {
            trustees.add(Map.of("name", "다라웹", "task", "홈페이지 운영과 서버 관리"));
        }
        answers.put("trustees", answer("choice", "rows", "rows", trustees));
        answers.put("subcontract", answer("choice", "none"));
        if (agency) {
            answers.putAll(overseasRows());
        } else {
            answers.putAll(overseasNone());
        }
        return answers;
    }

    /** 국외 이전이 없다는 답. */
    private static Map<String, PolicyAnswer> overseasNone() {
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        for (String id : PolicyOverseas.QUESTIONS) {
            answers.put(id, PolicyTestSupport.noOverseas(id));
        }
        return answers;
    }

    /** 다섯 질문의 여섯 선택에 모두 "예"로 답하고, 그 밖의 국외 이전은 근거와 범위가 다른 두 행을 적은 답. 거부 방법 하나는 직접 고친다. */
    private static Map<String, PolicyAnswer> overseasRows() {
        Map<String, String> storage = Map.of("recipient", "Example Storage, Inc.", "contact",
                "privacy@storage.example.com", "country", "us", "retention", "백업마다 60일");
        Map<String, String> relay = Map.of("recipient", "Example Edge, Inc.", "contact", "privacy@edge.example.com",
                "country", "other", "country-text", "미국과 유럽", "retention", "계약이 끝날 때까지", "refusal",
                "이 사이트에 접속하면 이전됩니다. 전화로 문의할 수 있습니다.");
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        answers.put("overseas-backup", answer("choice", "rows", "rows", List.of(storage), "records", "rows",
                "record-rows", List.of(Map.of("recipient", "Example Storage, Inc.", "contact",
                        "privacy@storage.example.com", "country", "eu", "retention", "2년"))));
        answers.put("overseas-hosting", answer("choice", "rows", "rows", List.of(Map.of("recipient",
                "Example Cloud", "contact", "privacy@cloud.example.com", "country", "jp", "retention",
                "계약이 끝날 때까지"))));
        answers.put("overseas-relay", answer("choice", "rows", "rows", List.of(relay)));
        answers.put("overseas-mail", answer("choice", "rows", "rows", List.of(Map.of("recipient", "Example Mail",
                "contact", "privacy@mail.example.com", "country", "us", "retention", "발송 후 30일"))));
        answers.put("overseas-other", answer("choice", "rows", "rows", List.of(Map.of("recipient", "Example Chat",
                "contact", "privacy@chat.example.com", "scope", "members", "purpose", "회원 상담", "country", "sg",
                "retention", "상담 후 1년", "basis", "consent"),
                Map.of("recipient", "Example Survey", "contact", "privacy@survey.example.com", "scope", "other",
                        "items", "설문에 답한 사람의 이메일", "purpose", "설문 발송", "country", "us", "retention", "설문 후 3개월",
                        "basis", "contract"))));
        return answers;
    }

    /** 내부 관리계획의 답(보이는 칸을 모두 채움). */
    private static Map<String, PolicyAnswer> planAnswers(boolean agency, boolean solo) {
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        answers.put("plan-agency", answer("choice", agency ? "agency" : "none"));
        answers.put("plan-solo", answer("choice", solo ? "solo" : "team"));
        answers.put("plan-2", answer("basis", solo ? "small-business" : "representative"));
        answers.put("plan-7", answer("backup", "server"));
        answers.put("plan-11", answer("server", "cloud"));
        return answers;
    }

    static Map<String, PolicyQuestions.Stored> stored(Map<String, PolicyAnswer> answers) {
        Map<String, PolicyQuestions.Stored> stored = new LinkedHashMap<>();
        answers.forEach((id, answer) -> stored.put(id,
                new PolicyQuestions.Stored(answer, PolicyQuestions.definition(id)
                        .rev(), PolicyQuestions.CATALOG)));
        return stored;
    }

    /**
     * 문서 전체: 관리 화면의 [초안에 넣기]와 같은 입력(사실, 사이트 설정의 값, 답)으로 만든다({@code PolicyDocuments.template}).
     *
     * @param settings
     *            답을 돌려주도록 준비한 설정 저장소
     * @param contacts
     *            사이트 설정의 값을 돌려주도록 준비한 처리방침 연락처
     */
    private static String draft(PolicyKind kind, Settings settings, PolicyContacts contacts) {
        KaslMessageSource messages = createMessages();
        Map<String, String> facts = createFacts();
        PolicyTemplates templates = new PolicyTemplates(messages);
        PolicyQuestions questions = new PolicyQuestions(settings, createPolicyFacts(facts), templates, contacts,
                messages, false, Clock.systemUTC(), () -> 1);
        Map<String, String> input = new LinkedHashMap<>(facts);
        input.putAll(contacts.draftValues());
        input.putAll(questions.templateAnswers());
        return templates.draft(kind, input, PROCESSOR, questions.fills());
    }

    /** 답이 없는 문서(작성할 자리만 있는 처음 초안). 제목 목록을 비교하는 기준이다. */
    private static String blank(PolicyKind kind) {
        return new PolicyTemplates(createMessages()).draft(kind, createFacts(), PROCESSOR);
    }

    static Stream<Arguments> cases() {
        Map<String, PolicyAnswer> team = new LinkedHashMap<>(privacyAnswers(false));
        team.putAll(planAnswers(false, false));
        Map<String, PolicyAnswer> solo = new LinkedHashMap<>(privacyAnswers(false));
        solo.putAll(planAnswers(false, true));
        Map<String, PolicyAnswer> agency = new LinkedHashMap<>(privacyAnswers(true));
        agency.putAll(planAnswers(true, false));
        return Stream.of(Arguments.of("plan-team", PolicyKind.INTERNAL_PLAN, team),
                Arguments.of("plan-solo", PolicyKind.INTERNAL_PLAN, solo),
                Arguments.of("plan-agency", PolicyKind.INTERNAL_PLAN, agency),
                Arguments.of("privacy-team", PolicyKind.PRIVACY_POLICY, team),
                Arguments.of("privacy-agency", PolicyKind.PRIVACY_POLICY, agency));
    }

    /**
     * 처리방침의 "없음"이라고 답할 수 있는 질문 가운데 없음으로 답한 것의 모든 조합. 나머지는 답하지 않아 작성할 자리로 남는다. 국외 이전의 다섯 질문은 모두 없음이거나 하나를 답하지 않은 것 둘로
     * 줄인다: 문단이 빠지는지는 모두 없음인지로만 갈린다.
     */
    static Stream<Map<String, PolicyAnswer>> noneCombinations() {
        List<String> ids = privacyAnswers(false).keySet()
                .stream()
                .filter(id -> !PolicyOverseas.QUESTIONS.contains(id) || id.equals(PolicyOverseas.BACKUP))
                .filter(id -> {
                    PolicyQuestions.Field choice = PolicyQuestions.definition(id)
                            .field("choice");
                    return choice != null && choice.options()
                            .contains(PolicyQuestionParts.NONE);
                })
                .toList();
        return IntStream.range(0, 1 << ids.size())
                .mapToObj(bits -> {
                    Map<String, PolicyAnswer> answers = new LinkedHashMap<>(overseasNone());
                    answers.remove(PolicyOverseas.BACKUP);
                    for (int i = 0; i < ids.size(); i++) {
                        if ((bits & (1 << i)) != 0) {
                            answers.put(ids.get(i), PolicyOverseas.QUESTIONS.contains(ids.get(i))
                                    ? PolicyTestSupport.noOverseas(ids.get(i))
                                    : answer("choice", PolicyQuestionParts.NONE));
                        }
                    }
                    return answers;
                });
    }

    /** 항목마다 문단 첫머리의 원문자 번호가 ①부터 빠짐없이 이어지지 않는 항목의 제목과 번호. */
    private static List<String> brokenNumbers(String html) {
        List<String> broken = new ArrayList<>();
        for (String section : SECTION.splitAsStream(html)
                .toList()) {
            StringBuilder numbers = new StringBuilder();
            Matcher matcher = NUMBERED.matcher(section);
            while (matcher.find()) {
                numbers.append(matcher.group(1));
            }
            if (!"①②③④⑤⑥⑦⑧⑨⑩".startsWith(numbers.toString())) {
                broken.add(headings(section) + " " + numbers);
            }
        }
        return broken;
    }

    static Stream<Arguments> planCases() {
        return cases().filter(arguments -> arguments.get()[1] == PolicyKind.INTERNAL_PLAN);
    }

    private static List<String> headings(String html) {
        List<String> headings = new ArrayList<>();
        Matcher matcher = H2.matcher(html);
        while (matcher.find()) {
            headings.add(matcher.group(1));
        }
        return headings;
    }

    private static String read(String name) throws IOException {
        try (InputStream in = PolicyDraftGoldenTest.class.getResourceAsStream("golden/" + name + ".html")) {
            return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Nested
    @DisplayName("draft 테스트")
    class DraftTest {

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.PolicyDraftGoldenTest#cases")
        @DisplayName("모든 칸을 채운 답으로 만든 문서에는 작성할 자리([작성 필요: …])가 하나도 남지 않는다")
        void draft_allAnswered_leavesNoPlaceholder(String name, PolicyKind kind, Map<String, PolicyAnswer> answers) {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(answers));
            PolicyContacts contacts = mock(PolicyContacts.class);
            when(contacts.draftValues()).thenReturn(createContactValues());

            // When
            String html = draft(kind, settings, contacts);

            // Then
            assertThat(html).doesNotContain("[작성 필요");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.PolicyDraftGoldenTest#cases")
        @DisplayName("답으로 채워도 처음 초안의 제목(처리방침의 기재 사항, 내부 관리계획의 18개 호)이 그 차례로 모두 남는다")
        void draft_allAnswered_keepsEveryHeading(String name, PolicyKind kind, Map<String, PolicyAnswer> answers) {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(answers));
            PolicyContacts contacts = mock(PolicyContacts.class);
            when(contacts.draftValues()).thenReturn(createContactValues());

            // When
            String html = draft(kind, settings, contacts);

            // Then
            assertThat(headings(html)).isEqualTo(headings(blank(kind)));
        }

        @Test
        @DisplayName("없음으로 답해 문단이 빠지는 모든 조합에서 항목 안의 번호가 ①부터 이어진다")
        void draft_everyNoneCombination_keepsNumbersContinuous() {
            // Given
            PolicyContacts contacts = mock(PolicyContacts.class);
            when(contacts.draftValues()).thenReturn(createContactValues());
            Settings settings = mock(Settings.class);
            Set<String> broken = new TreeSet<>();

            // When
            noneCombinations().forEach(answers -> {
                when(settings.get(any())).thenReturn(stored(answers));
                broken.addAll(brokenNumbers(draft(PolicyKind.PRIVACY_POLICY, settings, contacts)));
            });

            // Then
            assertThat(broken).isEmpty();
        }

        @Test
        @DisplayName("재위탁이 없다고 답해도 재위탁에 동의가 필요하다는 문장은 남고, 재수탁자를 안내하는 문장만 빠진다")
        void draft_noSubcontract_keepsConsentRule() {
            // Given
            PolicyContacts contacts = mock(PolicyContacts.class);
            when(contacts.draftValues()).thenReturn(createContactValues());
            Settings settings = mock(Settings.class);
            when(settings.get(any()))
                    .thenReturn(stored(Map.of("subcontract", answer("choice", PolicyQuestionParts.NONE))));

            // When
            String html = draft(PolicyKind.PRIVACY_POLICY, settings, contacts);

            // Then
            assertThat(html).contains("다시 위탁하려면 데모재단의 동의를 받아야 합니다(「개인정보 보호법」 제26조제6항)")
                    .doesNotContain("재수탁자와 재위탁 업무는");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.PolicyDraftGoldenTest#planCases")
        @DisplayName("내부 관리계획에는 고시 제4조 ①의 18개 호 제목이 1호부터 차례로 있다")
        void draft_planAllAnswered_hasEighteenItemsInOrder(String name, PolicyKind kind,
                Map<String, PolicyAnswer> answers) {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(answers));
            PolicyContacts contacts = mock(PolicyContacts.class);
            when(contacts.draftValues()).thenReturn(createContactValues());
            KaslMessageSource messages = createMessages();
            List<String> titles = new ArrayList<>();
            for (InternalPlanItem item : InternalPlanItem.values()) {
                titles.add(messages.getMessage(item.titleKey(), null, KaslLocales.ADMIN_LOCALE));
            }

            // When
            List<String> headings = headings(draft(kind, settings, contacts));

            // Then
            List<String> found = titles.stream()
                    .map(title -> headings.stream()
                            .filter(heading -> heading.contains(title))
                            .findFirst()
                            .orElse("(없음) " + title))
                    .toList();
            assertThat(headings).containsSubsequence(found);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.PolicyDraftGoldenTest#cases")
        @DisplayName("모든 칸을 채운 답으로 만든 문서 전체가 고정한 파일과 같다(바뀌면 build/policy-golden의 새 문서를 읽고 옮긴다)")
        void draft_allAnswered_matchesGolden(String name, PolicyKind kind, Map<String, PolicyAnswer> answers)
                throws IOException {
            // Given
            Settings settings = mock(Settings.class);
            when(settings.get(any())).thenReturn(stored(answers));
            PolicyContacts contacts = mock(PolicyContacts.class);
            when(contacts.draftValues()).thenReturn(createContactValues());

            // When
            String html = draft(kind, settings, contacts);

            // Then
            Path out = Path.of("build", "policy-golden", name + ".html");
            Files.createDirectories(out.getParent());
            Files.writeString(out, html, StandardCharsets.UTF_8);
            assertThat(html).as("초안이 기대 파일과 다릅니다. 의도한 변경이면 " + out.toAbsolutePath()
                    + "을 src/test/resources/dev/isaacwell/kasl/policy/golden/으로 옮기세요")
                    .isEqualTo(read(name));
        }
    }
}
