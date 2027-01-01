package dev.isaacwell.kasl.commerce.internal.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/** 다음 회차를 지금 결제하는 확인용 처리의 허용 조건. */
class DevelopmentActionsTest {

    @ParameterizedTest
    @CsvSource({"production, false", "development, true"})
    @DisplayName("다음 회차의 결제와 통지를 지금 실행하는 처리는 운영 환경에 없다")
    void developmentActions_environment_isDeniedInProduction(String environment, boolean expected) {
        // Given
        KaslProperties properties = new Binder(new MapConfigurationPropertySource(Map.of("kasl.environment",
                environment)))
                .bindOrCreate("kasl", KaslProperties.class);

        // When & Then
        assertThat(SubscriptionBeans.developmentActions(properties)).isEqualTo(expected);
    }
}
