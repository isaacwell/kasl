package dev.isaacwell.kasl.legal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.legal.internal.RetentionSettingRecorder;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 보관 기간 설정의 변경 기록: 앱이 시작할 때 직전에 적용한 값과 비교해 처음이면 "처음 값"을, 바뀌었으면 옛 값과 새 값을 감사 로그에 남긴다. 행위자는 설정 파일이다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class RetentionSettingRecorderTest {

    private static final String INITIAL = "legal.retention.initial";

    private static final String CHANGE = "legal.retention.change";

    private static final String YEARS = "kasl.legal.records-retention-years";

    private static final String DAYS = "kasl.legal.access-log-keep-days";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private Clock clock;

    @Autowired
    private RetentionSettingRecorder appRecorder;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    private RetentionSettingRecorder createRecorder(String years, @Nullable String reason) {
        RetentionSettingSource source = () -> List.of(new RetentionSettingSource.Setting(YEARS, years),
                new RetentionSettingSource.Setting("kasl.legal.records-retention-reason", reason),
                new RetentionSettingSource.Setting(DAYS, "93"));
        return new RetentionSettingRecorder(() -> List.of(source), jdbc, auditLog,
                new TransactionTemplate(transactionManager), clock);
    }

    /** 불법촬영물등 신고에 적용하는 값을 내는 원천(신고 모듈과 같은 이름과 값). */
    private RetentionSettingRecorder createIllegalFilmingRecorder(String preventive) {
        Map<String, String> values = new HashMap<>();
        values.put("kasl.legal.organization-type", "nonprofit");
        values.put("kasl.legal.child-protection-facilities", "none");
        values.put("kasl.legal.sensitive-membership", "no");
        values.put("kasl.legal.damage-guarantee", "below");
        values.put("kasl.legal.ciso", "designate");
        values.put("kasl.legal.sales.kinds", "none");
        values.put("kasl.legal.telecom-business", "yes");
        values.put("kasl.legal.preventive-measure-operator", preventive);
        values.put("kasl.legal.records-retention-years", "1");
        RetentionChoices choices = RetentionChoices.resolve(new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("kasl.legal", LegalProperties.class), false);
        RetentionSettingSource source = () -> List.of(new RetentionSettingSource.Setting(YEARS,
                Integer.toString(choices.processingRecords()
                        .getYears())),
                new RetentionSettingSource.Setting(RetentionChoices.SETTING_RECORDS_APPLIED_ILLEGAL_FILMING_REPORT,
                        Integer.toString(choices.illegalFilmingReportRecords()
                                .getYears())));
        return new RetentionSettingRecorder(() -> List.of(source), jdbc, auditLog,
                new TransactionTemplate(transactionManager), clock);
    }

    private static List<String> details(String action) {
        return TestArticles.db()
                .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action ORDER BY id")
                .param("action", action)
                .query((rs, rowNum) -> String.valueOf(rs.getString(1)))
                .list();
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("처음 시작하면 설정마다 처음 값을 감사 로그에 남기고 적용한 값을 적는다")
        void record_firstTime_auditsInitialValues() {
            // Given
            RetentionSettingRecorder recorder = createRecorder("3", "분쟁에 답하기 위해");

            // When
            int recorded = recorder.record();

            // Then
            List<String> details = details(INITIAL);
            assertThat(List.of(String.valueOf(recorded), String.valueOf(details.size()), details.get(0)
                    .contains("\"setting\": \"" + YEARS + "\"") ? "setting" : details.get(0),
                    details.get(0)
                            .contains("\"after\": \"3\"") ? "after" : details.get(0),
                    String.valueOf(auditCount(CHANGE)))).containsExactly("3", "3", "setting", "after", "0");
        }

        @Test
        @DisplayName("값이 그대로면 아무것도 남기지 않는다")
        void record_unchanged_auditsNothing() {
            // Given
            createRecorder("3", "분쟁에 답하기 위해").record();
            RetentionSettingRecorder again = createRecorder("3", "분쟁에 답하기 위해");

            // When
            int recorded = again.record();

            // Then
            assertThat(List.of(recorded, (int) auditCount(CHANGE))).containsExactly(0, 0);
        }

        @Test
        @DisplayName("값이 바뀌었으면 바뀐 설정만 옛 값과 새 값으로 남기고 적용한 값을 고친다")
        void record_changed_auditsBeforeAndAfter() {
            // Given
            createRecorder("3", null).record();
            RetentionSettingRecorder next = createRecorder("5", null);

            // When
            int recorded = next.record();

            // Then
            List<String> details = details(CHANGE);
            String applied = TestArticles.db()
                    .sql("SELECT value FROM kasl.retention_setting_applied WHERE name = :name")
                    .param("name", YEARS)
                    .query(String.class)
                    .single();
            assertThat(List.of(String.valueOf(recorded), String.valueOf(details.size()), details.get(0)
                    .contains("\"before\": \"3\"") ? "before" : details.get(0),
                    details.get(0)
                            .contains("\"after\": \"5\"") ? "after" : details.get(0),
                    applied)).containsExactly("1", "1", "before", "after", "5");
        }

        @Test
        @DisplayName("고른 값은 1년 그대로이고 사전조치의무사업자 여부만 바뀌어 불법촬영물등 신고의 적용 값이 1→3이 되면 적용 값의 이름으로 변경을 남긴다")
        void record_preventiveChanged_auditsAppliedIllegalFilmingValue() {
            // Given
            createIllegalFilmingRecorder("no").record();
            RetentionSettingRecorder next = createIllegalFilmingRecorder("yes");

            // When
            next.record();

            // Then
            assertThat(details(CHANGE)).singleElement()
                    .asString()
                    .contains("\"setting\": \"kasl.legal.records-retention-years.applied.illegal-filming-report\"",
                            "\"before\": \"1\"", "\"after\": \"3\"");
        }

        @Test
        @DisplayName("앱의 시작 기록은 처리 기록, 점검 기록과 그 이유, 정기 권한 점검에 적용하는 값을 남긴다")
        void record_appSources_includeReviewRecordSettings() {
            // Given
            RetentionSettingRecorder recorder = appRecorder;

            // When
            recorder.record();

            // Then
            assertThat(String.join("\n", details(INITIAL))).contains("\"kasl.legal.records-retention-years\"",
                    "\"kasl.legal.review-records-retention-years\"", "\"kasl.legal.review-records-retention-reason\"",
                    "\"kasl.legal.review-records-retention-years.applied.account-review\"");
        }

        @Test
        @DisplayName("고른 이유가 바뀐 것도 남긴다")
        void record_reasonChanged_isAudited() {
            // Given
            createRecorder("3", null).record();
            RetentionSettingRecorder next = createRecorder("3", "분쟁에 답하기 위해");

            // When
            int recorded = next.record();

            // Then
            assertThat(details(CHANGE)).singleElement()
                    .asString()
                    .contains("\"setting\": \"kasl.legal.records-retention-reason\"", "\"before\": null");
            assertThat(recorded).isEqualTo(1);
        }

        @Test
        @DisplayName("설정이 없어지면(모듈을 뺌) 새 값 없이 남기고 적용한 값을 지운다")
        void record_settingRemoved_auditsAndDeletes() {
            // Given
            createRecorder("3", null).record();
            RetentionSettingSource fewer = () -> List.of(new RetentionSettingSource.Setting(YEARS, "3"),
                    new RetentionSettingSource.Setting("kasl.legal.records-retention-reason", null));
            RetentionSettingRecorder next = new RetentionSettingRecorder(() -> List.of(fewer), jdbc, auditLog,
                    new TransactionTemplate(transactionManager), clock);

            // When
            next.record();

            // Then
            long rows = TestArticles.db()
                    .sql("SELECT count(*) FROM kasl.retention_setting_applied WHERE name = :name")
                    .param("name", DAYS)
                    .query(Long.class)
                    .single();
            assertThat(List.of(details(CHANGE).get(0)
                    .contains("\"after\": null") ? "removed" : details(CHANGE).get(0), String.valueOf(rows)))
                    .containsExactly("removed", "0");
        }
    }

    @Nested
    @DisplayName("감사 로그 화면 테스트")
    class AuditScreenTest {

        @Test
        @DisplayName("감사 로그 화면은 행위자를 설정 파일(바꾼 사람은 기록되지 않음)로, 설정을 이름으로 보인다")
        void auditLog_retentionChange_showsConfigurationFileActor() {
            // Given
            createRecorder("3", null).record();
            createRecorder("5", null).record();
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode items = admin.json(admin.get("/api/admin/audit-logs?action=" + CHANGE))
                    .get("items");

            // Then
            JsonNode item = items.get(0);
            assertThat(List.of(item.get("actorLabel")
                    .asString(),
                    item.get("actionLabel")
                            .asString(),
                    item.toString()
                            .contains("처리 기록(정보주체 요구·유출 통지·제공, 침해사고, 신고, 기관 요청 처리 경과)의 보관 기간(해)")
                                    ? "setting"
                                    : item.toString()))
                    .containsExactly("시스템 설정(변경한 사람은 기록되지 않음)", "보관 기간 설정 변경 적용(시스템 설정, 변경한 사람은 기록되지 않음)", "setting");
        }
    }
}
