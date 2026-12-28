package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.autoconfigure.internal.OutboundConnectToPostProcessor;
import dev.isaacwell.kasl.outbound.OutboundTarget;
import dev.isaacwell.kasl.outbound.OutboundTargetProvider;
import dev.isaacwell.kasl.outbound.internal.OutboundProbe;
import dev.isaacwell.kasl.outbound.internal.OutboundProperties;
import dev.isaacwell.kasl.outbound.internal.OutboundReviewAlertType;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 바깥 연결의 자동 구성.
 *
 * <ul>
 * <li>고정 포트 목적지(PostgreSQL, SMTP)에 연결할 주소만 바꾸는 설정({@code kasl.outbound.connect-to})을 DB 연결과 메일 발송에 넣는다. 설정이 비어 있으면 아무것도
 * 바꾸지 않는다. 인증서 확인을 끄거나 바꾸는 방식은 쓰지 않는다.
 * <li>앱 시작 점검: 웹 서버가 뜨는 운영 환경의 앱이 시작을 마치면 설정에서 아는 바깥 목적지({@link OutboundTargetProvider})에 짧게 이어 보고, 닿지 않으면 점검 알림을 낸다(닿을
 * 때까지 다시 이어 본다). 시작은 막지 않는다. 개발 환경과 테스트에서는 이어 보지 않는다(바깥으로 나가지 않게).
 * </ul>
 */
@AutoConfiguration(after = KaslCoreAutoConfiguration.class)
@EnableConfigurationProperties(OutboundProperties.class)
class KaslOutboundAutoConfiguration {

    /** 목적지 하나의 연결 시간 제한. */
    static final Duration PROBE_TIMEOUT = Duration.ofSeconds(5);

    /** 닿지 않은 목적지에 다시 이어 보는 간격. */
    static final Duration PROBE_RETRY_INTERVAL = Duration.ofMinutes(5);

    /** 목적지 "메일 서버"의 이름(메시지 키). */
    static final String MAIL_LABEL = "kasl.review.alert.outbound-unreachable.target.mail";

    /** 목적지 "캐시 퍼지 API"의 이름(메시지 키). */
    static final String CACHE_PURGE_LABEL = "kasl.review.alert.outbound-unreachable.target.cache-purge";

    @Bean
    static BeanPostProcessor kaslOutboundConnectTo(Environment environment) {
        return new OutboundConnectToPostProcessor(environment);
    }

    /**
     * 코어가 아는 바깥 목적지: 메일 서버({@code spring.mail.host}, 포트가 없으면 25)와 Cloudflare 캐시 퍼지 API.
     */
    @Bean
    OutboundTargetProvider kaslCoreOutboundTargets(KaslProperties properties, Environment environment) {
        return () -> {
            List<OutboundTarget> targets = new ArrayList<>();
            String mailHost = environment.getProperty("spring.mail.host");
            if (mailHost != null && !mailHost.isBlank()) {
                targets.add(new OutboundTarget(MAIL_LABEL, mailHost.strip(),
                        environment.getProperty("spring.mail.port", Integer.class, 25)));
            }
            if (properties.cachePurge()
                    .provider() == KaslProperties.CachePurgeProvider.CLOUDFLARE) {
                targets.add(OutboundTarget.of(CACHE_PURGE_LABEL, properties.cachePurge()
                        .cloudflare()
                        .apiBaseUrl()));
            }
            return targets;
        };
    }

    /**
     * 앱 시작 점검. 웹 서버가 뜨는 앱 모드에만 둔다(서버 명령·스키마 변경에서는 이어 보지 않는다).
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class StartupProbeConfiguration {

        @Bean
        OutboundProbe kaslOutboundProbe(ObjectProvider<OutboundTargetProvider> providers,
                OutboundProperties outbound) {
            return new OutboundProbe(providers.orderedStream()
                    .toList(), outbound.socketFactory(), PROBE_TIMEOUT);
        }

        @Bean
        ReviewAlertProvider kaslOutboundReviewAlerts(OutboundProbe probe, MessageSource messages) {
            return ReviewAlertProvider.of(OutboundReviewAlertType.class, () -> probe.reviewAlerts(messages));
        }

        /** 목적지의 이름이 문구 사전에 있고 주소를 읽을 수 있는지 시작할 때 본다(모든 환경. 이어 보지는 않는다). */
        @Bean
        SmartInitializingSingleton kaslOutboundTargetCheck(OutboundProbe probe, MessageSource messages) {
            return () -> probe.verify(messages);
        }

        /**
         * 시작을 마친 뒤 따로 이어 본다(시작을 늦추지도 막지도 않는다). 운영 환경에서만.
         */
        @Bean
        ApplicationListener<ApplicationReadyEvent> kaslOutboundStartupProbe(OutboundProbe probe,
                KaslProperties properties) {
            return event -> {
                if (properties.environment() == KaslEnvironment.PRODUCTION) {
                    probe.start(PROBE_RETRY_INTERVAL);
                }
            };
        }
    }
}
