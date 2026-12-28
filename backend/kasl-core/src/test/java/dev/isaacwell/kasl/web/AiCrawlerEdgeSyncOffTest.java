package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.internal.AiCrawlerStatus;
import dev.isaacwell.kasl.web.internal.AiCrawlerSync;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 앞단에 AI 봇 설정이 없는 사이트({@code kasl.seo.ai-crawlers-edge-sync=false}): AI 크롤러 설정을 바꿔도 robots.txt만 바뀌고 앞단 반영 대기와 운영 알림 메일이
 * 생기지 않는다. 받는 사람이 설정된 앱에서 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {"kasl.ops-alert.recipients=ops@example.org",
        "kasl.seo.ai-crawlers-edge-sync=false"})
class AiCrawlerEdgeSyncOffTest {

    private static final AtomicInteger TEST_COUNTER = new AtomicInteger();

    @Autowired
    private Settings settings;

    @Autowired
    private AiCrawlerSync sync;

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

    private static long outboxCount() {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = 'ops.ai-crawlers'")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("status 테스트")
    class StatusTest {

        @Test
        @DisplayName("앞단 맞추기를 끄면 상태가 그것을 알려 화면이 \"운영자에게 알립니다\" 안내를 빼게 한다")
        void status_edgeSyncOff_reportsEdgeSyncFalse() {
            // Given
            SettingChange change = SettingChange.because("고객사 요청");
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, change);

            // When
            AiCrawlerStatus status = sync.status();

            // Then
            assertThat(status.edgeSync()).isFalse();
        }
    }

    @Nested
    @DisplayName("onSettingChanged 테스트")
    class OnSettingChangedTest {

        @Test
        @DisplayName("앞단 맞추기를 끄면 허용으로 바꿔도 반영 대기가 생기지 않는다")
        void onSettingChanged_edgeSyncOff_doesNotStartPending() {
            // Given
            SettingChange change = SettingChange.because("고객사 요청");

            // When
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, change);

            // Then
            assertThat(sync.status()
                    .edgePending()).isFalse();
        }

        @Test
        @DisplayName("앞단 맞추기를 끄면 허용으로 바꿔도 운영 알림 메일이 나가지 않는다")
        void onSettingChanged_edgeSyncOff_enqueuesNoMail() {
            // Given
            SettingChange change = SettingChange.because("고객사 요청");

            // When
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, change);

            // Then
            assertThat(outboxCount()).isZero();
        }

        @Test
        @DisplayName("앞단 맞추기를 꺼도 바꾼 값은 그대로 적용된다(robots.txt가 이 값을 쓴다)")
        void onSettingChanged_edgeSyncOff_appliesPolicy() {
            // Given
            SettingChange change = SettingChange.because("고객사 요청");

            // When
            settings.set(SiteSettings.AI_CRAWLERS, AiCrawlerPolicy.ALLOW, change);

            // Then
            assertThat(sync.policy()).isEqualTo(AiCrawlerPolicy.ALLOW);
        }
    }
}
