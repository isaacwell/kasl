package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 마스터 키의 지문이 붙은 암호화 값 {@link Sealer}.
 */
@ExtendWith(OutputCaptureExtension.class)
class SealerTest {

    private static final String OLD = "test-master-value-not-a-real-secret-0001";

    private static final String NEW = "test-master-value-not-a-real-secret-0002";

    private static final String PURPOSE = "kasl.test.seal";

    private static final String COLUMN = "site.sample.sealed";

    private static final String CONTEXT = "row:1";

    private static Sealer createSealer(String master, String... previous) {
        return new Sealer(new ServerKeys(master, List.of(previous)), PURPOSE, COLUMN);
    }

    @Nested
    @DisplayName("Sealer 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("잠근 값을 둘 열을 적지 않거나 스키마 없이 적으면 만들지 못한다")
        void constructor_withoutUsableColumn_throws() {
            // Given
            ServerKeys keys = new ServerKeys(NEW);

            // When & Then
            assertThatThrownBy(() -> new Sealer(keys, PURPOSE)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new Sealer(keys, PURPOSE, "sample.sealed")).isInstanceOf(
                    IllegalArgumentException.class)
                    .hasMessageContaining("sample.sealed");
        }
    }

    @Nested
    @DisplayName("seal 테스트")
    class SealTest {

        @Test
        @DisplayName("만들 때 적지 않은 열에 둘 값은 잠그지 않고 그 열을 알린다: 다시 잠글 대상으로 등록하지 않은 열에 값이 쌓이지 않는다")
        void seal_undeclaredColumn_throws() {
            // Given
            Sealer sealer = createSealer(NEW);

            // When & Then
            assertThatThrownBy(() -> sealer.seal("site.sample.other", CONTEXT, "내용")).isInstanceOf(
                    IllegalArgumentException.class)
                    .hasMessageContaining("site.sample.other")
                    .hasMessageContaining("RekeyTargetProvider");
        }
    }

    @Nested
    @DisplayName("open 테스트")
    class OpenTest {

        @Test
        @DisplayName("잠근 값은 k2.<지문>.으로 시작하고 같은 자리에서만 풀린다")
        void open_sameContext_returnsPlain() {
            // Given
            Sealer sealer = createSealer(NEW);

            // When
            String sealed = sealer.seal(COLUMN, CONTEXT, "내용");

            // Then
            assertThat(sealed).startsWith("k2." + ServerKeys.keyIdOf(NEW) + ".");
            assertThat(Sealer.keyIdOf(sealed)).contains(ServerKeys.keyIdOf(NEW));
            assertThat(sealer.open(CONTEXT, sealed)).contains("내용");
            assertThat(sealer.open("row:2", sealed)).isEmpty();
        }

        @Test
        @DisplayName("예전 키로 잠근 값은 그 키가 설정에 있으면 풀리고, 새로 잠그는 값은 지금 키의 지문이 붙는다")
        void open_previousKey_returnsPlain() {
            // Given
            String sealed = createSealer(OLD).seal(COLUMN, CONTEXT, "내용");
            Sealer rotated = createSealer(NEW, OLD);

            // When & Then
            assertThat(rotated.open(CONTEXT, sealed)).contains("내용");
            assertThat(rotated.seal(COLUMN, CONTEXT, "새 내용")).startsWith(Sealer.prefix(ServerKeys.keyIdOf(NEW)));
        }

        @Test
        @DisplayName("설정에 없는 지문의 값은 풀리지 않고, 지문마다 한 번만 경고하며 로그에 키와 값이 나오지 않는다")
        void open_unknownKeyId_returnsEmptyAndWarnsOnce(CapturedOutput output) {
            // Given
            String sealed = createSealer(OLD).seal(COLUMN, CONTEXT, "내용");
            Sealer sealer = createSealer(NEW);

            // When
            sealer.open(CONTEXT, sealed);

            // Then
            assertThat(sealer.open(CONTEXT, sealed)).isEmpty();
            assertThat(output.getAll()).containsOnlyOnce("지문 " + ServerKeys.keyIdOf(OLD))
                    .doesNotContain(OLD)
                    .doesNotContain(NEW)
                    .doesNotContain(sealed);
        }

        @Test
        @DisplayName("지문을 고쳐 다른 키를 고르게 하거나, 깨졌거나, 모양이 다른 값은 풀리지 않는다")
        void open_brokenValue_returnsEmpty() {
            // Given
            Sealer sealer = createSealer(NEW, OLD);
            String sealed = sealer.seal(COLUMN, CONTEXT, "내용");
            String body = sealed.substring(sealed.lastIndexOf('.') + 1);

            // When & Then
            for (String broken : List.of(Sealer.prefix(ServerKeys.keyIdOf(OLD)) + body, sealed.substring(0, sealed
                    .length() - 4), Sealer.prefix(ServerKeys.keyIdOf(NEW)) + "AA", "k1." + body, "", "아무 글")) {
                assertThat(sealer.open(CONTEXT, broken)).as(broken)
                        .isEmpty();
            }
        }
    }

    @Nested
    @DisplayName("reseal 테스트")
    class ResealTest {

        @Test
        @DisplayName("예전 키의 값은 지금 키로 다시 잠겨 예전 키 없이도 풀린다")
        void reseal_previousKey_returnsCurrentKeyValue() {
            // Given
            String sealed = createSealer(OLD).seal(COLUMN, CONTEXT, "내용");

            // When
            String resealed = createSealer(NEW, OLD).reseal(CONTEXT, sealed)
                    .orElseThrow();

            // Then
            assertThat(createSealer(NEW).open(CONTEXT, resealed)).contains("내용");
        }

        @Test
        @DisplayName("이미 지금 키의 값이면 받은 그대로, 풀지 못하면 빈 값이다")
        void reseal_currentOrUnopenable_returnsSameOrEmpty() {
            // Given
            Sealer sealer = createSealer(NEW, OLD);
            String current = sealer.seal(COLUMN, CONTEXT, "내용");
            String previous = createSealer(OLD).seal(COLUMN, CONTEXT, "내용");

            // When & Then
            assertThat(sealer.reseal(CONTEXT, current)).contains(current);
            assertThat(sealer.reseal("row:2", previous)).isEmpty();
        }
    }
}
