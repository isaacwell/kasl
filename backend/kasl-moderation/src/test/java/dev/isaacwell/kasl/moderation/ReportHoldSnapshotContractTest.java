package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 신고 기록의 사본(신고 모듈)이 계약을 지키는지: 비회원이 공개 신고로 낸 신고의 사유·내용과 연락처가 그대로 남는다. 신고는 신고인이 고치거나 지우는 경로가 없다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ReportHoldSnapshotContractTest extends HoldSnapshotContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private MutableClock clock;

    @Override
    protected String targetType() {
        return Reports.RETENTION_TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        return report("SPAM", marker, "");
    }

    private long report(String reason, String detail, String extra) {
        long postId = posts.create();
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113.71")
                .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":"
                        + postId + ",\"reason\":\"" + reason + "\",\"detail\":\"" + detail + "\"" + extra + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    @Test
    @DisplayName("권리침해 신고의 연락받을 이메일은 사본에 평문으로 두지 않고 운영 테이블의 암호문도 넣지 않는다")
    void register_rightsReport_contactNotStoredInPlain() {
        // Given
        long id = report("RIGHTS_INFRINGEMENT", "권리침해-0811", ",\"email\":\"victim-0811@example.com\","
                + "\"emailConsent\":true");

        // When
        long holdId = register(id);

        // Then
        String raw = superuser().sql("""
                SELECT fields::text || ' ' || (text_wrapped_key IS NOT NULL)
                  FROM kasl_retained.hold_snapshot WHERE hold_id = :hold
                """)
                .param("hold", holdId)
                .query(String.class)
                .single();
        assertThat(raw.contains("victim-0811") + " " + raw.contains("\"sealed\"") + " " + raw.endsWith(" true"))
                .as(raw)
                .isEqualTo("false true true");
    }

    @Test
    @DisplayName("최고관리자가 사본을 열거나 내보내면 연락처를 풀어 보이고 운영 테이블의 암호문은 담지 않는다")
    void openAndExport_rightsReport_contactDecrypted() {
        // Given
        long id = report("RIGHTS_INFRINGEMENT", "권리침해-0812", ",\"email\":\"victim-0812@example.com\","
                + "\"emailConsent\":true");
        long holdId = register(id);
        RetainedSnapshot snapshot = holds.snapshots(holdId)
                .get(0);

        // When
        List<RetainedField> opened = holds.openSnapshot(holdId, snapshot.id())
                .fields();
        List<RetainedField> exported = holds.exportSnapshots(holdId, "경찰서 공문 제출")
                .snapshots()
                .get(0)
                .fields();

        // Then
        String all = opened.stream()
                .map(RetainedField::value)
                .collect(Collectors.joining("\n"));
        assertThat(contact(opened) + " | " + contact(exported) + " | " + all.contains("\"sealed\""))
                .isEqualTo("RIGHTS_EMAIL: victim-0812@example.com | RIGHTS_EMAIL: victim-0812@example.com | false");
    }

    @Test
    @DisplayName("보류를 해제하면 연락처의 암호문과 감싼 키가 함께 지워져 다시 풀 수 없다")
    void release_rightsReport_contactKeyDestroyed() {
        // Given
        long id = report("RIGHTS_INFRINGEMENT", "권리침해-0813", ",\"email\":\"victim-0813@example.com\","
                + "\"emailConsent\":true");
        long holdId = register(id);
        String keyName = superuser().sql("SELECT text_key_name FROM kasl_retained.hold_snapshot WHERE hold_id = :hold")
                .param("hold", holdId)
                .query(String.class)
                .single();
        RetentionHold hold = holds.find(holdId)
                .orElseThrow();

        // When
        holds.release(holdId, "수사기관의 종결 통보", hold.version());

        // Then
        long left = superuser().sql("SELECT count(*) FROM kasl_retained.hold_snapshot WHERE text_key_name = :name")
                .param("name", keyName)
                .query(Long.class)
                .single();
        assertThat(left + " " + holds.snapshots(holdId)
                .size()).isEqualTo("0 0");
    }

    private static String contact(List<RetainedField> fields) {
        return fields.stream()
                .filter(field -> field.labelKey()
                        .equals("kasl.report.snapshot.contact"))
                .map(RetainedField::value)
                .collect(Collectors.joining());
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private long register(long reportId) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson("/api/admin/retention-holds", "{\"targetType\":\""
                + Reports.RETENTION_TYPE + "\",\"targetId\":" + reportId
                + ",\"basis\":\"COURT_ORDER\",\"reason\":\"보전 요청 공문\",\"reference\":\"시험-2026-0811\","
                + "\"expiresOn\":\"" + KstTime.today(clock)
                        .plusDays(30)
                + "\"" + RetentionHoldRequests.requiredFields("COURT_ORDER") + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }
}
