package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.internal.ImageSlotState;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.publishing.internal.ScheduledPublisher;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import dev.isaacwell.kasl.testapp.TestForms;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 대시보드의 점검 알림과 조회 API: 권한, 알림 조건, "계정이 1개일 때" 규칙.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ReviewAlertsApiTest {

    private static final String BLOCKED_SCHEDULES = "/api/admin/dashboard/blocked-schedules";

    private static final String IMAGE_SLOT_CHANGES = "/api/admin/dashboard/image-slot-changes";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestArticles articles;

    @Autowired
    private Publishing publishing;

    @Autowired
    private ScheduledPublisher scheduledPublisher;

    @Autowired
    private StoredFiles files;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private ImageSlotState imageSlotState;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
        imaging.reset();
    }

    /** 예약 시각이 지났지만 설명 없는 이미지 때문에 공개되지 못한 글. 시각은 처음에서 3시간 뒤다. */
    private long createBlockedSchedule() {
        long id = articles.create("예약한 공지");
        StoredFile file = testFiles.uploadImage("사진.jpg", TestImages.jpeg(800, 600), "content", null, null);
        files.link(TestArticles.owner(id), "cover", List.of(file.id()));
        articles.with(id, article -> publishing.schedule(article, clock.instant()
                .plus(Duration.ofHours(2))));
        clock.advance(Duration.ofHours(3));
        scheduledPublisher.publishDue();
        return id;
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("최고관리자가 아니면 점검 알림을 볼 수 없다")
        void reviewAlerts_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.ALERTS);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자는 재인증 없이 점검 알림을 본다")
        void reviewAlerts_superAdminWithoutReauth_isOk() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.ALERTS);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("지난달 접속기록을 점검하지 않았으면 계정이 하나뿐이어도 접속기록 점검 알림이 나온다")
        void reviewAlerts_lastMonthUnreviewed_showsAccessReviewDue() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            clock.advance(Duration.ofDays(31));
            AdminBrowser browser = admins.login(admin);

            // When
            Iterable<String> kinds = ReviewTestSupport.alertKinds(browser);

            // Then
            assertThat(kinds).contains("access-review-due");
        }

        @Test
        @DisplayName("계정이 하나뿐이면 권한 점검과 장기 미사용 알림은 나오지 않는다")
        void reviewAlerts_singleAccount_hidesAccountAlerts() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            clock.advance(Duration.ofDays(300));
            AdminBrowser later = admins.login(browser.admin());

            // When
            Iterable<String> kinds = ReviewTestSupport.alertKinds(later);

            // Then
            assertThat(kinds).doesNotContain("account-review-due", "dormant-accounts");
        }

        @Test
        @DisplayName("지난달까지의 접속기록 점검을 저장하면 그 알림이 사라진다")
        void reviewAlerts_afterAccessReview_hidesAccessReviewDue() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            clock.advance(Duration.ofDays(31));
            AdminBrowser browser = admins.login(admin);
            ReviewTestSupport.saveAccessReview(browser, "이상 없음");

            // When
            Iterable<String> kinds = ReviewTestSupport.alertKinds(browser);

            // Then
            assertThat(kinds).doesNotContain("access-review-due");
        }

        @Test
        @DisplayName("달이 바뀌면 지난달에 점검했어도 접속기록 점검 알림이 다시 나온다")
        void reviewAlerts_nextMonth_showsAccessReviewDueAgain() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            ReviewTestSupport.saveAccessReview(browser, "이상 없음");
            clock.advance(Duration.ofDays(31));
            AdminBrowser nextMonth = admins.login(browser.admin());

            // When
            Iterable<String> kinds = ReviewTestSupport.alertKinds(nextMonth);

            // Then
            assertThat(kinds).contains("access-review-due");
        }

        @Test
        @DisplayName("시행 중인 처리방침과 내부 관리계획이 없다는 알림은 사이트 공개 준비가 맡아 할 일에서 빠진다")
        void reviewAlerts_noPolicyDocuments_leavesToLaunchChecklist() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            Iterable<String> kinds = ReviewTestSupport.alertKinds(browser);

            // Then
            assertThat(kinds).doesNotContain("privacy-policy-missing", "internal-plan-missing");
        }

        @Test
        @DisplayName("알림에는 서버가 푼 글과 바로 갈 화면의 키가 실린다")
        void reviewAlerts_alert_hasMessageAndLink() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            clock.advance(Duration.ofDays(31));
            AdminBrowser browser = admins.login(admin);

            // When
            JsonNode first = browser.json(browser.get(ReviewTestSupport.ALERTS))
                    .path(0);

            // Then
            assertThat(first.toString()).contains("\"kind\":\"access-review-due\"", "\"label\":\"접속기록 점검\"",
                    "\"reason\":\"month-unreviewed\"", "2026년 1월의 접속기록", "\"dueOn\":\"2026-02-28\"",
                    "\"link\":\"access-review\"");
        }

        @Test
        @DisplayName("권장 값보다 느슨한 설정(보유 기간 1년인 계약 체결 과정 폼)은 이름, 지금 값, 권장 값을 적어 알린다")
        void reviewAlerts_looseRecommendedSetting_showsLooseSettings() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode alerts = browser.json(browser.get(ReviewTestSupport.ALERTS));

            // Then
            List<String> loose = new ArrayList<>();
            for (JsonNode alert : alerts) {
                if ("loose-settings".equals(alert.path("kind")
                        .asString())) {
                    loose.add(alert.toString());
                }
            }
            assertThat(String.join("\n", loose)).contains("\"count\":1", "권장 기준보다 느슨한 설정: form."
                    + TestForms.CONSULT + ".retention, 현재 값 P1Y, 권장 값 P30D");
        }
    }

    @Nested
    @DisplayName("blockedSchedules 테스트")
    class BlockedSchedulesTest {

        @Test
        @DisplayName("로그인한 관리자는 최고관리자가 아니어도 예약 공개 실패를 조회할 수 있다")
        void blockedSchedules_anyAdmin_isOk() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BLOCKED_SCHEDULES);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("설명 없는 이미지 때문에 공개되지 못한 예약 글이 종류, 메뉴, 글 id, 이미지 수와 함께 나온다")
        void blockedSchedules_blockedPost_isListedWithImageCount() {
            // Given
            long id = createBlockedSchedule();
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");

            // When
            JsonNode items = browser.json(browser.get(BLOCKED_SCHEDULES));

            // Then
            assertThat(items.valueStream()
                    .map(item -> List.of(item.path("type")
                            .asString(),
                            item.path("menu")
                                    .asString(),
                            item.path("id")
                                    .asString(),
                            item.path("imageCount")
                                    .asString(),
                            item.path("failedAt")
                                    .asString())))
                    .containsExactly(
                            List.of(TestContentFeatures.ARTICLE, TestAdminFeatures.MENU, Long.toString(id), "1",
                                    MutableClock.INITIAL.plus(Duration.ofHours(3))
                                            .toString()));
        }

        @Test
        @DisplayName("공개되지 못한 예약 글에는 그 글의 제목이 실린다")
        void blockedSchedules_blockedPost_carriesTitle() {
            // Given
            createBlockedSchedule();
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");

            // When
            JsonNode items = browser.json(browser.get(BLOCKED_SCHEDULES));

            // Then
            assertThat(items.get(0)
                    .path("title")
                    .asString()).isEqualTo("예약한 공지");
        }

        @Test
        @DisplayName("그 글의 메뉴를 볼 수 없는 관리자에게는 공개되지 못한 예약 글이 보이지 않는다")
        void blockedSchedules_withoutMenuPermission_hidesPost() {
            // Given
            createBlockedSchedule();
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.OPERATION_MENU + ":VIEW");

            // When
            JsonNode items = browser.json(browser.get(BLOCKED_SCHEDULES));

            // Then
            assertThat(items.size()).isZero();
        }

        @Test
        @DisplayName("로그인하지 않으면 예약 공개 실패를 조회할 수 없다")
        void blockedSchedules_anonymous_isUnauthorized() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get(BLOCKED_SCHEDULES);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("imageSlotChanges 테스트")
    class ImageSlotChangesTest {

        @Test
        @DisplayName("최고관리자가 아니면 이미지 슬롯 변경을 볼 수 없다")
        void imageSlotChanges_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(IMAGE_SLOT_CHANGES);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("정의가 직전 실행과 달라진 슬롯이 알아챈 시각과 함께 나온다")
        void imageSlotChanges_changedSlot_isListedWithTime() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            imageSlotState.sync();
            TestArticles.db()
                    .sql("UPDATE kasl.image_slot_state SET definition = 'older-definition' WHERE name = 'hero'")
                    .update();
            imageSlotState.sync();

            // When
            JsonNode items = browser.json(browser.get(IMAGE_SLOT_CHANGES));

            // Then
            assertThat(items.valueStream()
                    .map(item -> item.path("slot")
                            .asString() + " "
                            + item.path("changedAt")
                                    .asString()))
                    .containsExactly("hero " + MutableClock.INITIAL);
        }

        @Test
        @DisplayName("최고관리자는 이미지 슬롯 변경을 본다")
        void imageSlotChanges_superAdmin_isOk() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(IMAGE_SLOT_CHANGES);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("operatorTasks 테스트")
    class OperatorTasksTest {

        private static final String OPERATOR_TASKS = "/api/admin/dashboard/operator-tasks";

        @Test
        @DisplayName("최고관리자가 아니면 운영자 정기 작업을 볼 수 없다")
        void operatorTasks_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get(OPERATOR_TASKS);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("결과 파일 폴더가 없는 구성에서는 빈 목록이다")
        void operatorTasks_statusNotConfigured_isEmpty() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode items = browser.json(browser.get(OPERATOR_TASKS));

            // Then
            assertThat(items.size()).isZero();
        }
    }
}
