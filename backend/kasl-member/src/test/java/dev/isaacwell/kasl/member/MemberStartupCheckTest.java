package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.compliance.internal.ComplianceViolationException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberProperties;
import dev.isaacwell.kasl.member.internal.PasswordHasher;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Period;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.MessageSource;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * 회원 모듈의 시작 검사: 운영 환경에서 페퍼나 사이트 주소가 없거나, 본인인증·세션·미이용 기간의 설정이 허용 범위를 벗어나면 앱이 뜨지 않는다.
 *
 * <p>
 * 페퍼로 쓰는 글자는 테스트용으로 지어낸 값이다.
 */
class MemberStartupCheckTest {

    private static final String TEST_PEPPER = "test-member-pepper-0123456789abcdef-not-real";

    private static KaslProperties createKaslProperties(String environment, boolean withBaseUrl) {
        Map<String, String> values = new HashMap<>();
        values.put("kasl.environment", environment);
        values.put("kasl.site.code", "startupcheck");
        if (withBaseUrl) {
            values.put("kasl.site.base-url", "https://www.example.org");
        }
        return bind(values, "kasl", KaslProperties.class);
    }

    private static MemberProperties createMemberProperties(Map<String, String> values) {
        return bind(values, "kasl.member", MemberProperties.class);
    }

    private static <T> T bind(Map<String, String> values, String prefix, Class<T> type) {
        return new Binder(new MapConfigurationPropertySource(values)).bindOrCreate(prefix, type);
    }

    @Nested
    @DisplayName("memberPasswordHasher 테스트")
    class MemberPasswordHasherTest {

        @Test
        @DisplayName("운영 환경에서 페퍼가 없으면 시작을 거부한다")
        void memberPasswordHasher_productionWithoutPepper_throws() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of());
            KaslProperties kasl = createKaslProperties("production", true);

            // When & Then
            assertThatThrownBy(() -> configuration.memberPasswordHasher(properties, kasl, new Argon2Hashing(1)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KaslMemberAutoConfiguration.PEPPER_PROPERTY);
        }

        @Test
        @DisplayName("개발 환경에서는 페퍼가 없어도 개발용 값으로 뜬다")
        void memberPasswordHasher_developmentWithoutPepper_usesDevelopmentPepper() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of());
            KaslProperties kasl = createKaslProperties("development", true);

            // When
            PasswordHasher hasher = configuration.memberPasswordHasher(properties, kasl, new Argon2Hashing(1));

            // Then
            assertThat(hasher).isNotNull();
        }

        @Test
        @DisplayName("운영 환경에서 페퍼가 코드의 개발용 값이면 시작을 거부하고 오류 문장에 값을 넣지 않는다")
        void memberPasswordHasher_productionWithDevelopmentPepper_throws() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.password-pepper",
                    KaslMemberAutoConfiguration.DEVELOPMENT_PEPPER));
            KaslProperties kasl = createKaslProperties("production", true);

            // When & Then
            assertThatThrownBy(() -> configuration.memberPasswordHasher(properties, kasl, new Argon2Hashing(1)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KaslMemberAutoConfiguration.PEPPER_PROPERTY)
                    .hasMessageNotContaining(KaslMemberAutoConfiguration.DEVELOPMENT_PEPPER);
        }

        @Test
        @DisplayName("개발 환경에서는 페퍼에 개발용 값을 적어도 뜬다")
        void memberPasswordHasher_developmentWithDevelopmentPepper_creates() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.password-pepper",
                    KaslMemberAutoConfiguration.DEVELOPMENT_PEPPER));
            KaslProperties kasl = createKaslProperties("development", true);

            // When
            PasswordHasher hasher = configuration.memberPasswordHasher(properties, kasl, new Argon2Hashing(1));

            // Then
            assertThat(hasher).isNotNull();
        }

        @Test
        @DisplayName("페퍼가 32자보다 짧으면 어느 환경에서든 시작을 거부한다")
        void memberPasswordHasher_shortPepper_throws() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.password-pepper", "too-short"));
            KaslProperties kasl = createKaslProperties("production", true);

            // When & Then
            assertThatThrownBy(() -> configuration.memberPasswordHasher(properties, kasl, new Argon2Hashing(1)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("32");
        }

        @Test
        @DisplayName("오류 문장에 페퍼의 값이 들어가지 않는다")
        void memberPasswordHasher_shortPepper_messageHasNoValue() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.password-pepper",
                    "short-pepper-value"));
            KaslProperties kasl = createKaslProperties("production", true);

            // When & Then
            assertThatThrownBy(() -> configuration.memberPasswordHasher(properties, kasl, new Argon2Hashing(1)))
                    .hasMessageNotContaining("short-pepper-value");
        }

        @Test
        @DisplayName("under-14가 guardian-consent(법정대리인 동의)여도 해시기를 만든다")
        void memberPasswordHasher_guardianConsent_creates() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.under-14", "guardian-consent",
                    "kasl.member.password-pepper", TEST_PEPPER));
            KaslProperties kasl = createKaslProperties("production", true);

            // When
            PasswordHasher hasher = configuration.memberPasswordHasher(properties, kasl, new Argon2Hashing(1));

            // Then
            assertThat(hasher).isNotNull();
        }

        private static void assertPreviousPepperRejected(String value, String reason) {
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.password-pepper", TEST_PEPPER,
                    "kasl.member.previous-peppers.20261224", value));
            KaslProperties kasl = createKaslProperties("production", true);
            assertThatThrownBy(() -> new KaslMemberAutoConfiguration().memberPasswordHasher(properties, kasl,
                    new Argon2Hashing(1))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.member.previous-peppers.20261224")
                    .hasMessageContaining(reason)
                    .satisfies(thrown -> assertThat(value.isEmpty() || !String.valueOf(thrown.getMessage())
                            .contains(value)).isTrue());
        }

        @Test
        @DisplayName("운영 환경에서 예전 페퍼가 비었거나 짧으면 설정 이름만 알리고 시작을 거부한다")
        void memberPasswordHasher_shortPreviousPepper_throwsWithoutValue() {
            // When & Then
            assertPreviousPepperRejected("", "32");
            assertPreviousPepperRejected("too-short-previous", "32");
        }

        @Test
        @DisplayName("운영 환경에서 예전 페퍼가 지금 페퍼와 같거나 개발용 값이면 설정 이름만 알리고 시작을 거부한다")
        void memberPasswordHasher_sameOrDevelopmentPreviousPepper_throwsWithoutValue() {
            // When & Then
            assertPreviousPepperRejected(TEST_PEPPER, "같은 값");
            assertPreviousPepperRejected(KaslMemberAutoConfiguration.DEVELOPMENT_PEPPER, "개발용");
        }

        @Test
        @DisplayName("설정을 글로 바꿔도 지금 페퍼와 예전 페퍼의 값이 나오지 않는다")
        void toString_withPeppers_masksValues() {
            // Given
            String previous = "test-previous-pepper-0123456789abcdef-not-real";
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.password-pepper", TEST_PEPPER,
                    "kasl.member.previous-peppers.20261224", previous));

            // When
            String text = properties.toString();

            // Then
            assertThat(text).contains("20261224")
                    .doesNotContain(TEST_PEPPER, previous);
        }
    }

    @Nested
    @DisplayName("memberRequiredSecrets 테스트")
    class MemberRequiredSecretsTest {

        @Test
        @DisplayName("페퍼를 운영 환경의 필수 비밀 값으로 등록한다")
        void memberRequiredSecrets_always_registersPepper() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();

            // When
            List<RequiredSecret> secrets = configuration.memberRequiredSecrets()
                    .requiredSecrets();

            // Then
            assertThat(secrets).extracting(RequiredSecret::property)
                    .contains(KaslMemberAutoConfiguration.PEPPER_PROPERTY);
        }
    }

    @Nested
    @DisplayName("memberMails 테스트")
    class MemberMailsTest {

        @Test
        @DisplayName("운영 환경에서 사이트 주소(kasl.site.base-url)가 없으면 시작을 거부한다")
        void memberMails_productionWithoutBaseUrl_throws() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            KaslProperties kasl = createKaslProperties("production", false);

            // When & Then
            assertThatThrownBy(() -> configuration.memberMails(mock(MailComposer.class), mock(MailOutbox.class), mock(
                    KaslLocales.class), mock(MessageSource.class), kasl,
                    new StaticListableBeanFactory()
                            .getBeanProvider(SocialLoginProvider.class)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.site.base-url");
        }
    }

    @Nested
    @DisplayName("memberUploadDomainCheck 테스트")
    class MemberUploadDomainCheckTest {

        /** 코어의 이미지 한도가 5MB인 사이트. */
        private static KaslProperties createCoreLimit() {
            return bind(Map.of("kasl.environment", "development", "kasl.site.code", "startupcheck",
                    "kasl.files.image-max-size", "5MB"), "kasl", KaslProperties.class);
        }

        @Test
        @DisplayName("회원 업로드를 켰는데 회원의 이미지 한도가 코어의 한도보다 크면 두 설정의 이름을 알리고 시작을 거부한다")
        void memberUploadDomainCheck_memberLimitLarger_throws() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.upload.enabled", "true",
                    "kasl.member.upload.image-max-size", "6MB"));

            // When & Then
            assertThatThrownBy(() -> configuration.memberUploadDomainCheck(properties, createCoreLimit()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.member.upload.image-max-size")
                    .hasMessageContaining("kasl.files.image-max-size");
        }

        @ParameterizedTest(name = "{0}={1}")
        @CsvSource({"kasl.member.upload.enabled, false, kasl.member.upload.enabled=true",
                "kasl.member.upload.documents.max-size, 101MB, kasl.files.document-max-size",
                "kasl.member.upload.documents.types, 'pdf,zip', zip"})
        @DisplayName("문서 업로드의 설정이 맞지 않으면 어느 설정을 수정할지 알리고 시작을 거부한다")
        void memberUploadDomainCheck_documentsMismatch_throws(String name, String value, String expected) {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            Map<String, String> values = new HashMap<>(Map.of("kasl.member.upload.enabled", "true",
                    "kasl.member.upload.image-max-size", "5MB", "kasl.member.upload.documents.enabled", "true"));
            values.put(name, value);
            MemberProperties properties = createMemberProperties(values);

            // When & Then
            assertThatThrownBy(() -> configuration.memberUploadDomainCheck(properties, createCoreLimit()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(expected);
        }

        @Test
        @DisplayName("두 한도가 같으면 시작한다")
        void memberUploadDomainCheck_sameLimit_passes() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.upload.enabled", "true",
                    "kasl.member.upload.image-max-size", "5MB"));

            // When & Then
            assertThatCode(() -> configuration.memberUploadDomainCheck(properties, createCoreLimit()))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("회원 업로드를 켜지 않은 사이트는 코어의 한도를 낮춰도 시작한다")
        void memberUploadDomainCheck_uploadOff_passes() {
            // Given
            KaslMemberAutoConfiguration configuration = new KaslMemberAutoConfiguration();
            MemberProperties properties = createMemberProperties(Map.of());

            // When & Then
            assertThatCode(() -> configuration.memberUploadDomainCheck(properties, createCoreLimit()))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("앱 시작 테스트")
    class ApplicationStartTest {

        /** 앱의 업로드 폴더와 내장 Tomcat 작업 폴더(KaslTestDatabase.commandLineArgs, 임시 폴더 검사). */
        @TempDir
        Path appTempDir;

        @Test
        @DisplayName("회원 업로드를 켰는데 media 도메인이 본 사이트의 하위 도메인이면 앱이 뜨지 않는다")
        void run_memberUploadWithSameSiteMediaDomain_failsToStart() {
            // Given
            List<String> args = new ArrayList<>(KaslPostgres.shared()
                    .database()
                    .commandLineArgs(appTempDir));
            args.removeIf(arg -> arg.startsWith("--kasl.site.base-url=") || arg.startsWith("--kasl.auth.rp-id="));
            args.add("--kasl.site.base-url=https://www.example.org");
            args.add("--kasl.auth.rp-id=example.org");
            args.add("--kasl.media.base-url=https://media.example.org");
            args.add("--kasl.member.upload.enabled=true");

            // When & Then
            assertThatThrownBy(() -> new SpringApplicationBuilder(MemberTestApplication.class).bannerMode(
                    Banner.Mode.OFF)
                    .run(args.toArray(String[]::new))).hasStackTraceContaining("같은 하위 도메인이 아니라 별도 도메인");
        }

    }

    @Nested
    @DisplayName("모르는 설정 이름 검사 테스트")
    class UnknownSettingNameTest {

        @TempDir
        private Path appTempDir;

        @Test
        @DisplayName("회원 모듈의 설정에 없는 이름이 있으면 그 이름을 알리고 앱이 시작하지 않는다")
        void run_unknownMemberSetting_failsToStart() {
            // Given
            List<String> args = new ArrayList<>(KaslPostgres.shared()
                    .database()
                    .commandLineArgs(appTempDir));
            args.add("--kasl.member.upload.max-file-size=5MB");

            // When & Then
            assertThatThrownBy(() -> new SpringApplicationBuilder(MemberTestApplication.class).bannerMode(
                    Banner.Mode.OFF)
                    .run(args.toArray(String[]::new))).hasStackTraceContaining(
                            "모르는 설정 이름이 있습니다: kasl.member.upload.max-file-size");
        }
    }

    @Nested
    @DisplayName("checkIdentitySettings 테스트")
    class CheckIdentitySettingsTest {

        @Test
        @DisplayName("본인인증을 쓰는 사이트가 CI 보관을 고르면 시작을 거부한다(CI 보관은 지원하지 않는다)")
        void checkIdentitySettings_storeCi_throws() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.identity.store", "DI,CI"));

            // When, Then
            assertThatThrownBy(() -> KaslMemberAutoConfiguration.checkIdentitySettings(properties.identity(),
                    KaslEnvironment.DEVELOPMENT)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("CI");
        }

        @Test
        @DisplayName("본인인증을 쓰는 운영 환경에서 DI의 HMAC 키가 없으면 시작을 거부한다")
        void checkIdentitySettings_productionWithoutKey_throws() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of());

            // When, Then
            assertThatThrownBy(() -> KaslMemberAutoConfiguration.checkIdentitySettings(properties.identity(),
                    KaslEnvironment.PRODUCTION)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KaslMemberAutoConfiguration.IDENTITY_KEY_PROPERTY);
        }

        @Test
        @DisplayName("운영 환경에서 DI의 HMAC 키가 코드의 개발용 값이면 시작을 거부하고 오류 문장에 값을 넣지 않는다")
        void checkDevelopmentIdentityKey_productionWithDevelopmentKey_throws() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.identity.di-hmac-key",
                    KaslMemberAutoConfiguration.DEVELOPMENT_IDENTITY_KEY));

            // When, Then
            assertThatThrownBy(() -> KaslMemberAutoConfiguration.checkDevelopmentIdentityKey(properties.identity(),
                    KaslEnvironment.PRODUCTION)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KaslMemberAutoConfiguration.IDENTITY_KEY_PROPERTY)
                    .hasMessageNotContaining(KaslMemberAutoConfiguration.DEVELOPMENT_IDENTITY_KEY);
        }

        @Test
        @DisplayName("개발 환경에서는 DI의 HMAC 키에 개발용 값을 적어도 통과한다")
        void checkDevelopmentIdentityKey_developmentWithDevelopmentKey_passes() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.identity.di-hmac-key",
                    KaslMemberAutoConfiguration.DEVELOPMENT_IDENTITY_KEY));

            // When, Then
            assertThatCode(() -> KaslMemberAutoConfiguration.checkDevelopmentIdentityKey(properties.identity(),
                    KaslEnvironment.DEVELOPMENT)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("운영 환경에서는 테스트 전용 업체 연동(testOnly)이면 시작을 거부하고, 개발 환경과 실제 연동은 받는다")
        void checkTestOnlyVerifiers_productionTestOnly_throws() {
            // Given
            IdentityVerifier testOnly = verifier("test-only", true);
            IdentityVerifier real = verifier("real", false);

            // When, Then
            assertThatThrownBy(() -> KaslMemberAutoConfiguration.checkTestOnlyVerifiers(List.of(real, testOnly),
                    KaslEnvironment.PRODUCTION)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("test-only");
            KaslMemberAutoConfiguration.checkTestOnlyVerifiers(List.of(testOnly), KaslEnvironment.DEVELOPMENT);
            KaslMemberAutoConfiguration.checkTestOnlyVerifiers(List.of(real), KaslEnvironment.PRODUCTION);
        }

        private static IdentityVerifier verifier(String provider, boolean testOnly) {
            return new IdentityVerifier() {

                @Override
                public String provider() {
                    return provider;
                }

                @Override
                public Optional<VerifiedIdentity> verify(String requestId, Map<String, String> response) {
                    return Optional.empty();
                }

                @Override
                public boolean testOnly() {
                    return testOnly;
                }
            };
        }

        @Test
        @DisplayName("기본 설정은 DI의 HMAC 값만 보관한다")
        void identity_defaultStore_isDiOnly() {
            // Given
            Map<String, String> values = Map.of();

            // When
            MemberProperties properties = createMemberProperties(values);

            // Then
            assertThat(properties.identity()
                    .store()).containsExactly(MemberProperties.IdentityItem.DI);
        }
    }

    @Nested
    @DisplayName("checkSessionSettings 테스트")
    class CheckSessionSettingsTest {

        @Test
        @DisplayName("기본값은 최대 유지 24시간, 로그인 유지 30일이고 시작을 막지 않는다")
        void checkSessionSettings_defaults_pass() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of());

            // When
            KaslMemberAutoConfiguration.checkSessionSettings(properties);

            // Then
            assertThat(List.of(properties.sessionMaxLifetime(), properties.keepLogin()
                    .validity())).containsExactly(Duration.ofHours(24), Duration.ofDays(30));
        }

        @Test
        @DisplayName("최대 유지 시간을 24시간보다 길게 두면 시작을 거부한다")
        void checkSessionSettings_maxLifetimeOverLimit_throws() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.session-max-lifetime", "PT25H"));

            // When & Then
            assertThatThrownBy(() -> KaslMemberAutoConfiguration.checkSessionSettings(properties))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.member.session-max-lifetime");
        }

        @Test
        @DisplayName("최대 유지 시간이 비활동 만료보다 짧으면 시작을 거부한다")
        void checkSessionSettings_maxLifetimeBelowIdleTimeout_throws() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.session-max-lifetime", "PT30M"));

            // When & Then
            assertThatThrownBy(() -> KaslMemberAutoConfiguration.checkSessionSettings(properties))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.member.session-max-lifetime");
        }

        @Test
        @DisplayName("로그인 유지 기간을 30일보다 길게 두면 시작을 거부한다")
        void checkSessionSettings_keepLoginOverLimit_throws() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.keep-login.validity", "P31D"));

            // When & Then
            assertThatThrownBy(() -> KaslMemberAutoConfiguration.checkSessionSettings(properties))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.member.keep-login.validity");
        }
    }

    @Nested
    @DisplayName("checkDormantSettings 테스트")
    class CheckDormantSettingsTest {

        @Test
        @DisplayName("미리 알림 기간이 0이면 시작을 거부한다")
        void checkDormantSettings_zeroNotice_throws() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.dormant.notice", "P0D"));

            // When & Then
            assertThatThrownBy(() -> KaslMemberAutoConfiguration.checkDormantSettings(properties))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.member.dormant.notice");
        }

        @Test
        @DisplayName("미리 알림 기간이 권장 값(30일)보다 짧아도 0보다 크면 시작을 막지 않는다")
        void checkDormantSettings_shortNotice_passes() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.dormant.notice", "P7D"));

            // When
            KaslMemberAutoConfiguration.checkDormantSettings(properties);

            // Then
            assertThat(properties.dormant()
                    .notice()).isEqualTo(Period.ofDays(7));
        }
    }

    @Nested
    @DisplayName("memberComplianceChecks 테스트")
    class MemberComplianceChecksTest {

        @Test
        @DisplayName("장기 미이용·승인 대기의 기간은 권장 값이라 느슨해도 시작을 막지 않고 경고 목록에만 든다")
        void memberComplianceChecks_looseRecommendedValues_doNotBlockStartup() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.dormant.period", "P2Y",
                    "kasl.member.dormant.notice", "P7D", "kasl.member.approval-retention", "P60D"));
            ComplianceValidator validator = new ComplianceValidator(List.of(new KaslMemberAutoConfiguration()
                    .memberComplianceChecks(properties)));

            // When
            validator.validate();

            // Then
            assertThat(validator.looseRecommendations()).extracting(ComplianceCheck::property)
                    .containsExactly("kasl.member.approval-retention", "kasl.member.dormant.period",
                            "kasl.member.dormant.notice");
        }

        @Test
        @DisplayName("로그인 실패 횟수와 비밀번호 길이는 KASL 보안 기준이라 느슨하면 시작을 거부한다")
        void memberComplianceChecks_looseSecurityBaseline_blocksStartup() {
            // Given
            MemberProperties properties = createMemberProperties(Map.of("kasl.member.login-failure-limit", "10",
                    "kasl.member.password-min-length", "8"));
            ComplianceValidator validator = new ComplianceValidator(List.of(new KaslMemberAutoConfiguration()
                    .memberComplianceChecks(properties)));

            // When & Then
            assertThatThrownBy(validator::validate).isInstanceOf(ComplianceViolationException.class)
                    .hasMessageContaining("kasl.member.login-failure-limit=10")
                    .hasMessageContaining("kasl.member.password-min-length=8");
        }
    }
}
