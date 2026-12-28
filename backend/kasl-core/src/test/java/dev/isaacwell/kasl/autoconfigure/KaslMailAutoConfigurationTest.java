package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.mail.MailSender;
import dev.isaacwell.kasl.mail.internal.MailSettings;
import dev.isaacwell.kasl.mail.internal.SmtpMailSender;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * 메일 발송의 자동 구성: 개발 PC도 운영과 같이 SMTP로만 보낸다.
 */
class KaslMailAutoConfigurationTest {

    private static final MailSettings SETTINGS = new MailSettings("no-reply@example.org", "localhost", 3,
            Duration.ofMinutes(10), true);

    @Nested
    @DisplayName("smtpMailSender 테스트")
    class SmtpMailSenderTest {

        @Test
        @DisplayName("SMTP 주소가 없으면 개발 환경이어도 시작하지 않고, 개발용 컨테이너를 실행하라고 알린다")
        void smtpMailSender_withoutJavaMailSender_failsWithAdvice() {
            // Given
            DefaultListableBeanFactory beans = new DefaultListableBeanFactory();

            // When & Then
            assertThatThrownBy(() -> new KaslMailAutoConfiguration().smtpMailSender(SETTINGS,
                    beans.getBeanProvider(JavaMailSender.class)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("spring.mail.host")
                    .hasMessageContaining("start --no-app");
        }

        @Test
        @DisplayName("SMTP 접속이 있으면 SMTP로 보낸다")
        void smtpMailSender_withJavaMailSender_usesSmtp() {
            // Given
            DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
            beans.registerSingleton("javaMailSender", new JavaMailSenderImpl());

            // When
            MailSender sender = new KaslMailAutoConfiguration().smtpMailSender(SETTINGS,
                    beans.getBeanProvider(JavaMailSender.class));

            // Then
            assertThat(sender).isInstanceOf(SmtpMailSender.class);
        }
    }
}
