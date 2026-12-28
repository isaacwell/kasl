package dev.isaacwell.kasl.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.review.internal.ReviewSettingKeys;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestSettings;
import dev.isaacwell.kasl.web.AiCrawlerPolicy;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@KaslIntegrationTest(classes = TestApplication.class)
class SettingsTest {

    private static final AtomicInteger TEST_COUNTER = new AtomicInteger();

    @Autowired
    private Settings settings;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // DB를 직접 비웠으므로 앞선 테스트가 캐시에 남긴 값이 보이지 않게, 테스트마다 캐시 유효 시간보다 뒤의 시각에서 시작한다.
        clock.set(MutableClock.INITIAL.plus(Duration.ofHours(TEST_COUNTER.incrementAndGet())));
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private List<AuditRecord> findChangeRecords() {
        return auditLog.find(AuditLogQuery.builder()
                .action(CoreAuditAction.SETTING_CHANGE)
                .build(), Pageable.unpaged())
                .getContent();
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("저장된 값이 없으면 키의 기본값을 돌려준다")
        void get_nothingStored_returnsDefault() {
            // Given
            SettingKey<String> key = TestSettings.CONTACT_PHONE;

            // When
            String value = settings.get(key);

            // Then
            assertThat(value).isEqualTo("02-000-0000");
        }

        @Test
        @DisplayName("저장한 값을 키의 타입으로 돌려준다")
        void get_storedPeriod_returnsTypedValue() {
            // Given
            settings.set(TestSettings.ACCESS_REVIEW_INTERVAL, Period.ofDays(14), SettingChange.because("더 자주 점검"));

            // When
            Period value = settings.get(TestSettings.ACCESS_REVIEW_INTERVAL);

            // Then
            assertThat(value).isEqualTo(Period.ofDays(14));
        }

        @Test
        @DisplayName("등록하지 않은 키는 읽기를 거부한다")
        void get_unregisteredKey_throws() {
            // Given
            SettingKey<String> key = TestSettings.UNREGISTERED;

            // When & Then
            assertThatThrownBy(() -> settings.get(key)).isInstanceOf(UnknownSettingKeyException.class);
        }

        @Test
        @DisplayName("이름만 같은 다른 정의로는 읽을 수 없다")
        void get_lookAlikeKey_throws() {
            // Given
            SettingKey<Boolean> lookAlike = SettingKey.builder("test.contact-phone", SettingTypes.BOOLEAN, false)
                    .build();

            // When & Then
            assertThatThrownBy(() -> settings.get(lookAlike)).isInstanceOf(UnknownSettingKeyException.class);
        }

        @Test
        @DisplayName("언어별 값은 그 언어의 값이 있으면 그 값을 돌려준다")
        void get_localizedValueStoredForLocale_returnsThatValue() {
            // Given
            settings.set(TestSettings.FOOTER_TEXT, "ko", "한국어 바닥글", SettingChange.withoutReason());
            settings.set(TestSettings.FOOTER_TEXT, "en", "English footer", SettingChange.withoutReason());

            // When
            String value = settings.get(TestSettings.FOOTER_TEXT, "en");

            // Then
            assertThat(value).isEqualTo("English footer");
        }

        @Test
        @DisplayName("언어별 값이 그 언어에 없으면 기본 언어의 값을 돌려준다")
        void get_localizedValueMissingForLocale_fallsBackToDefaultLocale() {
            // Given
            settings.set(TestSettings.FOOTER_TEXT, "ko", "한국어 바닥글", SettingChange.withoutReason());

            // When
            String value = settings.get(TestSettings.FOOTER_TEXT, "ja");

            // Then
            assertThat(value).isEqualTo("한국어 바닥글");
        }

        @Test
        @DisplayName("언어별 값이 기본 언어에도 없으면 키의 기본값을 돌려준다")
        void get_localizedValueMissingEverywhere_returnsDefault() {
            // Given
            SettingKey<String> key = TestSettings.FOOTER_TEXT;

            // When
            String value = settings.get(key, "ja");

            // Then
            assertThat(value).isEqualTo("기본 바닥글");
        }

        @Test
        @DisplayName("다른 인스턴스가 DB에서 바꾼 값은 캐시 유효 시간 안에는 이전 값으로 보인다")
        void get_changedElsewhereWithinTtl_returnsCachedValue() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());
            settings.get(TestSettings.CONTACT_PHONE);
            superuser().sql("UPDATE kasl.setting SET value = '\"02-222-2222\"' WHERE key = 'test.contact-phone'")
                    .update();

            // When
            String value = settings.get(TestSettings.CONTACT_PHONE);

            // Then
            assertThat(value).isEqualTo("02-111-1111");
        }

        @Test
        @DisplayName("다른 인스턴스가 DB에서 바꾼 값은 캐시 유효 시간이 지나면 보인다")
        void get_changedElsewhereAfterTtl_returnsNewValue() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());
            settings.get(TestSettings.CONTACT_PHONE);
            superuser().sql("UPDATE kasl.setting SET value = '\"02-222-2222\"' WHERE key = 'test.contact-phone'")
                    .update();
            clock.advance(Duration.ofSeconds(6));

            // When
            String value = settings.get(TestSettings.CONTACT_PHONE);

            // Then
            assertThat(value).isEqualTo("02-222-2222");
        }
    }

    @Nested
    @DisplayName("set 테스트")
    class SetTest {

        @Test
        @DisplayName("저장하면 이 인스턴스에서는 캐시 유효 시간을 기다리지 않고 바로 새 값이 보인다")
        void set_newValue_visibleImmediately() {
            // Given
            settings.get(TestSettings.CONTACT_PHONE);

            // When
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());

            // Then
            assertThat(settings.get(TestSettings.CONTACT_PHONE)).isEqualTo("02-111-1111");
        }

        @Test
        @DisplayName("등록하지 않은 키는 저장을 거부한다")
        void set_unregisteredKey_throws() {
            // Given
            SettingKey<String> key = TestSettings.UNREGISTERED;

            // When & Then
            assertThatThrownBy(() -> settings.set(key, "값", SettingChange.withoutReason()))
                    .isInstanceOf(UnknownSettingKeyException.class);
        }

        @Test
        @DisplayName("변경이 감사 로그에 변경 전후 값과 사유로 남는다")
        void set_changedValue_recordsBeforeAfterAndReason() {
            // Given
            settings.set(TestSettings.ACCESS_REVIEW_INTERVAL, Period.ofDays(14), SettingChange.because("처음"));

            // When
            settings.set(TestSettings.ACCESS_REVIEW_INTERVAL, Period.ofDays(7), SettingChange.because("더 자주 점검"));

            // Then
            AuditRecord latest = findChangeRecords().get(0);
            assertThat(latest.detail()).containsEntry("before", "P14D")
                    .containsEntry("after", "P7D")
                    .containsEntry("reason", "더 자주 점검");
        }

        @Test
        @DisplayName("감사 기록의 대상은 설정 키 이름이다")
        void set_changedValue_recordsKeyAsTarget() {
            // Given
            SettingKey<String> key = TestSettings.CONTACT_PHONE;

            // When
            settings.set(key, "02-111-1111", SettingChange.withoutReason());

            // Then
            assertThat(findChangeRecords()).extracting(AuditRecord::targetType, AuditRecord::targetId)
                    .containsExactly(tuple("setting", "test.contact-phone"));
        }

        @Test
        @DisplayName("같은 값으로 다시 저장하면 감사 기록을 더 남기지 않는다")
        void set_sameValue_recordsNothingMore() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());

            // When
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());

            // Then
            assertThat(findChangeRecords()).hasSize(1);
        }

        @Test
        @DisplayName("법정 기준보다 느슨한 값은 저장을 거부한다")
        void set_valueLooserThanLegalFloor_throws() {
            // Given
            Period twoMonths = Period.ofMonths(2);

            // When & Then
            assertThatThrownBy(() -> settings.set(TestSettings.ACCESS_REVIEW_INTERVAL, twoMonths,
                    SettingChange.because("덜 자주 점검")))
                    .isInstanceOfSatisfying(InvalidSettingValueException.class,
                            e -> assertThat(e.messageKey()).isEqualTo(InvalidSettingValueException.COMPLIANCE));
        }

        @Test
        @DisplayName("거부된 값은 저장되지 않는다")
        void set_valueLooserThanLegalFloor_keepsPreviousValue() {
            // Given
            Period twoMonths = Period.ofMonths(2);

            // When
            try {
                settings.set(TestSettings.ACCESS_REVIEW_INTERVAL, twoMonths, SettingChange.because("덜 자주 점검"));
            } catch (InvalidSettingValueException e) {
                // 기대한 거부
            }

            // Then
            assertThat(settings.get(TestSettings.ACCESS_REVIEW_INTERVAL)).isEqualTo(Period.ofMonths(1));
        }

        @Test
        @DisplayName("사유가 필요한 키를 사유 없이 바꾸면 거부한다")
        void set_reasonRequiredButMissing_throws() {
            // Given
            SettingChange change = SettingChange.withoutReason();

            // When & Then
            assertThatThrownBy(() -> settings.set(TestSettings.ACCESS_REVIEW_INTERVAL, Period.ofDays(7), change))
                    .isInstanceOfSatisfying(InvalidSettingValueException.class,
                            e -> assertThat(e.messageKey()).isEqualTo(InvalidSettingValueException.REASON_REQUIRED));
        }

        @Test
        @DisplayName("키의 검증을 통과하지 못한 값은 그 이유의 메시지 키와 함께 거부한다")
        void set_valueFailingValidator_throwsWithMessageKey() {
            // Given
            String blank = "  ";

            // When & Then
            assertThatThrownBy(() -> settings.set(TestSettings.CONTACT_PHONE, blank, SettingChange.withoutReason()))
                    .isInstanceOfSatisfying(InvalidSettingValueException.class,
                            e -> assertThat(e.messageKey()).isEqualTo("test.settings.error.blank"));
        }

        @Test
        @DisplayName("언어별 값을 갖지 않는 키에 언어를 주면 거부한다")
        void set_localeForNonLocalizedKey_throws() {
            // Given
            SettingKey<String> key = TestSettings.CONTACT_PHONE;

            // When & Then
            assertThatThrownBy(() -> settings.set(key, "en", "02-111-1111", SettingChange.withoutReason()))
                    .isInstanceOf(InvalidSettingValueException.class);
        }

        @Test
        @DisplayName("화면이 읽은 버전이 지금 버전과 다르면 거부한다")
        void set_staleExpectedVersion_throws() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());
            SettingChange stale = SettingChange.withoutReason()
                    .expectingVersion(0);

            // When & Then
            assertThatThrownBy(() -> settings.set(TestSettings.CONTACT_PHONE, "02-333-3333", stale))
                    .isInstanceOf(SettingConflictException.class);
        }

        @Test
        @DisplayName("저장할 때마다 버전이 1씩 오른다")
        void set_twice_incrementsVersion() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());

            // When
            settings.set(TestSettings.CONTACT_PHONE, "02-222-2222", SettingChange.withoutReason());

            // Then
            assertThat(settings.find(TestSettings.CONTACT_PHONE, null)
                    .version()).isEqualTo(2);
        }

        @Test
        @DisplayName("바깥 트랜잭션이 롤백되면 값도 감사 기록도 남지 않는다")
        void set_outerTransactionRolledBack_keepsNothing() {
            // Given
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);

            // When
            transaction.executeWithoutResult(status -> {
                settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());
                status.setRollbackOnly();
            });

            // Then
            assertThat(findChangeRecords()).isEmpty();
            assertThat(settings.get(TestSettings.CONTACT_PHONE)).isEqualTo("02-000-0000");
        }

        @Test
        @DisplayName("쓴 트랜잭션 안에서는 읽은 값을 다음에 쓸 때까지 다시 쓰고, 쓰면 새로 읽는다")
        void set_readRepeatedlyInSameTransaction_readsOnceUntilNextWrite() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);

            // When
            List<String> seen = transaction.execute(status -> {
                settings.set(TestSettings.FOOTER_TEXT, "ko", "처음", SettingChange.withoutReason());
                String first = settings.get(TestSettings.CONTACT_PHONE);
                superuser().sql("UPDATE kasl.setting SET value = '\"02-222-2222\"' WHERE key = :key")
                        .param("key", TestSettings.CONTACT_PHONE.name())
                        .update();
                String second = settings.get(TestSettings.CONTACT_PHONE);
                settings.set(TestSettings.FOOTER_TEXT, "ko", "다음", SettingChange.withoutReason());
                return List.of(first, second, settings.get(TestSettings.CONTACT_PHONE),
                        settings.get(TestSettings.FOOTER_TEXT, "ko"));
            });

            // Then
            assertThat(seen).containsExactly("02-111-1111", "02-111-1111", "02-222-2222", "다음");
        }

        @Test
        @DisplayName("쓴 트랜잭션이 멈춘 동안 시작한 새 트랜잭션은 커밋 전의 값을 보지 않고, 돌아오면 쓴 값이 보인다")
        void set_readInNewTransactionBeforeCommit_doesNotMixValues() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());
            TransactionTemplate outer = new TransactionTemplate(transactionManager);
            TransactionTemplate inner = new TransactionTemplate(transactionManager);
            inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

            // When
            List<String> seen = outer.execute(status -> {
                settings.set(TestSettings.CONTACT_PHONE, "02-222-2222", SettingChange.withoutReason());
                String before = settings.get(TestSettings.CONTACT_PHONE);
                String inside = inner.execute(nested -> settings.get(TestSettings.CONTACT_PHONE));
                return List.of(before, inside, settings.get(TestSettings.CONTACT_PHONE));
            });

            // Then
            assertThat(seen).containsExactly("02-222-2222", "02-111-1111", "02-222-2222");
            assertThat(settings.get(TestSettings.CONTACT_PHONE)).isEqualTo("02-222-2222");
        }

        @Test
        @DisplayName("설정을 쓴 트랜잭션 안에서는 커밋 전에도 자기가 쓴 값을 읽는다")
        void set_readInSameTransaction_seesOwnWrite() {
            // Given
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);

            // When
            String value = transaction.execute(status -> {
                settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());
                return settings.get(TestSettings.CONTACT_PHONE);
            });

            // Then
            assertThat(value).isEqualTo("02-111-1111");
        }
    }

    @Nested
    @DisplayName("reset 테스트")
    class ResetTest {

        @Test
        @DisplayName("저장된 값을 지우면 기본값으로 돌아간다")
        void reset_storedValue_returnsToDefault() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());

            // When
            settings.reset(TestSettings.CONTACT_PHONE, null, SettingChange.withoutReason());

            // Then
            assertThat(settings.get(TestSettings.CONTACT_PHONE)).isEqualTo("02-000-0000");
        }

        @Test
        @DisplayName("언어 없이 되돌리면 언어별 값을 갖는 키는 기본 언어의 값만 지운다")
        void reset_localizedKeyWithoutLocale_removesDefaultLocaleValue() {
            // Given
            settings.set(TestSettings.FOOTER_TEXT, "기본 언어 바닥글", SettingChange.withoutReason());
            settings.set(TestSettings.FOOTER_TEXT, "en", "English footer", SettingChange.withoutReason());

            // When
            settings.reset(TestSettings.FOOTER_TEXT, SettingChange.withoutReason());

            // Then
            assertThat(settings.find(TestSettings.FOOTER_TEXT, "ko")
                    .stored() + " " + settings.get(TestSettings.FOOTER_TEXT, "en")).isEqualTo("false English footer");
        }

        @Test
        @DisplayName("되돌린 것도 감사 로그에 변경 전 값과 함께 남는다")
        void reset_storedValue_recordsChange() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());

            // When
            settings.reset(TestSettings.CONTACT_PHONE, null, SettingChange.because("잘못 넣음"));

            // Then
            AuditRecord latest = findChangeRecords().get(0);
            assertThat(latest.detail()).containsEntry("before", "02-111-1111")
                    .containsEntry("after", null)
                    .containsEntry("reason", "잘못 넣음");
        }
    }

    @Nested
    @DisplayName("find 테스트")
    class FindTest {

        @Test
        @DisplayName("저장된 값이 없는 칸은 기본값과 버전 0으로 알려 준다")
        void find_nothingStored_returnsDefaultWithVersionZero() {
            // Given
            SettingKey<String> key = TestSettings.FOOTER_TEXT;

            // When
            SettingValue<String> value = settings.find(key, "en");

            // Then
            assertThat(value).extracting(SettingValue::value, SettingValue::stored, SettingValue::version)
                    .containsExactly("기본 바닥글", false, 0L);
        }

        @Test
        @DisplayName("저장된 칸은 바꾼 시각을 Clock 빈의 시각으로 알려 준다")
        void find_storedValue_returnsUpdatedAtFromClock() {
            // Given
            settings.set(TestSettings.CONTACT_PHONE, "02-111-1111", SettingChange.withoutReason());

            // When
            SettingValue<String> value = settings.find(TestSettings.CONTACT_PHONE, null);

            // Then
            assertThat(value.updatedAt()).isEqualTo(clock.instant());
        }
    }

    @Nested
    @DisplayName("defaultValue 테스트")
    class DefaultValueTest {

        @Autowired
        private JdbcClient jdbcClient;

        @Autowired
        private AuditContextProvider contextProvider;

        private Settings createSettings(SettingDefinitions definitions, Map<String, String> yaml) {
            return new Settings(jdbcClient, transactionManager, auditLog, contextProvider, clock, List.of(definitions),
                    "ko", Duration.ZERO, new Binder(new MapConfigurationPropertySource(yaml)));
        }

        @Test
        @DisplayName("설정 파일이 AI 크롤러를 허용하면 저장된 값이 없을 때 기본값은 허용이다")
        void defaultValue_yamlAllow_returnsAllow() {
            // Given
            Settings store = createSettings(SiteSettings::all, Map.of("kasl.seo.ai-crawlers", "allow"));

            // When
            AiCrawlerPolicy value = store.defaultValue(SiteSettings.AI_CRAWLERS);

            // Then
            assertThat(value).isEqualTo(AiCrawlerPolicy.ALLOW);
        }

        @Test
        @DisplayName("저장된 값이 없으면 읽는 값도 설정 파일의 기본값이다")
        void get_nothingStored_returnsYamlDefault() {
            // Given
            Settings store = createSettings(SiteSettings::all, Map.of("kasl.seo.ai-crawlers", "allow"));

            // When
            SettingValue<AiCrawlerPolicy> value = store.find(SiteSettings.AI_CRAWLERS, null);

            // Then
            assertThat(value).extracting(SettingValue::value, SettingValue::stored)
                    .containsExactly(AiCrawlerPolicy.ALLOW, false);
        }

        @Test
        @DisplayName("설정 파일에 값이 없으면 키에 적은 기본값(차단)이다")
        void defaultValue_yamlMissing_returnsBuilderDefault() {
            // Given
            Settings store = createSettings(SiteSettings::all, Map.of());

            // When
            AiCrawlerPolicy value = store.defaultValue(SiteSettings.AI_CRAWLERS);

            // Then
            assertThat(value).isEqualTo(AiCrawlerPolicy.BLOCK);
        }

        @Test
        @DisplayName("설정 파일의 점검 날짜가 키의 검사를 통과하지 못하면 시작하지 않는다")
        void constructor_invalidYamlDefault_fails() {
            // Given
            Map<String, String> yaml = Map.of("kasl.account-review.dates[0]", "02-29");

            // When / Then
            assertThatThrownBy(() -> createSettings(ReviewSettingKeys::all, yaml))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
