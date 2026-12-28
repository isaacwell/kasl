package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.internal.MemberScheduledSuspensions;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 예약 정지 (저작권법 제133조의2 ②): 시작 시각에 회원을 정지하고 세션을 끝내며, 끝 시각에 푼다. 이미 다른 까닭으로 정지 중이던 회원은 끝 시각에도 풀지 않는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberScheduledSuspensionTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberScheduledSuspensions suspensions;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static String status(long memberId) {
        return MemberFixtures.superuser()
                .sql("SELECT status FROM kasl.member WHERE id = :id")
                .param("id", memberId)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("apply 테스트")
    class ApplyTest {

        @Test
        @DisplayName("시작 시각이 되면 정지하고 로그인 상태를 끝내며, 끝 시각이 되면 저절로 푼다")
        void apply_startAndEnd_suspendsThenResumes() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "예약 정지 회원");
            long memberId = MemberFixtures.memberId(email);
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(3)), "legal-request", 1);

            // When
            int beforeStart = suspensions.apply();
            clock.set(start);
            int started = suspensions.apply();

            // Then
            assertThat(beforeStart).isZero();
            assertThat(started).isEqualTo(1);
            assertThat(status(memberId)).isEqualTo("SUSPENDED");
            assertThat(member.get("/api/member/me")
                    .getStatus()).isEqualTo(401);
            assertThat(MemberFixtures.auditActions()).contains("member.suspension-schedule", "member.suspend");

            clock.set(start.plus(Duration.ofDays(3)));
            suspensions.apply();
            assertThat(status(memberId)).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("이미 다른 까닭으로 정지 중이던 회원은 끝 시각에도 풀지 않는다")
        void apply_alreadySuspended_keepsSuspensionAtEnd() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension-other");
            MemberFixtures.activeMember(admins, mails, email, "이미 정지 회원");
            long memberId = MemberFixtures.memberId(email);
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = status_changed_at WHERE id = :id")
                    .param("id", memberId)
                    .update();
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(1)), "legal-request", 2);

            // When
            clock.set(start);
            suspensions.apply();
            clock.set(start.plus(Duration.ofDays(1)));
            suspensions.apply();

            // Then
            assertThat(status(memberId)).isEqualTo("SUSPENDED");
        }

        @Test
        @DisplayName("겹친 다른 예약이 아직 기간 안이면 앞 예약이 끝나도 풀지 않고 뒤 예약이 끝날 때 푼다")
        void apply_overlappingSchedules_resumesAtLastEnd() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension-overlap");
            MemberFixtures.activeMember(admins, mails, email, "겹친 예약 회원");
            long memberId = MemberFixtures.memberId(email);
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(1)), "legal-request", 3);
            suspensions.schedule(memberId, start.plus(Duration.ofHours(12)), start.plus(Duration.ofDays(3)),
                    "legal-request", 4);
            clock.set(start);
            suspensions.apply();
            clock.set(start.plus(Duration.ofHours(12)));
            suspensions.apply();

            // When
            clock.set(start.plus(Duration.ofDays(1)));
            suspensions.apply();
            String afterFirst = status(memberId);
            clock.set(start.plus(Duration.ofDays(3)));
            suspensions.apply();

            // Then
            assertThat(afterFirst).isEqualTo("SUSPENDED");
            assertThat(status(memberId)).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("정지한 뒤 회원의 상태가 다른 까닭으로 바뀌었으면(풀었다가 다시 정지) 끝 시각에 풀지 않는다")
        void apply_statusChangedAfterStart_keepsSuspension() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension-changed");
            MemberFixtures.activeMember(admins, mails, email, "다시 정지 회원");
            long memberId = MemberFixtures.memberId(email);
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(1)), "legal-request", 5);
            clock.set(start);
            suspensions.apply();
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET status_changed_at = :at WHERE id = :id")
                    .param("at", Timestamp.from(start.plus(Duration.ofHours(2))))
                    .param("id", memberId)
                    .update();

            // When
            clock.set(start.plus(Duration.ofDays(1)));
            suspensions.apply();

            // Then
            assertThat(status(memberId)).isEqualTo("SUSPENDED");
        }

        @Test
        @DisplayName("시작 시각에 활성이 아니었던 회원이 기간 안에 활성이 되면 그때 정지한다")
        void apply_activatedWithinPeriod_suspends() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension-later");
            MemberFixtures.activeMember(admins, mails, email, "나중 활성 회원");
            long memberId = MemberFixtures.memberId(email);
            setStatus(memberId, "GUARDIAN_REQUIRED");
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(2)), "legal-request", 6);
            clock.set(start);
            suspensions.apply();
            setStatus(memberId, "ACTIVE");

            // When
            clock.set(start.plus(Duration.ofHours(5)));
            suspensions.apply();

            // Then
            assertThat(status(memberId)).isEqualTo("SUSPENDED");
        }
    }

    @Nested
    @DisplayName("cancel 테스트")
    class CancelTest {

        @Test
        @DisplayName("요청이 철회되면 그 요청으로 건 정지를 푼다")
        void cancel_startedSchedule_resumes() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension-cancel");
            MemberFixtures.activeMember(admins, mails, email, "철회 회원");
            long memberId = MemberFixtures.memberId(email);
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(3)), "legal-request", 7);
            clock.set(start);
            suspensions.apply();

            // When
            int cancelled = suspensions.cancel("legal-request", 7);

            // Then
            assertThat(cancelled).isEqualTo(1);
            assertThat(status(memberId)).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("시작하기 전에 철회되면 정지를 걸지 않는다")
        void cancel_beforeStart_neverSuspends() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension-cancel-early");
            MemberFixtures.activeMember(admins, mails, email, "미리 철회 회원");
            long memberId = MemberFixtures.memberId(email);
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(3)), "legal-request", 8);

            // When
            suspensions.cancel("legal-request", 8);
            clock.set(start);
            suspensions.apply();

            // Then
            assertThat(status(memberId)).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("관리자가 정지를 푼 뒤 그 요청을 거두어도, 아직 걸리지 않은 다른 예약은 다음 실행이 정지한다")
        void cancel_afterAdminResume_leavesUnstartedScheduleToSuspend() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension-resumed");
            MemberFixtures.activeMember(admins, mails, email, "풀린 회원");
            long memberId = MemberFixtures.memberId(email);
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(3)), "legal-request", 9);
            suspensions.schedule(memberId, start.plus(Duration.ofHours(12)), start.plus(Duration.ofDays(5)),
                    "legal-request", 10);
            clock.set(start);
            suspensions.apply();
            clock.set(start.plus(Duration.ofHours(12)));
            suspensions.apply();
            resumeByAdmin(memberId);

            // When
            suspensions.cancel("legal-request", 9);
            String afterCancel = status(memberId);
            clock.advance(Duration.ofHours(1));
            suspensions.apply();
            String afterNextRun = status(memberId);
            clock.set(start.plus(Duration.ofDays(5)));
            suspensions.apply();

            // Then
            assertThat(List.of(afterCancel, afterNextRun, status(memberId))).containsExactly("ACTIVE", "SUSPENDED",
                    "ACTIVE");
        }

        @Test
        @DisplayName("관리자가 푼 예약에는 다른 예약이 건 정지를 넘기지 않는다: 그 예약이 끝나면 푼다")
        void cancel_otherScheduleLiftedByAdmin_resumes() {
            // Given
            String email = MemberFixtures.email("scheduled-suspension-lifted");
            MemberFixtures.activeMember(admins, mails, email, "먼저 푼 회원");
            long memberId = MemberFixtures.memberId(email);
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            suspensions.schedule(memberId, start, start.plus(Duration.ofDays(5)), "legal-request", 11);
            suspensions.schedule(memberId, start.plus(Duration.ofHours(12)), start.plus(Duration.ofDays(3)),
                    "legal-request", 12);
            clock.set(start);
            suspensions.apply();
            clock.set(start.plus(Duration.ofHours(6)));
            resumeByAdmin(memberId);
            clock.set(start.plus(Duration.ofHours(12)));
            suspensions.apply();
            String during = status(memberId);

            // When
            clock.set(start.plus(Duration.ofDays(3)));
            suspensions.apply();

            // Then
            assertThat(during + " " + status(memberId)).isEqualTo("SUSPENDED ACTIVE");
        }
    }

    /** 관리자가 회원 관리 화면에서 정지를 푼다. */
    private void resumeByAdmin(long memberId) {
        AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                .reauthenticate();
        long version = admin.json(admin.get("/api/admin/members/" + memberId))
                .get("version")
                .asLong();
        MockHttpServletResponse response = admin.postJson("/api/admin/members/" + memberId + "/resume",
                "{\"version\":" + version + "}");
        assertThat(response.getStatus()).as("정지 해제의 상태 코드")
                .isEqualTo(200);
    }

    private static void setStatus(long memberId, String status) {
        MemberFixtures.superuser()
                .sql("UPDATE kasl.member SET status = :status WHERE id = :id")
                .param("status", status)
                .param("id", memberId)
                .update();
    }

    @Nested
    @DisplayName("기관 요청의 계정 정지 API 테스트")
    class LegalSuspensionApiTest {

        private static final String REQUESTS = "/api/admin/legal-requests";

        @Test
        @DisplayName("계정 정지 명령을 받은 회원의 정지를 예약하면 통지한 다음 날부터 7일을 센 뒤 정지하고 기간이 끝나면 푼다")
        void suspend_memberAuthor_schedulesSuspensionAndRecords() {
            // Given
            String email = MemberFixtures.email("legal-suspension");
            MemberFixtures.activeMember(admins, mails, email, "명령 대상 회원");
            long memberId = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            JsonNode created = admin.json(admin.postJson(REQUESTS, "{\"basis\":\"COPYRIGHT_ORDER\","
                    + "\"measure\":\"SUSPEND_ACCOUNT\",\"requester\":\"문화체육관광부\",\"receivedOn\":\""
                    + KstTime.today(clock)
                    + "\",\"targets\":[{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + createNote(
                            memberId)
                    + "}]}"))
                    .get("requests")
                    .get(0);

            // When
            MockHttpServletResponse response = admin.postJson(REQUESTS + "/" + created.get("id")
                    .asLong() + "/suspension", "{\"targetId\":"
                            + created.at("/targets/0/id")
                                    .asLong()
                            + ",\"days\":30,\"version\":" + created.get("version")
                                    .asLong()
                            + "}");

            // Then
            Instant start = KstTime.startOfDay(KstTime.today(clock)
                    .plusDays(8));
            clock.set(start.minusSeconds(1));
            suspensions.apply();
            String before = status(memberId);
            clock.set(start);
            suspensions.apply();
            String during = status(memberId);
            clock.set(start.plus(Duration.ofDays(30)));
            suspensions.apply();
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("events")
                    .toString()
                    .contains("SUSPENSION_SCHEDULED") + " " + before + " " + during + " " + status(memberId))
                    .isEqualTo("200 true ACTIVE SUSPENDED ACTIVE");
        }

        @ParameterizedTest
        @CsvSource({"', \"detail\":\"2026-15호 명령\"', 2026-15호 명령, true", "'', '', false"})
        @DisplayName("통지 메일은 명령의 내용을 적었을 때만 \"아래 명령의 내용\"을 가리킨다")
        void suspend_noticeMail_mentionsDetailOnlyWhenWritten(String detail, String shown, boolean mentioned) {
            // Given
            String email = MemberFixtures.email("legal-suspension-mail");
            MemberFixtures.activeMember(admins, mails, email, "통지 받을 회원");
            long memberId = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            JsonNode created = admin.json(admin.postJson(REQUESTS, "{\"basis\":\"COPYRIGHT_ORDER\","
                    + "\"measure\":\"SUSPEND_ACCOUNT\",\"requester\":\"문화체육관광부\",\"receivedOn\":\""
                    + KstTime.today(clock)
                    + "\"" + detail + ",\"targets\":[{\"targetType\":\"" + NoteReportTarget.TYPE
                    + "\",\"targetId\":" + createNote(memberId) + "}]}"))
                    .get("requests")
                    .get(0);

            // When
            admin.postJson(REQUESTS + "/" + created.get("id")
                    .asLong() + "/suspension", "{\"targetId\":"
                            + created.at("/targets/0/id")
                                    .asLong()
                            + ",\"days\":30,\"version\":" + created.get("version")
                                    .asLong()
                            + "}");

            // Then
            outbox.deliverPending();
            String text = mails.lastTo(email)
                    .text();
            assertThat(text).contains("경고를 3회 이상 받았고", shown);
            assertThat(text.contains("아래 명령의 내용을 보세요")).isEqualTo(mentioned);
        }

        /** 회원들의 글마다 대상으로 넣은 계정 정지 명령. */
        private JsonNode suspensionOrder(AdminBrowser admin, long... memberIds) {
            String targets = LongStream.of(memberIds)
                    .mapToObj(memberId -> "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":"
                            + createNote(
                                    memberId)
                            + "}")
                    .collect(Collectors.joining(","));
            return admin.json(admin.postJson(REQUESTS, "{\"basis\":\"COPYRIGHT_ORDER\","
                    + "\"measure\":\"SUSPEND_ACCOUNT\",\"requester\":\"문화체육관광부\",\"receivedOn\":\""
                    + KstTime.today(clock) + "\",\"targets\":[" + targets + "]}"))
                    .get("requests")
                    .get(0);
        }

        private MockHttpServletResponse post(AdminBrowser admin, long id, String path, String fields) {
            long version = admin.json(admin.get(REQUESTS + "/" + id))
                    .get("version")
                    .asLong();
            return admin.postJson(REQUESTS + "/" + id + path, "{" + fields + ",\"version\":" + version + "}");
        }

        private long member(String name) {
            String email = MemberFixtures.email(name);
            MemberFixtures.activeMember(admins, mails, email, name);
            return MemberFixtures.memberId(email);
        }

        @Test
        @DisplayName("계정 정지 요청에서 같은 회원의 글은 나눌 수 없다")
        void split_sameMemberPosts_rejected() {
            // Given
            long memberId = member("split-same-member");
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            JsonNode created = suspensionOrder(admin, memberId, memberId);

            // When
            MockHttpServletResponse response = post(admin, created.get("id")
                    .asLong(), "/split",
                    "\"targetIds\":[" + created.at("/targets/0/id")
                            .asLong() + "]");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @ParameterizedTest(name = "예약한 회원의 글을 옮김: {0}")
        @ValueSource(booleans = {true, false})
        @DisplayName("예약한 계정 정지는 그 회원의 글이 있는 요청을 따라가, 그 요청에서만 철회할 수 있고 철회하면 정지하지 않는다")
        void split_scheduledSuspension_followsMemberPost(boolean moveSuspended) {
            // Given
            long suspended = member("split-suspended-" + moveSuspended);
            long other = member("split-other-" + moveSuspended);
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            JsonNode created = suspensionOrder(admin, suspended, other);
            long id = created.get("id")
                    .asLong();
            assertThat(post(admin, id, "/suspension", "\"targetId\":" + created.at("/targets/0/id")
                    .asLong() + ",\"days\":30").getStatus()).isEqualTo(200);

            // When
            JsonNode original = admin.json(post(admin, id, "/split", "\"targetIds\":[" + created.at(moveSuspended
                    ? "/targets/0/id"
                    : "/targets/1/id")
                    .asLong() + "]"));
            long split = original.at("/siblings/0/id")
                    .asLong();
            long with = moveSuspended ? split : id;
            long without = moveSuspended ? id : split;

            // Then
            assertThat(admin.json(admin.get(REQUESTS + "/" + without))
                    .get("actions")
                    .toString()).doesNotContain("WITHDRAWN");
            assertThat(post(admin, with, "/actions", "\"action\":\"WITHDRAWN\"").getStatus()).isEqualTo(200);
            clock.set(KstTime.startOfDay(KstTime.today(clock)
                    .plusDays(8)));
            suspensions.apply();
            assertThat(status(suspended)).isEqualTo("ACTIVE");
        }

        private static long createNote(long memberId) {
            return MemberFixtures.superuser()
                    .sql("INSERT INTO site.member_note (member_id, body) VALUES (:member, '시험 글') RETURNING id")
                    .param("member", memberId)
                    .query(Long.class)
                    .single();
        }
    }
}
