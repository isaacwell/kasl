package dev.isaacwell.kasl.compliance;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.compliance.internal.InternalPlanItem;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 내부 관리계획에 넣을 사항(고시 제4조 ① 1호~18호)의 정의: 계획 초안의 절과 이행 점검의 체크리스트가 같은 정의를 쓴다.
 */
class InternalPlanItemTest {

    private static Properties createMessages(String name) {
        Properties properties = new Properties();
        try (InputStream in = InternalPlanItemTest.class.getResourceAsStream("/messages/kasl/" + name)) {
            assertThat(in).as(name)
                    .isNotNull();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return properties;
    }

    @Nested
    @DisplayName("values 테스트")
    class ValuesTest {

        @Test
        @DisplayName("호 번호는 1부터 18까지 빠짐없이 순서대로다")
        void values_numbers_areOneToEighteen() {
            // Given
            List<Integer> expected = IntStream.rangeClosed(1, 18)
                    .boxed()
                    .toList();

            // When
            List<Integer> numbers = Arrays.stream(InternalPlanItem.values())
                    .map(InternalPlanItem::number)
                    .toList();

            // Then
            assertThat(numbers).isEqualTo(expected);
        }

        @Test
        @DisplayName("\"해당 없음\"은 조문 스스로 조건을 둔 16호와 18호에만 있다")
        void values_notApplicable_isOnlySixteenAndEighteen() {
            // Given
            InternalPlanItem[] items = InternalPlanItem.values();

            // When
            List<Integer> allowed = Arrays.stream(items)
                    .filter(InternalPlanItem::notApplicableAllowed)
                    .map(InternalPlanItem::number)
                    .toList();

            // Then
            assertThat(allowed).containsExactly(16, 18);
        }

        @Test
        @DisplayName("모든 항목에 이름(계획 초안의 절 제목)과 근거의 서버 문구가 있다")
        void values_messages_exist() {
            // Given
            Properties policy = createMessages("policy.properties");
            Properties review = createMessages("review.properties");

            // When
            List<String> missing = Arrays.stream(InternalPlanItem.values())
                    .flatMap(item -> Stream.of(item.titleKey(), item.basisKey()))
                    .filter(key -> !policy.containsKey(key) && !review.containsKey(key))
                    .toList();

            // Then
            assertThat(missing).isEmpty();
        }

        @Test
        @DisplayName("키로 다시 찾을 수 있고 키가 겹치지 않는다")
        void byKey_everyKey_findsItself() {
            // Given
            InternalPlanItem[] items = InternalPlanItem.values();

            // When
            List<InternalPlanItem> found = Arrays.stream(items)
                    .map(item -> InternalPlanItem.byKey(item.key())
                            .orElseThrow())
                    .toList();

            // Then
            assertThat(found).containsExactly(items);
        }
    }
}
