package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 처리방침·내부 관리계획의 순수 로직: 남은 자리 세기, 설정 요약 모으기. 자리 세기의 사례 표는 프론트와 함께 쓰는
 * {@code frontend/packages/kasl/test/fixtures/policy-fill-in.json}이다.
 */
class PolicyDocumentsTest {

    /** 사례 표의 줄마다 (이름, 본문 HTML, 기대하는 수). */
    static Stream<Arguments> fillInCases() throws IOException {
        Path file = Path.of(System.getProperty("kasl.fill-in-cases"));
        JsonNode root = JsonMapper.builder()
                .build()
                .readTree(Files.readString(file, StandardCharsets.UTF_8));
        List<Arguments> cases = new ArrayList<>();
        for (JsonNode node : root.get("cases")) {
            cases.add(Arguments.of(node.get("name")
                    .asString(),
                    node.get("html")
                            .asString(),
                    node.get("count")
                            .asInt()));
        }
        return cases.stream();
    }

    @Nested
    @DisplayName("placeholders 테스트")
    class PlaceholdersTest {

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.policy.PolicyDocumentsTest#fillInCases")
        @DisplayName("본문에 남은 작성할 자리([작성 필요: …])를 프론트와 같은 사례 표대로 센다")
        void placeholders_sharedCases_matchesExpectedCount(String name, String html, int expected) {
            // Given: 사례 표의 본문

            // When
            int count = PolicyDocuments.placeholders(html);

            // Then
            assertThat(count).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("emptyBody 테스트")
    class EmptyBodyTest {

        @ParameterizedTest(name = "[{0}] → {1}")
        @CsvSource({"'',true", "'<p></p>',true", "'<p> &nbsp;</p><p><br></p>',true", "'<p>\u00a0</p>',true",
                "'<p>가</p>',false", "'<p>[작성 필요: 처리 목적]</p>',false"})
        @DisplayName("태그와 공백만 있는 본문을 빈 본문으로 본다")
        void emptyBody_variousBodies_ignoresTagsAndSpaces(String html, boolean expected) {
            // Given: 본문

            // When
            boolean empty = PolicyDocuments.emptyBody(html);

            // Then
            assertThat(empty).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("current 테스트")
    class CurrentTest {

        @Test
        @DisplayName("여러 제공자의 사실을 이름 순으로 모은다")
        void current_twoProviders_mergesSortedByKey() {
            // Given
            PolicyFacts facts = new PolicyFacts(List.of(() -> List.of(PolicyFact.of("retention.audit-log", "P3Y")),
                    () -> List.of(PolicyFact.of("module.kasl-board", "enabled"))));

            // When
            SortedMap<String, String> current = facts.current();

            // Then
            assertThat(current.toString()).isEqualTo("{module.kasl-board=enabled, retention.audit-log=P3Y}");
        }

        @Test
        @DisplayName("두 제공자가 같은 이름의 사실을 내면 예외다")
        void current_duplicateKey_throws() {
            // Given
            PolicyFacts facts = new PolicyFacts(List.of(() -> List.of(PolicyFact.of("processor.mail", "a")),
                    () -> List.of(PolicyFact.of("processor.mail", "b"))));

            // When, Then
            assertThatThrownBy(facts::current).isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("reusing 테스트")
    class ReusingTest {

        @Test
        @DisplayName("하는 동안 사실을 한 번만 모으고, 받은 쪽이 고친 값은 남지 않으며, 끝나면 다시 모은다")
        void reusing_severalCalls_collectsOnce() {
            // Given
            AtomicInteger collected = new AtomicInteger();
            PolicyFacts facts = new PolicyFacts(List.of(() -> List.of(PolicyFact.of("module.kasl-board", "enabled"),
                    PolicyFact.of("test.count", Integer.toString(collected.incrementAndGet())))));

            // When
            List<String> inside = facts.reusing(() -> {
                facts.current()
                        .clear();
                return List.of(facts.current()
                        .toString(),
                        facts.reusing(() -> facts.current()
                                .toString()));
            });
            String after = facts.current()
                    .toString();

            // Then
            assertThat(inside).containsOnly("{module.kasl-board=enabled, test.count=1}");
            assertThat(after).isEqualTo("{module.kasl-board=enabled, test.count=2}");
        }
    }
}
