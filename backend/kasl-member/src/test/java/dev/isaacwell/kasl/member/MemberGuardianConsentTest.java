package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.FakeIdentityVerifier;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 만 14세 미만의 보호자 동의(아동이 가입하는 화면에서 바로 받는다): 보호자가 확인 문구를 체크하고 휴대폰 본인인증(테스트용 업체)을 마친 뒤에야 아동의 계정을 만든다. 만 14세가 되기 전의 새 동의도
 * 보호자가 함께 하고, 본인이 "만 14세가 되었습니다"로 바꾼 뒤에는 본인이 한다. 관리자가 "만 14세 미만 확인됨"으로 표시한 계정은 멈추고, 로그인하면 보호자 동의 화면만 쓸 수 있으며, 기한이 지나면
 * 파기한다. 인증은 우회하지 않는다: 가입은 인증 코드로, 보호자의 동의는 시작한 요청에 묶인 본인인증 결과로만 받는다.
 *
 * <p>
 * 이메일과 DI는 지어낸 값이다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.under-14=guardian-consent")
class MemberGuardianConsentTest {

    private static final String START = "/api/member/auth/guardian/start";

    private static final String VERIFY = "/api/member/auth/guardian/verify";

    private static final String SIGNUP = "/api/member/auth/signup";

    private static final String LOGIN = "/api/member/auth/login";

    private static final String ME = "/api/member/me";

    private static final String CHILD_BODY = "{\"password\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
            + ",\"nickname\":\"꼬마별\",\"ageOver14\":false,\"termsVersion\":1,\"consents\":[\""
            + MemberTestApplication.CONSENT
            + "\"]}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberJobs jobs;

    @Autowired
    private List<PolicyFactProvider> factProviders;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        mails.failing(false);
    }

    /** 보호자의 본인인증을 시작한다(확인 문구 버전 2를 체크했다). */
    private static MockHttpServletResponse start(AdminBrowser browser, String purpose) {
        return browser.postJson(START, "{\"purpose\":\"" + purpose + "\",\"provider\":" + MemberFixtures.json(
                FakeIdentityVerifier.PROVIDER) + ",\"statementVersion\":\"3\"}");
    }

    private static String requestId(AdminBrowser browser, MockHttpServletResponse response) {
        assertThat(response.getStatus()).as("보호자 본인인증 시작의 상태 코드")
                .isEqualTo(200);
        return browser.json(response)
                .get("requestId")
                .asString();
    }

    /** 테스트용 업체의 결과 모양. */
    private static String result(String requestId, boolean adult) {
        return "ok|" + requestId + "|DI-guardian-0199|보호자|" + adult;
    }

    private static MockHttpServletResponse verify(AdminBrowser browser, String purpose, String requestId,
            boolean adult) {
        return browser.postJson(VERIFY, "{\"purpose\":\"" + purpose + "\",\"provider\":" + MemberFixtures.json(
                FakeIdentityVerifier.PROVIDER) + ",\"response\":{\"token\":"
                + MemberFixtures.json(result(requestId,
                        adult))
                + "}}");
    }

    /** 이 브라우저에서 보호자가 그 자리에서 동의한다. */
    private static void guardianConsents(AdminBrowser browser) {
        MockHttpServletResponse response = verify(browser, "SIGNUP", requestId(browser, start(browser, "SIGNUP")),
                true);
        assertThat(response.getStatus()).as("보호자 동의의 상태 코드")
                .isEqualTo(200);
    }

    /** 보호자 동의 → 이메일 확인 → 정보 입력으로 아동이 가입하고 로그인한 브라우저. */
    private AdminBrowser childMember(String email) {
        AdminBrowser child = admins.newBrowser();
        guardianConsents(child);
        MemberFixtures.verifyEmail(child, mails, email);
        assertThat(child.postJson(SIGNUP, CHILD_BODY)
                .getStatus()).as("아동 가입의 상태 코드")
                .isEqualTo(200);
        assertThat(child.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                .getStatus()).as("아동 로그인의 상태 코드")
                .isEqualTo(200);
        return child;
    }

    private static int count(String sql) {
        return MemberFixtures.superuser()
                .sql(sql)
                .query(Integer.class)
                .single();
    }

    private static String memberStatus(String email) {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(max(status), 'NONE') FROM kasl.member WHERE email = :email")
                .param("email", email)
                .query(String.class)
                .single();
    }

    private static String guardianRow(String email) {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT coalesce(max(coalesce(g.basis, '-') || ',' || coalesce(g.statement_version, '-') || ','
                                            || (g.di_hmac IS NOT NULL)::text || ',' || coalesce(g.provider, '-')),
                                        'NONE')
                          FROM kasl.member_guardian g JOIN kasl.member m ON m.id = g.member_id
                         WHERE m.email = :email
                        """)
                .param("email", email)
                .query(String.class)
                .single();
    }

    private static String code(AdminBrowser browser, MockHttpServletResponse response) {
        return browser.json(response)
                .get("code")
                .asString();
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("본인인증 업체가 있으면 가입 화면에 만 14세 미만 가입을 받을 수 있다고 알리고 확인 문구의 버전을 준다")
        void signupOptions_withVerifier_reportsGuardianConsentAvailable() {
            // When
            AdminBrowser browser = admins.newBrowser();
            JsonNode options = browser.json(browser.get("/api/member/auth/signup-options"));

            // Then
            assertThat(List.of(options.get("under14")
                    .asString(),
                    options.get("guardianConsentAvailable")
                            .asString(),
                    options.get("guardianStatementVersion")
                            .asString()))
                    .containsExactly("GUARDIAN_CONSENT", "true", "3");
        }

        @Test
        @DisplayName("보호자가 그 자리에서 동의한 뒤에야 계정을 만들고 동의 기록(업체, DI의 HMAC, 문구 버전)을 남긴다. 동의 전에는 아무것도 저장하지 않는다")
        void signUp_afterGuardianConsent_createsChildAccount() {
            // Given
            String email = MemberFixtures.email("child");
            AdminBrowser child = admins.newBrowser();
            MockHttpServletResponse verified = verify(child, "SIGNUP", requestId(child, start(child, "SIGNUP")),
                    true);
            int membersAfterConsent = count("SELECT count(*) FROM kasl.member");
            int guardiansAfterConsent = count("SELECT count(*) FROM kasl.member_guardian");

            // When
            MemberFixtures.verifyEmail(child, mails, email);
            MockHttpServletResponse response = child.postJson(SIGNUP, CHILD_BODY);

            // Then
            assertThat(List.of(String.valueOf(verified.getStatus()), child.json(verified)
                    .get("purpose")
                    .asString(),
                    String.valueOf(child.json(verified)
                            .has("validUntil")),
                    String.valueOf(membersAfterConsent), String.valueOf(guardiansAfterConsent),
                    String.valueOf(response.getStatus()), memberStatus(email), guardianRow(email)))
                    .containsExactly("200", "SIGNUP", "true", "0", "0", "200", "ACTIVE",
                            "signup,3,true," + FakeIdentityVerifier.PROVIDER);
            assertThat(count("SELECT count(*) FROM kasl.member_consent WHERE guardian_di_hmac IS NOT NULL"))
                    .as("가입 때 동의한 선택 항목에 보호자 확인 결과가 붙습니다")
                    .isEqualTo(1);
            assertThat(MemberFixtures.auditActions()).contains("member.signup", "member.guardian.consent");
        }

        @Test
        @DisplayName("보호자 동의 없이 만 14세 미만으로 가입하면 403 guardian-consent-required이고 계정을 만들지 않는다")
        void signUp_childWithoutConsent_isRejected() {
            // Given
            AdminBrowser child = admins.newBrowser();
            MemberFixtures.verifyEmail(child, mails, MemberFixtures.email("noconsent"));

            // When
            MockHttpServletResponse response = child.postJson(SIGNUP, CHILD_BODY);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), code(child, response), String.valueOf(count(
                    "SELECT count(*) FROM kasl.member")))).containsExactly("403", "guardian-consent-required", "0");
        }

        @Test
        @DisplayName("성인이 아닌 본인인증 결과는 받지 않고(400 response) 그 뒤의 가입도 막는다")
        void verify_notAdult_isRejected() {
            // Given
            AdminBrowser child = admins.newBrowser();
            String requestId = requestId(child, start(child, "SIGNUP"));

            // When
            MockHttpServletResponse response = verify(child, "SIGNUP", requestId, false);
            MemberFixtures.verifyEmail(child, mails, MemberFixtures.email("minor"));
            MockHttpServletResponse signup = child.postJson(SIGNUP, CHILD_BODY);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), child.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString(), String.valueOf(signup.getStatus()),
                    String.valueOf(count(
                            "SELECT count(*) FROM kasl.member"))))
                    .containsExactly("400", "response", "403", "0");
        }

        @Test
        @DisplayName("다른 브라우저에서 시작한 요청의 결과, 한 번 쓴 요청 번호, 지금 버전이 아닌 확인 문구는 받지 않는다")
        void verify_otherSessionOrReused_isRejected() {
            // Given
            AdminBrowser guardian = admins.newBrowser();
            AdminBrowser other = admins.newBrowser();
            String requestId = requestId(guardian, start(guardian, "SIGNUP"));

            // When
            MockHttpServletResponse elsewhere = verify(other, "SIGNUP", requestId, true);
            MockHttpServletResponse first = verify(guardian, "SIGNUP", requestId, true);
            MockHttpServletResponse again = verify(guardian, "SIGNUP", requestId, true);
            MockHttpServletResponse oldStatement = guardian.postJson(START, "{\"purpose\":\"SIGNUP\",\"provider\":"
                    + MemberFixtures.json(FakeIdentityVerifier.PROVIDER) + ",\"statementVersion\":\"2\"}");

            // Then
            assertThat(List.of(elsewhere.getStatus(), first.getStatus(), again.getStatus(), oldStatement
                    .getStatus())).containsExactly(400, 200, 400, 400);
        }

        @Test
        @DisplayName("한 번의 보호자 동의로는 계정 하나만 만들고, 동의 뒤 30분이 지나면 다시 받아야 한다")
        void signUp_consentIsSingleUseAndShortLived() {
            // Given
            AdminBrowser child = admins.newBrowser();
            guardianConsents(child);
            MemberFixtures.verifyEmail(child, mails, MemberFixtures.email("first"));
            int first = child.postJson(SIGNUP, CHILD_BODY)
                    .getStatus();
            AdminBrowser late = admins.newBrowser();
            guardianConsents(late);
            clock.advance(Duration.ofMinutes(31));

            // When
            MemberFixtures.verifyEmail(child, mails, MemberFixtures.email("second"));
            MockHttpServletResponse second = child.postJson(SIGNUP, CHILD_BODY);
            MemberFixtures.verifyEmail(late, mails, MemberFixtures.email("late"));
            MockHttpServletResponse expired = late.postJson(SIGNUP, CHILD_BODY);

            // Then
            assertThat(List.of(first, second.getStatus(), expired.getStatus(), count(
                    "SELECT count(*) FROM kasl.member"))).containsExactly(200, 403, 403, 1);
        }

        @Test
        @DisplayName("가입의 확인된 상태를 늘리면 이 브라우저의 보호자 동의도 같은 때까지 쓸 수 있다")
        void signUp_extendedVerification_keepsGuardianConsent() {
            // Given
            AdminBrowser child = admins.newBrowser();
            guardianConsents(child);
            MemberFixtures.verifyEmail(child, mails, MemberFixtures.email("slow-child"));
            clock.advance(Duration.ofMinutes(25));
            int extended = child.postJson("/api/member/auth/signup/extend", "{}")
                    .getStatus();
            clock.advance(Duration.ofMinutes(25));

            // When
            MockHttpServletResponse response = child.postJson(SIGNUP, CHILD_BODY);

            // Then
            assertThat(List.of(extended, response.getStatus(), count("SELECT count(*) FROM kasl.member")))
                    .containsExactly(200, 200, 1);
        }

        @Test
        @DisplayName("이 브라우저에서 로그인하지 않았으면 되살리기 동의를 시작할 수 없다(400 login)")
        void start_restoreWithoutLogin_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = start(browser, "RESTORE");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString())).containsExactly("400", "login");
        }
    }

    @Nested
    @DisplayName("child 테스트")
    class ChildTest {

        @Test
        @DisplayName("아동 가입 회원의 내 정보에 아동 가입 표시가 있고, 만 14세 전의 새 동의는 보호자 본인인증으로만 받는다")
        void agree_beforeTurning14_needsGuardian() {
            // Given
            AdminBrowser child = childMember(MemberFixtures.email("kid"));
            child.delete(ME + "/consents/" + MemberTestApplication.CONSENT);

            // When
            MockHttpServletResponse alone = child.putJson(ME + "/consents/" + MemberTestApplication.CONSENT, "{}");
            MockHttpServletResponse started = child.postJson(ME + "/guardian/start", "{\"item\":\""
                    + MemberTestApplication.CONSENT + "\",\"provider\":" + MemberFixtures.json(
                            FakeIdentityVerifier.PROVIDER)
                    + ",\"statementVersion\":\"3\"}");
            MockHttpServletResponse minor = child.postJson(ME + "/guardian/consent", "{\"provider\":"
                    + MemberFixtures.json(FakeIdentityVerifier.PROVIDER) + ",\"response\":{\"token\":"
                    + MemberFixtures.json(result(requestId(child, started), false)) + "}}");
            String requestId = requestId(child, child.postJson(ME + "/guardian/start", "{\"item\":\""
                    + MemberTestApplication.CONSENT + "\",\"provider\":" + MemberFixtures.json(
                            FakeIdentityVerifier.PROVIDER)
                    + ",\"statementVersion\":\"3\"}"));
            MockHttpServletResponse agreed = child.postJson(ME + "/guardian/consent", "{\"provider\":"
                    + MemberFixtures.json(FakeIdentityVerifier.PROVIDER) + ",\"response\":{\"token\":"
                    + MemberFixtures.json(result(requestId, true)) + "}}");

            // Then
            JsonNode me = child.json(child.get(ME));
            assertThat(List.of(String.valueOf(alone.getStatus()), code(child, alone), String.valueOf(minor
                    .getStatus()), String.valueOf(agreed.getStatus()), String.valueOf(
                            me.get("child")
                                    .has("consentedAt")),
                    String.valueOf(me.get("child")
                            .get("turned14At")
                            .isNull())))
                    .containsExactly("403", "guardian-consent-required", "400", "200", "true", "true");
            assertThat(count("""
                    SELECT count(*) FROM kasl.member_consent
                     WHERE withdrawn_at IS NULL AND guardian_provider IS NOT NULL
                    """)).as("보호자와 함께한 새 동의 행에 보호자 확인 결과가 있습니다")
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("\"만 14세가 되었습니다\"로 바꾸면 시각을 남기고 그 뒤의 동의는 본인이 한다. 다시 바꾸거나 아동 가입이 아닌 회원은 409")
        void turned14_thenAgreesAlone() {
            // Given
            AdminBrowser child = childMember(MemberFixtures.email("teen"));
            AdminBrowser adult = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("adult"), "어른");
            child.delete(ME + "/consents/" + MemberTestApplication.CONSENT);

            // When
            MockHttpServletResponse turned = child.postJson(ME + "/turned-14", "{}");
            MockHttpServletResponse again = child.postJson(ME + "/turned-14", "{}");
            MockHttpServletResponse alone = child.putJson(ME + "/consents/" + MemberTestApplication.CONSENT, "{}");
            MockHttpServletResponse adultTurned = adult.postJson(ME + "/turned-14", "{}");
            MockHttpServletResponse adultGuardian = adult.postJson(ME + "/guardian/start", "{\"item\":\""
                    + MemberTestApplication.CONSENT + "\",\"provider\":" + MemberFixtures.json(
                            FakeIdentityVerifier.PROVIDER)
                    + ",\"statementVersion\":\"3\"}");

            // Then
            assertThat(List.of(String.valueOf(turned.getStatus()), String.valueOf(child.json(turned)
                    .get("child")
                    .get("turned14At")
                    .isNull()), String.valueOf(again.getStatus()), String.valueOf(alone.getStatus()),
                    String.valueOf(adultTurned.getStatus()), String.valueOf(adultGuardian.getStatus())))
                    .containsExactly("200", "false", "409", "200", "409", "409");
            assertThat(MemberFixtures.auditActions()).contains("member.turned-14");
        }
    }

    @Nested
    @DisplayName("markUnder14 테스트")
    class MarkUnder14Test {

        private MockHttpServletResponse mark(AdminBrowser admin, long id) {
            long version = admin.json(admin.get("/api/admin/members/" + id))
                    .get("version")
                    .asLong();
            return admin.postJson("/api/admin/members/" + id + "/under-14", "{\"version\":" + version
                    + ",\"reason\":\"보호자 연락으로 확인\"}");
        }

        private MockHttpServletResponse revert(AdminBrowser admin, long id) {
            long version = admin.json(admin.get("/api/admin/members/" + id))
                    .get("version")
                    .asLong();
            return admin.postJson("/api/admin/members/" + id + "/under-14/revert", "{\"version\":" + version
                    + ",\"reason\":\"만 14세 이상으로 확인\"}");
        }

        @Test
        @DisplayName("표시하면 계정이 바로 멈추고(세션 끊김) 5일 기한과 방법을 회원에게 알린다")
        void mark_activeMember_suspendsAndMailsDeadline() {
            // Given
            String email = MemberFixtures.email("liar");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "속인회원");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            Instant deadline = clock.instant()
                    .plus(Duration.ofDays(5));

            // When
            MockHttpServletResponse response = mark(admin, id);

            // Then
            JsonNode detail = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), detail.get("status")
                    .asString(),
                    detail.get("guardian")
                            .get("stage")
                            .asString(),
                    detail.get("guardian")
                            .get("expiresAt")
                            .asString(),
                    String.valueOf(member.get(ME)
                            .getStatus())))
                    .containsExactly("200", "GUARDIAN_REQUIRED", "REQUIRED", deadline.toString(), "401");
            outbox.deliverPending();
            assertThat(mails.lastTo(email)
                    .text()).contains("보호자와 함께", "휴대폰 본인인증");
            assertThat(MemberFixtures.auditActions()).contains("member.under-14.mark");
        }

        @Test
        @DisplayName("표시된 계정으로 로그인하면 세션 없이 동의 화면 정보만 받고, 그 자리 보호자 동의를 마치면 정상으로 돌아와 아동 가입 표시가 붙는다")
        void login_markedMember_restoresWithGuardianConsent() {
            // Given
            String email = MemberFixtures.email("restore");
            MemberFixtures.activeMember(admins, mails, email, "되살릴회원");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            mark(admin, id);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse login = browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD));
            int meWhileRequired = browser.get(ME)
                    .getStatus();
            MockHttpServletResponse restored = verify(browser, "RESTORE", requestId(browser, start(browser,
                    "RESTORE")), true);
            MockHttpServletResponse relogin = browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD));

            // Then
            JsonNode body = browser.json(login);
            assertThat(List.of(String.valueOf(login.getStatus()), body.get("memberStatus")
                    .asString(),
                    body.get("guardianConsentAvailable")
                            .asString(),
                    String.valueOf(body.has("guardianDeadline")), String.valueOf(meWhileRequired), String.valueOf(
                            restored.getStatus()),
                    browser.json(restored)
                            .get("status")
                            .asString(),
                    String.valueOf(relogin.getStatus()), guardianRow(email), String.valueOf(browser.json(
                            relogin)
                            .get("child")
                            .isObject())))
                    .containsExactly("403", "GUARDIAN_REQUIRED", "true", "true", "401", "200", "ACTIVE", "200",
                            "restore,3,true," + FakeIdentityVerifier.PROVIDER, "true");
        }

        @Test
        @DisplayName("기한(5일)이 지나기 전에는 두고, 지나면 예약 작업이 계정째 파기하고 감사 로그에 남긴다")
        void purge_afterDeadline_destroysAccount() {
            // Given
            String email = MemberFixtures.email("expire");
            MemberFixtures.activeMember(admins, mails, email, "기한회원");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            mark(admin, MemberFixtures.memberId(email));

            // When
            clock.advance(Duration.ofDays(5)
                    .minusMinutes(1));
            int before = jobs.purgeGuardianRequired();
            clock.advance(Duration.ofMinutes(2));
            int after = jobs.purgeGuardianRequired();

            // Then
            assertThat(List.of(String.valueOf(before), String.valueOf(after), memberStatus(email))).containsExactly(
                    "0", "1", "NONE");
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'member.purge' "
                            + "AND detail ->> 'reason' = 'guardian-unconfirmed'")
                    .query(Integer.class)
                    .single()).isEqualTo(1);
        }

        @Test
        @DisplayName("관리자는 기한 안에 표시를 되돌릴 수 있고(회원은 다시 로그인), 기한이 지나면 되돌릴 수 없다")
        void revert_withinDeadlineOnly() {
            // Given
            String email = MemberFixtures.email("revert");
            String lateEmail = MemberFixtures.email("revertlate");
            MemberFixtures.activeMember(admins, mails, email, "되돌릴회원");
            MemberFixtures.activeMember(admins, mails, lateEmail, "늦은회원");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            mark(admin, MemberFixtures.memberId(email));
            mark(admin, MemberFixtures.memberId(lateEmail));

            // When
            MockHttpServletResponse reverted = revert(admin, MemberFixtures.memberId(email));
            int login = admins.newBrowser()
                    .postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                    .getStatus();
            clock.advance(Duration.ofDays(5)
                    .plusMinutes(1));
            AdminBrowser later = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            MockHttpServletResponse late = revert(later, MemberFixtures.memberId(lateEmail));

            // Then
            assertThat(List.of(String.valueOf(reverted.getStatus()), later.json(reverted)
                    .get("status")
                    .asString(), String.valueOf(login), String.valueOf(late.getStatus()))).containsExactly("200",
                            "ACTIVE", "200", "409");
            assertThat(MemberFixtures.auditActions()).contains("member.under-14.revert");
        }

        @Test
        @DisplayName("보기 권한만 있는 관리자와 회원 세션은 표시할 수 없고, 아동 가입 계정은 표시하지 않는다(409)")
        void mark_withoutPermissionOrChild_isRejected() {
            // Given
            String email = MemberFixtures.email("guarded");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "보통회원");
            long id = MemberFixtures.memberId(email);
            String childEmail = MemberFixtures.email("kid2");
            childMember(childEmail);
            AdminBrowser viewer = admins.loginWith("members:VIEW")
                    .reauthenticate();
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            int byViewer = mark(viewer, id).getStatus();
            int byMember = member.postJson("/api/admin/members/" + id + "/under-14",
                    "{\"version\":0,\"reason\":\"회원\"}")
                    .getStatus();
            int child = mark(admin, MemberFixtures.memberId(childEmail)).getStatus();

            // Then
            assertThat(List.of(String.valueOf(byViewer), String.valueOf(child), memberStatus(email)))
                    .containsExactly("403", "409", "ACTIVE");
            assertThat(byMember).isIn(401, 403);
        }
    }

    @Nested
    @DisplayName("hideAuthorContent 테스트")
    class HideAuthorContentTest {

        private MockHttpServletResponse mark(AdminBrowser admin, long id) {
            long version = admin.json(admin.get("/api/admin/members/" + id))
                    .get("version")
                    .asLong();
            return admin.postJson("/api/admin/members/" + id + "/under-14", "{\"version\":" + version
                    + ",\"reason\":\"보호자 연락으로 확인\"}");
        }

        private MockHttpServletResponse revert(AdminBrowser admin, long id) {
            long version = admin.json(admin.get("/api/admin/members/" + id))
                    .get("version")
                    .asLong();
            return admin.postJson("/api/admin/members/" + id + "/under-14/revert", "{\"version\":" + version
                    + ",\"reason\":\"만 14세 이상으로 확인\"}");
        }

        private static long note(long memberId) {
            return MemberFixtures.superuser()
                    .sql("INSERT INTO site.member_note (member_id, body) VALUES (:memberId, '회원 글') RETURNING id")
                    .param("memberId", memberId)
                    .query(Long.class)
                    .single();
        }

        /** 글의 작성자(없으면 none), 가림 표시, 다른 까닭의 가림, 내용. */
        private static String noteState(long noteId) {
            return MemberFixtures.superuser()
                    .sql("""
                            SELECT coalesce(member_id::text, 'none') || '/' || author_hidden::text || '/' || hidden::text
                                   || '/' || body
                              FROM site.member_note WHERE id = :id
                            """)
                    .param("id", noteId)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("표시하면 그 회원의 글만 가리고, 되돌리면 다시 보인다")
        void markAndRevert_hidesThenShowsOnlyThatMembersContent() {
            // Given
            String email = MemberFixtures.email("hide");
            String otherEmail = MemberFixtures.email("hideother");
            MemberFixtures.activeMember(admins, mails, email, "가릴회원");
            MemberFixtures.activeMember(admins, mails, otherEmail, "다른회원");
            long id = MemberFixtures.memberId(email);
            long otherId = MemberFixtures.memberId(otherEmail);
            long noteId = note(id);
            long otherNoteId = note(otherId);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            mark(admin, id);
            String marked = noteState(noteId);
            String other = noteState(otherNoteId);
            revert(admin, id);

            // Then
            assertThat(List.of(marked, other, noteState(noteId))).containsExactly(id + "/true/false/회원 글", otherId
                    + "/false/false/회원 글", id + "/false/false/회원 글");
        }

        @Test
        @DisplayName("보호자가 그 자리에서 동의해 정상으로 돌아오면 글이 다시 보인다")
        void restore_withGuardianConsent_showsContent() {
            // Given
            String email = MemberFixtures.email("hiderestore");
            MemberFixtures.activeMember(admins, mails, email, "되살릴글회원");
            long id = MemberFixtures.memberId(email);
            long noteId = note(id);
            mark(admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate(), id);
            AdminBrowser browser = admins.newBrowser();
            browser.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));
            String marked = noteState(noteId);

            // When
            int restored = verify(browser, "RESTORE", requestId(browser, start(browser, "RESTORE")), true)
                    .getStatus();

            // Then
            assertThat(List.of(marked, String.valueOf(restored), noteState(noteId))).containsExactly(id
                    + "/true/false/회원 글", "200", id + "/false/false/회원 글");
        }

        @Test
        @DisplayName("기한이 지나 파기하면 글도 함께 파기하고 감사 로그에는 기능과 건수만 남는다")
        void purge_afterDeadline_destroysContent() {
            // Given
            String email = MemberFixtures.email("hidepurge");
            MemberFixtures.activeMember(admins, mails, email, "파기글회원");
            long id = MemberFixtures.memberId(email);
            long noteId = note(id);
            mark(admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate(), id);
            clock.advance(Duration.ofDays(5)
                    .plusMinutes(1));

            // When
            int purged = jobs.purgeGuardianRequired();

            // Then
            assertThat(List.of(String.valueOf(purged), noteState(noteId), memberStatus(email))).containsExactly("1",
                    "none/false/true/삭제된 게시물입니다", "NONE");
            assertThat(MemberFixtures.superuser()
                    .sql("""
                            SELECT action || ':' || coalesce(detail ->> 'content', detail ->> 'handler') || ':'
                                   || coalesce(detail ->> 'count', '-')
                              FROM kasl_audit.audit_log
                             WHERE id >= (SELECT max(id) FROM kasl_audit.audit_log
                                           WHERE action = 'member.purge' AND target_id = :id)
                               AND action IN ('member.purge', 'member.content.purge')
                             ORDER BY id
                            """)
                    .param("id", String.valueOf(id))
                    .query(String.class)
                    .list()).containsExactly("member.purge:DELETE:-", "member.content.purge:member-note:1");
        }

        @Test
        @DisplayName("감사 로그 화면은 글을 정리한 기능을 키가 아니라 그 기능이 등록한 글 이름으로 보인다")
        void purge_auditLog_showsContentName() {
            // Given
            String email = MemberFixtures.email("hidename");
            MemberFixtures.activeMember(admins, mails, email, "이름글회원");
            long id = MemberFixtures.memberId(email);
            note(id);
            mark(admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate(), id);
            clock.advance(Duration.ofDays(5)
                    .plusMinutes(1));
            jobs.purgeGuardianRequired();
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode details = browser.json(browser.get("/api/admin/audit-logs?action=member.content.purge"))
                    .path("items")
                    .path(0)
                    .path("details");

            // Then
            assertThat(details.valueStream()
                    .map(detail -> detail.path("label")
                            .asString() + "="
                            + detail.path("text")
                                    .asString())
                    .toList()).contains("처리한 기능=회원 글");
        }

        @Test
        @DisplayName("기한 안에 되돌린 회원이 스스로 탈퇴하며 남기기를 고르면 글은 그대로 남는다")
        void withdraw_afterRevert_keepsContent() {
            // Given
            String email = MemberFixtures.email("hidekeep");
            MemberFixtures.activeMember(admins, mails, email, "남길글회원");
            long id = MemberFixtures.memberId(email);
            long noteId = note(id);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            mark(admin, id);
            revert(admin, id);
            AdminBrowser again = admins.newBrowser();
            again.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));

            // When
            int withdrawn = again.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                    .getStatus();

            // Then
            assertThat(List.of(String.valueOf(withdrawn), noteState(noteId), memberStatus(email))).containsExactly(
                    "204", "none/false/false/회원 글", "NONE");
        }
    }

    @Nested
    @DisplayName("memberPolicyFacts 테스트")
    class MemberPolicyFactsTest {

        @Test
        @DisplayName("본인인증 업체가 있으면 처리방침 사실에 확인 방법(휴대폰 본인인증)과 만 14세 미만 확인됨의 기한(5일)을 낸다")
        void facts_withVerifier_includeGuardian() {
            // When
            Map<String, String> facts = factProviders.stream()
                    .flatMap(provider -> provider.facts()
                            .stream())
                    .collect(Collectors.toMap(PolicyFact::key, PolicyFact::value));

            // Then
            assertThat(List.of(facts.get("member.under-14"), facts.get("member.under-14.guardian"))).containsExactly(
                    "guardian-consent", "phone-identity;PT120H");
        }
    }
}
