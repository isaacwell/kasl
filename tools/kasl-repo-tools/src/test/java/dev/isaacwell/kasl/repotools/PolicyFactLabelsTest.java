package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 백엔드 코드가 내는 처리방침 사실({@code PolicyFact.of("member.upload", …)})마다 이름표({@code kasl.policy.fact.<이름>})가 어느 모듈의 사전에 있는지
 * 본다. 없으면 처리방침 화면의 "달라진 사이트 설정"에 내부 이름이 보인다. 사이트의 계약 테스트({@code SiteStartupTest})는 그 사이트가 지금 내는 사실만 보므로, 켤 때만 내는 사실은
 * 여기서 소스로 본다. 상수로 적은 이름은 그 상수의 값으로 바꿔 보고, 이어 붙여 만든 이름(폼의 이름이 들어간 것 등)은 여기서 보지 않는다.
 */
class PolicyFactLabelsTest {

    /** 이름을 글자나 상수로 적은 호출. 뒤에 쉼표가 와야 한다(이어 붙인 이름은 빼고 본다). */
    private static final Pattern FACT = Pattern
            .compile("PolicyFact\\s*\\.of\\(\\s*(?:\"([a-z0-9._-]+)\"|(?:\\w+\\.)?([A-Z][A-Z0-9_]*))\\s*,");

    private static final Pattern CONSTANT = Pattern.compile("String\\s+([A-Z][A-Z0-9_]*)\\s*=\\s*\"([a-z0-9._-]+)\"");

    private static final Pattern LABEL = Pattern.compile("(?m)^kasl\\.policy\\.fact\\.([^=\\s]+)=");

    /** 달라지면 언제나 알리는 사실: 본문에 들어갈 값이 사실에 없거나(요약값), 초안이 코드의 상수를 바로 읽거나, 내부 관리계획 질문의 문장에만 들어간다. */
    private static final Set<String> ALWAYS = Set.of("contact.access-request", "contact.privacy-officer",
            "contact.privacy-officer-contact", "contact.privacy-officer-department", "legal.processor-name",
            "legal.site-name", "legal.ciso", "overseas.answers", "retention.audit-log", "retention.backup-max",
            "review.access-log-interval", "review.internal-plan-interval", "access.admin-domestic-only",
            "access.admin-allow-only", "review.work-hours", "review.training-interval", "review.training-start",
            "review.training-methods", "commerce.payment.buyer-fields");

    /** 소스들이 내는 사실의 이름. 상수의 값은 모든 소스에서 찾는다. */
    static Set<String> facts(List<String> sources) {
        Map<String, String> constants = new HashMap<>();
        for (String source : sources) {
            Matcher constant = CONSTANT.matcher(source);
            while (constant.find()) {
                constants.put(constant.group(1), constant.group(2));
            }
        }
        Set<String> facts = new TreeSet<>();
        for (String source : sources) {
            Matcher fact = FACT.matcher(source);
            while (fact.find()) {
                facts.add(fact.group(1) != null
                        ? fact.group(1)
                        : constants.getOrDefault(fact.group(2), "값을 찾지 못한 상수 " + fact.group(2)));
            }
        }
        return facts;
    }

    /** 사전의 이름표들. */
    static Set<String> labels(List<String> dictionaries) {
        Set<String> labels = new TreeSet<>();
        for (String dictionary : dictionaries) {
            Matcher label = LABEL.matcher(dictionary);
            while (label.find()) {
                labels.add(label.group(1));
            }
        }
        return labels;
    }

    @Nested
    @DisplayName("facts 테스트")
    class FactsTest {

        @Test
        @DisplayName("글자와 상수로 적은 이름은 모으고, 이어 붙인 이름은 넘긴다")
        void facts_literalAndConstant_collected() {
            // Given
            String source = """
                    static final String FACT_CISO = "legal.ciso";
                    facts.add(PolicyFact.of("member.upload", "on"));
                    facts.add(PolicyFact.of(PolicyImports.FACT_CISO, ciso));
                    facts.add(PolicyFact.of(prefix + "retention", value));
                    facts.add(PolicyFact.of("module." + module, "enabled"));
                    """;

            // When
            Set<String> facts = facts(List.of(source));

            // Then
            assertThat(facts).containsExactly("legal.ciso", "member.upload");
        }
    }

    @Nested
    @DisplayName("저장소 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("백엔드 코드가 내는 처리방침 사실마다 이름표가 있다")
        void repository_policyFacts_haveLabels() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> sources = read(root, "backend/*/src/main/java/*.java");
            List<String> dictionaries = read(root, "backend/*/src/main/resources/messages/*.properties");

            // When
            Set<String> facts = facts(sources);
            Set<String> unlabeled = new TreeSet<>(facts);
            unlabeled.removeAll(labels(dictionaries));

            // Then
            assertThat(facts).contains("member.upload", "legal.ciso");
            assertThat(unlabeled).as("이름표(kasl.policy.fact.<이름>)가 없는 처리방침 사실. 그 모듈의 사전에 이름표를 두세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("백엔드 코드가 내는 처리방침 사실마다 \"갱신 필요\"를 정하는 방법이 있다: 초안을 비교하거나, 달라지면 언제나 알린다")
        void repository_policyFacts_haveOutdatedRule() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> sources = read(root, "backend/*/src/main/java/*.java");
            Set<String> compared = new TreeSet<>();
            Matcher literal = Pattern.compile("\"([a-z0-9._-]+)\"")
                    .matcher(read(root, "backend/kasl-core/src/main/java/dev/isaacwell/kasl/policy/PolicyFactUse.java")
                            .getFirst());
            while (literal.find()) {
                compared.add(literal.group(1));
            }

            // When
            Set<String> undecided = new TreeSet<>(facts(sources));
            undecided.removeAll(compared);
            undecided.removeAll(ALWAYS);

            // Then
            assertThat(undecided).as(
                    "PolicyFactUse.COMPARED에 넣거나(초안이 사실에서 값을 읽거나 문서에 적지 않는 것), 언제나 알릴 것이면 이 테스트의 ALWAYS에 넣으세요")
                    .isEmpty();
        }

        private static List<String> read(Path root, String pattern) throws IOException, InterruptedException {
            List<String> texts = new ArrayList<>();
            for (String file : TrackedFiles.list(root, pattern)) {
                Path path = root.resolve(file);
                if (Files.isRegularFile(path)) {
                    texts.add(Files.readString(path, StandardCharsets.UTF_8));
                }
            }
            return texts;
        }
    }
}
