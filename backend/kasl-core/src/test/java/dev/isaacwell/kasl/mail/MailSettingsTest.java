package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.mail.internal.MailSettings;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

/**
 * 메일 설정의 검증: 운영 환경에서 메일을 보낼 수 없는 설정이면 시작하지 않는다.
 */
class MailSettingsTest {

    private static MockEnvironment createEnvironment(String kaslEnvironment) {
        return new MockEnvironment().withProperty("kasl.environment", kaslEnvironment)
                .withProperty("kasl.site.code", "demo")
                .withProperty("kasl.site.base-url", "https://www.example.org");
    }

    private static KaslProperties createProperties(MockEnvironment environment) {
        return Binder.get(environment)
                .bindOrCreate("kasl", KaslProperties.class);
    }

    @Nested
    @DisplayName("from 테스트")
    class FromTest {

        @Test
        @DisplayName("운영 환경에 SMTP 서버 설정이 없으면 시작을 거부한다")
        void from_productionWithoutSmtpHost_fails() {
            // Given
            MockEnvironment environment = createEnvironment("production");
            KaslProperties properties = createProperties(environment);

            // When & Then
            assertThatThrownBy(() -> MailSettings.from(properties, environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("spring.mail.host");
        }

        @Test
        @DisplayName("운영 환경에 SMTP 서버 설정이 있으면 시작한다")
        void from_productionWithSmtpHost_succeeds() {
            // Given
            MockEnvironment environment = createEnvironment("production").withProperty("spring.mail.host",
                    "email-smtp.ap-northeast-2.amazonaws.com");
            KaslProperties properties = createProperties(environment);

            // When
            MailSettings settings = MailSettings.from(properties, environment);

            // Then
            assertThat(settings.host()).isEqualTo("www.example.org");
        }

        @Test
        @DisplayName("발신 주소를 적지 않으면 사이트 도메인의 no-reply 주소다(www는 뗀다)")
        void from_withoutFromAddress_usesNoReplyAtSiteDomain() {
            // Given
            MockEnvironment environment = createEnvironment("development");
            KaslProperties properties = createProperties(environment);

            // When
            MailSettings settings = MailSettings.from(properties, environment);

            // Then
            assertThat(settings.from()).isEqualTo("no-reply@example.org");
        }
    }
}
