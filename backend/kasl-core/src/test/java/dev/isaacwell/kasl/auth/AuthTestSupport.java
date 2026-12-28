package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.auth.internal.AdminSessions;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.TestAdmin;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 인증 영역 테스트가 DB를 직접 읽을 때 쓰는 조회. superuser 연결을 쓴다.
 */
final class AuthTestSupport {

    private AuthTestSupport() {
    }

    static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    static void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    /** 그 작업 종류의 감사 기록에서 detail의 한 값을 시간순으로. */
    static List<@Nullable String> auditDetails(AuthAuditAction action, String detailKey) {
        return db().sql("SELECT detail->>:key FROM kasl_audit.audit_log WHERE action = :action ORDER BY id")
                .param("key", detailKey)
                .param("action", action.code())
                .query(String.class)
                .list();
    }

    static int auditCount(AuthAuditAction action) {
        return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action.code())
                .query(Integer.class)
                .single();
    }

    static String accountStatus(long adminUserId) {
        return db().sql("SELECT status FROM kasl.admin_user WHERE id = :id")
                .param("id", adminUserId)
                .query(String.class)
                .single();
    }

    static int failedLoginCount(long adminUserId) {
        return db().sql("SELECT failed_login_count FROM kasl.admin_user WHERE id = :id")
                .param("id", adminUserId)
                .query(Integer.class)
                .single();
    }

    static boolean isLocked(long adminUserId) {
        return db().sql("SELECT locked_until IS NOT NULL FROM kasl.admin_user WHERE id = :id")
                .param("id", adminUserId)
                .query(Boolean.class)
                .single();
    }

    static List<Long> credentialIds(long adminUserId) {
        return db().sql("SELECT id FROM kasl.admin_credential WHERE admin_user_id = :id ORDER BY id")
                .param("id", adminUserId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    static long signCount(long credentialId) {
        return db().sql("SELECT sign_count FROM kasl.admin_credential WHERE id = :id")
                .param("id", credentialId)
                .query(Long.class)
                .single();
    }

    /** 재인증하고 복구 코드를 다시 발급받는다. */
    static List<String> regenerateRecoveryCodes(AdminBrowser browser) {
        browser.reauthenticate();
        MockHttpServletResponse response = browser.post("/api/admin/me/recovery-codes/regenerate");
        List<String> codes = new ArrayList<>();
        for (JsonNode code : browser.json(response)
                .get("codes")) {
            codes.add(code.asString());
        }
        return codes;
    }

    /** 테스트 계정의 이메일 주소({@code AdminTestClient}가 만드는 형식). */
    static String emailOf(TestAdmin admin) {
        return admin.username() + "@example.org";
    }

    /**
     * 그 종류의 발송 대기 행의 받는 사람(넣은 순서). 받는 사람 주소는 보내기 전(PENDING)에만 남으므로 아직 보내지 않은 알림 메일만 본다. 보낸 메일의 받는 사람은
     * {@code CapturedMails}로 본다.
     */
    static List<String> outboxRecipients(String kind) {
        return db().sql("SELECT recipient FROM kasl.mail_outbox WHERE kind = :kind AND status = 'PENDING' ORDER BY id")
                .param("kind", kind)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 발송 대기 테이블의 모든 글자 열을 이어 붙인 것(누출 검사용). */
    static String outboxDump() {
        List<String> rows = db().sql("""
                SELECT concat_ws('|', kind, recipient, subject, body, body_html, status, last_error)
                  FROM kasl.mail_outbox ORDER BY id
                """)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
        return String.join("\n", rows);
    }

    static int sessionCount(long adminUserId) {
        return db().sql("SELECT count(*) FROM kasl.spring_session WHERE principal_name = :name")
                .param("name", AdminSessions.principalName(adminUserId))
                .query(Integer.class)
                .single();
    }
}
