package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.ai.internal.AiTransferFacts;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.policy.PolicyFact;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * 처리방침의 AI 공급자 위탁·국외 이전 사실: 사이트가 적은 칸이 사실로 나가고, AI를 켰는데 필수 칸이 비면 운영 환경에서는 시작하지 않는다.
 */
class AiTransferFactsTest {

    /** 설정 파일과 같은 이름으로 설정을 묶는다. AI를 켜고 공급자는 anthropic이다. */
    private static AiProperties createProperties(Map<String, String> transfer) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("kasl.ai.enabled", "true");
        values.put("kasl.ai.provider", "anthropic");
        values.put("kasl.ai.model", "model-a");
        transfer.forEach((name, value) -> values.put("kasl.ai.transfer." + name, value));
        return new Binder(new MapConfigurationPropertySource(values)).bindOrCreate("kasl.ai", AiProperties.class);
    }

    /** 계약에 달린 칸을 모두 적은 설정(이전받는 자는 공급자 모듈의 기본값을 쓴다). */
    private static Map<String, String> createCompleteTransfer() {
        Map<String, String> transfer = new LinkedHashMap<>();
        transfer.put("country", "미국");
        transfer.put("retention", "입력 후 30일 보관 뒤 삭제");
        transfer.put("training", "not-used");
        return transfer;
    }

    /** 이전받는 자의 기본값을 줄 수 있는 공급자 모듈. 공급자를 만들지 않는다. */
    private static AiProviderFactory createFactory(String key, @Nullable String defaultRecipient) {
        return new AiProviderFactory() {

            @Override
            public String key() {
                return key;
            }

            @Override
            public @Nullable String defaultRecipient() {
                return defaultRecipient;
            }

            @Override
            public AiProvider create(AiProviderSettings settings) {
                throw new UnsupportedOperationException("테스트용 구현이라 공급자를 만들지 않습니다");
            }
        };
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("운영 환경에서 필수 칸을 모두 적으면 시작한다(이전받는 자는 공급자 모듈의 기본값)")
        void check_productionComplete_passes() {
            // Given
            AiProperties properties = createProperties(createCompleteTransfer());

            // When, Then
            assertThatCode(() -> AiTransferFacts.check(properties, KaslEnvironment.PRODUCTION, List.of(createFactory(
                    "anthropic", "Anthropic, PBC")))).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("운영 환경에서 국가·보유 기간·학습 사용이 비면 시작하지 않고 빈 설정 이름을 모두 알린다")
        void check_productionMissingContractFacts_throws() {
            // Given
            AiProperties properties = createProperties(Map.of());

            // When, Then
            assertThatThrownBy(() -> AiTransferFacts.check(properties, KaslEnvironment.PRODUCTION, List.of(
                    createFactory("anthropic", "Anthropic, PBC")))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.ai.transfer.country")
                    .hasMessageContaining("kasl.ai.transfer.retention")
                    .hasMessageContaining("kasl.ai.transfer.training")
                    .hasMessageNotContaining("kasl.ai.transfer.recipient");
        }

        @Test
        @DisplayName("공급자 모듈이 기본 이름을 주지 않고 사이트도 적지 않으면 이전받는 자가 빈 칸이다")
        void check_productionNoRecipient_throws() {
            // Given
            AiProperties properties = createProperties(createCompleteTransfer());

            // When, Then
            assertThatThrownBy(() -> AiTransferFacts.check(properties, KaslEnvironment.PRODUCTION, List.of(
                    createFactory("anthropic", null)))).hasMessageContaining("kasl.ai.transfer.recipient");
        }

        @Test
        @DisplayName("학습에 쓴다고 적었으면 그 설명(거부 방법)이 있어야 한다")
        void check_productionTrainingUsedWithoutNote_throws() {
            // Given
            Map<String, String> transfer = createCompleteTransfer();
            transfer.put("training", "used");
            AiProperties properties = createProperties(transfer);

            // When, Then
            assertThatThrownBy(() -> AiTransferFacts.check(properties, KaslEnvironment.PRODUCTION, List.of(
                    createFactory("anthropic", "Anthropic, PBC")))).hasMessageContaining(
                            "kasl.ai.transfer.training-note");
        }

        @Test
        @DisplayName("개발 환경에서는 필수 칸이 비어도 경고만 하고 시작한다")
        void check_developmentMissing_passes() {
            // Given
            AiProperties properties = createProperties(Map.of());

            // When, Then
            assertThatCode(() -> AiTransferFacts.check(properties, KaslEnvironment.DEVELOPMENT, List.of()))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("AI를 끈 사이트는 칸을 보지 않는다")
        void check_aiDisabled_passes() {
            // Given
            AiProperties properties = new Binder(new MapConfigurationPropertySource(Map.of("kasl.ai.provider",
                    "anthropic"))).bindOrCreate("kasl.ai", AiProperties.class);

            // When, Then
            assertThatCode(() -> AiTransferFacts.check(properties, KaslEnvironment.PRODUCTION, List.of()))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("recipient 테스트")
    class RecipientTest {

        @Test
        @DisplayName("사이트가 적은 이전받는 자가 공급자 모듈의 기본값보다 앞선다")
        void recipient_configured_overridesModuleDefault() {
            // Given
            Map<String, String> transfer = createCompleteTransfer();
            transfer.put("recipient", "계약서의 법인 이름");
            AiProperties properties = createProperties(transfer);

            // When
            String recipient = AiTransferFacts.recipient(properties, List.of(createFactory("anthropic",
                    "Anthropic, PBC")));

            // Then
            assertThat(recipient).isEqualTo("계약서의 법인 이름");
        }

        @Test
        @DisplayName("설정의 공급자와 다른 모듈의 기본값은 쓰지 않는다")
        void recipient_otherModule_isIgnored() {
            // Given
            AiProperties properties = createProperties(createCompleteTransfer());

            // When
            String recipient = AiTransferFacts.recipient(properties, List.of(createFactory("openai", "OpenAI")));

            // Then
            assertThat(recipient).isNull();
        }
    }

    @Nested
    @DisplayName("facts 테스트")
    class FactsTest {

        @Test
        @DisplayName("적은 칸만 ai.transfer.* 사실로 내고 학습 사용은 not-used·used로 적는다")
        void facts_configured_areWrittenWithPrefix() {
            // Given
            Map<String, String> transfer = createCompleteTransfer();
            transfer.put("training", "used");
            transfer.put("training-note", "공급자 설정 화면에서 학습 사용을 끌 수 있다");
            transfer.put("contact", " ");
            AiProperties properties = createProperties(transfer);

            // When
            List<PolicyFact> facts = AiTransferFacts.facts(properties, "Anthropic, PBC");

            // Then
            assertThat(facts).containsExactly(PolicyFact.of("ai.transfer.recipient", "Anthropic, PBC"), PolicyFact.of(
                    "ai.transfer.country", "미국"), PolicyFact.of("ai.transfer.retention", "입력 후 30일 보관 뒤 삭제"),
                    PolicyFact.of("ai.transfer.training", "used"), PolicyFact.of("ai.transfer.training-note",
                            "공급자 설정 화면에서 학습 사용을 끌 수 있다"));
        }
    }
}
