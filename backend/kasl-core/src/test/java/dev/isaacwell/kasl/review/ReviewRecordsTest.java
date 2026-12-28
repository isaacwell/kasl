package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.review.internal.ReviewRecordKind;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository;
import dev.isaacwell.kasl.review.internal.ReviewRecords;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Period;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/**
 * 점검 기록의 보관: 앱 계정은 고치거나 지울 수 없고, 사이트가 고른 기간(정기 권한 점검과 감사 로그를 따르는 두 종류는 3년 하한)이 지난 기록만 DB 함수가 종류별 하한을 강제하며 파기한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ReviewRecordsTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ReviewRecords records;

    @Autowired
    private JdbcClient appJdbcClient;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReviewRecordRepository repository;

    @Autowired
    private AuditLog auditLog;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    private void createAccessReview() {
        AdminBrowser browser = admins.loginAsSuperAdmin();
        ReviewTestSupport.saveAccessReview(browser, "이상 없음");
    }

    @Autowired
    private PlatformTransactionManager transactionManager;

    /** 빈이 아닌 인스턴스라 트랜잭션은 부르는 쪽이 연다(감사 기록은 작업과 같은 트랜잭션에 남는다). */
    private ReviewRecords createRecords(Period chosen) {
        return new ReviewRecords(repository, auditLog, chosen, null);
    }

    private ThrowingCallable createPurgeCall(@Nullable String kind, @Nullable String retention) {
        return () -> appJdbcClient.sql("SELECT kasl_audit.purge_review_records(:kind, CAST(:retention AS interval))")
                .param("kind", kind)
                .param("retention", retention)
                .query(Long.class)
                .single();
    }

    private static void age(String table, String interval) {
        ReviewTestSupport.db()
                .sql("UPDATE kasl_audit." + table + " SET recorded_at = now() - CAST(:age AS interval)")
                .param("age", interval)
                .update();
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("기록된 지 3년이 지난 점검 기록을 지운다")
        void purgeExpired_olderThanRetention_isDeleted() {
            // Given
            createAccessReview();
            age("access_review", "4 years");

            // When
            records.purgeExpired();

            // Then
            assertThat(ReviewTestSupport.rowCount("access_review")).isZero();
        }

        @Test
        @DisplayName("이행 점검은 점검 기록의 기록 시각으로 세어 조치 기록, 항목, 점검 순서로 함께 지운다")
        void purgeExpired_planReview_deletesItemsAndActions() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            ReviewTestSupport.createInternalPlan(browser, "2026-01-01");
            browser.postJson(ReviewTestSupport.PLAN, ReviewTestSupport.json(ReviewTestSupport.planBody(browser,
                    "groups", ReviewTestSupport.planGroups(Map.of("paper",
                            ReviewTestSupport.notTrue("서류함 잠금장치 없음", "잠금장치 설치", "2026-03-31"))))));
            long itemId = ReviewTestSupport.db()
                    .sql("SELECT id FROM kasl_audit.plan_review_item WHERE item_key = 'physical'")
                    .query(Long.class)
                    .single();
            browser.postJson(ReviewTestSupport.PLAN + "/items/" + itemId + "/actions",
                    ReviewTestSupport.json(ReviewTestSupport.body("kind", "DONE", "note", "잠금장치 설치함")));
            age("plan_review", "4 years");

            // When
            records.purgeExpired();

            // Then
            assertThat(List.of(ReviewTestSupport.rowCount("plan_review_action"),
                    ReviewTestSupport.rowCount("plan_review_item"), ReviewTestSupport.rowCount("plan_review")))
                    .containsExactly(0L, 0L, 0L);
        }

        @Test
        @DisplayName("3년이 지나지 않은 점검 기록은 남긴다")
        void purgeExpired_withinRetention_isKept() {
            // Given
            createAccessReview();
            age("access_review", "2 years");

            // When
            records.purgeExpired();

            // Then
            assertThat(ReviewTestSupport.rowCount("access_review")).isEqualTo(1);
        }

        @Test
        @DisplayName("파기한 사실이 지운 행 수와 함께 감사 로그에 남는다")
        void purgeExpired_deletion_isAudited() {
            // Given
            createAccessReview();
            age("access_review", "4 years");

            // When
            records.purgeExpired();

            // Then
            assertThat(ReviewTestSupport.auditDetail("review.purge", "deleted_rows")).isEqualTo("1");
        }

        @Test
        @DisplayName("지울 것이 없으면 파기 기록을 남기지 않는다")
        void purgeExpired_nothingToDelete_isNotAudited() {
            // Given
            createAccessReview();

            // When
            records.purgeExpired();

            // Then
            assertThat(ReviewTestSupport.auditCount("review.purge")).isZero();
        }
    }

    @Nested
    @DisplayName("purgeExpired 보관 기간 테스트")
    class PurgeExpiredRetentionTest {

        @Test
        @DisplayName("점검 기록을 1년으로 골랐으면 2년 된 접속기록 점검을 지운다")
        void purgeExpired_chosenOneYear_deletesTwoYearOld() {
            // Given
            createAccessReview();
            age("access_review", "2 years");
            ReviewRecords chosen = createRecords(Period.ofYears(1));

            // When
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> chosen.purgeExpired());

            // Then
            assertThat(ReviewTestSupport.rowCount("access_review")).isZero();
        }

        @Test
        @DisplayName("점검 기록을 1년으로 골라도 3년 하한 종류(정기 권한 점검, 유지 사유, 감사 기록의 확인 결과)에는 3년을 넘겨 함수가 거부하지 않는다")
        void purgeExpired_chosenOneYear_passesFloorToThreeYearKinds() {
            // Given
            ReviewRecords chosen = createRecords(Period.ofYears(1));

            // When
            ThrowingCallable purge = () -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> chosen.purgeExpired());

            // Then
            assertThatCode(purge).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("종류마다 적용한 기간과 종류가 파기 감사 기록에 남는다")
        void purgeExpired_deletion_auditsKindAndRetention() {
            // Given
            createAccessReview();
            age("access_review", "2 years");
            ReviewRecords chosen = createRecords(Period.ofYears(1));

            // When
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> chosen.purgeExpired());

            // Then
            assertThat(List.of(String.valueOf(ReviewTestSupport.auditDetail("review.purge", "kind")),
                    String.valueOf(ReviewTestSupport.auditDetail("review.purge", "retention"))))
                    .containsExactly("ACCESS_REVIEW", "P1Y");
        }
    }

    @Nested
    @DisplayName("앱 계정 권한 테스트")
    class AppPrivilegeTest {

        @Test
        @DisplayName("파기 함수는 3년 하한 종류(정기 권한 점검)에 2년을 넘기면 거부한다")
        void purgeFunction_accountReviewTwoYears_isRejected() {
            // When
            ThrowingCallable purge = createPurgeCall("ACCOUNT_REVIEW", "P2Y");

            // Then
            assertThatThrownBy(purge).isInstanceOf(DataAccessException.class);
        }

        @Test
        @DisplayName("파기 함수는 1년 하한 종류(접속기록 점검)에 11개월을 넘기면 거부한다")
        void purgeFunction_accessReviewElevenMonths_isRejected() {
            // When
            ThrowingCallable purge = createPurgeCall("ACCESS_REVIEW", "P11M");

            // Then
            assertThatThrownBy(purge).isInstanceOf(DataAccessException.class);
        }

        @Test
        @DisplayName("파기 함수는 기간이 없거나 모르는 종류면 거부한다")
        void purgeFunction_nullOrUnknown_isRejected() {
            // When
            List<ThrowingCallable> calls = List.of(createPurgeCall("ACCESS_REVIEW", null),
                    createPurgeCall("SOMETHING", "P5Y"), createPurgeCall(null, "P5Y"));

            // Then
            for (ThrowingCallable call : calls) {
                assertThatThrownBy(call).isInstanceOf(DataAccessException.class);
            }
        }

        @Test
        @DisplayName("파기 함수의 종류별 하한은 앱의 ReviewRecordKind 하한과 같다: 하한은 받고 하루 짧으면 거부한다")
        void purgeFunction_floors_matchReviewRecordKind() {
            for (ReviewRecordKind kind : ReviewRecordKind.values()) {
                // Given
                String floor = kind.floor()
                        .toString();
                String shorter = kind.floor()
                        .minusDays(1)
                        .toString();

                // When
                long deleted = appJdbcClient
                        .sql("SELECT kasl_audit.purge_review_records(:kind, CAST(:retention AS interval))")
                        .param("kind", kind.name())
                        .param("retention", floor)
                        .query(Long.class)
                        .single();

                // Then
                assertThat(deleted).isGreaterThanOrEqualTo(0);
                assertThatThrownBy(createPurgeCall(kind.name(), shorter)).isInstanceOf(DataAccessException.class);
            }
        }

        @Test
        @DisplayName("종류 없이 기간만 받는 파기 함수는 없다(종류별 하한을 비켜 가지 못하게)")
        void purgeFunction_oldSignature_isGone() {
            // When
            long count = ReviewTestSupport.db()
                    .sql("""
                            SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
                             WHERE n.nspname = 'kasl_audit' AND p.proname = 'purge_review_records'
                               AND pg_get_function_identity_arguments(p.oid) = 'p_retention interval'
                            """)
                    .query(Long.class)
                    .single();

            // Then
            assertThat(count).isZero();
        }

        @Test
        @DisplayName("앱 계정은 점검 기록을 고칠 수 없다")
        void update_byApp_isDenied() {
            // Given
            createAccessReview();

            // When
            ThrowingCallable update = () -> appJdbcClient.sql("UPDATE kasl_audit.access_review SET opinion = '고침'")
                    .update();

            // Then
            assertThatThrownBy(update).isInstanceOf(DataAccessException.class);
        }

        @Test
        @DisplayName("앱 계정은 이행 점검의 조치 기록을 고칠 수 없다")
        void updatePlanAction_byApp_isDenied() {
            // When
            ThrowingCallable update = () -> appJdbcClient
                    .sql("UPDATE kasl_audit.plan_review_action SET note = '고침'")
                    .update();

            // Then
            assertThatThrownBy(update).isInstanceOf(DataAccessException.class);
        }

        @Test
        @DisplayName("앱 계정은 점검 기록을 지울 수 없다")
        void delete_byApp_isDenied() {
            // Given
            createAccessReview();

            // When
            ThrowingCallable delete = () -> appJdbcClient.sql("DELETE FROM kasl_audit.access_review")
                    .update();

            // Then
            assertThatThrownBy(delete).isInstanceOf(DataAccessException.class);
        }
    }

    @Nested
    @DisplayName("retention API 테스트")
    class RetentionApiTest {

        @Test
        @DisplayName("최고관리자는 점검 기록의 고른 값, 정기 권한 점검의 적용 값과 하한, 감사 로그 기간을 본다")
        void retention_superAdmin_returnsChosenAndApplied() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode body = browser.json(browser.get("/api/admin/reviews/retention"));

            // Then
            assertThat(List.of(body.get("chosenYears")
                    .asInt(),
                    body.get("accountReviewYears")
                            .asInt(),
                    body.get("accountReviewFloorYears")
                            .asInt(),
                    body.get("auditLogYears")
                            .asInt()))
                    .containsExactly(3, 3, 3, 3);
        }

        @Test
        @DisplayName("최고관리자가 아니면 점검 기록의 보관 기간을 볼 수 없다")
        void retention_otherAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            int status = browser.get("/api/admin/reviews/retention")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }
    }
}
