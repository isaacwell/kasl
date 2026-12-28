package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * AI 크롤러 설정을 바꿨을 때의 운영 알림 메일. 받는 사람이 설정된 앱에서 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients=ops@example.org")
class AiCrawlerAlertMailTest {

    private static final String MAIL_KIND = "ops.ai-crawlers";

    private static final AtomicInteger TEST_COUNTER = new AtomicInteger();

    @Autowired
    private Settings settings;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        // DB를 직접 비웠으므로 앞선 테스트가 설정 캐시에 남긴 값이 보이지 않게, 테스트마다 캐시 유효 시간보다 뒤의 시각에서 시작한다.
        clock.set(MutableClock.INITIAL.plus(Duration.ofHours(TEST_COUNTER.incrementAndGet())));
    }

    private static List<String> outboxBodies() {
        return TestArticles.db()
                .sql("SELECT body FROM kasl.mail_outbox WHERE kind = :kind ORDER BY id")
                .param("kind", MAIL_KIND)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    @Nested
    @DisplayName("onSettingChanged 테스트")
    class OnSettingChangedTest {

        @Test
        @DisplayName("허용으로 바꾸면 운영자에게 앞단을 허용으로 맞추라는 메일이 한 통 나간다")
        void onSettingChanged_toAllow_enqueuesOneAllowMail() {
            // Given
            SettingChange change = SettingChange.because("고객사 요청");

            // When
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, change);

            // Then
            assertThat(outboxBodies()).singleElement()
                    .asString()
                    .contains("CDN·웹 방화벽의 AI 봇 설정을 \"허용\"으로 맞춰 주세요");
        }

        @Test
        @DisplayName("다시 차단으로 바꾸면 차단으로 맞추라는 메일이 나간다")
        void onSettingChanged_backToBlock_enqueuesBlockMail() {
            // Given
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, SettingChange.because("고객사 요청"));

            // When
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.BLOCK, SettingChange.because("다시 차단"));

            // Then
            assertThat(outboxBodies()).last()
                    .asString()
                    .contains("CDN·웹 방화벽의 AI 봇 설정을 \"차단\"으로 맞춰 주세요");
        }

        @Test
        @DisplayName("같은 값을 다시 저장하면 메일이 나가지 않는다")
        void onSettingChanged_sameValueAgain_enqueuesNothing() {
            // Given
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, SettingChange.because("고객사 요청"));

            // When
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, SettingChange.because("한 번 더"));

            // Then
            assertThat(outboxBodies()).hasSize(1);
        }

        @Test
        @DisplayName("적용 값이 그대로인 저장에는 메일이 나가지 않는다")
        void onSettingChanged_sameAsDefault_enqueuesNothing() {
            // Given
            SettingChange change = SettingChange.because("기본값을 명시");

            // When
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.BLOCK, change);

            // Then
            assertThat(outboxBodies()).isEmpty();
        }
    }
}
