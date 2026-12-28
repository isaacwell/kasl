package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.internal.FilePurgeAlerts;
import dev.isaacwell.kasl.files.internal.FilePurgeJobs;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RecordingCachePurger;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 삭제하거나 비공개로 바꾼 파일을 캐시에서 한 시간 넘게 지우지 못한 것의 알림. 예약 작업이 부르는 {@link FilePurgeAlerts#alert()}를 직접 부른다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients=ops@example.org")
class FilePurgeAlertsTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 1);

    private static final String KIND = "ops.file-purge-stuck";

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private FilePurgeAlerts alerts;

    @Autowired
    private FilePurgeJobs purgeJobs;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private RecordingCachePurger purger;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        purger.clear();
    }

    /** 공개 파일 하나를 비공개로 바꾸는데 캐시에서 지우지 못한 상태. */
    private void createFailedPurge() {
        testFiles.uploadPublic(POST, "attachment");
        purger.failing(true);
        files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);
    }

    @Nested
    @DisplayName("alert 테스트")
    class AlertTest {

        @Test
        @DisplayName("한 시간이 지나기 전에는 알리지 않고, 지나면 하루에 한 번 메일로 알린다")
        void alert_stuckOverAnHour_mailsDaily() {
            // Given
            createFailedPurge();
            boolean early = alerts.alert();
            clock.advance(Duration.ofHours(1));

            // When
            boolean first = alerts.alert();
            boolean again = alerts.alert();
            clock.advance(Duration.ofDays(1));
            boolean nextDay = alerts.alert();

            // Then
            assertThat(List.of(early, first, again, nextDay)).containsExactly(false, true, false, true);
            assertThat(FileTestSupport.outboxCount(KIND)).isEqualTo(2);
        }

        @Test
        @DisplayName("지우면 더 알리지 않는다")
        void alert_purged_sendsNothing() {
            // Given
            createFailedPurge();
            purger.failing(false);
            clock.advance(Duration.ofHours(1));
            purgeJobs.runPending();

            // When
            boolean alerted = alerts.alert();

            // Then
            assertThat(alerted).isFalse();
        }

        @Test
        @DisplayName("최고관리자의 점검 알림에 캐시에 남은 파일의 수가 뜬다")
        void reviewAlerts_stuck_showsCount() {
            // Given
            createFailedPurge();
            clock.advance(Duration.ofHours(1));
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            List<String> found = new ArrayList<>();
            for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
                if ("file-purge-stuck".equals(alert.get("kind")
                        .asString())) {
                    found.add(alert.get("message")
                            .asString());
                }
            }

            // Then
            assertThat(found).singleElement()
                    .asString()
                    .contains("파일 1개", "캐시");
        }
    }
}
