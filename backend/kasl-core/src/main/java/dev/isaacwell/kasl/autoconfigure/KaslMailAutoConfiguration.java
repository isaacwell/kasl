package dev.isaacwell.kasl.autoconfigure;

import java.util.Optional;

import dev.isaacwell.kasl.mail.internal.MailAttachmentLoader;

import dev.isaacwell.kasl.files.FileVault;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailSender;
import dev.isaacwell.kasl.mail.MailTestSends;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.mail.internal.MailSettings;
import dev.isaacwell.kasl.mail.internal.SmtpMailSender;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.security.RequiredSecretProvider;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 메일 발송의 자동 구성 ({@code docs/environment/roles/mail.md}).
 *
 * <p>
 * DB가 있는 모든 모드에서 켜진다. 서버 명령({@code issue-reset-link})도 알림 메일을 발송 대기에 넣기 때문이다. 넣은 메일은 앱의 예약 작업이 보낸다.
 *
 * <ul>
 * <li>SMTP로 보낸다({@code spring.mail.*}, AWS SES는 SES의 SMTP 접속). {@code spring.mail.host}가 없으면 시작하지 않는다. 운영 환경에서는 SMTP 자격
 * 증명도 꼭 있어야 하는 비밀 값으로 등록한다.
 * <li>개발 PC도 같은 길로 보낸다: 개발용 컨테이너의 메일 수신(mailpit)이 받아 화면으로 보이고 밖으로 내보내지 않는다. 그 주소는 개발용 컨테이너의 상태 파일이 알린다.
 * <li>사이트나 테스트가 {@link MailSender} 빈을 직접 등록하면 그것을 쓴다({@code kasl-test}의 {@code CapturedMails}).
 * </ul>
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, KaslI18nAutoConfiguration.class,
        KaslAuditAutoConfiguration.class, KaslRateLimitAutoConfiguration.class,
        MailSenderAutoConfiguration.class}, before = KaslAuthAutoConfiguration.class)
@ConditionalOnBean({AuditLog.class, JdbcClient.class, PlatformTransactionManager.class})
public class KaslMailAutoConfiguration {

    /**
     * 메일 설정. 운영 환경에서 메일을 보낼 수 없는 설정이면 여기서 시작을 막는다.
     */
    @Bean
    MailSettings mailSettings(KaslProperties properties, Environment environment) {
        return MailSettings.from(properties, environment);
    }

    /**
     * SMTP 발송. 다른 {@link MailSender} 빈(테스트용, 사이트가 등록한 것)이 없을 때 쓴다.
     */
    @Bean
    @ConditionalOnMissingBean(MailSender.class)
    MailSender smtpMailSender(MailSettings settings, ObjectProvider<JavaMailSender> javaMailSender) {
        JavaMailSender sender = javaMailSender.getIfAvailable();
        if (sender == null) {
            throw new IllegalStateException(
                    "SMTP 접속 설정(spring.mail.host)이 없어 메일을 보낼 수 없습니다. 개발 PC에서는 ./kasl start --no-app으로 개발용 컨테이너를 실행하고, 알려 주는 환경 변수 파일의 값을 앱에 주세요");
        }
        if (sender instanceof JavaMailSenderImpl smtp) {
            limitWaiting(smtp);
        }
        return new SmtpMailSender(sender, settings.from());
    }

    /**
     * 응답하지 않는 메일 서버를 끝없이 기다리지 않게 한다(메일 라이브러리의 기본값은 제한 없음). 한 통이 멈춰 있으면 뒤의 메일이 모두 밀리고, 예약 작업의 잠금이 풀려 다른 앱이 같은 메일을 또 보낼 수
     * 있다. 사이트가 {@code spring.mail.properties.*}로 정한 값은 그대로 둔다.
     */
    private static void limitWaiting(JavaMailSenderImpl sender) {
        String protocol = sender.getProtocol();
        String prefix = "mail." + (protocol == null ? JavaMailSenderImpl.DEFAULT_PROTOCOL : protocol) + ".";
        Properties properties = sender.getJavaMailProperties();
        properties.putIfAbsent(prefix + "connectiontimeout", "10000");
        properties.putIfAbsent(prefix + "timeout", "60000");
        properties.putIfAbsent(prefix + "writetimeout", "60000");
    }

    /**
     * SMTP 자격 증명은 운영 환경에서 꼭 있어야 한다({@code docs/environment/README.md}).
     */
    @Bean
    RequiredSecretProvider mailRequiredSecrets() {
        return () -> List.of(new RequiredSecret("spring.mail.username", "메일 발송(SMTP)의 사용자 이름. AWS SES는 SMTP 자격 증명"),
                new RequiredSecret("spring.mail.password", "메일 발송(SMTP)의 비밀번호. AWS SES는 SMTP 자격 증명"));
    }

    @Bean
    MailHealth mailHealth(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, AuditLog auditLog,
            Clock clock, MailSettings settings) {
        return new MailHealth(jdbcClient, transactionManager, auditLog, clock, settings.outageThreshold(),
                settings.outageProbeInterval());
    }

    @Bean
    MailOutbox mailOutbox(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, MailSender sender,
            MailHealth health, AuditLog auditLog, ServerKeys serverKeys, Clock clock, MailSettings settings,
            ObjectProvider<FileVault> vaults) {
        // 첨부는 보낼 때 암호화 보관에서 푼다. 암호화 보관이 없는 앱이면 붙일 파일이 없는 것으로 본다
        MailAttachmentLoader attachments = (vaultId, kind) -> {
            FileVault vault = vaults.getIfAvailable();
            return vault == null ? Optional.empty() : vault.attachment(vaultId, kind);
        };
        return new MailOutbox(jdbcClient, transactionManager, sender, health, auditLog,
                new KeyedHasher(serverKeys, MailOutbox.RECIPIENT_KEY_PURPOSE), clock, settings.async(), attachments);
    }

    /**
     * 메일 만들기. 설정 저장소는 메일을 만들 때 찾는다: 사이트 이름의 지금 값을 읽고, 시작할 때 메일과 설정의 빈이 서로 기다리지 않는다.
     */
    @Bean
    MailComposer mailComposer(MessageSource messages, MailSettings mailSettings, ObjectProvider<Settings> settings) {
        return new MailComposer(messages, mailSettings.host(), locale -> siteName(settings.getIfAvailable(), locale));
    }

    /** 그 언어의 사이트 이름. 비워 두었으면 기본 언어의 이름이다. */
    private static String siteName(@Nullable Settings settings, Locale locale) {
        if (settings == null) {
            return "";
        }
        String name = settings.get(SiteSettings.SITE_NAME, locale.toLanguageTag());
        return name.isBlank() ? settings.get(SiteSettings.SITE_NAME) : name;
    }

    /** 관리자가 보내는 메일의 미리보기와 테스트 발송. */
    @Bean
    @ConditionalOnBean(RateLimiter.class)
    MailTestSends mailTestSends(JdbcClient jdbcClient, MailComposer composer, MailOutbox outbox,
            RateLimiter rateLimiter, MailSettings mailSettings, Clock clock) {
        return new MailTestSends(jdbcClient, composer, outbox, rateLimiter, mailSettings.from(), clock);
    }

    /**
     * 운영 알림 메일({@code docs/environment/roles/monitoring.md}). 받는 사람은 {@code kasl.ops-alert.recipients}다.
     */
    @Bean
    OpsAlerts opsAlerts(MailOutbox outbox, MailComposer composer, KaslProperties properties) {
        return new OpsAlerts(outbox, composer, properties.opsAlert()
                .recipients());
    }
}
