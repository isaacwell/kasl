package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.MemoryPosts;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 조치의 내용과 조회를 확인하는 테스트의 공통 도구: 신고 접수, 처리, 기관 요청 등록. */
abstract class MeasureTestSupport {

    static final String REPORTS = "/api/admin/reports";

    static final String LEGAL = "/api/admin/legal-requests";

    static final String OPS_EMAIL = "ops@example.com";

    /** 2026-04-06(월) 9시(한국 시간). */
    static final Instant MONDAY = Instant.parse("2026-04-06T00:00:00Z");

    @Autowired
    AdminTestClient admins;

    @Autowired
    CapturedMails mails;

    @Autowired
    MailOutbox outbox;

    @Autowired
    MutableClock clock;

    private int visitor;

    /** 이 테스트가 사용하는 신고 대상. */
    abstract MemoryPosts posts();

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts().reset();
        clock.set(MONDAY);
        visitor = 10;
    }

    static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    String target(long post) {
        return "\"targetType\":\"" + posts().type() + "\",\"targetId\":" + post;
    }

    MockHttpServletResponse tryReport(long post, String reason) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        return admins.newBrowser()
                .remoteAddress("203.0.113." + visitor++)
                .postJson(ReportLookup.PUBLIC_PATH, "{" + target(post) + ",\"reason\":\"" + reason
                        + "\",\"illegalKinds\":" + kinds + "}");
    }

    /** 새 방문자가 글을 신고하고 신고의 번호를 돌려준다. */
    long report(long post, String reason) {
        assertThat(tryReport(post, reason).getStatus()).as("신고 응답")
                .isEqualTo(201);
        return lastReport();
    }

    static long lastReport() {
        return db().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    JsonNode view(long reportId) {
        AdminBrowser admin = reportAdmin();
        return admin.json(admin.get(REPORTS + "/" + reportId));
    }

    MockHttpServletResponse tryHandle(long reportId, String fields) {
        return reportAdmin().postJson(REPORTS + "/" + reportId + "/handle", "{" + fields
                + ",\"note\":\"직접 확인함\",\"version\":" + view(reportId).get("version")
                        .asLong()
                + "}");
    }

    void handle(long reportId, String fields) {
        MockHttpServletResponse response = tryHandle(reportId, fields);
        assertThat(response.getStatus()).as(fields)
                .isEqualTo(200);
    }

    /** 방송미디어통신심의위원회의 시정요구를 등록한다. 요청의 번호를 돌려준다. */
    long correction(long post, boolean notifyAuthor) {
        AdminBrowser admin = reportAdmin();
        MockHttpServletResponse response = admin.postJson(LEGAL, "{\"basis\":\"KCSC_CORRECTION\","
                + "\"measure\":\"DELETE_OR_BLOCK\",\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\","
                + "\"notifyReason\":\"시험\",\"notifyAuthor\":" + notifyAuthor
                + ",\"receivedOn\":\"2026-04-06\",\"targets\":[{" + target(post) + "}]}");
        assertThat(response.getStatus()).as("요청 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
    }

    void legalAction(long requestId, String action) {
        AdminBrowser admin = reportAdmin();
        long version = admin.json(admin.get(LEGAL + "/" + requestId))
                .get("version")
                .asLong();
        assertThat(admin.postJson(LEGAL + "/" + requestId + "/actions", "{\"action\":\"" + action + "\",\"version\":"
                + version + "}")
                .getStatus()).as(action)
                .isEqualTo(200);
    }

    /** 그 주소로 보낸 메일. */
    List<MailMessage> sentTo(String address) {
        outbox.deliverPending();
        return mails.to(address);
    }
}
