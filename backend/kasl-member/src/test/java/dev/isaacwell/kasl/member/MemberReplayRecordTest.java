package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.internal.MemberScheduledSuspensions;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayReport.Outcome;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.FileSystemUtils;
import org.junit.jupiter.api.AfterAll;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원 영역의 닫는 변경이 다시 적용 기록에 남고, 복원한 DB에 다시 적용되는지: 신고 조치(차단·삭제), 회원 로그인 수단의 닫는 변경, 만 14세 미만 확인됨 표시, 이용·제공 내역 통지 거부. 실제
 * API로 변경하고, 복원을 흉내 내 되돌린 뒤, 서버 명령 {@code replay}가 쓰는 실행기를 돌린다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.replay.dir=build/tmp/member-replay/${random.uuid}")
class MemberReplayRecordTest {

    private static final AtomicInteger DAY = new AtomicInteger();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private MemberJobs jobs;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MemberScheduledSuspensions suspensions;

    /** 앱이 실제로 쓰는 기록 폴더는 여기서 읽는다(설정의 {@code random.uuid}는 읽을 때마다 값이 달라진다). */
    @Autowired
    private KaslProperties properties;

    private Instant since = MutableClock.INITIAL;

    /** 이 클래스의 앱이 쓴 다시 적용 기록 폴더를 지운다(설정의 {@code random.uuid} 아래라 실행마다 쌓인다). */
    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/member-replay"));
    }

    @BeforeEach
    void resetSharedTestState() {
        MemberFixtures.cleanUp(mails, admins);
        // 기록 폴더를 테스트끼리 함께 쓴다. 테스트마다 다른 달의 기록만 다시 적용한다(시계를 며칠씩 옮기는 테스트가 있다).
        since = MutableClock.INITIAL.plus(Duration.ofDays(30L * DAY.incrementAndGet()));
        clock.set(since);
    }

    private ReplayReport replay() {
        return replayRunner.run(new ReplayOptions(since, false, Set.of()));
    }

    private static List<ReplayStatus> statuses(ReplayReport report, String kind) {
        return report.outcomes()
                .stream()
                .filter(outcome -> outcome.record()
                        .kind()
                        .equals(kind))
                .map(Outcome::status)
                .toList();
    }

    /** 이 테스트가 쓴 날의 기록 줄(파일은 날짜마다 따로다). */
    private String recordedLines() {
        StringBuilder lines = new StringBuilder();
        Path replayDir = properties.replay()
                .dir();
        if (replayDir == null) {
            throw new IllegalStateException("다시 적용할 기록의 폴더(kasl.replay.dir)가 설정되지 않았습니다");
        }
        try (Stream<Path> files = Files.list(replayDir)) {
            for (Path file : files.sorted()
                    .toList()) {
                for (String line : Files.readAllLines(file)) {
                    if (line.contains("\"at\":\"" + since.toString()
                            .substring(0, 10))) {
                        lines.append(line)
                                .append('\n');
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return lines.toString();
    }

    private void adminPost(long id, String path) {
        AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                .reauthenticate();
        long version = admin.json(admin.get("/api/admin/members/" + id))
                .get("version")
                .asLong();
        assertThat(admin.postJson("/api/admin/members/" + id + path, "{\"version\":" + version + ",\"reason\":\"확인\""
                + ("/suspend".equals(path) ? ",\"memberNotice\":\"약관 위반\"" : "") + "}")
                .getStatus()).as(path + "의 상태 코드")
                .isEqualTo(200);
    }

    private static long createNote() {
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (NULL, '시험 글') RETURNING id")
                .query(Long.class)
                .single();
    }

    private static String noteState(long noteId) {
        return MemberFixtures.superuser()
                .sql("SELECT hidden::text || '/' || body FROM site.member_note WHERE id = :id")
                .param("id", noteId)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    private static String reportStates() {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT coalesce(string_agg(status || '/' || auto_blocked::text, ',' ORDER BY id), 'none')
                          FROM kasl.report
                        """)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    private void report(long noteId, String reason) {
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113.40")
                .postJson("/api/public/reports", "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":"
                        + noteId + ",\"reason\":\"" + reason + "\",\"illegalKinds\":"
                        + ("ILLEGAL_FILMING".equals(reason)
                                ? "[\"NONCONSENSUAL_FILMING\"]"
                                : "null")
                        + ",\"detail\":\"홍길동의 사진이 올라와 있음\"}");
        assertThat(response.getStatus()).isEqualTo(201);
    }

    private void handle(String action, String days) {
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long id = MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
        long version = MemberFixtures.superuser()
                .sql("SELECT version FROM kasl.report WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .single();
        MockHttpServletResponse response = admin.postJson("/api/admin/reports/" + id + "/handle", "{\"action\":\""
                + action + "\",\"days\":" + days + ",\"note\":\"김철수 요청으로 처리\",\"confirmedNotIllegal\":true,\"version\":"
                + version + "}");
        assertThat(response.getStatus()).isEqualTo(200);
    }

    /** 복원을 흉내 낸다: 글이 조치 전으로 돌아가고, 백업 뒤에 들어온 신고는 사라진다. */
    private static void restoreNoteAndDropReports(long noteId) {
        MemberFixtures.superuser()
                .sql("UPDATE site.member_note SET hidden = false, body = '시험 글' WHERE id = :id")
                .param("id", noteId)
                .update();
        MemberFixtures.superuser()
                .sql("DELETE FROM kasl.report")
                .update();
    }

    private static String passwordHash(long memberId) {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(password_hash, 'none') FROM kasl.member WHERE id = :id")
                .param("id", memberId)
                .query(String.class)
                .single();
    }

    private int loginStatus(String email, String password) {
        return admins.newBrowser()
                .postJson("/api/member/auth/login", MemberFixtures.loginBody(email, password))
                .getStatus();
    }

    @Nested
    @DisplayName("신고 조치의 다시 적용 테스트")
    class ReportMeasureTest {

        @Test
        @DisplayName("신고로 지운 글이 복원으로 되살아나면 다시 적용이 다시 지운다")
        void replay_removedByReport_removesAgain() {
            // Given
            long noteId = createNote();
            report(noteId, "ABUSE");
            handle("REMOVE", "null");
            restoreNoteAndDropReports(noteId);

            // When
            replay();

            // Then
            assertThat(noteState(noteId)).isEqualTo("true/삭제된 게시물입니다");
        }

        @Test
        @DisplayName("임시조치로 막은 글이 복원으로 다시 보이면 다시 적용이 다시 막는다")
        void replay_temporarilyBlocked_blocksAgain() {
            // Given
            long noteId = createNote();
            report(noteId, "RIGHTS_INFRINGEMENT");
            handle("TEMPORARY_BLOCK", "30");
            restoreNoteAndDropReports(noteId);

            // When
            replay();

            // Then
            assertThat(noteState(noteId)).isEqualTo("true/시험 글");
        }

        @Test
        @DisplayName("불법촬영물 등의 신고로 바로 막힌 글도 다시 적용이 다시 막는다")
        void replay_autoBlocked_blocksAgain() {
            // Given
            long noteId = createNote();
            report(noteId, "ILLEGAL_FILMING");
            restoreNoteAndDropReports(noteId);

            // When
            replay();

            // Then
            assertThat(noteState(noteId)).isEqualTo("true/시험 글");
        }

        @Test
        @DisplayName("다시 막은 글에는 관리자가 판단할 수 있게 '바로 차단, 판단 대기' 신고가 생긴다")
        void replay_blockedWithoutReport_createsUrgentReport() {
            // Given
            long noteId = createNote();
            report(noteId, "ILLEGAL_FILMING");
            restoreNoteAndDropReports(noteId);

            // When
            replay();

            // Then
            assertThat(reportStates()).isEqualTo("BLOCKED/true");
        }

        @Test
        @DisplayName("다시 막은 글에는 가린 것을 글쓴이에게 알렸는지도 기록대로 되살린다")
        void replay_blockedWithoutReport_keepsAuthorNotice() {
            // Given
            long noteId = createNote();
            report(noteId, "ILLEGAL_FILMING");
            restoreNoteAndDropReports(noteId);

            // When
            replay();

            // Then: 이 글에는 글쓴이가 없어 알릴 주소가 없었다
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT string_agg(author_hide_notice, ',') FROM kasl.report")
                    .query(String.class)
                    .single()).isEqualTo("NO_ADDRESS");
        }

        @Test
        @DisplayName("차단을 푼 것은 권한을 넓히는 변경이라 기록하지 않는다")
        void handle_restore_recordsNothingMore() {
            // Given
            long noteId = createNote();
            report(noteId, "ILLEGAL_FILMING");

            // When
            handle("RESTORE", "null");

            // Then
            assertThat(recordedLines().lines()).singleElement()
                    .asString()
                    .contains("\"kind\":\"report.block\"");
        }

        @Test
        @DisplayName("신고 조치의 기록에는 신고 내용, 처리 메모, 신고한 사람의 주소가 없다")
        void handle_remove_recordsNoFreeTextOrIdentifiers() {
            // Given
            long noteId = createNote();
            report(noteId, "ABUSE");

            // When
            handle("REMOVE", "null");

            // Then
            assertThat(recordedLines()).contains("\"kind\":\"report.remove\"")
                    .doesNotContain("홍길동", "김철수", "203.0.113");
        }
    }

    @Nested
    @DisplayName("로그인 수단의 다시 적용 테스트")
    class CredentialCloseTest {

        @Test
        @DisplayName("비밀번호를 바꾼 뒤 복원하면 다시 적용이 되살아난 이전 비밀번호를 못 쓰게 한다")
        void replay_passwordChanged_disablesRestoredOldPassword() {
            // Given
            String email = MemberFixtures.email("replay-password");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "비밀번호 바꾼 회원");
            long id = MemberFixtures.memberId(email);
            String oldHash = passwordHash(id);
            assertThat(member.postJson("/api/member/me/password", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"newPassword\":"
                    + MemberFixtures.json(
                            MemberFixtures.OTHER_PASSWORD)
                    + "}")
                    .getStatus()).isEqualTo(204);
            // 복원: 이전 비밀번호가 되살아났다
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET password_hash = :hash WHERE id = :id")
                    .param("hash", oldHash)
                    .param("id", id)
                    .update();

            // When
            replay();

            // Then
            assertThat(List.of(passwordHash(id), Integer.toString(loginStatus(email, MemberFixtures.PASSWORD))))
                    .containsExactly("none", "401");
        }

        @Test
        @DisplayName("이메일을 바꾼 뒤 복원하면 이전 주소로 로그인하거나 재설정하지 못하게 회원을 정지하고 그렇게 알린다")
        void replay_emailChanged_suspendsMember() {
            // Given
            String oldEmail = MemberFixtures.email("replay-old");
            String newEmail = MemberFixtures.email("replay-new");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, oldEmail, "주소 바꾼 회원");
            long id = MemberFixtures.memberId(oldEmail);
            assertThat(member.postJson("/api/member/me/email", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"newEmail\":" + MemberFixtures.json(newEmail) + "}")
                    .getStatus()).isEqualTo(204);
            assertThat(member.postJson("/api/member/me/email/confirm", "{\"code\":" + MemberFixtures.json(mails.codeOf(
                    mails.lastTo(newEmail))) + "}")
                    .getStatus()).isEqualTo(204);
            // 복원: 이전 주소가 되살아났다
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET email = :email WHERE id = :id")
                    .param("email", oldEmail)
                    .param("id", id)
                    .update();

            // When
            ReplayReport report = replay();

            // Then
            assertThat(List.of(statuses(report, "member.credential.close")
                    .toString(), Integer.toString(loginStatus(oldEmail, MemberFixtures.PASSWORD))))
                    .containsExactly("[APPLIED_CLOSED]", "403");
        }

        @Test
        @DisplayName("2단계 로그인을 켠 뒤 복원하면 다시 적용이 2단계 로그인을 다시 켠다")
        void replay_twoStepEnabled_isEnabledAgain() {
            // Given
            String email = MemberFixtures.email("replay-two-step");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "2단계 켠 회원");
            assertThat(member.postJson("/api/member/me/two-step/code", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"action\":\"TWO_STEP_ENABLE\"}")
                    .getStatus()).isEqualTo(204);
            assertThat(member.postJson("/api/member/me/two-step/confirm", "{\"code\":" + MemberFixtures.json(mails
                    .codeOf(mails.lastTo(email))) + ",\"enabled\":true}")
                    .getStatus()).isEqualTo(200);
            // 복원: 켜기 전으로 돌아갔다
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET two_step_enabled_at = NULL WHERE id = :id")
                    .param("id", MemberFixtures.memberId(email))
                    .update();

            // When
            ReplayReport report = replay();

            // Then
            assertThat(List.of(statuses(report, "member.credential.close")
                    .toString(), Integer.toString(loginStatus(email, MemberFixtures.PASSWORD))))
                    .containsExactly("[APPLIED]", "403");
            assertThat(recordedLines()).contains("\"method\":\"TWO_STEP_ENABLE\"")
                    .doesNotContain(email);
        }

        @Test
        @DisplayName("로그인 수단의 기록에는 회원의 이메일과 닉네임이 없다")
        void record_credentialClose_hasNoIdentifiers() {
            // Given
            String oldEmail = MemberFixtures.email("replay-private-old");
            String newEmail = MemberFixtures.email("replay-private-new");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, oldEmail, "숨길닉네임");
            assertThat(member.postJson("/api/member/me/email", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"newEmail\":" + MemberFixtures.json(newEmail) + "}")
                    .getStatus()).isEqualTo(204);

            // When
            member.postJson("/api/member/me/email/confirm", "{\"code\":" + MemberFixtures.json(mails.codeOf(
                    mails.lastTo(newEmail))) + "}");

            // Then
            assertThat(recordedLines()).contains("\"method\":\"EMAIL_CHANGE\"")
                    .doesNotContain(oldEmail, newEmail, "숨길닉네임");
        }
    }

    @Nested
    @DisplayName("만 14세 미만 확인됨의 다시 적용 테스트")
    class Under14Test {

        private static long memberNote(long memberId) {
            return MemberFixtures.superuser()
                    .sql("INSERT INTO site.member_note (member_id, body) VALUES (:memberId, '회원 글') RETURNING id")
                    .param("memberId", memberId)
                    .query(Long.class)
                    .single();
        }

        /** 회원 상태, 표시의 기한(없으면 none), 글의 가림 표시. */
        private static String state(long memberId, long noteId) {
            return MemberFixtures.superuser()
                    .sql("""
                            SELECT m.status || '/' || coalesce((SELECT g.expires_at::text FROM kasl.member_guardian g
                                                                 WHERE g.member_id = m.id), 'none')
                                   || '/' || (SELECT n.author_hidden::text FROM site.member_note n WHERE n.id = :noteId)
                              FROM kasl.member m WHERE m.id = :id
                            """)
                    .param("id", memberId)
                    .param("noteId", noteId)
                    .query(String.class)
                    .single();
        }

        /** 복원을 흉내 낸다: 표시하기 전의 백업으로 돌아간다. */
        private static void restoreBeforeMark(long memberId) {
            MemberFixtures.superuser()
                    .sql("DELETE FROM kasl.member_guardian WHERE member_id = :id")
                    .param("id", memberId)
                    .update();
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET status = 'ACTIVE' WHERE id = :id")
                    .param("id", memberId)
                    .update();
            MemberFixtures.superuser()
                    .sql("UPDATE site.member_note SET author_hidden = false WHERE member_id = :id")
                    .param("id", memberId)
                    .update();
        }

        @Test
        @DisplayName("표시한 뒤 복원하면 정지가 아닌 표시로 다시 적용해 글을 가리고, 기한은 다시 적용한 때부터 새로 잡는다")
        void replay_marked_marksAgainWithNewDeadline() {
            // Given
            String email = MemberFixtures.email("replay-under14");
            MemberFixtures.activeMember(admins, mails, email, "표시회원");
            long id = MemberFixtures.memberId(email);
            long noteId = memberNote(id);
            adminPost(id, "/under-14");
            String marked = state(id, noteId);
            restoreBeforeMark(id);
            clock.advance(Duration.ofDays(1));

            // When
            ReplayReport report = replay();

            // Then
            assertThat(List.of(statuses(report, "member.under-14.mark").toString(), statuses(report,
                    "member.suspend").toString(), String.valueOf(recordedLines().contains("\"deadline\""))))
                    .containsExactly("[APPLIED]", "[]", "true");
            assertThat(state(id, noteId)).isNotEqualTo(marked)
                    .startsWith("GUARDIAN_REQUIRED/")
                    .endsWith("/true");
        }

        @Test
        @DisplayName("보호자가 이미 동의한 회원은 표시한 기한이 지난 뒤 복원해도 파기하지 않고, 새 기한을 회원에게 메일로 알린다")
        void replay_consentedAfterMark_isNotPurgedAndIsNotifiedAgain() {
            // Given: 표시한 뒤 보호자가 동의해 정상이던 회원. 표시하기 전의 백업으로 돌아가 동의 기록도 사라졌다
            String email = MemberFixtures.email("replay-under14-consented");
            MemberFixtures.activeMember(admins, mails, email, "동의했던회원");
            long id = MemberFixtures.memberId(email);
            long noteId = memberNote(id);
            adminPost(id, "/under-14");
            restoreBeforeMark(id);
            clock.advance(Duration.ofDays(10));
            replay();
            // 사이트를 다시 여는 데 기한보다 오래 걸렸다
            clock.advance(Duration.ofDays(6));
            outbox.deliverPending();
            mails.clear();

            // When
            jobs.purgeGuardianRequired();
            jobs.runSendGuardianNotices();
            jobs.sendGuardianNotices();
            outbox.deliverPending();
            clock.advance(Duration.ofDays(4));
            jobs.purgeGuardianRequired();

            // Then
            assertThat(state(id, noteId)).startsWith("GUARDIAN_REQUIRED/")
                    .endsWith("/true");
            assertThat(mails.to(email)).hasSize(1);
            assertThat(mails.lastTo(email)
                    .text()).contains("백업에서 복구");

            // 알린 기한이 지나도록 동의가 없으면 파기한다
            clock.advance(Duration.ofDays(2));
            assertThat(jobs.purgeGuardianRequired()).isEqualTo(1);
        }

        @Test
        @DisplayName("표시한 뒤이고 보호자가 동의하기 전의 백업으로 돌아간 회원도 백업에 든 옛 기한에 파기하지 않는다")
        void replay_backupBetweenMarkAndConsent_renewsDeadline() {
            // Given: 다시 적용할 기록은 없다(표시는 백업에 들어 있다)
            String email = MemberFixtures.email("replay-under14-between");
            MemberFixtures.activeMember(admins, mails, email, "표시뒤백업회원");
            long id = MemberFixtures.memberId(email);
            adminPost(id, "/under-14");
            clock.advance(Duration.ofDays(6));
            since = clock.instant();

            // When
            replay();
            int purged = jobs.purgeGuardianRequired();

            // Then
            String status = MemberFixtures.superuser()
                    .sql("SELECT status FROM kasl.member WHERE id = :id")
                    .param("id", id)
                    .query(String.class)
                    .optional()
                    .orElse("파기됨");
            assertThat(purged + "/" + status).isEqualTo("0/GUARDIAN_REQUIRED");
        }

        @Test
        @DisplayName("표시하고 되돌린 뒤 복원하면 표시와 되돌리기를 차례로 다시 적용해 정상으로 끝난다")
        void replay_markedThenReverted_endsActive() {
            // Given
            String email = MemberFixtures.email("replay-under14-revert");
            MemberFixtures.activeMember(admins, mails, email, "되돌린회원");
            long id = MemberFixtures.memberId(email);
            long noteId = memberNote(id);
            adminPost(id, "/under-14");
            clock.advance(Duration.ofMinutes(5));
            adminPost(id, "/under-14/revert");
            restoreBeforeMark(id);

            // When
            ReplayReport report = replay();

            // Then
            assertThat(List.of(statuses(report, "member.under-14.mark").toString(), statuses(report,
                    "member.under-14.revert").toString(), state(id, noteId), Integer.toString(
                            loginStatus(email,
                                    MemberFixtures.PASSWORD))))
                    .containsExactly("[APPLIED]", "[APPLIED]", "ACTIVE/none/false", "200");
        }
    }

    @Nested
    @DisplayName("기간을 정한 정지의 다시 적용 테스트")
    class ScheduledSuspensionTest {

        private long suspendedMember(String name, Duration length) {
            String email = MemberFixtures.email(name);
            MemberFixtures.activeMember(admins, mails, email, "기간정지회원");
            long id = MemberFixtures.memberId(email);
            suspensions.schedule(id, since, since.plus(length), "legal-request", 7);
            suspensions.apply();
            return id;
        }

        private static String statusOf(long memberId) {
            return MemberFixtures.superuser()
                    .sql("SELECT status FROM kasl.member WHERE id = :id")
                    .param("id", memberId)
                    .query(String.class)
                    .single();
        }

        /** 복원을 흉내 낸다: 정지가 시작되기 전의 백업으로 돌아간다. 예약한 뒤의 백업이면 예약은 남아 있다. */
        private static void restoreBeforeStart(long memberId, boolean scheduled) {
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET status = 'ACTIVE', suspended_at = NULL WHERE id = :id")
                    .param("id", memberId)
                    .update();
            MemberFixtures.superuser()
                    .sql(scheduled
                            ? "UPDATE kasl.member_scheduled_suspension SET started_at = NULL WHERE member_id = :id"
                            : "DELETE FROM kasl.member_scheduled_suspension WHERE member_id = :id")
                    .param("id", memberId)
                    .update();
        }

        @ParameterizedTest(name = "백업에 예약이 있음: {0}")
        @ValueSource(booleans = {true, false})
        @DisplayName("정지가 시작되기 전의 백업으로 돌아가도 다시 정지하고, 정한 기간이 끝나면 푼다")
        void replay_startedAfterBackup_suspendsUntilEnd(boolean scheduled) {
            // Given
            long id = suspendedMember("replay-period-" + scheduled, Duration.ofDays(3));
            restoreBeforeStart(id, scheduled);
            clock.advance(Duration.ofDays(1));

            // When: 두 번 실행해도 같다
            replay();
            replay();
            suspensions.apply();
            String during = statusOf(id);
            clock.advance(Duration.ofDays(2));
            suspensions.apply();

            // Then
            assertThat(List.of(during, statusOf(id))).containsExactly("SUSPENDED", "ACTIVE");
        }

        @Test
        @DisplayName("요청의 글을 나눠 예약이 새 요청으로 옮겨진 뒤 정지했어도, 나누기 전의 백업에 있던 예약 하나로 다시 정지한다")
        void replay_movedAfterBackup_reusesSchedule() {
            // Given
            String email = MemberFixtures.email("replay-period-moved");
            MemberFixtures.activeMember(admins, mails, email, "나눈정지회원");
            long id = MemberFixtures.memberId(email);
            suspensions.schedule(id, since, since.plus(Duration.ofDays(3)), "legal-request", 7);
            suspensions.move("legal-request", 7, 8, Set.of(id));
            suspensions.apply();
            restoreBeforeStart(id, true);
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member_scheduled_suspension SET request_id = 7 WHERE member_id = :id")
                    .param("id", id)
                    .update();

            // When
            replay();

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_scheduled_suspension WHERE member_id = :id")
                    .param("id", id)
                    .query(Long.class)
                    .single() + " " + statusOf(id)).isEqualTo("1 SUSPENDED");
        }

        @Test
        @DisplayName("다시 적용할 때 기간이 이미 끝난 정지는 걸지 않는다")
        void replay_periodAlreadyOver_isSkipped() {
            // Given
            long id = suspendedMember("replay-period-over", Duration.ofDays(1));
            restoreBeforeStart(id, false);
            clock.advance(Duration.ofDays(2));

            // When
            ReplayReport report = replay();

            // Then
            assertThat(statuses(report, "member.suspend")).containsExactly(ReplayStatus.SKIPPED);
            assertThat(statusOf(id)).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("기간 정지를 풀고 관리자가 기간 없이 다시 정지한 회원은 앞 기간이 끝나도 풀지 않는다")
        void replay_suspendedAgainByAdmin_staysSuspended() {
            // Given
            long id = suspendedMember("replay-period-admin", Duration.ofDays(3));
            clock.advance(Duration.ofHours(1));
            adminPost(id, "/resume");
            clock.advance(Duration.ofHours(1));
            adminPost(id, "/suspend");
            restoreBeforeStart(id, false);

            // When
            replay();
            clock.advance(Duration.ofDays(4));
            suspensions.apply();

            // Then
            assertThat(statusOf(id)).isEqualTo("SUSPENDED");
        }

        @Test
        @DisplayName("앞 정지를 넘겨받은 겹친 정지도 앞 정지의 기간이 끝난 뒤 다시 적용된다")
        void replay_handedOver_suspendsUntilLaterEnd() {
            // Given: 앞 정지가 끝나며 겹친 정지에 넘어갔다. 예약하기 전의 백업으로 돌아간다
            String email = MemberFixtures.email("replay-period-overlap");
            MemberFixtures.activeMember(admins, mails, email, "겹친정지회원");
            long id = MemberFixtures.memberId(email);
            suspensions.schedule(id, since, since.plus(Duration.ofDays(1)), "legal-request", 8);
            suspensions.schedule(id, since, since.plus(Duration.ofDays(3)), "legal-request", 9);
            suspensions.apply();
            clock.advance(Duration.ofDays(1));
            suspensions.apply();
            restoreBeforeStart(id, false);

            // When
            replay();
            String during = statusOf(id);
            clock.advance(Duration.ofDays(2));
            suspensions.apply();

            // Then
            assertThat(List.of(during, statusOf(id))).containsExactly("SUSPENDED", "ACTIVE");
        }
    }

    @Nested
    @DisplayName("이용약관 재동의 취소의 다시 적용 테스트")
    class TermsCancelTest {

        @Test
        @DisplayName("취소한 뒤 재동의한 상태의 백업으로 돌아가면 다시 취소하고, 기록에는 확인한 방법·이메일·닉네임이 없다")
        void replay_cancelled_cancelsAgainWithoutVerification() {
            // Given
            String email = MemberFixtures.email("replay-terms-cancel");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "재동의취소회원");
            long id = MemberFixtures.memberId(email);
            admins.enforceAdverseTerms();
            assertThat(member.postJson("/api/member/me/terms-agreement", "{\"version\":2}")
                    .getStatus()).isEqualTo(200);
            clock.advance(Duration.ofMinutes(5));
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            long version = admin.json(admin.get("/api/admin/members/" + id))
                    .get("version")
                    .asLong();
            assertThat(admin.postJson("/api/admin/members/" + id + "/terms-agreement/cancel", "{\"version\":" + version
                    + ",\"agreedVersion\":2,\"termsVersion\":2,\"requestedBy\":\"GUARDIAN\",\"verification\":\"숨길방법\"}")
                    .getStatus()).isEqualTo(200);
            // 복원: 취소하기 전의 백업으로 돌아가 재동의가 되살아났다
            MemberFixtures.superuser()
                    .sql("""
                            INSERT INTO kasl.member_terms_history (member_id, version, agreed_at)
                            SELECT id, terms_version, terms_agreed_at FROM kasl.member WHERE id = :id
                            """)
                    .param("id", id)
                    .update();
            MemberFixtures.superuser()
                    .sql("""
                            UPDATE kasl.member SET terms_version = 2, terms_agreed_at = :agreedAt
                             WHERE id = :id
                            """)
                    .param("id", id)
                    .param("agreedAt", Timestamp.from(since))
                    .update();

            // When
            ReplayReport report = replay();

            // Then
            int agreed = MemberFixtures.superuser()
                    .sql("SELECT terms_version FROM kasl.member WHERE id = :id")
                    .param("id", id)
                    .query(Integer.class)
                    .single();
            assertThat(List.of(statuses(report, "member.terms.agree-cancel").toString(), agreed))
                    .containsExactly("[APPLIED]", 1);
            assertThat(recordedLines()).contains("\"kind\":\"member.terms.agree-cancel\"")
                    .doesNotContain("숨길방법", "GUARDIAN", email, "재동의취소회원");
        }
    }

    @Nested
    @DisplayName("이용·제공 내역 통지 거부의 다시 적용 테스트")
    class UsageNoticeTest {

        private static final String ME_PATH = "/api/member/me/usage-notice";

        /** 올해 알릴 의무가 있다고 답한다(의무가 아니면 거부를 적을 수 없다). */
        private void answerTarget() {
            MockHttpServletResponse response = admins.loginAsSuperAdmin()
                    .postJson("/api/admin/usage-notices/target", """
                            {"forYear":2026,"target":"TARGET"}
                            """);
            assertThat(response.getStatus()).isEqualTo(201);
        }

        /** 거부 행의 받은 길과 받은 날(없으면 none). 거부하지 않았으면 receiving. */
        private static String refusal(long memberId) {
            return MemberFixtures.superuser()
                    .sql("""
                            SELECT method || '/' || coalesce(received_on::text, 'none')
                              FROM kasl.member_usage_notice_refusal WHERE member_id = :id
                            """)
                    .param("id", memberId)
                    .query(String.class)
                    .optional()
                    .orElse("receiving");
        }

        /** 복원을 흉내 낸다: 거부하기 전의 백업으로 돌아간다. */
        private static void restoreBeforeRefusal(long memberId) {
            MemberFixtures.superuser()
                    .sql("DELETE FROM kasl.member_usage_notice_refusal WHERE member_id = :id")
                    .param("id", memberId)
                    .update();
        }

        @Test
        @DisplayName("관리자가 대신 적은 거부는 복원 뒤 받은 길과 날 그대로 다시 적히고, 기록에는 설명·이메일·닉네임이 없다")
        void replay_proxyRefusal_refusesAgainWithoutNote() {
            // Given
            answerTarget();
            String email = MemberFixtures.email("replay-usage-proxy");
            MemberFixtures.activeMember(admins, mails, email, "통지거부회원");
            long id = MemberFixtures.memberId(email);
            String today = since.toString()
                    .substring(0, 10);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            assertThat(admin.postJson("/api/admin/members/" + id + "/usage-notice", """
                    {"refuse":true,"method":"OTHER","methodNote":"숨길설명","receivedOn":"%s"}
                    """.formatted(today))
                    .getStatus()).isEqualTo(200);
            restoreBeforeRefusal(id);

            // When
            ReplayReport report = replay();

            // Then
            assertThat(List.of(statuses(report, "member.usage-notice.refuse").toString(), refusal(id)))
                    .containsExactly("[APPLIED]", "OTHER/" + today);
            assertThat(recordedLines()).contains("\"kind\":\"member.usage-notice.refuse\"")
                    .doesNotContain("숨길설명", email, "통지거부회원");
        }

        @Test
        @DisplayName("본인이 거부했다가 다시 받기로 한 뒤 복원하면 둘을 차례로 다시 적용해 받는 상태로 끝난다")
        void replay_refusedThenAccepted_endsReceiving() {
            // Given
            answerTarget();
            String email = MemberFixtures.email("replay-usage-self");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "다시받는회원");
            long id = MemberFixtures.memberId(email);
            assertThat(member.putJson(ME_PATH, "{\"refuse\":true}")
                    .getStatus()).isEqualTo(200);
            clock.advance(Duration.ofMinutes(5));
            assertThat(member.putJson(ME_PATH, "{\"refuse\":false}")
                    .getStatus()).isEqualTo(200);
            // 복원: 거부한 뒤의 백업으로 돌아가 거부가 되살아났다
            MemberFixtures.superuser()
                    .sql("""
                            INSERT INTO kasl.member_usage_notice_refusal (member_id, refused_at, method)
                            VALUES (:id, now(), 'SELF')
                            """)
                    .param("id", id)
                    .update();

            // When
            ReplayReport report = replay();

            // Then
            assertThat(List.of(statuses(report, "member.usage-notice.refuse").toString(), statuses(report,
                    "member.usage-notice.accept").toString(), refusal(id)))
                    .containsExactly("[SKIPPED]", "[APPLIED]", "receiving");
        }
    }
}
