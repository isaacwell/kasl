package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.ComplianceCheckProvider;
import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.compliance.internal.ComplianceViolationException;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.lang.reflect.Modifier;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.util.ClassUtils;

class KaslCoreAutoConfigurationTest {

    private static ApplicationContextRunner createRunner() {
        return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(KaslCoreAutoConfiguration.class));
    }

    @Nested
    @DisplayName("앱 컨텍스트 테스트")
    @KaslIntegrationTest(classes = TestApplication.class)
    class ApplicationContextTest {

        @Autowired
        private ApplicationContext applicationContext;

        @Autowired
        private JdbcClient jdbcClient;

        @Autowired
        private Clock clock;

        @Autowired
        private Environment environment;

        @Test
        @DisplayName("테스트 앱은 스키마 소유자가 아니라 app 계정으로 DB에 접속한다")
        void dataSource_integrationTest_connectsAsApp() {
            // Given
            String sql = "SELECT current_user";

            // When
            String currentUser = jdbcClient.sql(sql)
                    .query((result, rowNumber) -> result.getString(1))
                    .single();

            // Then
            assertThat(currentUser).isEqualTo("app");
        }

        @Test
        @DisplayName("패키지 공개인 자동 구성도 Spring Boot가 AutoConfiguration.imports의 이름으로 올린다")
        void autoConfigurations_packagePrivate_areLoadedFromImports() {
            // Given
            List<String> packagePrivate = ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader())
                    .getCandidates()
                    .stream()
                    .filter(name -> name.startsWith("dev.isaacwell.kasl."))
                    .filter(name -> !Modifier.isPublic(ClassUtils.resolveClassName(name, getClass().getClassLoader())
                            .getModifiers()))
                    // 유료 판매를 켠 사이트에서만 올라온다
                    .filter(name -> !name.equals(KaslSalesAutoConfiguration.class.getName()))
                    .toList();

            // When
            List<String> loaded = packagePrivate.stream()
                    .filter(applicationContext::containsBean)
                    .toList();

            // Then
            assertThat(packagePrivate).contains(KaslWebAutoConfiguration.class.getName(),
                    KaslStatusAutoConfiguration.class.getName());
            assertThat(loaded).isEqualTo(packagePrivate);
        }

        @Test
        @DisplayName("테스트 DB는 PostgreSQL 18이다")
        void dataSource_integrationTest_isPostgres18() {
            // Given
            String sql = "SHOW server_version_num";

            // When
            String version = jdbcClient.sql(sql)
                    .query((result, rowNumber) -> result.getString(1))
                    .single();

            // Then
            assertThat(version).startsWith("18");
        }

        @Test
        @DisplayName("통합 테스트에서는 Clock 빈이 테스트가 옮길 수 있는 시계로 바뀐다")
        void clock_integrationTest_isMutableClock() {
            // Given & When
            Clock bean = clock;

            // Then
            assertThat(bean).isInstanceOf(MutableClock.class);
        }

        @Test
        @DisplayName("사이트가 따로 설정하지 않아도 JPA 기본 스키마는 site다")
        void defaults_noSiteConfiguration_setsHibernateDefaultSchemaToSite() {
            // Given
            String key = "spring.jpa.properties.hibernate.default_schema";

            // When
            String value = environment.getProperty(key);

            // Then
            assertThat(value).isEqualTo("site");
        }

        @Test
        @DisplayName("사이트가 따로 설정하지 않아도 open-in-view는 꺼져 있다")
        void defaults_noSiteConfiguration_disablesOpenInView() {
            // Given
            String key = "spring.jpa.open-in-view";

            // When
            String value = environment.getProperty(key);

            // Then
            assertThat(value).isEqualTo("false");
        }

        @Test
        @DisplayName("사이트가 따로 설정하지 않아도 Hibernate는 테이블을 만들거나 고치지 않는다")
        void defaults_noSiteConfiguration_disablesDdlAuto() {
            // Given
            String key = "spring.jpa.hibernate.ddl-auto";

            // When
            String value = environment.getProperty(key);

            // Then
            assertThat(value).isEqualTo("none");
        }
    }

    @Nested
    @DisplayName("휴지통 보관 기간 검사 테스트")
    class TrashRetentionTest {

        @Test
        @DisplayName("하루보다 짧으면 시작하지 않는다(1m은 1분이다)")
        void retention_shorterThanDay_fails() {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo",
                    "kasl.trash.retention=1m");

            // When & Then
            runner.run(context -> assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining("trash.retention"));
        }

        @Test
        @DisplayName("하루는 받는다")
        void retention_oneDay_starts() {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo",
                    "kasl.trash.retention=1d");

            // When & Then
            runner.run(context -> assertThat(context.getBean(KaslProperties.class)
                    .trash()
                    .retention()).isEqualTo(Duration.ofDays(1)));
        }
    }

    @Nested
    @DisplayName("clock 테스트")
    class ClockTest {

        @Test
        @DisplayName("다른 Clock 빈이 없으면 UTC 시스템 시계를 등록한다")
        void clock_noOtherClockBean_registersSystemUtc() {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo");

            // When & Then
            runner.run(context -> assertThat(context.getBean(Clock.class)
                    .getZone()).isEqualTo(ZoneOffset.UTC));
        }

        @Test
        @DisplayName("사이트나 테스트가 Clock 빈을 등록하면 그 시계를 쓴다")
        void clock_userClockBean_backsOff() {
            // Given
            MutableClock userClock = new MutableClock();
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo")
                    .withBean(Clock.class, () -> userClock);

            // When & Then
            runner.run(context -> assertThat(context.getBean(Clock.class)).isSameAs(userClock));
        }
    }

    @Nested
    @DisplayName("설정 검증 테스트")
    class PropertiesValidationTest {

        @Test
        @DisplayName("사이트 코드가 없으면 시작하지 않는다")
        void properties_missingSiteCode_failsToStart() {
            // Given
            ApplicationContextRunner runner = createRunner();

            // When & Then
            runner.run(context -> assertThat(context).hasFailed());
        }

        @ParameterizedTest
        @ValueSource(strings = {"Demo-Site", "demo_site"})
        @DisplayName("DB 이름이나 컨테이너의 호스트 이름으로 쓸 수 없는 사이트 코드면 시작하지 않는다")
        void properties_invalidSiteCode_failsToStart(String code) {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=" + code);

            // When & Then
            runner.run(context -> assertThat(context).hasFailed());
        }

        @Test
        @DisplayName("올바른 사이트 코드면 설정을 읽어 시작한다")
        void properties_validSiteCode_binds() {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo");

            // When & Then
            runner.run(context -> assertThat(context.getBean(KaslProperties.class)
                    .site()
                    .requiredCode()).isEqualTo("demo"));
        }

        @Test
        @DisplayName("모드를 주지 않으면 앱 모드이고 스키마 변경 계정은 migrator, 잠금 대기 한도는 5초다")
        void properties_defaults_useAppModeAndMigratorAccount() {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo");

            // When & Then
            runner.run(context -> assertThat(context.getBean(KaslProperties.class))
                    .extracting(KaslProperties::mode, properties -> properties.migrate()
                            .resolvedUsername(properties.db()
                                    .roles()),
                            properties -> properties.migrate()
                                    .lockTimeout()
                                    .toSeconds())
                    .containsExactly(KaslMode.APP, "migrator", 5L));
        }

        @Test
        @DisplayName("역할 이름의 접두어를 정하면 스키마 변경 계정은 접두어를 붙인 migrator다")
        void properties_rolePrefix_prefixesMigratorAccount() {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo",
                    "kasl.db.role-prefix=demo_");

            // When & Then
            runner.run(context -> {
                KaslProperties properties = context.getBean(KaslProperties.class);
                assertThat(properties.migrate()
                        .resolvedUsername(properties.db()
                                .roles()))
                        .isEqualTo("demo_migrator");
            });
        }

        @Test
        @DisplayName("역할 이름의 접두어가 밑줄로 끝나지 않으면 앱이 시작하지 않는다")
        void properties_badRolePrefix_failsToStart() {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo",
                    "kasl.db.role-prefix=Demo");

            // When & Then
            runner.run(context -> assertThat(context).hasFailed());
        }

        @Test
        @DisplayName("스키마 변경 설정을 글자로 바꿔도 비밀번호는 드러나지 않는다")
        void properties_migrateToString_hidesPassword() {
            // Given
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo",
                    "kasl.migrate.password=top-secret-value");

            // When & Then
            runner.run(context -> assertThat(context.getBean(KaslProperties.class)
                    .toString()).doesNotContain("top-secret-value"));
        }
    }

    @Nested
    @DisplayName("complianceValidator 테스트")
    class ComplianceValidatorTest {

        @Test
        @DisplayName("법정 기준보다 느슨한 설정을 내놓는 기능이 있으면 앱이 시작하지 않는다")
        void complianceValidator_violatingProvider_failsToStart() {
            // Given
            ComplianceCheckProvider provider = () -> List
                    .of(ComplianceCheck.atMost("kasl.auth.login-failure-limit", "R-SAFE 제5조 ⑥", 10,
                            SecurityBaseline.LOGIN_FAILURE_LIMIT));
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo")
                    .withBean(ComplianceCheckProvider.class, () -> provider);

            // When & Then
            runner.run(context -> assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(ComplianceViolationException.class));
        }

        @Test
        @DisplayName("법정 기준을 지키는 설정만 있으면 앱이 시작한다")
        void complianceValidator_satisfiedProvider_starts() {
            // Given
            ComplianceCheckProvider provider = () -> List
                    .of(ComplianceCheck.atMost("kasl.auth.login-failure-limit", "R-SAFE 제5조 ⑥", 5,
                            SecurityBaseline.LOGIN_FAILURE_LIMIT));
            ApplicationContextRunner runner = createRunner().withPropertyValues("kasl.site.code=demo")
                    .withBean(ComplianceCheckProvider.class, () -> provider);

            // When & Then
            runner.run(context -> assertThat(context).hasNotFailed());
        }
    }
}
