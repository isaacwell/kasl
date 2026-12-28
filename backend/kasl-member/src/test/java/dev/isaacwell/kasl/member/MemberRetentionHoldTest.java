package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldBasis;
import dev.isaacwell.kasl.retention.RetentionHoldReasonType;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원의 자동 삭제 보류 (코어 {@code RetentionHolds}): 보류가 걸린 회원은 장기 미이용 자동 파기가 건너뛰고, 해제하면 다음 실행이 파기한다. 회원 보류에는 기간을 둘 수 있고, 그 기간에
 * 쓴 것만 다른 모듈이 함께 붙잡는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberRetentionHoldTest {

    private static final String BASE = "/api/admin/retention-holds";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberJobs jobs;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private Reports reports;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static long memberCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member")
                .query(Long.class)
                .single();
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    /** 최고관리자가 재인증 뒤 API로 회원 보류를 등록한다. 보류의 id를 돌려준다. */
    private long createHold(long memberId, LocalDate expiresOn) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(BASE, "{\"targetType\":\"member\",\"targetId\":" + memberId
                + ",\"basis\":\"OTHER\",\"reason\":\"보전 요청 공문에 따른 보류\",\"reference\":\"시험-2026-0199\",\"expiresOn\":\""
                + expiresOn
                + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    /** 그 브라우저(회원이거나 비회원)가 작성자 없는 글을 신고하고 관리자가 기각한다. 신고의 id를 돌려준다. */
    private long createHandledReport(AdminBrowser browser) {
        long noteId = MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (NULL, '시험 글') RETURNING id")
                .query(Long.class)
                .single();
        MockHttpServletResponse response = browser.postJson("/api/public/reports", "{\"targetType\":\""
                + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                + ",\"reason\":\"SPAM\",\"illegalKinds\":null,\"detail\":\"시험 신고\"}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        long reportId = MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long version = admin.json(admin.get("/api/admin/reports/" + reportId))
                .get("version")
                .asLong();
        int status = admin.postJson("/api/admin/reports/" + reportId + "/handle", "{\"action\":\"DISMISS\","
                + "\"days\":null,\"note\":\"시험 처리\",\"confirmedNotIllegal\":true,\"version\":" + version + "}")
                .getStatus();
        assertThat(status).as("신고 처리 응답")
                .isEqualTo(200);
        return reportId;
    }

    private static List<Long> remainingReports() {
        return MemberFixtures.superuser()
                .sql("SELECT id FROM kasl.report ORDER BY id")
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 안내를 받고 파기의 때가 된 상태로 만든다(가입 뒤 336일에 안내, 31일 뒤). */
    private void passDormantPeriod() {
        clock.advance(Duration.ofDays(336));
        jobs.processDormant();
        clock.advance(Duration.ofDays(31));
    }

    @Nested
    @DisplayName("processDormant 테스트")
    class ProcessDormantTest {

        @Test
        @DisplayName("보류가 걸린 회원은 파기의 때가 돼도 파기하지 않고 다른 회원은 그대로 파기한다")
        void processDormant_memberUnderHold_isKeptWhileOthersArePurged() {
            // Given
            String email = MemberFixtures.email("held-member");
            MemberFixtures.activeMember(admins, mails, email, "보류된 회원");
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("plain-member"), "지워질 회원");
            passDormantPeriod();
            createHold(MemberFixtures.memberId(email), today().plusDays(90));

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(purged + " " + memberCount()).isEqualTo("1 1");
        }

        @Test
        @DisplayName("보류를 해제하면 다음 실행이 파기한다")
        void processDormant_holdReleased_purgesOnNextRun() {
            // Given
            String email = MemberFixtures.email("released-member");
            MemberFixtures.activeMember(admins, mails, email, "풀려날 회원");
            passDormantPeriod();
            long holdId = createHold(MemberFixtures.memberId(email), today().plusDays(90));
            int held = jobs.processDormant();
            RetentionHold hold = holds.list(false, 0, 10)
                    .get(0);
            holds.release(holdId, "요청 기관의 종결 통보", hold.version());

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(held + " " + purged + " " + memberCount()).isEqualTo("0 1 0");
        }

        @Test
        @DisplayName("보류가 만료되면 따로 해제하지 않아도 다음 실행이 파기한다")
        void processDormant_holdExpired_purgesOnNextRun() {
            // Given
            String email = MemberFixtures.email("expired-hold");
            MemberFixtures.activeMember(admins, mails, email, "기한이 지날 회원");
            passDormantPeriod();
            createHold(MemberFixtures.memberId(email), today().plusDays(5));
            int held = jobs.processDormant();
            clock.advance(Duration.ofDays(6));

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(held + " " + purged + " " + memberCount()).isEqualTo("0 1 0");
        }
    }

    @Nested
    @DisplayName("purgeRecords 테스트")
    class PurgeRecordsTest {

        @Test
        @DisplayName("보류된 회원이 접수한 신고의 기록은 3년이 지나도 지우지 않고 다른 사람의 신고만 지운다")
        void purgeRecords_reportByMemberUnderHold_isKept() {
            // Given
            String email = MemberFixtures.email("held-reporter");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "신고한 회원");
            long mine = createHandledReport(member);
            createHandledReport(admins.newBrowser()
                    .remoteAddress("203.0.113.191"));
            clock.advance(Duration.ofDays(3 * 366));
            createHold(MemberFixtures.memberId(email), today().plusDays(90));

            // When
            int purged = reports.purgeRecords();

            // Then
            assertThat(purged + " " + remainingReports()).isEqualTo("1 [" + mine + "]");
        }
    }

    @Nested
    @DisplayName("searchTargets 테스트")
    class SearchTargetsTest {

        @Test
        @DisplayName("보류 등록 화면에서 회원을 이메일 주소 전체나 닉네임 일부로 찾으면 닉네임과 가린 이메일이 나오고, 이메일 일부로는 나오지 않는다")
        void searchTargets_memberByEmailOrNickname_returnsMember() {
            // Given
            String email = MemberFixtures.email("hold-search");
            MemberFixtures.activeMember(admins, mails, email, "보전대상회원");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode byPartOfEmail = admin.json(admin.get(BASE + "/targets/member?q=hold-search"));
            JsonNode byEmail = admin.json(admin.get(BASE + "/targets/member?q=" + email.toUpperCase(Locale.ROOT)));
            JsonNode byNickname = admin.json(admin.get(BASE + "/targets/member?q=보전대상"));

            // Then
            assertThat(byPartOfEmail.get("items")
                    .toString()).isEqualTo("[]");
            String joined = byEmail.at("/items/0/date")
                    .asString();
            assertThat(joined).matches("20\\d\\d-\\d\\d-\\d\\d");
            assertThat(List.of(byEmail.get("items")
                    .toString(),
                    byNickname.get("items")
                            .toString()))
                    .containsOnly("[{\"type\":\"member\",\"id\":" + id
                            + ",\"label\":\"보전대상회원\",\"author\":null,\"date\":\"" + joined
                            + "\",\"status\":\"활성\",\"detail\":\"me***" + email.substring(email.indexOf('@'))
                            + "\"}]");
        }
    }

    @Nested
    @DisplayName("everCovered 테스트")
    class EverCoveredTest {

        @Test
        @DisplayName("회원 보류는 기간 안에 쓴 것만 덮고, 끝난 뒤에는 걸린 적이 있었다는 것만 남는다")
        void everCovered_memberHoldWithPeriod_coversOnlyPeriodAndRemembers() {
            // Given
            holds.register(new RetentionHoldOperations.Draft(RetentionHoldOperations.MEMBER_TYPE, 41,
                    today().minusDays(10), today()
                            .minusDays(5),
                    RetentionHoldBasis.OTHER, "시험", null, today().plusDays(3),
                    new RetentionHold.Legal(
                            RetentionHoldReasonType.INVESTIGATION, null, null, null, Set.of()),
                    RetentionHold.Notice
                            .none(),
                    null, RetentionHold.Investigation.none()));
            boolean inside = holds.covers("comment", 900, 41L, clock.instant()
                    .minus(Duration.ofDays(7)));
            boolean outside = holds.covers("comment", 901, 41L, clock.instant()
                    .minus(Duration.ofDays(1)));
            boolean otherMember = holds.covers("comment", 902, 42L, clock.instant()
                    .minus(Duration.ofDays(7)));

            // When
            clock.advance(Duration.ofDays(5));

            // Then
            assertThat(inside + " " + outside + " " + otherMember + " " + holds.covers("comment", 900, 41L, clock
                    .instant()
                    .minus(Duration.ofDays(12))) + " "
                    + holds.everCovered("comment", 900, 41L, clock.instant()
                            .minus(Duration.ofDays(12))))
                    .isEqualTo("true false false false true");
        }
    }

    @Nested
    @DisplayName("보류에서 만든 요구의 수정 테스트")
    class LinkedRequestTest {

        private static final String REQUESTS = "/api/admin/privacy-requests";

        @Test
        @DisplayName("보류한 회원이 파기된 뒤에도 그 보류에서 만든 요구의 접수 내용을 고칠 수 있고 회원 참조가 남는다")
        void update_purgedMember_savesAndKeepsReference() {
            // Given
            String email = MemberFixtures.email("purged-requester");
            MemberFixtures.activeMember(admins, mails, email, "파기될 회원");
            passDormantPeriod();
            long memberId = MemberFixtures.memberId(email);
            long holdId = createHold(memberId, today().plusDays(90));
            AdminBrowser before = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long requestId = before.json(before.postJson(BASE + "/" + holdId + "/access-request",
                    "{\"requestedOn\":\"" + today() + "\",\"channel\":\"EMAIL\"}"))
                    .at("/accessRequests/0/id")
                    .asLong();
            holds.release(holdId, "요청 기관의 종결 통보", holds.list(false, 0, 10)
                    .get(0)
                    .version());
            assertThat(jobs.processDormant()).isEqualTo(1);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.putJson(REQUESTS + "/" + requestId, "{\"receivedOn\":\""
                    + today() + "\",\"channel\":\"PHONE\",\"kinds\":[\"ACCESS\"],\"relation\":\"SELF\","
                    + "\"requestDetail\":\"고친 요구 내용\",\"memberId\":null,\"subjectRefs\":[\"member:" + memberId
                    + "\"],\"version\":0}");

            // Then
            JsonNode saved = admin.json(response);
            assertThat(response.getStatus() + " " + saved.path("channel")
                    .asString() + " "
                    + saved.path("subject")
                            .asString())
                    .isEqualTo("200 PHONE member:" + memberId);
        }

        @Test
        @DisplayName("요구를 받은 뒤에 건 보류의 상세에도 그 회원의 요구가 나온다")
        void detail_holdAfterRequest_listsRequest() {
            // Given
            String email = MemberFixtures.email("hold-after-request");
            MemberFixtures.activeMember(admins, mails, email, "요구한 회원");
            long memberId = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            MockHttpServletResponse created = admin.postJson(REQUESTS, "{\"receivedOn\":\"" + today()
                    + "\",\"channel\":\"PHONE\",\"kinds\":[\"DELETION\"],\"relation\":\"SELF\","
                    + "\"requestDetail\":\"삭제 요구\",\"memberId\":" + memberId + ",\"subjectRefs\":[\"member:"
                    + memberId + "\"]}");
            assertThat(created.getStatus()).as("요구 등록 응답")
                    .isEqualTo(201);
            long requestId = admin.json(created)
                    .get("id")
                    .asLong();

            // When
            long holdId = createHold(memberId, today().plusDays(90));

            // Then
            JsonNode detail = admin.json(admin.get(BASE + "/" + holdId));
            assertThat(detail.at("/accessRequests/0/id")
                    .asLong()).isEqualTo(requestId);
        }
    }
}
