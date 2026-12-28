package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 대시보드 요약 API: "이번 주" 숫자는 볼 수 있는 메뉴의 건수만, 최근 활동은 최고관리자에게만 개인정보 없이 준다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class DashboardSummaryApiTest {

    private static final String WEEKLY = "/api/admin/dashboard/weekly-counts";

    private static final String RECENT = "/api/admin/dashboard/recent-activity";

    /** 정보주체 요구 하나(테스트 시계의 날짜에 받음). */
    private static final String PRIVACY_REQUEST = "{\"receivedOn\":\"2026-01-01\",\"channel\":\"EMAIL\","
            + "\"kinds\":[\"ACCESS\"],\"relation\":\"SELF\",\"requestDetail\":\"가입 정보 열람\","
            + "\"requesterName\":\"홍길동\",\"requesterContact\":\"hong-0199@example.com\",\"version\":0}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private static Map<String, Long> counts(JsonNode view) {
        Map<String, Long> counts = new HashMap<>();
        for (JsonNode item : view.get("items")) {
            counts.put(item.get("key")
                    .asString(),
                    item.get("count")
                            .asLong());
        }
        return counts;
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("weeklyCounts 테스트")
    class WeeklyCountsTest {

        @Test
        @DisplayName("이번 주는 한국 시간 월요일 0시부터이고, 최고관리자는 그 뒤에 받은 정보주체 요구의 수를 본다")
        void weeklyCounts_superAdmin_countsSinceKstMonday() {
            // Given: 테스트 시계는 2026-01-01(목) 한국 시간
            AdminBrowser admin = admins.loginAsSuperAdmin();
            assertThat(admin.postJson("/api/admin/privacy-requests", PRIVACY_REQUEST)
                    .getStatus()).as("요구 적기")
                    .isEqualTo(201);

            // When
            JsonNode view = admin.json(admin.get(WEEKLY));

            // Then
            assertThat(view.get("since")
                    .asString()).isEqualTo("2025-12-28T15:00:00Z");
            assertThat(counts(view)).containsEntry("privacy-requests", 1L);
            assertThat(view.get("items")
                    .get(0)
                    .has("label")).isTrue();
        }

        @Test
        @DisplayName("볼 수 있는 메뉴가 없는 관리자에게는 숫자가 없다")
        void weeklyCounts_noMenus_empty() {
            // Given
            AdminBrowser admin = admins.loginWith();

            // When
            JsonNode view = admin.json(admin.get(WEEKLY));

            // Then
            assertThat(view.get("items")
                    .size()).isZero();
        }
    }

    @Nested
    @DisplayName("recentActivity 테스트")
    class RecentActivityTest {

        @Test
        @DisplayName("최고관리자는 최근 행위를 행위자·행위·대상 종류만으로 받고, 이 조회는 열람 기록을 남기지 않는다")
        void recentActivity_superAdmin_minimalFieldsWithoutAuditView() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            admin.postJson("/api/admin/privacy-requests", PRIVACY_REQUEST);
            long views = auditCount("audit.view");

            // When
            JsonNode items = admin.json(admin.get(RECENT));

            // Then
            assertThat(items.size()).isBetween(1, 5);
            JsonNode first = items.get(0);
            assertThat(first.propertyNames()).containsExactlyInAnyOrder("id", "occurredAt", "actorType", "actorLabel",
                    "action", "actionLabel", "targetTypeName");
            assertThat(auditCount("audit.view")).isEqualTo(views);
        }

        @Test
        @DisplayName("사이트 공개 준비의 단계를 미룬 기록은 대상을 종류 키가 아니라 이름으로 준다")
        void recentActivity_launchStepDeferred_hasReadableTargetName() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            int deferred = admin.postJson("/api/admin/launch-checklist/steps/site-name/deferral", "{}")
                    .getStatus();

            // When
            JsonNode items = admin.json(admin.get(RECENT));

            // Then
            assertThat(deferred).isEqualTo(200);
            assertThat(items.get(0)
                    .path("action")
                    .asString()).isEqualTo("launch.step.defer");
            assertThat(items.get(0)
                    .path("targetTypeName")
                    .asString()).isEqualTo("사이트 공개 준비 단계");
        }

        @Test
        @DisplayName("최고관리자가 아니면 403이다")
        void recentActivity_regularAdmin_forbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW");

            // When
            int status = admin.get(RECENT)
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }
    }
}
