package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 개발용 비밀 값을 운영 환경에서 막는 검사. 비교하는 값은 테스트용으로 지어낸 글이다.
 */
class DevelopmentSecretsTest {

    private static final String PROPERTY = "kasl.test.secret";

    private static final String DEVELOPMENT_VALUE = "development-only-value-for-test-0123456789";

    @Nested
    @DisplayName("rejectInProduction 테스트")
    class RejectInProductionTest {

        @Test
        @DisplayName("운영 환경에서 설정값이 개발용 값과 같으면 시작을 막고 오류 문장에는 설정 이름만 넣는다")
        void rejectInProduction_productionWithDevelopmentValue_throws() {
            // When, Then
            assertThatThrownBy(() -> DevelopmentSecrets.rejectInProduction(KaslEnvironment.PRODUCTION, PROPERTY,
                    DEVELOPMENT_VALUE, DEVELOPMENT_VALUE)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(PROPERTY)
                    .hasMessageNotContaining(DEVELOPMENT_VALUE);
        }

        @Test
        @DisplayName("개발 환경에서는 개발용 값을 받는다")
        void rejectInProduction_developmentWithDevelopmentValue_passes() {
            // When, Then
            assertThatCode(() -> DevelopmentSecrets.rejectInProduction(KaslEnvironment.DEVELOPMENT, PROPERTY,
                    DEVELOPMENT_VALUE, DEVELOPMENT_VALUE)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("운영 환경에서 다른 값이나 설정이 없는 것은 여기서 막지 않는다(없는 것은 기능의 검사가 막는다)")
        void rejectInProduction_productionWithOtherOrMissingValue_passes() {
            // When, Then
            assertThatCode(() -> {
                DevelopmentSecrets.rejectInProduction(KaslEnvironment.PRODUCTION, PROPERTY,
                        DEVELOPMENT_VALUE + "-changed", DEVELOPMENT_VALUE);
                DevelopmentSecrets.rejectInProduction(KaslEnvironment.PRODUCTION, PROPERTY, null, DEVELOPMENT_VALUE);
            }).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("sameValue 테스트")
    class SameValueTest {

        @Test
        @DisplayName("길이가 달라도 내용이 다르면 다르다고 하고, 같은 글만 같다고 한다")
        void sameValue_variousValues_comparesContent() {
            // When
            String result = DevelopmentSecrets.sameValue(DEVELOPMENT_VALUE, DEVELOPMENT_VALUE) + " "
                    + DevelopmentSecrets.sameValue(DEVELOPMENT_VALUE, DEVELOPMENT_VALUE.substring(1)) + " "
                    + DevelopmentSecrets.sameValue(DEVELOPMENT_VALUE, DEVELOPMENT_VALUE.toUpperCase(Locale.ROOT));

            // Then
            assertThat(result).isEqualTo("true false false");
        }
    }
}
