package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 보류 중의 본인 탈퇴: 영장·법원 명령이나 법령상 보존 의무를 근거로 한 보류가 걸린 회원이 탈퇴하면 보통의 탈퇴와 똑같이 <b>정말 파기된다</b>(세션이 끝나고 로그인할 수 없고 같은 주소로 다시 가입할 수
 * 있다). 보류를 걸 때 뜬 회원 사본은 보존 스키마에 그대로 남고, 그 뒤의 닉네임·이메일 변경은 사본에 들지 않는다. 보류를 해제하면 사본이 파기된다. 기타 근거의 보류는 사본을 뜨지 않고 탈퇴를 막지
 * 않는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberWithdrawalDuringHoldTest {

    private static final String HOLDS = "/api/admin/retention-holds";

    private static final String ME = "/api/member/me";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    /** 최고관리자가 재인증 뒤 회원 보류를 등록한다. 보류의 id를 돌려준다. */
    private long createHold(long memberId, String basis) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"member\",\"targetId\":" + memberId
                + ",\"basis\":\"" + basis + "\",\"reason\":\"압수수색 영장에 따른 보전\",\"reference\":\"시험-2026-0300\","
                + "\"expiresOn\":\"" + today().plusDays(60) + "\"" + RetentionHoldRequests.requiredFields(basis) + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    private void releaseHold(long holdId) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        long version = MemberFixtures.superuser()
                .sql("SELECT version FROM kasl.retention_hold WHERE id = :id")
                .param("id", holdId)
                .query(Long.class)
                .single();
        assertThat(admin.postJson(HOLDS + "/" + holdId + "/release", "{\"reason\":\"수사 종결 통보\",\"version\":" + version
                + "}")
                .getStatus()).as("보류 해제 응답")
                .isEqualTo(200);
    }

    private static MockHttpServletResponse withdraw(AdminBrowser member) {
        return member.postJson(ME + "/withdrawal",
                "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                        + ",\"contentChoice\":\"KEEP\"}");
    }

    private static long count(String sql, long id) {
        return MemberFixtures.superuser()
                .sql(sql)
                .param("id", id)
                .query(Long.class)
                .single();
    }

    /** 그 보류의 회원 사본 칸들을 한 글로 잇는다(사본이 없으면 빈 글). */
    private static String memberSnapshot(long holdId) {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT coalesce(string_agg(f ->> 'value', ' '), '')
                          FROM kasl_retained.hold_snapshot s, jsonb_array_elements(s.fields) f
                         WHERE s.hold_id = :hold AND s.target_type = 'member'
                        """)
                .param("hold", holdId)
                .query(String.class)
                .single();
    }

    /** 그 회원을 가리키는 보존 스키마의 사본 수. */
    private static long snapshotCount(long memberId) {
        return count(
                "SELECT count(*) FROM kasl_retained.hold_snapshot WHERE target_type = 'member' AND target_id = :id",
                memberId);
    }

    private static long auditCount(String action) {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("withdraw 테스트")
    class WithdrawTest {

        @Test
        @DisplayName("영장 근거의 보류가 걸린 회원의 탈퇴는 보통의 탈퇴로 정말 파기되고, 보류를 걸 때 뜬 사본은 남는다")
        void withdraw_courtOrderHold_destroysAndKeepsSnapshot() {
            // Given
            String email = MemberFixtures.email("held-leave");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "보류된 탈퇴");
            long memberId = MemberFixtures.memberId(email);
            long holdId = createHold(memberId, "COURT_ORDER");

            // When
            int status = withdraw(member).getStatus();

            // Then
            int me = member.get(ME)
                    .getStatus();
            int login = admins.newBrowser()
                    .postJson("/api/member/auth/login", MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                    .getStatus();
            AdminBrowser admin = admins.loginWith("members:VIEW");
            String list = admin.json(admin.get("/api/admin/members"))
                    .toString();
            assertThat(status + " " + me + " " + login + " " + list.contains(email) + " " + count(
                    "SELECT count(*) FROM kasl.member WHERE id = :id", memberId) + " "
                    + count("SELECT count(*) FROM kasl.member_session WHERE member_id = :id", memberId) + " "
                    + memberSnapshot(holdId).contains(email))
                    .isEqualTo("204 401 401 false 0 0 true");
        }

        @Test
        @DisplayName("회원 사본에는 비밀번호 해시와 세션이 없고 회원 모듈 표의 행은 있다")
        void withdraw_statutoryHold_snapshotHasNoSecrets() {
            // Given
            String email = MemberFixtures.email("held-secret");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "비밀 없음");
            long memberId = MemberFixtures.memberId(email);
            long holdId = createHold(memberId, "STATUTORY");

            // When
            withdraw(member);

            // Then
            String snapshot = memberSnapshot(holdId);
            assertThat(snapshot.contains(email) + " " + snapshot.contains("password_hash") + " " + snapshot.contains(
                    "member_session") + " " + snapshot.contains("member_consent"))
                    .isEqualTo("true false false true");
        }

        @Test
        @DisplayName("앞서 동의한 약관의 이력도 회원 사본에 들어가고 원래 표에서는 지워진다")
        void withdraw_reagreedMember_snapshotHasTermsHistory() {
            // Given
            String email = MemberFixtures.email("held-terms");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "약관 이력");
            long memberId = MemberFixtures.memberId(email);
            admins.enforceAdverseTerms();
            assertThat(member.postJson(ME + "/terms-agreement", "{\"version\":2}")
                    .getStatus()).as("재동의 응답")
                    .isEqualTo(200);
            String history = "SELECT count(*) FROM kasl.member_terms_history WHERE member_id = :id";
            long before = count(history, memberId);
            long holdId = createHold(memberId, "STATUTORY");

            // When
            withdraw(member);

            // Then
            assertThat(before + " " + memberSnapshot(holdId).contains("member_terms_history") + " " + count(history,
                    memberId)).isEqualTo("1 true 0");
        }

        @Test
        @DisplayName("보류 중에 탈퇴한 주소로 다시 가입할 수 있고, 탈퇴한 회원의 사본은 그대로 남는다")
        void withdraw_courtOrderHold_allowsSignupWithSameEmail() {
            // Given
            String email = MemberFixtures.email("held-again");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "다시 가입");
            long memberId = MemberFixtures.memberId(email);
            long holdId = createHold(memberId, "COURT_ORDER");
            withdraw(member);

            // When
            MemberFixtures.activeMember(admins, mails, email, "다시 가입한 뒤");

            // Then
            assertThat(MemberFixtures.memberId(email)).isNotEqualTo(memberId);
            String snapshot = memberSnapshot(holdId);
            assertThat(snapshotCount(memberId) + " " + snapshot.contains(email) + " " + snapshot.contains("다시 가입한 뒤"))
                    .isEqualTo("1 true false");
        }

        @Test
        @DisplayName("기타 근거의 보류는 사본을 뜨지 않고 탈퇴를 미루지 않는다")
        void withdraw_otherBasis_isNotDeferred() {
            // Given
            String email = MemberFixtures.email("other-leave");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "기타 근거");
            long memberId = MemberFixtures.memberId(email);
            createHold(memberId, "OTHER");

            // When
            int status = withdraw(member).getStatus();

            // Then
            assertThat(status + " " + count("SELECT count(*) FROM kasl.member WHERE id = :id", memberId) + " "
                    + snapshotCount(memberId))
                    .isEqualTo("204 0 0");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("보류를 건 뒤 닉네임과 이메일을 바꾸면 회원 정보는 바뀌고 사본은 처음 닉네임·이메일 그대로다")
        void update_nicknameAndEmailAfterHold_snapshotKeepsOriginal() {
            // Given
            String email = MemberFixtures.email("held-edit");
            String newEmail = MemberFixtures.email("held-edit-new");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "처음 닉네임");
            long memberId = MemberFixtures.memberId(email);
            long holdId = createHold(memberId, "COURT_ORDER");

            // When
            int nickname = member
                    .putJson(ME,
                            "{\"nickname\":\"바꾼 닉네임\",\"locale\":\"ko\",\"version\":" + MemberFixtures.version(member)
                                    + "}")
                    .getStatus();
            assertThat(member.postJson(ME + "/email", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"newEmail\":" + MemberFixtures.json(newEmail) + "}")
                    .getStatus()).as("이메일 변경 요청")
                    .isEqualTo(204);
            String code = mails.codeOf(mails.lastTo(newEmail));
            int confirmed = member.postJson(ME + "/email/confirm", "{\"code\":" + MemberFixtures.json(code) + "}")
                    .getStatus();

            // Then
            String current = MemberFixtures.superuser()
                    .sql("SELECT nickname || ' ' || (email = :email) FROM kasl.member WHERE id = :id")
                    .param("email", newEmail)
                    .param("id", memberId)
                    .query(String.class)
                    .single();
            String snapshot = memberSnapshot(holdId);
            assertThat(nickname + " " + confirmed + " " + current + " " + snapshot.contains("처음 닉네임") + " "
                    + snapshot.contains(email) + " " + snapshot.contains("바꾼 닉네임") + " " + snapshot.contains(
                            newEmail))
                    .isEqualTo("200 204 바꾼 닉네임 true true true false false");
        }
    }

    @Nested
    @DisplayName("release 테스트")
    class ReleaseTest {

        @Test
        @DisplayName("보류 중에 탈퇴한 회원의 사본은 보류가 살아 있는 동안 남고, 해제하면 그 자리에서 파기되고 파기 기록에 담기는 감사 로그가 남는다")
        void release_afterWithdrawal_destroysSnapshot() {
            // Given
            String email = MemberFixtures.email("held-finish");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "마무리");
            long memberId = MemberFixtures.memberId(email);
            long holdId = createHold(memberId, "COURT_ORDER");
            withdraw(member);
            long whileHeld = snapshotCount(memberId);

            // When
            releaseHold(holdId);

            // Then
            assertThat(whileHeld + " " + snapshotCount(memberId) + " " + auditCount("retention.hold.snapshot-destroy"))
                    .isEqualTo("1 0 1");
        }
    }

    @Nested
    @DisplayName("동의 항목 테스트")
    class ConsentItemsTest {

        @Test
        @DisplayName("회원 사본에는 영장·요청서에 포함됨으로 표시한 묶음의 동의 기록만 들고, 탈퇴하면 나머지 동의 기록은 사본 없이 파기된다")
        void register_markedConsentItems_snapshotsOnlyMarked() {
            // Given
            String email = MemberFixtures.email("consent-leave");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "동의 항목 탈퇴");
            long memberId = MemberFixtures.memberId(email);
            MemberFixtures.superuser()
                    .sql("""
                            INSERT INTO kasl.member_consent (member_id, item, version, agreed_at)
                            VALUES (:id, 'newsletter-topics', '1', now()), (:id, 'sensitive-health', '1', now())
                            """)
                    .param("id", memberId)
                    .update();
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"member\",\"targetId\":"
                    + memberId + ",\"basis\":\"COURT_ORDER\",\"reason\":\"압수수색 영장에 따른 보전\","
                    + "\"reference\":\"시험-2026-0301\",\"expiresOn\":\"" + today().plusDays(60) + "\""
                    + RetentionHoldRequests.requiredFields("COURT_ORDER")
                    + ",\"consentItems\":[\"SENSITIVE\"]}");
            long holdId = admin.json(response)
                    .get("id")
                    .asLong();

            // When
            withdraw(member);

            // Then
            String snapshot = memberSnapshot(holdId);
            assertThat(response.getStatus() + " " + snapshot.contains("sensitive-health") + " " + snapshot.contains(
                    "newsletter-topics") + " "
                    + count("SELECT count(*) FROM kasl.member_consent WHERE member_id = :id",
                            memberId))
                    .isEqualTo("201 true false 0");
        }

        @Test
        @DisplayName("법령상 보존 의무에 동의 항목을 표시하면 동의 철회 때 사유를 알릴지 골라야 등록한다(기본값이 없다)")
        void register_statutoryConsentItemsWithoutConsentNotice_isRejected() {
            // Given
            String email = MemberFixtures.email("consent-notice");
            MemberFixtures.activeMember(admins, mails, email, "동의 철회 통지");
            long memberId = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            int status = admin.postJson(HOLDS, "{\"targetType\":\"member\",\"targetId\":" + memberId
                    + ",\"basis\":\"STATUTORY\",\"reason\":\"보전요청\",\"reference\":\"시험-2026-0302\","
                    + "\"expiresOn\":\"" + today().plusDays(60) + "\""
                    + RetentionHoldRequests.requiredFields("STATUTORY")
                    + ",\"consentItems\":[\"OPTIONAL\"]}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("noticeSend 테스트")
    class NoticeSendTest {

        @Test
        @DisplayName("비밀유지 요청이 없고 수사기관이 통지해도 된다고 확인한 보류는 고정 문구의 통지를 회원의 이메일로 발송 대기에 넣고 보낸 시각을 적는다")
        void noticeSend_permittedHold_queuesMailToMember() {
            // Given
            String email = MemberFixtures.email("notice-member");
            MemberFixtures.activeMember(admins, mails, email, "통지 받을 회원");
            long memberId = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long holdId = admin.json(admin.postJson(HOLDS, "{\"targetType\":\"member\",\"targetId\":" + memberId
                    + ",\"basis\":\"COURT_ORDER\",\"reason\":\"압수수색 영장\",\"reference\":\"시험-2026-0303\","
                    + "\"expiresOn\":\"" + today().plusDays(60) + "\""
                    + RetentionHoldRequests.requiredFields("COURT_ORDER")
                            .replace("\"secrecy\":true", "\"secrecy\":false")
                    + ",\"noticePermitted\":true}"))
                    .get("id")
                    .asLong();

            // When
            JsonNode view = admin.json(admin.postJson(HOLDS + "/" + holdId + "/notice/send", "{\"version\":0}"));

            // Then
            outbox.deliverPending();
            long delivered = mails.to(email)
                    .stream()
                    .map(MailMessage::subject)
                    .filter(subject -> subject.contains("정보를 보관하고 있음을"))
                    .count();
            assertThat(delivered + " " + view.get("noticeSentAt")
                    .isNull() + " " + auditCount("retention.hold.notice-send")).isEqualTo("1 false 1");
        }
    }

    @Nested
    @DisplayName("noticeSend 탈퇴 뒤 테스트")
    class NoticeSendAfterWithdrawalTest {

        @Test
        @DisplayName("보류를 건 뒤 탈퇴한 회원에게는 사본에 남은 이메일로 통지를 보낸다")
        void noticeSend_withdrawnMember_usesSnapshotEmail() {
            // Given
            String email = MemberFixtures.email("notice-withdrawn");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "탈퇴한 통지 대상");
            long memberId = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long holdId = admin.json(admin.postJson(HOLDS, "{\"targetType\":\"member\",\"targetId\":" + memberId
                    + ",\"basis\":\"COURT_ORDER\",\"reason\":\"압수수색 영장\",\"reference\":\"시험-2026-0304\","
                    + "\"expiresOn\":\"" + today().plusDays(60) + "\""
                    + RetentionHoldRequests.requiredFields("COURT_ORDER")
                            .replace("\"secrecy\":true", "\"secrecy\":false")
                    + ",\"noticePermitted\":true}"))
                    .get("id")
                    .asLong();
            withdraw(member);
            mails.clear();

            // When
            int status = admin.postJson(HOLDS + "/" + holdId + "/notice/send", "{\"version\":0}")
                    .getStatus();

            // Then
            outbox.deliverPending();
            long delivered = mails.to(email)
                    .stream()
                    .map(MailMessage::subject)
                    .filter(subject -> subject.contains("정보를 보관하고 있음을"))
                    .count();
            assertThat(status + " " + delivered).isEqualTo("200 1");
        }
    }

    @Nested
    @DisplayName("forceWithdraw 테스트")
    class ForceWithdrawTest {

        @Test
        @DisplayName("영장·법원 명령의 보류가 걸린 회원도 관리자가 까닭 없이 강제 탈퇴하면 파기되고, 보류를 걸 때 뜬 회원 사본은 남는다")
        void forceWithdraw_courtOrderHold_destroysAndKeepsSnapshot() {
            // Given
            String email = MemberFixtures.email("force-held");
            MemberFixtures.activeMember(admins, mails, email, "강제 탈퇴 보전");
            long memberId = MemberFixtures.memberId(email);
            long holdId = createHold(memberId, "COURT_ORDER");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            int status = admin.deleteJson("/api/admin/members/" + memberId,
                    "{\"reason\":\"약관 위반\",\"contentChoice\":\"KEEP\",\"memberNotice\":\"안내\","
                            + "\"earlyReason\":\"회원이 요청함\"}")
                    .getStatus();

            // Then
            String nickname = MemberFixtures.superuser()
                    .sql("""
                            SELECT coalesce(string_agg(f ->> 'value', ' '), '')
                              FROM kasl_retained.hold_snapshot s, jsonb_array_elements(s.fields) f
                             WHERE s.hold_id = :hold AND s.target_type = 'member'
                               AND f ->> 'labelKey' = 'kasl.member.retained.nickname'
                            """)
                    .param("hold", holdId)
                    .query(String.class)
                    .single();
            assertThat(status + " " + count("SELECT count(*) FROM kasl.member WHERE id = :id", memberId) + " "
                    + auditCount("retention.hold.admin-delete") + " " + nickname).isEqualTo("204 0 0 강제 탈퇴 보전");
        }

        @Test
        @DisplayName("기타 근거의 보류만 걸린 회원은 강제 탈퇴하되 그 사유를 보류의 감사 로그에도 남긴다")
        void forceWithdraw_otherHold_auditsReason() {
            // Given
            String email = MemberFixtures.email("force-other");
            MemberFixtures.activeMember(admins, mails, email, "강제 탈퇴 기타");
            long memberId = MemberFixtures.memberId(email);
            createHold(memberId, "OTHER");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            int status = admin.deleteJson("/api/admin/members/" + memberId,
                    "{\"reason\":\"약관 위반\",\"contentChoice\":\"KEEP\",\"memberNotice\":\"안내\","
                            + "\"earlyReason\":\"회원이 요청함\"}")
                    .getStatus();

            // Then
            assertThat(status + " " + count("SELECT count(*) FROM kasl.member WHERE id = :id", memberId) + " "
                    + auditCount("retention.hold.admin-delete")).isEqualTo("204 0 1");
        }
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("회원 상세는 가입 거절·강제 탈퇴를 누르기 전에 기타 근거의 보류에만 까닭 필요를 알리고, 영장 근거의 보류는 막지 않는다")
        void get_heldMembers_reportPurgeCheck() {
            // Given
            String courtEmail = MemberFixtures.email("detail-court");
            MemberFixtures.activeMember(admins, mails, courtEmail, "상세 영장");
            long courtId = MemberFixtures.memberId(courtEmail);
            createHold(courtId, "COURT_ORDER");
            String otherEmail = MemberFixtures.email("detail-other");
            MemberFixtures.activeMember(admins, mails, otherEmail, "상세 기타");
            long otherId = MemberFixtures.memberId(otherEmail);
            createHold(otherId, "OTHER");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            String court = admin.json(admin.get("/api/admin/members/" + courtId))
                    .get("purgeCheck")
                    .asString();
            String other = admin.json(admin.get("/api/admin/members/" + otherId))
                    .get("purgeCheck")
                    .asString();

            // Then
            assertThat(court + " " + other).isEqualTo("FREE REASON_REQUIRED");
        }
    }
}
