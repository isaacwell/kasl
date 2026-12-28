package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.RowLockRace;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAuthenticator;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원의 선택 패스키: 등록(지금 비밀번호 필요), 패스키 로그인, 삭제, 재전송과 복제 의심의 거부. 테스트용 인증기로 실제 서명을 만든다(인증을 우회하지 않는다).
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberPasskeyTest {

    private static final String PASSKEYS = "/api/member/me/passkeys";

    private static final String LOGIN_OPTIONS = "/api/member/auth/passkey/options";

    private static final String LOGIN_VERIFY = "/api/member/auth/passkey/verify";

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

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    private static MockHttpServletResponse registerPasskey(AdminBrowser member, TestAuthenticator authenticator) {
        MockHttpServletResponse options = member.postJson(PASSKEYS + "/options", "{\"currentPassword\":"
                + MemberFixtures.json(MemberFixtures.PASSWORD) + "}");
        assertThat(options.getStatus()).as("등록 옵션의 상태 코드")
                .isEqualTo(200);
        return member.postJson(PASSKEYS, "{\"credential\":" + authenticator.create(member.publicKey(options))
                + ",\"name\":\"시험 인증기\"}");
    }

    private static MockHttpServletResponse loginWithPasskey(AdminBrowser browser, TestAuthenticator authenticator) {
        MockHttpServletResponse options = browser.post(LOGIN_OPTIONS);
        assertThat(options.getStatus()).as("로그인 옵션의 상태 코드")
                .isEqualTo(200);
        return browser.postJson(LOGIN_VERIFY, "{\"credential\":" + authenticator.get(browser.publicKey(options))
                + "}");
    }

    private static long credentialCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member_credential")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("지금 비밀번호를 넣고 받은 옵션으로 패스키를 등록하면 201이고 목록에 나온다")
        void register_withCurrentPassword_addsPasskey() {
            // Given
            AdminBrowser member = createMember("register");

            // When
            MockHttpServletResponse response = registerPasskey(member, new TestAuthenticator());

            // Then
            JsonNode list = member.json(response);
            assertThat(List.of(Integer.toString(response.getStatus()), Integer.toString(list.size()), list.get(0)
                    .get("name")
                    .asString())).containsExactly("201", "1", "시험 인증기");
        }

        @Test
        @DisplayName("지금 비밀번호가 틀리면 등록 옵션을 받지 못한다(400, 필드 currentPassword)")
        void registrationOptions_wrongPassword_isBadRequest() {
            // Given
            AdminBrowser member = createMember("wrong");

            // When
            MockHttpServletResponse response = member.postJson(PASSKEYS + "/options", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString())).containsExactly("400", "currentPassword");
        }

        @Test
        @DisplayName("옵션을 받지 않고 보낸 등록 응답은 거부한다(400, 필드 credential)")
        void register_withoutOptions_isRejected() {
            // Given
            AdminBrowser member = createMember("first");
            MockHttpServletResponse options = member.postJson(PASSKEYS + "/options", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + "}");
            String credential = new TestAuthenticator().create(member.publicKey(options));
            member.postJson(PASSKEYS, "{\"credential\":" + credential + "}");

            // When
            MockHttpServletResponse replayed = member.postJson(PASSKEYS, "{\"credential\":" + credential + "}");

            // Then
            assertThat(List.of(Integer.toString(replayed.getStatus()), Long.toString(credentialCount())))
                    .containsExactly("400", "1");
        }

        @Test
        @DisplayName("로그인하지 않으면 패스키를 등록할 수 없다(401)")
        void registrationOptions_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson(PASSKEYS + "/options", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("login 테스트")
    class LoginTest {

        @Test
        @DisplayName("등록한 패스키로 비밀번호 없이 로그인하면 내 정보와 회원 세션이 온다")
        void login_withRegisteredPasskey_startsMemberSession() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("login"), authenticator);
            AdminBrowser other = admins.newBrowser();

            // When
            MockHttpServletResponse response = loginWithPasskey(other, authenticator);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Integer.toString(other.get("/api/member/me")
                    .getStatus()))).containsExactly("200", "200");
        }

        @Test
        @DisplayName("서명을 확인한 뒤 세션을 열기 전에 그 패스키가 지워지면 로그인되지 않는다")
        void login_passkeyRemovedMeanwhile_doesNotStartSession() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("race"), authenticator);
            long id = MemberFixtures.memberId(MemberFixtures.email("race"));
            AdminBrowser browser = admins.newBrowser();
            String removed = "WITH gone AS (DELETE FROM kasl.member_credential WHERE member_id = " + id
                    + ") UPDATE kasl.member SET version = version + 1 WHERE id = " + id;

            // When
            MockHttpServletResponse response = RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                    .database()
                    .superuserDataSource(), removed, () -> loginWithPasskey(browser, authenticator));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Integer.toString(browser.get("/api/member/me")
                    .getStatus()))).containsExactly("401", "401");
        }

        @Test
        @DisplayName("패스키 로그인은 감사 로그에 수단(passkey)과 함께 남는다")
        void login_withRegisteredPasskey_recordsMethod() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("audit"), authenticator);

            // When
            loginWithPasskey(admins.newBrowser(), authenticator);

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'member.login' "
                            + "AND detail ->> 'method' = 'passkey'")
                    .query(Long.class)
                    .single()).isEqualTo(1L);
        }

        @Test
        @DisplayName("등록하지 않은 패스키로는 로그인할 수 없고(401 login-failed) 화면이 안내하도록 unknownCredential 표시가 붙는다")
        void login_withUnknownPasskey_isLoginFailed() {
            // Given
            createMember("unknown");
            TestAuthenticator authenticator = new TestAuthenticator();
            authenticator.createLocalOnly(TestAuthenticator.DEFAULT_RP_ID);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = loginWithPasskey(browser, authenticator);
            JsonNode body = browser.json(response);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), body.get("code")
                    .asString(),
                    String.valueOf(body.path("unknownCredential")
                            .asBoolean())))
                    .containsExactly("401", "login-failed", "true");
        }

        @Test
        @DisplayName("등록된 패스키의 실패(다른 origin의 서명)에는 unknownCredential 표시가 없다")
        void login_knownPasskeyFailure_hasNoUnknownMark() throws Exception {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("known"), authenticator);
            authenticator.origin("https://phishing.example.net");

            // When
            MockHttpServletResponse response = loginWithPasskey(admins.newBrowser(), authenticator);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), String.valueOf(response.getContentAsString()
                    .contains("unknownCredential")))).containsExactly("401", "false");
        }

        @Test
        @DisplayName("한 번 쓴 서명 응답을 다시 보내면 로그인할 수 없다(challenge는 한 번만 쓴다)")
        void login_replayedAssertion_isLoginFailed() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("replay"), authenticator);
            AdminBrowser browser = admins.newBrowser();
            String assertion = authenticator.get(browser.publicKey(browser.post(LOGIN_OPTIONS)));
            browser.postJson(LOGIN_VERIFY, "{\"credential\":" + assertion + "}");

            // When
            MockHttpServletResponse replayed = admins.newBrowser()
                    .postJson(LOGIN_VERIFY, "{\"credential\":" + assertion + "}");

            // Then
            assertThat(replayed.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("다른 origin에서 만든 서명은 거부한다")
        void login_assertionFromOtherOrigin_isLoginFailed() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("origin"), authenticator);
            authenticator.origin("https://phishing.example.net");

            // When
            MockHttpServletResponse response = loginWithPasskey(admins.newBrowser(), authenticator);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("서명 횟수가 되감긴 패스키(복제 의심)는 로그인을 거부하고 그 패스키를 지운다")
        void login_signCountRegressed_rejectsAndRemovesPasskey() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("clone"), authenticator);
            loginWithPasskey(admins.newBrowser(), authenticator);
            loginWithPasskey(admins.newBrowser(), authenticator);
            authenticator.latest()
                    .signCount(0);

            // When
            MockHttpServletResponse response = loginWithPasskey(admins.newBrowser(), authenticator);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Long.toString(credentialCount())))
                    .containsExactly("401", "0");
        }

        @Test
        @DisplayName("복제가 의심되어 패스키를 지우면 까닭과 할 일을 본인에게 메일로 알린다")
        void login_signCountRegressed_notifiesMember() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("clone-mail"), authenticator);
            loginWithPasskey(admins.newBrowser(), authenticator);
            loginWithPasskey(admins.newBrowser(), authenticator);
            authenticator.latest()
                    .signCount(0);

            // When
            loginWithPasskey(admins.newBrowser(), authenticator);
            outbox.deliverPending();

            // Then
            MailMessage mail = mails.lastTo(MemberFixtures.email("clone-mail"));
            assertThat(mail.subject()).contains("복제가 의심되는 패스키를 삭제했습니다");
            assertThat(mail.text()).contains("복제되었을 수 있어", "다른 방법으로 로그인", "비밀번호를 바로 변경")
                    .doesNotContain("본인이 한 일이 아니면");
        }

        @Test
        @DisplayName("옵션을 받은 지 5분이 넘으면 그 challenge로는 로그인할 수 없다")
        void login_afterChallengeTimeout_isLoginFailed() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("timeout"), authenticator);
            AdminBrowser browser = admins.newBrowser();
            String assertion = authenticator.get(browser.publicKey(browser.post(LOGIN_OPTIONS)));
            clock.advance(Duration.ofMinutes(6));

            // When
            MockHttpServletResponse response = browser.postJson(LOGIN_VERIFY, "{\"credential\":" + assertion + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("남이 비밀번호를 여러 번 틀려 비밀번호 로그인이 잠겨도 패스키로는 로그인된다")
        void login_whilePasswordLocked_succeedsWithPasskey() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(createMember("locked"), authenticator);
            for (int count = 0; count < 5; count++) {
                admins.newBrowser()
                        .postJson("/api/member/auth/login", MemberFixtures.loginBody(MemberFixtures.email("locked"),
                                MemberFixtures.OTHER_PASSWORD));
            }

            // When
            int password = admins.newBrowser()
                    .postJson("/api/member/auth/login", MemberFixtures.loginBody(MemberFixtures.email("locked"),
                            MemberFixtures.PASSWORD))
                    .getStatus();
            int other = loginWithPasskey(admins.newBrowser(), authenticator)
                    .getStatus();

            // Then
            assertThat(List.of(password, other)).containsExactly(401, 200);
        }
    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        @Test
        @DisplayName("지운 패스키로는 로그인할 수 없다")
        void delete_ownPasskey_disablesPasskeyLogin() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            AdminBrowser member = createMember("delete");
            long id = member.json(registerPasskey(member, authenticator))
                    .get(0)
                    .get("id")
                    .asLong();
            member.delete(PASSKEYS + "/" + id);

            // When
            MockHttpServletResponse response = loginWithPasskey(admins.newBrowser(), authenticator);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("다른 회원의 패스키는 지울 수 없다(404)")
        void delete_passkeyOfOtherMember_isNotFound() {
            // Given
            AdminBrowser owner = createMember("owner");
            long id = owner.json(registerPasskey(owner, new TestAuthenticator()))
                    .get(0)
                    .get("id")
                    .asLong();
            AdminBrowser other = createMember("other");

            // When
            MockHttpServletResponse response = other.delete(PASSKEYS + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
