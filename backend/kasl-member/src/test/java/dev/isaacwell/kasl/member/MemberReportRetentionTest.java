package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 사전조치의무사업자의 신고 기록 보관: 불법촬영물등 신고는 처리 기록을 1년으로 골라도 불법촬영물등 유통방지 고시 제5조 ④에 따라 3년 두고, 그 밖의 신고는 고른 1년이 지나면 지운다. 불법촬영물등인지는 접수
 * 사유로만 정한다. 처리 결과(조치하지 않음 포함)와 세부 사유가 있는지는 보지 않는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.legal.telecom-business=yes",
        "kasl.legal.preventive-measure-operator=yes", "kasl.legal.records-retention-years=1",
        "kasl.legal.request-documents-retention-months=6"})
class MemberReportRetentionTest {

    private static final String REPORT = "/api/public/reports";

    private static final String ADMIN = "/api/admin/reports";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Reports reports;

    private int nextIp = 1;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static long createNote() {
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (NULL, '시험 글') RETURNING id")
                .query(Long.class)
                .single();
    }

    /** 비회원이 글을 신고하고 그 신고의 id를 돌려준다. */
    private long createReport(long noteId, String reason) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113." + nextIp++)
                .postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                        + ",\"reason\":\"" + reason + "\",\"illegalKinds\":" + kinds + ",\"detail\":\"시험 신고\"}");
        assertThat(response.getStatus()).isEqualTo(201);
        return MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    /** 관리자가 신고를 처리한다. 처리 완료는 지금 시계다. */
    private void handle(long reportId, String action) {
        long version = MemberFixtures.superuser()
                .sql("SELECT version FROM kasl.report WHERE id = :id")
                .param("id", reportId)
                .query(Long.class)
                .single();
        MockHttpServletResponse handled = admins.loginWith("reports:VIEW", "reports:UPDATE")
                .postJson(ADMIN + "/" + reportId + "/handle", "{\"action\":\"" + action
                        + "\",\"days\":null,\"note\":\"시험 처리\",\"confirmedNotIllegal\":true,\"version\":" + version
                        + "}");
        assertThat(handled.getStatus()).isEqualTo(200);
    }

    /**
     * 처리를 마친 신고를 만든다. 불법촬영물등 신고는 같은 글에 두 번 신고해 처음 신고(자동 차단)는 "해제", 해제한 뒤의 신고(다시 막지 않고 접수)는 "조치하지 않음"으로 끝낸다. 그 밖의 사유는
     * "조치하지 않음"으로 끝낸다.
     */
    private void createClosedReports(String reason) {
        long noteId = createNote();
        long first = createReport(noteId, reason);
        if ("ILLEGAL_FILMING".equals(reason)) {
            handle(first, "RESTORE");
            handle(createReport(noteId, reason), "DISMISS");
        } else {
            handle(first, "DISMISS");
        }
    }

    private Instant yearsAfterNow(int years) {
        return KstTime.toDateTime(clock.instant())
                .plusYears(years)
                .toInstant();
    }

    private static String remainingReasons() {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(string_agg(reason, ',' ORDER BY id), 'none') FROM kasl.report")
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("purgeRecords 테스트")
    class PurgeRecordsTest {

        @Test
        @DisplayName("고른 1년이 지나면 스팸·권리침해 신고는 지우고 불법촬영물등 신고는 조치하지 않음·해제로 끝났어도 남긴다")
        void purgeRecords_afterOneYear_keepsIllegalFilmingOnly() {
            // Given
            createClosedReports("SPAM");
            createClosedReports("RIGHTS_INFRINGEMENT");
            createClosedReports("ILLEGAL_FILMING");
            clock.set(yearsAfterNow(2));

            // When
            reports.purgeRecords();

            // Then
            assertThat(remainingReasons()).isEqualTo("ILLEGAL_FILMING,ILLEGAL_FILMING");
        }

        @Test
        @DisplayName("세부 사유가 없는 불법촬영물등 신고 행(다시 적용 기록 등)도 접수 사유로 3년 남긴다")
        void purgeRecords_illegalFilmingWithoutKinds_keepsThreeYears() {
            // Given
            createClosedReports("ILLEGAL_FILMING");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.report SET illegal_kinds = NULL")
                    .update();
            clock.set(yearsAfterNow(2));

            // When
            reports.purgeRecords();

            // Then
            assertThat(remainingReasons()).isEqualTo("ILLEGAL_FILMING,ILLEGAL_FILMING");
        }

        @Test
        @DisplayName("불법촬영물등 신고도 처리 완료일부터 3년이 지나면 지운다")
        void purgeRecords_afterThreeYears_deletesIllegalFilming() {
            // Given
            createClosedReports("ILLEGAL_FILMING");
            clock.set(yearsAfterNow(3));

            // When
            reports.purgeRecords();

            // Then
            assertThat(remainingReasons()).isEqualTo("none");
        }
    }

    @Nested
    @DisplayName("retention 테스트")
    class RetentionTest {

        @Test
        @DisplayName("신고 목록의 보관 기간은 고른 1년과 불법촬영물등 신고의 3년을 함께 준다")
        void retention_preventiveShort_returnsChosenAndIllegalFilmingYears() {
            // Given
            AdminBrowser admin = admins.loginWith("reports:VIEW");

            // When
            JsonNode body = admin.json(admin.get(ADMIN + "/retention"));

            // Then
            assertThat(body.get("years")
                    .asInt() + " "
                    + body.get("illegalFilmingYears")
                            .asInt())
                    .isEqualTo("1 3");
        }
    }
}
