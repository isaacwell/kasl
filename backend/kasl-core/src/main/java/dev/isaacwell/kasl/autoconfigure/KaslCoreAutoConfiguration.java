package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.autoconfigure.internal.BeanOverrideValidator;
import dev.isaacwell.kasl.autoconfigure.internal.OnSchedulingOffInProductionCondition;
import dev.isaacwell.kasl.autoconfigure.internal.UnknownSettingNames;
import dev.isaacwell.kasl.compliance.ComplianceCheckProvider;
import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.core.KaslApplication;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * KASL 코어의 자동 구성. 사이트 앱이 {@code kasl-core}를 의존성으로 넣으면 켜진다.
 *
 * <ul>
 * <li>{@code kasl.*} 설정을 읽고 검증한다. 감사 로그, 설정 저장소, 다시 적용 기록, 서버 명령, 예약 작업은 영역별 자동 구성({@code Kasl…AutoConfiguration})이
 * 맡는다.
 * <li>{@code dev.isaacwell.kasl} 패키지를 자동 구성 패키지에 더한다. 사이트의 패키지와 함께 코어와 선택 모듈의 JPA 엔티티·리포지토리가 스캔된다. 사이트가
 * {@code @EntityScan}이나 {@code @EnableJpaRepositories}를 직접 쓰면 이 기본값이 꺼지므로 쓰지 않는다.
 * <li>JPA 기본 스키마 {@code site}, {@code open-in-view} 끔, DDL 자동 생성 끔 같은 기본 속성은
 * {@code KaslDefaultsEnvironmentPostProcessor}가 넣는다.
 * </ul>
 */
@AutoConfiguration
@AutoConfigurationPackage(basePackages = "dev.isaacwell.kasl")
@EnableConfigurationProperties(KaslProperties.class)
public class KaslCoreAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(KaslCoreAutoConfiguration.class);

    /**
     * 앱 컨텍스트가 {@code migrate} 모드로 뜨는 것을 막는다.
     *
     * <p>
     * {@code migrate} 모드는 {@link KaslApplication}이 사이트의 빈을 만들지 않는 별도 컨텍스트로 실행한다. 이 자동 구성이 {@code migrate} 설정을 봤다면
     * {@link KaslApplication}을 거치지 않았거나 모드를 설정 파일에 적은 것이다. 그대로 두면 스키마 변경 없이 앱이 떠 버린다.
     */
    KaslCoreAutoConfiguration(KaslProperties properties, Environment environment) {
        if (properties.mode() == KaslMode.MIGRATE || properties.mode() == KaslMode.MIGRATE_REPAIR) {
            throw new IllegalStateException(
                    "kasl.mode=" + (properties.mode() == KaslMode.MIGRATE ? "migrate" : "migrate-repair")
                            + "는 명령줄 인자나 환경 변수로 주고, main에서 KaslApplication.run(...)으로 시작해야 합니다");
        }
        // 서버 명령도 KaslApplication이 웹 서버 없이 띄운다. 그렇지 않은데 kasl.ops가 보이면 명령은 실행되지 않고 앱이 떠 버린다.
        String ops = properties.ops();
        boolean webServerOff = "none".equalsIgnoreCase(environment.getProperty("spring.main.web-application-type"));
        if (ops != null && !ops.isBlank() && !webServerOff) {
            throw new IllegalStateException(
                    "kasl.ops는 명령줄 인자로 주고, main에서 KaslApplication.run(...)으로 시작해야 합니다");
        }
        // 조건 보고 모드도 같다. 설정 파일에 적으면 보고 없이 앱이 떠 버린다.
        if (properties.mode() == KaslMode.CONDITIONS && !webServerOff) {
            throw new IllegalStateException(
                    "kasl.mode=conditions는 명령줄 인자로 주고, main에서 KaslApplication.run(...)으로 시작해야 합니다");
        }
    }

    /**
     * 사이트가 덮어쓴 KASL 빈을 시작할 때 본다: 목록({@link OverridableBeans}) 밖이면 경고, 보안 빈이면 시작하지 않는다.
     */
    @Bean
    static BeanOverrideValidator kaslBeanOverrideValidator(ConfigurableListableBeanFactory beanFactory) {
        return new BeanOverrideValidator(beanFactory);
    }

    /**
     * {@code kasl.} 아래에 KASL과 설치한 모듈이 모르는 이름이 있으면 시작하지 않는다. 환경 변수의 모르는 이름은 운영 환경에서 경고 로그로 알린다.
     */
    @Bean
    static UnknownSettingNames kaslUnknownSettingNames(ApplicationContext context,
            ObjectProvider<KnownSettingPrefixes> prefixes) {
        return new UnknownSettingNames(context, prefixes);
    }

    /**
     * 운영 환경의 웹 앱이 예약 작업을 끈 채 시작하면 로그로 알린다. 시작은 막지 않는다: 여러 인스턴스 가운데 일부만 예약 작업을 돌리는 구성이 있다. 어느 인스턴스도 돌리지 않으면 점검 알림이 따로
     * 나온다.
     */
    @Configuration(proxyBeanMethods = false)
    @Conditional(OnSchedulingOffInProductionCondition.class)
    static class SchedulingOffWarningConfiguration {

        SchedulingOffWarningConfiguration() {
            log.warn("kasl.scheduling.enabled=false라 이 인스턴스는 예약 작업을 실행하지 않습니다. 보관 기간이 지난 자료의 삭제, 감사 기록 봉인, 예약 공개가 "
                    + "다른 인스턴스에서 돌고 있는지 확인하세요. 여러 인스턴스를 띄워도 작업은 한 번만 실행되므로 끌 필요가 없습니다");
        }
    }

    /**
     * 현재 시각의 출처. 코드에서 {@code Instant.now()}를 직접 부르지 않고 이 빈을 주입해 쓴다. 테스트는 다른 {@link Clock} 빈을 등록해 시간을 옮긴다.
     */
    @Bean
    @ConditionalOnMissingBean
    Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * 법정 값이나 KASL 보안 기준보다 느슨한 설정이 있으면 시작을 막고, 권장 값보다 느슨한 설정은 경고한다.
     */
    @Bean
    ComplianceValidator complianceValidator(ObjectProvider<ComplianceCheckProvider> providers) {
        return new ComplianceValidator(providers.orderedStream()
                .toList());
    }
}
