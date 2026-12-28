package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 아청법 제34조 ②의 신고의무 기관(여기서는 학교)이 아동·청소년성착취물 신고를 삭제로 처리할 때의 수사기관 신고 기록.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = "kasl.legal.child-protection-facilities=school")
class ModerationInvestigatorReportTest {

    private static final String ADMIN = "/api/admin/reports";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ModerationGuestReportTest.GuestPosts posts;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.reset();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** 비회원이 새 글 하나를 그 종류로 신고한다. 신고의 id를 돌려준다. */
    private long createReport(String kind) {
        long id = posts.create();
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113.90")
                .postJson(ReportLookup.PUBLIC_PATH,
                        "{\"targetType\":\"" + ModerationGuestReportTest.GuestPosts.TYPE + "\",\"targetId\":" + id
                                + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"" + kind + "\"]}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private static List<String> errorFields(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> fields = new ArrayList<>();
        for (JsonNode error : browser.json(response)
                .path("errors")) {
            fields.add(error.get("field")
                    .asString());
        }
        return fields;
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("성착취물 신고를 삭제로 처리하면서 수사기관 신고 기록이 없으면 지우지 않고 400이다")
        void handle_removeChildMaterialWithoutInvestigatorReport_isRejected() {
            // Given
            long reportId = createReport("CHILD_SEXUAL_EXPLOITATION");
            AdminBrowser admin = reportAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"REMOVE\",\"note\":\"직접 확인함\",\"version\":0}");

            // Then
            String status = superuser().sql("SELECT status FROM kasl.report WHERE id = :id")
                    .param("id", reportId)
                    .query(String.class)
                    .single();
            assertThat(response.getStatus() + " " + errorFields(admin, response) + " " + status).isEqualTo(
                    "400 [investigatorReportedOn] BLOCKED");
        }

        @Test
        @DisplayName("수사기관에 신고한 날과 기관을 적으면 지우고 신고 기록이 신고와 감사 로그에 남는다")
        void handle_removeChildMaterialWithInvestigatorReport_recordsAndAudits() {
            // Given
            long reportId = createReport("CHILD_SEXUAL_EXPLOITATION");
            AdminBrowser admin = reportAdmin();

            // When
            JsonNode view = admin.json(admin.postJson(ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"REMOVE\",\"note\":\"직접 확인함\",\"version\":0,\"investigatorReportedOn\":\""
                            + KstTime.today(clock) + "\","
                            + "\"investigatorAgency\":\"가상경찰서 여성청소년과\",\"investigatorReceipt\":\"접수-1\"}"));

            // Then
            String audited = superuser().sql("SELECT detail ->> 'investigatorAgency' FROM kasl_audit.audit_log"
                    + " WHERE action = 'report.handle'")
                    .query(String.class)
                    .single();
            assertThat(view.get("status")
                    .asString() + " "
                    + view.get("investigatorReport")
                            .get("agency")
                            .asString()
                    + " " + audited).isEqualTo(
                            "REMOVED 가상경찰서 여성청소년과 가상경찰서 여성청소년과");
        }

        @Test
        @DisplayName("성착취물이 아닌 불법촬영물 신고의 삭제에는 수사기관 신고 기록을 받지 않아도 된다")
        void handle_removeOtherIllegalWithoutInvestigatorReport_removes() {
            // Given
            long reportId = createReport("NONCONSENSUAL_FILMING");

            // When
            MockHttpServletResponse response = reportAdmin().postJson(ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"REMOVE\",\"note\":\"직접 확인함\",\"version\":0}");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }
}
