package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.policy.PolicyTestSupport;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.review.internal.PlanReviewCheck;
import dev.isaacwell.kasl.review.internal.PlanReviewGroup;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingSettingKeys;
import dev.isaacwell.kasl.review.internal.ReviewSettingKeys;
import dev.isaacwell.kasl.review.internal.ReviewSettings;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 정기 점검 테스트가 함께 쓰는 준비와 조회. DB는 superuser 연결로 들여다본다.
 *
 * <p>
 * 감사 로그의 기록 시각은 DB의 시각이라 테스트 시계로 옮길 수 없다. 기간을 따지는 테스트는 기록을 만든 뒤 superuser 연결로 {@code occurred_at}을 테스트 시계 기준의 시각으로 옮긴다.
 */
final class ReviewTestSupport {

    static final String ALERTS = "/api/admin/dashboard/review-alerts";

    static final String ACCESS = "/api/admin/reviews/access";

    static final String ACCOUNTS = "/api/admin/reviews/accounts";

    static final String DORMANT = "/api/admin/reviews/dormant-accounts";

    static final String PLAN = "/api/admin/reviews/plan";

    static final String EXPORT = "/api/admin/reviews/export";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private ReviewTestSupport() {
    }

    static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** DB를 비우고 점검 날짜 설정, IP 규칙 캐시, 시계를 처음으로 돌린다. */
    static void cleanUp(Settings settings, IpAccess ipAccess, MutableClock clock) {
        settings.reset(ReviewSettingKeys.ACCOUNT_REVIEW_DATES, null, SettingChange.withoutReason());
        PrivacyTrainingSettingKeys.all()
                .forEach(key -> settings.reset(key, null, SettingChange.withoutReason()));
        settings.reset(PolicyQuestions.ANSWERS, null, SettingChange.withoutReason());
        KaslPostgres.shared()
                .database()
                .truncateAll();
        ipAccess.refresh();
        clock.reset();
    }

    /** 기본값과 같은 점검 설정. 테스트가 값 몇 개만 바꿔 서비스를 따로 만들 때 쓴다. */
    static ReviewSettings createSettings(List<MonthDay> dates, int accessAlertDay, boolean autoSuspend) {
        return new ReviewSettings(dates, Period.ofMonths(6), accessAlertDay, 90, autoSuspend, 9, 18, true, true, 5,
                300);
    }

    /**
     * 이행 점검 저장 요청의 묶음: 모두 "그렇습니다"이고, {@code details}에 그렇지 않은 것({@code notTrue})이 있는 묶음만 "그렇지 않은 것이 있습니다"다.
     *
     * @param details
     *            확인할 것의 키 → 그 칸들
     */
    static List<Map<String, @Nullable Object>> planGroups(Map<String, Map<String, @Nullable Object>> details) {
        List<Map<String, @Nullable Object>> groups = new ArrayList<>();
        for (PlanReviewGroup group : PlanReviewGroup.values()) {
            List<Map<String, @Nullable Object>> checks = new ArrayList<>();
            boolean some = false;
            for (PlanReviewCheck check : group.checks()) {
                Map<String, @Nullable Object> detail = details.get(check.key());
                if (detail != null) {
                    Map<String, @Nullable Object> sent = body("key", check.key(), "notTrue", false);
                    sent.putAll(detail);
                    checks.add(sent);
                    some |= Boolean.TRUE.equals(sent.get("notTrue"));
                }
            }
            groups.add(body("key", group.key(), "answer", some ? "SOME_NOT" : "ALL_TRUE", "checks", checks));
        }
        return groups;
    }

    /** 그렇지 않은 것 하나의 칸들. */
    static Map<String, @Nullable Object> notTrue(@Nullable String memo, @Nullable String action,
            @Nullable String dueOn) {
        return body("notTrue", true, "memo", memo, "action", action, "actionDueOn", dueOn);
    }

    /** 화면이 받은 문장을 확인했다는 이행 점검 저장 요청. 묶음은 모두 "그렇습니다"이고 {@code pairs}로 바꾼다. */
    static Map<String, @Nullable Object> planBody(AdminBrowser browser, @Nullable Object... pairs) {
        Map<String, @Nullable Object> body = body("checklistRevision", ComplianceDefaults.INTERNAL_PLAN_ITEMS_REVISION,
                "checkedText", browser.json(browser.get(PLAN + "/form"))
                        .path("checklist")
                        .path("checkedText")
                        .asString(),
                "groups", planGroups(Map.of()));
        body.putAll(body(pairs));
        return body;
    }

    static String json(Map<String, @Nullable Object> body) {
        return JSON.writeValueAsString(body);
    }

    static Map<String, @Nullable Object> body(@Nullable Object... pairs) {
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            body.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return body;
    }

    /** 요청 밖에서 서비스를 부를 때 쓰는 최고관리자의 모습. */
    static AdminPrincipal createPrincipal(TestAdmin admin) {
        return new AdminPrincipal(admin.id(), admin.username(), "점검자", admin.roleId(), "최고관리자", true, Set.of(),
                null);
    }

    /** 감사 기록 한 행을 그 관리자의 것으로 남긴다. */
    static void createAudit(AuditLog auditLog, AuditActionType action, long adminId, @Nullable String subjectRef,
            Map<String, Object> detail) {
        AuditEntry.Builder entry = AuditEntry.builder(action)
                .actor(AuditActor.admin(adminId, "시험 관리자"))
                .target("test", null)
                .subjectRef(subjectRef);
        detail.forEach(entry::detail);
        auditLog.recordInNewTransaction(entry.build());
    }

    /** 그 작업 종류의 감사 기록을 모두 그 시각의 것으로 옮긴다. */
    static void moveAudit(String action, Instant at) {
        db().sql("UPDATE kasl_audit.audit_log SET occurred_at = :at WHERE action = :action")
                .param("at", Timestamp.from(at))
                .param("action", action)
                .update();
    }

    /** 그 작업 종류의 감사 기록의 접속지를 바꾼다. */
    static void setAuditIp(String action, String ip) {
        db().sql("UPDATE kasl_audit.audit_log SET ip = CAST(:ip AS inet) WHERE action = :action")
                .param("ip", ip)
                .param("action", action)
                .update();
    }

    static long auditCount(String action) {
        return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    static @Nullable String auditDetail(String action, String key) {
        return db().sql("""
                SELECT detail ->> :key FROM kasl_audit.audit_log WHERE action = :action ORDER BY id DESC LIMIT 1
                """)
                .param("key", key)
                .param("action", action)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    static long rowCount(String table) {
        return db().sql("SELECT count(*) FROM kasl_audit." + table)
                .query(Long.class)
                .single();
    }

    static String accountStatus(long adminUserId) {
        return db().sql("SELECT status FROM kasl.admin_user WHERE id = :id")
                .param("id", adminUserId)
                .query(String.class)
                .single();
    }

    /** 점검 알림의 종류들. */
    static List<String> alertKinds(AdminBrowser browser) {
        MockHttpServletResponse response = browser.get(ALERTS);
        assertThat(response.getStatus()).as("점검 알림 응답")
                .isEqualTo(200);
        List<String> kinds = new ArrayList<>();
        for (JsonNode alert : browser.json(response)) {
            kinds.add(alert.path("kind")
                    .asString());
        }
        return kinds;
    }

    /** 이상 징후 종류 하나의 건수. */
    static long anomalyCount(JsonNode summary, AccessAnomalyKind kind) {
        for (JsonNode count : summary.path("anomalies")) {
            if (count.path("kind")
                    .asString()
                    .equals(kind.name())) {
                return count.path("count")
                        .asLong();
            }
        }
        throw new IllegalStateException("응답에 없는 이상 징후 종류: " + kind);
    }

    /** 접속기록 점검을 저장하고 응답을 돌려준다. */
    static MockHttpServletResponse saveAccessReview(AdminBrowser browser, String opinion) {
        return browser.postJson(ACCESS, json(body("opinion", opinion, "serverAccessChecked", true)));
    }

    /** 내부 관리계획을 만들어 오늘 날짜로 시행한다(관리 API로, 재인증한 브라우저여야 한다). */
    static void createInternalPlan(AdminBrowser browser, String today) {
        String base = "/api/admin/policy-documents";
        JsonNode draft = browser.json(browser.postJson(base, "{\"kind\":\"INTERNAL_PLAN\"}"));
        long id = draft.path("id")
                .asLong();
        JsonNode updated = browser.json(browser.putJson(base + "/" + id, json(body("bodyHtml",
                "<p>내부 관리계획 본문</p>", "lockVersion",
                draft.path("lockVersion")
                        .asLong()))));
        MockHttpServletResponse response = PolicyTestSupport.enforce(browser, updated, LocalDate.parse(today));
        assertThat(response.getStatus()).as("내부 관리계획 시행 응답")
                .isEqualTo(200);
    }
}
