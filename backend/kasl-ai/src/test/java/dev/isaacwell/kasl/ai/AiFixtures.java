package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.ai.internal.AiAdminController;
import dev.isaacwell.kasl.ai.internal.AiAuditAction;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * AI 모듈 테스트가 함께 쓰는 것: 공유 상태 초기화, 요청 본문, 기록 조회. 관리자 API는 실제 로그인으로 부른다.
 */
final class AiFixtures {

    static final String RUN = AiAdminController.BASE + "/tasks/%s/run";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private AiFixtures() {
    }

    /** 편집 화면의 작업이 알리는 글: 테스트용 글의 만들기 화면. */
    static final Map<String, Object> NEW_POST_TARGET = Map.of("menu", AiTestApplication.TEST_POST);

    /** 테스트마다 빈 DB, 처음 시각, 빈 각본, 꺼진 끄기 스위치에서 시작한다. */
    static void reset(ScriptedAiProvider provider, MutableClock clock, Settings settings) {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        provider.reset();
        settings.set(AiSettings.PAUSED, false, SettingChange.because("테스트 초기화"));
        settings.set(AiSettings.ALT_TEXT_IMAGES, false, SettingChange.because("테스트 초기화"));
    }

    /** 테스트용 글을 만들고 고칠 수 있는 관리자로 로그인한다(작성 보조의 권한). */
    static AdminBrowser editor(AdminTestClient admins) {
        return admins.loginWith(AiTestApplication.TEST_POST + ":VIEW", AiTestApplication.TEST_POST + ":CREATE",
                AiTestApplication.TEST_POST + ":UPDATE");
    }

    /** 테스트용 글을 만들 수 있는 관리자의 주체(게이트웨이를 직접 부르는 테스트). */
    static AdminPrincipal editorPrincipal(TestAdmin admin) {
        return new AdminPrincipal(admin.id(), admin.username(), "시험", admin.roleId(), "역할", false, Set.of(
                new AdminPermission(AiTestApplication.TEST_POST, PermissionAction.CREATE)), null);
    }

    static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    static String json(Object value) {
        return JSON.writeValueAsString(value);
    }

    /** 입력 text 하나를 보내는 실행 요청(테스트용 글의 만들기 화면에서). */
    static String runBody(String text) {
        return json(Map.of("input", Map.of("text", text), "target", NEW_POST_TARGET));
    }

    /** 입력 text를 보내면서 개인정보를 확인했다고 알리는 실행 요청. */
    static String confirmedRunBody(String text) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("input", Map.of("text", text));
        body.put("personalDataConfirmed", true);
        body.put("target", NEW_POST_TARGET);
        return json(body);
    }

    static MockHttpServletResponse run(AdminBrowser browser, String task, String text) {
        return browser.postJson(RUN.formatted(task), runBody(text));
    }

    static String usageRows(String columns) {
        return String.join(";", superuser().sql("SELECT concat_ws(',', " + columns + ") FROM kasl.ai_usage ORDER BY id")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list());
    }

    static List<AuditRecord> audit(AuditLog auditLog, AiAuditAction action) {
        return auditLog.find(AuditLogQuery.builder()
                .action(action)
                .build(), Pageable.unpaged())
                .getContent();
    }
}
