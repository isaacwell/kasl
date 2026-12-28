package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberIpHasher;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원 이메일 변경: 지금 비밀번호 확인 → 새 주소로 보낸 6자리 코드 확인 → 교체, 세션 종료, 이전 주소 알림.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberEmailChangeTest {

    private static final String REQUEST = "/api/member/me/email";

    private static final String CONFIRM = "/api/member/me/email/confirm";

    private static final String EXTEND = "/api/member/me/email/extend";

    private static final String LOGIN = "/api/member/auth/login";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MemberJobs jobs;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static String requestBody(String password, String newEmail) {
        return "{\"currentPassword\":" + MemberFixtures.json(password) + ",\"newEmail\":" + MemberFixtures.json(
                newEmail) + "}";
    }

    private static String codeBody(String code) {
        return "{\"code\":" + MemberFixtures.json(code) + "}";
    }

    /** 변경을 요청하고 새 주소로 간 인증 코드를 돌려준다. */
    private String requestChange(AdminBrowser member, String newEmail) {
        MockHttpServletResponse response = member.postJson(REQUEST, requestBody(MemberFixtures.PASSWORD, newEmail));
        assertThat(response.getStatus()).isEqualTo(204);
        return mails.codeOf(mails.lastTo(newEmail));
    }

    private static String otherCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    private static long pendingChanges() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member_email_code WHERE purpose = 'EMAIL_CHANGE'")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("request 테스트")
    class RequestTest {

        @Test
        @DisplayName("요청만으로는 이메일이 바뀌지 않고 새 주소로 인증 코드가 간다")
        void request_validPassword_sendsLinkAndKeepsEmail() {
            // Given
            String oldEmail = MemberFixtures.email("change-old");
            String newEmail = MemberFixtures.email("change-new");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, oldEmail, "바꾸는 회원");

            // When
            String code = requestChange(member, newEmail);

            // Then
            assertThat(List.of(!code.matches("\\d{6}"), member.json(member.get("/api/member/me"))
                    .get("email")
                    .asString()
                    .equals(oldEmail))).containsExactly(false, true);
        }

        @Test
        @DisplayName("코드 메일에는 링크가 없다(같은 화면에서 코드를 넣는다)")
        void request_validPassword_mailHasNoLink() {
            // Given
            String newEmail = MemberFixtures.email("change-link");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("change-link-old"),
                    "링크 확인");

            // When
            requestChange(member, newEmail);

            // Then
            MailMessage mail = mails.lastTo(newEmail);
            assertThat(mail.text()).doesNotContain("http");
        }

        @Test
        @DisplayName("지금 비밀번호가 틀리면 400이고 메일을 보내지 않는다")
        void request_wrongPassword_isRejected() {
            // Given
            String newEmail = MemberFixtures.email("change-wrongpw");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("change-wrongpw-old"),
                    "틀린 비밀번호");
            mails.clear();

            // When
            MockHttpServletResponse response = member.postJson(REQUEST, requestBody(MemberFixtures.OTHER_PASSWORD,
                    newEmail));

            // Then
            assertThat(response.getStatus() + " " + mails.to(newEmail)
                    .size() + " " + pendingChanges()).isEqualTo("400 0 0");
        }

        @Test
        @DisplayName("지금 쓰는 주소와 같으면 400(newEmail)이다")
        void request_sameEmail_isRejected() {
            // Given
            String email = MemberFixtures.email("change-same");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "같은 주소");

            // When
            MockHttpServletResponse response = member.postJson(REQUEST, requestBody(MemberFixtures.PASSWORD, email));

            // Then
            assertThat(response.getStatus() + " " + member.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("400 newEmail");
        }

        @Test
        @DisplayName("이미 가입된 주소로 요청해도 응답은 204로 같고, 코드 행(보내지 않는 가짜)을 만들고 그 주소에는 코드 없이 안내만 간다")
        void request_addressAlreadyRegistered_respondsSameAndSendsNoticeOnly() {
            // Given
            String taken = MemberFixtures.email("change-taken");
            MemberFixtures.activeMember(admins, mails, taken, "주소의 주인");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("change-wants"),
                    "남의 주소로");
            mails.clear();

            // When
            MockHttpServletResponse response = member.postJson(REQUEST, requestBody(MemberFixtures.PASSWORD, taken));

            // Then
            assertThat(response.getStatus() + " " + pendingChanges() + " " + mails.lastTo(taken)
                    .text()
                    .matches("(?s).*\\d{6}(?!\\d).*")).isEqualTo("204 1 false");
        }

        @Test
        @DisplayName("로그인하지 않으면 401이다")
        void request_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(REQUEST, requestBody(MemberFixtures.PASSWORD,
                    MemberFixtures.email("change-anon")));

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("confirm 테스트")
    class ConfirmTest {

        @Test
        @DisplayName("코드를 맞히면 새 주소로 로그인되고 이전 주소로는 로그인되지 않는다")
        void confirm_rightCode_switchesLoginEmail() {
            // Given
            String oldEmail = MemberFixtures.email("confirm-old");
            String newEmail = MemberFixtures.email("confirm-new");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, oldEmail, "확인하는 회원");
            String token = requestChange(member, newEmail);

            // When
            MockHttpServletResponse response = member.postJson(CONFIRM, codeBody(token));

            // Then
            int withNew = admins.newBrowser()
                    .postJson(LOGIN, MemberFixtures.loginBody(newEmail, MemberFixtures.PASSWORD))
                    .getStatus();
            int withOld = admins.newBrowser()
                    .postJson(LOGIN, MemberFixtures.loginBody(oldEmail, MemberFixtures.PASSWORD))
                    .getStatus();
            assertThat(List.of(response.getStatus(), withNew, withOld)).containsExactly(204, 200, 401);
        }

        @Test
        @DisplayName("이메일이 바뀌면 그 회원의 켜 둔 세션이 모두 끝난다")
        void confirm_validToken_endsSessions() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("confirm-session"),
                    "세션 종료");
            String token = requestChange(member, MemberFixtures.email("confirm-session-new"));

            // When
            member.postJson(CONFIRM, codeBody(token));

            // Then
            assertThat(member.get("/api/member/me")
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("이메일이 바뀌면 이전 주소에 알림이 가고, 그 메일에는 새 주소와 링크가 없다")
        void confirm_validToken_notifiesOldAddressWithoutNewAddress() {
            // Given
            String oldEmail = MemberFixtures.email("confirm-notify");
            String newEmail = MemberFixtures.email("confirm-notify-new");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, oldEmail, "알림 확인");
            String token = requestChange(member, newEmail);
            mails.clear();

            // When
            member.postJson(CONFIRM, codeBody(token));
            outbox.deliverPending();

            // Then
            MailMessage notice = mails.lastTo(oldEmail);
            assertThat(List.of(notice.subject()
                    .contains("이메일이 변경되었습니다"),
                    notice.text()
                            .contains(newEmail),
                    notice.text()
                            .contains("http"),
                    notice.text()
                            .contains("개인정보 보호책임자 연락처로 바로 알려 주세요")))
                    .as("제목, 새 주소, 링크, 알릴 곳")
                    .containsExactly(true, false, false, true);
        }

        @Test
        @DisplayName("이전 주소로 나갔던 비밀번호 재설정 링크는 이메일이 바뀌면 쓸 수 없다")
        void confirm_validToken_discardsResetLinksSentToOldAddress() {
            // Given
            String oldEmail = MemberFixtures.email("confirm-reset");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, oldEmail, "재설정 폐기");
            admins.newBrowser()
                    .postJson("/api/member/auth/password-reset/request", "{\"email\":" + MemberFixtures.json(oldEmail)
                            + "}");
            String resetToken = MemberFixtures.tokenOf(mails, oldEmail);
            String token = requestChange(member, MemberFixtures.email("confirm-reset-new"));
            member.postJson(CONFIRM, codeBody(token));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson("/api/member/auth/password-reset/confirm", "{\"token\":" + MemberFixtures.json(
                            resetToken) + ",\"password\":" + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("틀린 코드는 400 code-invalid와 남은 입력 수이고 이메일은 그대로다")
        void confirm_wrongCode_returnsAttemptsLeft() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("confirm-wrong"),
                    "틀린 코드");
            String code = requestChange(member, MemberFixtures.email("confirm-wrong-new"));

            // When
            MockHttpServletResponse response = member.postJson(CONFIRM, codeBody(otherCode(code)));

            // Then
            assertThat(member.json(response)
                    .get("code")
                    .asString() + " "
                    + member.json(response)
                            .get("attemptsLeft")
                            .asInt())
                    .isEqualTo("code-invalid 4");
        }

        @Test
        @DisplayName("다섯 번 틀리면 그 코드는 맞는 값이어도 쓸 수 없다")
        void confirm_afterFiveWrong_rightCodeIsExpired() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("confirm-five"),
                    "다섯 번");
            String code = requestChange(member, MemberFixtures.email("confirm-five-new"));
            for (int attempt = 0; attempt < 5; attempt++) {
                member.postJson(CONFIRM, codeBody(otherCode(code)));
            }

            // When
            MockHttpServletResponse response = member.postJson(CONFIRM, codeBody(code));

            // Then
            assertThat(member.json(response)
                    .get("code")
                    .asString()).isEqualTo("code-expired");
        }

        @Test
        @DisplayName("같은 회원이라도 다른 브라우저에서는 그 코드를 쓸 수 없다")
        void confirm_otherBrowserOfSameMember_isExpired() {
            // Given
            String email = MemberFixtures.email("confirm-other");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "두 브라우저");
            String code = requestChange(member, MemberFixtures.email("confirm-other-new"));
            AdminBrowser other = admins.newBrowser();
            other.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));

            // When
            MockHttpServletResponse response = other.postJson(CONFIRM, codeBody(code));

            // Then
            assertThat(other.json(response)
                    .get("code")
                    .asString()).isEqualTo("code-expired");
        }

        @Test
        @DisplayName("10분이 지난 코드는 쓸 수 없고 이메일도 그대로다")
        void confirm_expiredCode_isExpired() {
            // Given
            String oldEmail = MemberFixtures.email("confirm-expired");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, oldEmail, "늦은 확인");
            String token = requestChange(member, MemberFixtures.email("confirm-expired-new"));
            clock.advance(Duration.ofMinutes(11));

            // When
            MockHttpServletResponse response = member.postJson(CONFIRM, codeBody(token));

            // Then
            assertThat(response.getStatus() + " " + MemberFixtures.memberId(oldEmail)).startsWith("400 ");
        }

        @Test
        @DisplayName("다시 요청하면 앞서 보낸 코드는 쓸 수 없다")
        void confirm_supersededCode_isRejected() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("confirm-super"),
                    "다시 요청");
            String first = requestChange(member, MemberFixtures.email("confirm-super-a"));
            String second = requestChange(member, MemberFixtures.email("confirm-super-b"));

            // When
            MockHttpServletResponse response = member.postJson(CONFIRM, codeBody(first));

            // Then
            assertThat(response.getStatus()).isEqualTo(first.equals(second) ? 204 : 400);
        }

        @Test
        @DisplayName("요청한 뒤 다른 회원이 그 주소로 가입을 마쳤으면 코드를 맞혀도 바뀌지 않고 409 email-taken이다")
        void confirm_addressTakenMeanwhile_isConflict() {
            // Given
            String wanted = MemberFixtures.email("confirm-race");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("confirm-race-old"),
                    "늦은 회원");
            String token = requestChange(member, wanted);
            MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, wanted, "먼저 가입");

            // When
            MockHttpServletResponse response = member.postJson(CONFIRM, codeBody(token));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("요청과 변경이 감사 로그에 남는다")
        void confirm_validToken_recordsAudit() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("confirm-audit"),
                    "감사 기록");
            String token = requestChange(member, MemberFixtures.email("confirm-audit-new"));

            // When
            member.postJson(CONFIRM, codeBody(token));

            // Then
            assertThat(MemberFixtures.auditActions()).contains("member.email.change-request", "member.email.change");
        }
    }

    @Nested
    @DisplayName("extend 테스트")
    class ExtendTest {

        @Test
        @DisplayName("연장한 코드는 처음 기한(10분)이 지나도 늘린 기한 안에 맞히면 이메일이 바뀐다")
        void extend_beforeExpiry_sameCodeWorksLater() {
            // Given
            String newEmail = MemberFixtures.email("extend-change-new");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("extend-change"),
                    "연장");
            String code = requestChange(member, newEmail);
            clock.advance(Duration.ofMinutes(9));
            member.postJson(EXTEND, "{}");
            clock.advance(Duration.ofMinutes(9));

            // When
            MockHttpServletResponse response = member.postJson(CONFIRM, codeBody(code));

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("연장하면 새 기한까지 남은 시간과 남은 연장 수가 온다")
        void extend_beforeExpiry_returnsNewExpiry() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("extend-body"),
                    "연장 응답");
            requestChange(member, MemberFixtures.email("extend-body-new"));
            clock.advance(Duration.ofMinutes(3));

            // When
            MockHttpServletResponse response = member.postJson(EXTEND, "{}");

            // Then
            assertThat(List.of(member.json(response)
                    .get("expiresInSeconds")
                    .asInt(),
                    member.json(response)
                            .get("extensionsLeft")
                            .asInt()))
                    .containsExactly(600, 9);
        }

        @Test
        @DisplayName("연장이 감사 로그에 남는다")
        void extend_beforeExpiry_recordsAudit() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("extend-audit"),
                    "연장 기록");
            requestChange(member, MemberFixtures.email("extend-audit-new"));
            clock.advance(Duration.ofMinutes(3));

            // When
            member.postJson(EXTEND, "{}");

            // Then
            assertThat(MemberFixtures.auditActions()).contains("member.email.code-extend");
        }

        @Test
        @DisplayName("코드를 요청하지 않은 회원의 연장은 400 code-expired이고 감사 로그를 남기지 않는다")
        void extend_withoutRequest_isExpired() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("extend-none"),
                    "요청 없음");

            // When
            MockHttpServletResponse response = member.postJson(EXTEND, "{}");

            // Then
            assertThat(List.of(member.json(response)
                    .get("code")
                    .asString(),
                    String.valueOf(MemberFixtures.auditActions()
                            .contains("member.email.code-extend"))))
                    .containsExactly("code-expired", "false");
        }

        @Test
        @DisplayName("로그인하지 않은 브라우저의 연장은 401이다")
        void extend_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(EXTEND, "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("pendingChange 테스트")
    class PendingChangeTest {

        private void resetPassword(String email) {
            AdminBrowser browser = admins.newBrowser();
            browser.postJson("/api/member/auth/password-reset/request", "{\"email\":" + MemberFixtures.json(email)
                    + "}");
            String resetToken = MemberFixtures.tokenOf(mails, email);
            assertThat(browser.postJson("/api/member/auth/password-reset/confirm", "{\"token\":" + MemberFixtures
                    .json(resetToken) + ",\"password\":" + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}")
                    .getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("공격자가 이메일 변경을 걸어 두어도 본인이 비밀번호를 재설정하면 그 코드는 쓸 수 없다(세션이 끝나 401, 코드도 지워짐, 이메일 그대로)")
        void confirm_afterVictimResetsPassword_isNotFoundAndKeepsEmail() {
            // Given
            String victimEmail = MemberFixtures.email("victim");
            String attackerEmail = MemberFixtures.email("attacker");
            AdminBrowser stolenSession = MemberFixtures.activeMember(admins, mails, victimEmail, "피해자");
            String attackerToken = requestChange(stolenSession, attackerEmail);
            resetPassword(victimEmail);

            // When
            MockHttpServletResponse response = stolenSession.postJson(CONFIRM, codeBody(attackerToken));

            // Then
            Long stillVictims = MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member WHERE email = :email")
                    .param("email", victimEmail)
                    .query(Long.class)
                    .single();
            assertThat(response.getStatus() + " " + stillVictims + " " + pendingChanges()).isEqualTo("401 1 0");
        }

        @Test
        @DisplayName("로그인한 상태에서 비밀번호를 바꿔도 걸려 있던 이메일 변경은 지워진다")
        void changePassword_withPendingChange_discardsIt() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("pw-old"), "변경");
            String token = requestChange(member, MemberFixtures.email("pw-new"));
            member.postJson("/api/member/me/password", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"newPassword\":" + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD)
                    + "}");

            // When
            MockHttpServletResponse response = member.postJson(CONFIRM, codeBody(token));

            // Then: 지금 세션은 그대로지만 코드가 지워져 쓸 수 없다
            assertThat(response.getStatus() + " " + pendingChanges()).isEqualTo("400 0");
        }

        @Test
        @DisplayName("관리자가 회원을 정지하면 걸려 있던 이메일 변경은 지워진다(정지를 푼 뒤에도 쓸 수 없다)")
        void suspend_withPendingChange_discardsIt() {
            // Given
            String email = MemberFixtures.email("suspend-old");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "정지 대상");
            requestChange(member, MemberFixtures.email("suspend-new"));
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            long version = admin.json(admin.get("/api/admin/members/" + id))
                    .get("version")
                    .asLong();

            // When
            admin.postJson("/api/admin/members/" + id + "/suspend", "{\"version\":" + version
                    + ",\"reason\":\"계정 도용 의심\",\"memberNotice\":\"안내\"}");

            // Then
            assertThat(pendingChanges()).isZero();
        }

        @Test
        @DisplayName("탈퇴하면 걸려 있던 이메일 변경도 함께 사라진다")
        void withdraw_withPendingChange_discardsIt() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("leave-old"), "탈퇴");
            requestChange(member, MemberFixtures.email("leave-new"));

            // When
            member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}");

            // Then
            assertThat(pendingChanges()).isZero();
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeTest {

        @Test
        @DisplayName("기한이 지난 변경 코드는 매시 정리 작업이 지운다")
        void purgeExpired_expiredChangeCode_isDeleted() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("purge-change"),
                    "정리 대상");
            requestChange(member, MemberFixtures.email("purge-change-new"));
            clock.advance(Duration.ofMinutes(11));

            // When
            jobs.purgeExpired();

            // Then
            assertThat(pendingChanges()).isZero();
        }
    }

    @Nested
    @DisplayName("이미 가입된 새 주소의 가짜 코드 테스트")
    class RegisteredEmailDecoyTest {

        /** 코드 행의 HMAC 용도. {@code MemberEmailCodes}의 값과 같다. */
        private static final String CODE_HASH_PURPOSE = "email-code";

        @Autowired
        private MemberIpHasher hasher;

        /** 회원으로 로그인해 그 주소로 바꾸기를 요청한 브라우저. */
        private AdminBrowser requestFor(String name, String newEmail) {
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name),
                    "바꾸는 회원 " + name);
            MockHttpServletResponse response = member.postJson(REQUEST, requestBody(MemberFixtures.PASSWORD,
                    newEmail));
            assertThat(response.getStatus()).as("이메일 변경 요청의 상태 코드")
                    .isEqualTo(204);
            return member;
        }

        private String registered(String name) {
            String email = MemberFixtures.email(name);
            MemberFixtures.activeMember(admins, mails, email, "주인 " + name);
            mails.clear();
            return email;
        }

        /** 상태 코드와 문제 응답의 본문. */
        private String answer(AdminBrowser browser, MockHttpServletResponse response) {
            return response.getStatus() + " " + browser.json(response);
        }

        @Test
        @DisplayName("틀린 코드의 응답(400 code-invalid와 남은 입력 수, 다 쓴 뒤의 응답)이 새 주소의 가입 여부와 관계없이 같다")
        void confirm_wrongCode_sameForRegisteredAndNew() {
            // Given
            String freshEmail = MemberFixtures.email("change-decoy-new");
            String takenEmail = registered("change-decoy-taken");
            AdminBrowser fresh = requestFor("change-decoy-a", freshEmail);
            AdminBrowser taken = requestFor("change-decoy-b", takenEmail);
            // 넣을 틀린 값(000000~000005)이 우연히 맞지 않게 두 코드를 모두 그 밖의 값으로 둔다
            setCode(freshEmail, "999999");
            setCode(takenEmail, "999999");

            // When
            List<String> freshAnswers = new ArrayList<>();
            List<String> takenAnswers = new ArrayList<>();
            for (int attempt = 0; attempt < 6; attempt++) {
                String wrong = String.format(Locale.ROOT, "%06d", attempt);
                freshAnswers.add(answer(fresh, fresh.postJson(CONFIRM, codeBody(wrong))));
                takenAnswers.add(answer(taken, taken.postJson(CONFIRM, codeBody(wrong))));
            }

            // Then
            assertThat(takenAnswers).containsExactlyElementsOf(freshAnswers)
                    .first()
                    .asString()
                    .contains("code-invalid", "\"attemptsLeft\":4");
        }

        @Test
        @DisplayName("연장의 응답(기한·남은 연장 수, 다 쓴 뒤의 응답)이 새 주소의 가입 여부와 관계없이 같다")
        void extend_sameForRegisteredAndNew() {
            // Given
            AdminBrowser fresh = requestFor("change-decoy-extend-a", MemberFixtures.email("change-decoy-extend-new"));
            AdminBrowser taken = requestFor("change-decoy-extend-b", registered("change-decoy-extend-taken"));

            // When
            List<String> freshAnswers = new ArrayList<>();
            List<String> takenAnswers = new ArrayList<>();
            for (int count = 0; count < 11; count++) {
                clock.advance(Duration.ofMinutes(9));
                freshAnswers.add(answer(fresh, fresh.postJson(EXTEND, "{}")));
                takenAnswers.add(answer(taken, taken.postJson(EXTEND, "{}")));
            }

            // Then
            assertThat(takenAnswers).containsExactlyElementsOf(freshAnswers)
                    .first()
                    .asString()
                    .startsWith("200 ")
                    .contains("\"extensionsLeft\":9");
        }

        @Test
        @DisplayName("가짜 코드를 맞혀도 409 email-taken이고 두 회원의 이메일이 바뀌지 않으며 세션도 그대로다")
        void confirm_decoyMatched_changesNothing() {
            // Given
            String taken = registered("change-decoy-match");
            String requesterEmail = MemberFixtures.email("change-decoy-match-req");
            AdminBrowser requester = MemberFixtures.activeMember(admins, mails, requesterEmail, "가로채려는 회원");
            requester.postJson(REQUEST, requestBody(MemberFixtures.PASSWORD, taken));
            // 메일로 가지 않는 가짜 코드를 테스트에서만 아는 값으로 바꾼다(백만 분의 일로 맞힌 경우)
            setCode(taken, "123456");

            // When
            MockHttpServletResponse response = requester.postJson(CONFIRM, codeBody("123456"));

            // Then
            long holders = MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member WHERE email IN (:taken, :requester)")
                    .param("taken", taken)
                    .param("requester", requesterEmail)
                    .query(Long.class)
                    .single();
            assertThat(List.of(String.valueOf(response.getStatus()), requester.json(response)
                    .get("code")
                    .asString(), String.valueOf(holders),
                    requester.json(requester.get("/api/member/me"))
                            .get("email")
                            .asString()))
                    .containsExactly("409", "email-taken", "2", requesterEmail);
        }

        /** 그 주소의 코드 행이 받는 코드를 정한다. 가짜 코드는 메일로 가지 않아 테스트가 알 수 없다. */
        private void setCode(String email, String code) {
            long id = MemberFixtures.superuser()
                    .sql("SELECT id FROM kasl.member_email_code WHERE email = :email")
                    .param("email", email)
                    .query(Long.class)
                    .single();
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member_email_code SET code_hash = :hash WHERE id = :id")
                    .param("hash", hasher.hash(CODE_HASH_PURPOSE, id + ":" + code))
                    .param("id", id)
                    .update();
        }
    }
}
