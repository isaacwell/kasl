package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 작성할 자리의 분류표({@link PolicyPlaceholders})가 템플릿의 자리를 빠짐없이 다루는지, 모두 답하면 질문이 채우는 자리가 남지 않는지 확인한다.
 */
class PolicyPlaceholdersTest {

    private static final List<Path> SOURCES = List.of(
            Path.of("src/main/java/dev/isaacwell/kasl/policy/internal/PolicyTemplates.java"),
            Path.of("src/main/java/dev/isaacwell/kasl/policy/internal/TermsTemplates.java"),
            Path.of("src/main/java/dev/isaacwell/kasl/policy/internal/SalesTerms.java"),
            Path.of("src/main/java/dev/isaacwell/kasl/policy/internal/SalesPrivacy.java"));

    /** 자리를 만드는 메소드의 부름. {@code contact}는 {@code privacy.contact.} 뒤의 이름을 받는다. */
    private static final Pattern CALL = Pattern.compile("\\b(placeholder|factOrPlaceholder|contact)\\(");

    private static final Pattern KEY = Pattern.compile("(PRIVACY|CHILD|TERMS|\\bkey)\\s*\\+\\s*\"([^\"]+)\"");

    private static final Pattern LITERAL = Pattern.compile("\"([^\"]+)\"");

    private static final Pattern DEFINITION = Pattern.compile("(?:private |\\s)String \\w+\\($");

    /** 부름의 인자(괄호의 짝까지). */
    private static String arguments(String source, int start) {
        int depth = 1;
        int i = start;
        while (depth > 0) {
            char c = source.charAt(i++);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
            }
        }
        return source.substring(start, i - 1);
    }

    private static Properties messages() throws IOException {
        Properties properties = new Properties();
        try (InputStream in = Objects.requireNonNull(PolicyPlaceholdersTest.class.getResourceAsStream(
                "/messages/kasl/policy.properties"))) {
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return properties;
    }

    /** 템플릿의 코드가 만드는 자리의 메시지 키({@code kasl.policy.template.} 뒤, 이용약관은 {@code terms.}로 시작)와, 키를 읽지 못한 부름. */
    private static Set<String> keysInSource(List<String> unread) throws IOException {
        StringBuilder sources = new StringBuilder();
        for (Path file : SOURCES) {
            sources.append(Files.readString(file));
        }
        String source = sources.toString();
        Properties messages = messages();
        Set<String> keys = new TreeSet<>();
        Matcher call = CALL.matcher(source);
        while (call.find()) {
            if (DEFINITION.matcher(source.substring(0, call.end()))
                    .find()) {
                continue;
            }
            String arguments = arguments(source, call.end());
            if (arguments.isEmpty()) {
                // 제공받는 자의 연락처를 읽는 접근자다
                continue;
            }
            int before = keys.size();
            boolean read = false;
            if (call.group(1)
                    .equals("contact")) {
                Matcher literal = LITERAL.matcher(arguments);
                while (literal.find()) {
                    keys.add("privacy.contact." + literal.group(1));
                    read = true;
                }
            }
            Matcher key = KEY.matcher(arguments);
            while (key.find()) {
                read = true;
                String name = key.group(2);
                switch (key.group(1)) {
                    case "PRIVACY" -> keys.add("privacy." + name);
                    case "CHILD" -> keys.add("child." + name);
                    case "TERMS" -> keys.add("terms." + name);
                    // 내부 관리계획의 호마다: 문구가 있는 호의 자리
                    default -> messages.stringPropertyNames()
                            .stream()
                            .filter(property -> property.matches("kasl\\.policy\\.template\\.plan\\.\\d+\\."
                                    + Pattern.quote(name)))
                            .forEach(property -> keys.add(property.substring("kasl.policy.template.".length())));
                }
            }
            if (!read && keys.size() == before && !arguments.equals("processorNameKey(facts)")
                    && !arguments.equals("placeholderKey")) {
                unread.add(arguments);
            }
        }
        // 이름을 받아 잇는 메소드의 앞부분. 이름은 부르는 곳에서 읽었다
        keys.remove("privacy.contact.");
        keys.add("privacy.intro.name.commercial");
        keys.add("privacy.intro.name.nonprofit");
        return keys;
    }

    private static Set<String> questionKeys() {
        Set<String> keys = new TreeSet<>();
        for (PolicyQuestions.Definition definition : PolicyQuestions.QUESTIONS) {
            keys.addAll(definition.allKeys());
        }
        return keys;
    }

    @Test
    @DisplayName("템플릿의 작성할 자리는 모두 질문, 관리 화면의 설정, 화면에서 채울 수 없음 가운데 하나로 나뉘어 있다")
    void classification_everyPlaceholder_isInExactlyOnePlace() throws IOException {
        // Given
        List<String> unread = new ArrayList<>();
        Set<String> keys = keysInSource(unread);

        // When
        List<String> problems = new ArrayList<>();
        for (String key : keys) {
            int places = (questionKeys().contains(key) ? 1 : 0)
                    + (PolicyPlaceholders.WITH_QUESTION.contains(key) ? 1 : 0)
                    + (PolicyPlaceholders.SETTINGS.containsKey(key) ? 1 : 0)
                    + (PolicyPlaceholders.ELSEWHERE.contains(key) ? 1 : 0);
            if (places != 1) {
                problems.add(key + ": " + places + "곳");
            }
        }

        // Then
        assertThat(unread).as("메시지 키를 읽지 못한 호출의 인자(이 테스트의 KEY가 읽을 수 있는 형식으로 쓰세요)")
                .isEmpty();
        assertThat(problems).as("한 곳에만 있어야 하는데 없거나 여러 곳에 있는 자리(PolicyPlaceholders의 분류나 질문 가운데 한 곳에만 넣으세요)")
                .isEmpty();
        assertThat(keys).as("분류표에만 있고 템플릿에 없는 자리")
                .containsAll(PolicyPlaceholders.SETTINGS.keySet())
                .containsAll(PolicyPlaceholders.ELSEWHERE)
                .containsAll(PolicyPlaceholders.WITH_QUESTION)
                .containsAll(questionKeys());
    }

    private static Map<String, String> createFacts(String organization, boolean training) {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("legal.organization-type", organization);
        facts.put("legal.ciso", "report");
        facts.put("legal.sensitive-membership", "true");
        facts.put("module.member", "enabled");
        facts.put("member.signup-mode", "invite");
        facts.put("member.under-14", "guardian-consent");
        facts.put("member.upload", "on");
        facts.put("member.identity.providers", "가나인증");
        facts.put("report.records", "P3Y;P5D");
        facts.put("report.review-provision", "kcsc");
        facts.put("ai.provider", "가나AI");
        facts.put("ai.admin-assistant", "true");
        facts.put("sales.kinds", "goods,digital,service");
        facts.put("sales.buyers", "members");
        facts.put("sales.recurring", "prorated-refund");
        facts.put("sales.records", "contract,payment-and-supply,complaint");
        if (training) {
            facts.put("ai.transfer.training", "used");
            facts.put("ai.transfer.recipient", "가나에이아이");
        }
        return facts;
    }

    @ParameterizedTest
    @CsvSource({"PRIVACY_POLICY, nonprofit, true", "PRIVACY_POLICY, commercial, false",
            "INTERNAL_PLAN, nonprofit, true", "INTERNAL_PLAN, commercial, false", "CHILD_PRIVACY, nonprofit, true",
            "CHILD_PRIVACY, commercial, false", "TERMS, nonprofit, true", "TERMS, commercial, false"})
    @DisplayName("질문에 모두 답하면 채울 질문이 없고, 초안에는 관리 화면의 설정과 화면에서 채울 수 없는 자리만 남는다")
    void missing_allAnswered_leavesNoQuestionPlaceholders(PolicyKind kind, String organization, boolean training) {
        // Given
        Map<String, String> facts = createFacts(organization, training);
        PolicyFacts policyFacts = new PolicyFacts(List.of(() -> facts.entrySet()
                .stream()
                .map(entry -> PolicyFact.of(entry.getKey(), entry.getValue()))
                .toList()));
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames("messages/kasl/policy", "messages/kasl/terms", "messages/kasl/sales");
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        PolicyTemplates templates = new PolicyTemplates(messages);
        PolicyContacts contacts = mock(PolicyContacts.class);
        Map<String, String> officer = Map.of(PolicyContacts.DRAFT_OFFICER_NAME, "윤정호",
                PolicyContacts.DRAFT_OFFICER_TITLE, "사무국장", PolicyContacts.DRAFT_OFFICER_PHONE, "02-0000-0000");
        when(contacts.draftValues()).thenReturn(officer);
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        for (PolicyQuestions.Definition definition : PolicyQuestions.QUESTIONS) {
            answers.put(definition.id(), PolicyAnswer.of(Map.of()));
        }
        for (PolicyQuestions.Definition definition : PolicyQuestions.QUESTIONS) {
            answers.put(definition.id(), PolicyTestSupport.completed(definition, Objects.requireNonNull(answers.get(
                    definition.id())), answers));
        }
        Map<String, PolicyQuestions.Stored> stored = new LinkedHashMap<>();
        answers.forEach((id, answer) -> {
            if (!answer.fields()
                    .isEmpty()) {
                stored.put(id, new PolicyQuestions.Stored(answer, PolicyQuestions.definition(id)
                        .rev(), PolicyQuestions.CATALOG));
            }
        });
        Settings settings = mock(Settings.class);
        when(settings.get(PolicyQuestions.ANSWERS)).thenReturn(stored);
        PolicyQuestions questions = new PolicyQuestions(settings, policyFacts, templates, contacts, messages, false,
                Clock.systemUTC(), () -> 1);
        Map<String, String> input = new LinkedHashMap<>(facts);
        input.putAll(officer);
        input.putAll(questions.templateAnswers());

        // When
        PolicyMissingItems missing = questions.missing(kind);
        Set<String> remaining = templates.remainingKeys(kind, input, "데모재단", questions.fills());

        // Then
        assertThat(missing.none()).as("채울 것: %s", missing)
                .isTrue();
        assertThat(remaining).allSatisfy(key -> assertThat(PolicyPlaceholders.ELSEWHERE.contains(key)
                || PolicyPlaceholders.SETTINGS.containsKey(key)).as(key)
                .isTrue());
        // 생성기가 만든 문장 안의 자리는 키가 없어 따로 본다: 서버 설정 파일의 백업 보관 날수(13호) 말고는 없다
        Map<String, PolicyTemplates.Fill> fills = new LinkedHashMap<>(questions.fills());
        remaining.forEach(key -> fills.put(key, PolicyTemplates.Fill.text("채움")));
        assertThat(templates.draft(kind, input, "데모재단", fills)
                .replaceAll("\\[작성 필요: 백업의 보관 기간[^\\]]*\\]", "")).doesNotContain("[작성 필요");
    }
}
