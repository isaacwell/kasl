package dev.isaacwell.kasl.mail.internal;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import org.springframework.core.env.Environment;

/**
 * 메일 영역이 쓰는 설정을 풀어 검증한 값.
 *
 * @param from
 *            발신 주소
 * @param host
 *            사이트 주소의 호스트. 사이트 이름을 정하지 않은 사이트의 메일 표시와 맺음말에 쓴다
 * @param outageThreshold
 *            메일 장애 상태로 보는 연속 실패 횟수
 * @param outageProbeInterval
 *            장애 상태에서 다시 보내 보게 허용하기까지의 시간
 * @param async
 *            링크가 든 메일을 다른 스레드에서 보낼지
 */
public record MailSettings(String from, String host, int outageThreshold,
        Duration outageProbeInterval, boolean async) {

    /** SMTP 서버 주소의 설정 이름. */
    public static final String SMTP_HOST_PROPERTY = "spring.mail.host";

    private static final String DEVELOPMENT_HOST = "localhost";

    /**
     * 설정에서 값을 푼다.
     *
     * @throws IllegalStateException
     *             운영 환경에 메일 설정이 없을 때. 보안 알림을 보낼 수 없으므로 앱이 시작하지 않는다
     */
    public static MailSettings from(KaslProperties properties, Environment environment) {
        KaslProperties.Mail mail = properties.mail();
        if (properties.environment() == KaslEnvironment.PRODUCTION) {
            String smtpHost = environment.getProperty(SMTP_HOST_PROPERTY);
            if (smtpHost == null || smtpHost.isBlank()) {
                throw new IllegalStateException(
                        "메일 설정이 없습니다: spring.mail.host(SMTP 서버, AWS SES는 SES의 SMTP 주소)가 필요합니다. 초대와 보안 알림을 보낼 수 없으면 시작하지 않습니다");
            }
        }
        URI baseUrl = properties.site()
                .baseUrl();
        String host = baseUrl == null || baseUrl.getHost() == null
                ? DEVELOPMENT_HOST
                : baseUrl.getHost()
                        .toLowerCase(Locale.ROOT);
        String configuredFrom = mail.from();
        String from = configuredFrom != null && !configuredFrom.isBlank()
                ? configuredFrom
                : "no-reply@" + (host.startsWith("www.") ? host.substring("www.".length()) : host);
        return new MailSettings(from, host, mail.outageThreshold(), mail.outageProbeInterval(),
                mail.async());
    }
}
