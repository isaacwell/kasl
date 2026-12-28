package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.sales.internal.BusinessInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 사업자 정보의 값 검사. */
class BusinessInfoTest {

    @Nested
    @DisplayName("validRegistrationNumber 테스트")
    class ValidRegistrationNumberTest {

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"123-45-67891, true", "1234567891, true", "123-45-67892, false", "123-45-6789, false",
                "123_45_67891, false", "000-00-00001, false"})
        @DisplayName("10자리이고 검증 숫자가 맞을 때만 받는다. 붙임표는 있어도 없어도 된다")
        void validRegistrationNumber_value_checksDigit(String value, boolean expected) {
            // When / Then
            assertThat(BusinessInfo.validRegistrationNumber(value)).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("configuredHostingProvider 테스트")
    class ConfiguredHostingProviderTest {

        @Test
        @DisplayName("운영 환경에서 호스팅서비스 제공자가 없으면 무엇을 적는지 알리고 시작을 막는다")
        void configuredHostingProvider_missingInProduction_throws() {
            // When / Then
            assertThatThrownBy(() -> BusinessInfo.configuredHostingProvider(" ", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContainingAll("kasl.legal.sales.hosting-provider가 없습니다", "시행령 제11조의4");
        }

        @Test
        @DisplayName("개발 환경에서는 없어도 되고, 있으면 앞뒤 공백을 뗀다")
        void configuredHostingProvider_development_isOptional() {
            // When / Then
            assertThat(BusinessInfo.configuredHostingProvider(null, false)).isNull();
            assertThat(BusinessInfo.configuredHostingProvider(" 견본호스팅 ", true)).isEqualTo("견본호스팅");
        }
    }
}
