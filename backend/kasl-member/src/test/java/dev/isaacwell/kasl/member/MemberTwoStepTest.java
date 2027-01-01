package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.FakeSocialProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RowLockRace;
import dev.isaacwell.kasl.test.TestAuthenticator;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원의 2단계 로그인: 스스로 켜고 끄는 일, 비밀번호나 소셜 계정 뒤의 두 번째 확인(패스키나 이메일 인증 코드), 두 번째 확인 전에는 아무것도 열리지 않는지, 관리자가 끄는 일. 모든 로그인은 실제
 * API와 메일의 코드, 테스트용 인증기의 서명을 거친다(인증을 우회하지 않는다).
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
@DisplayName("회원의 2단계 로그인 테스트")
class MemberTwoStepTest {

    private static final String LOGIN = "/api/member/auth/login";

    private static final String TWO_STEP = "/api/member/auth/two-step";

    private static final String CODE = TWO_STEP + "/email-code";

    private static final String VERIFY = CODE + "/verify";

    private static final String PASSKEY = TWO_STEP + "/passkey";

    private static final String ME = "/api/member/me";

    private static final String SETTING = ME + "/two-step";

    private static final String SUSPENDED_CONTENT = "/api/member/auth/suspended/content";

    private static final String SESSION_COOKIE = "KASL-MEMBER";

    private static final String KEEP_COOKIE = "KASL-MEMBER-KEEP";

    private static final String REQUIRED = "403 two-step-required";

    private static final String EXPIRED = "401 two-step-expired";

    private static final String LOCKED = "401 two-step-locked";

    private static final String LOGIN_FAILED = "401 login-failed";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    /** 2단계 로그인을 켠 회원의 로그인된 브라우저. 메일의 시간당 한도에 걸리지 않게 두 시간 뒤로 옮겨 둔다. */
    private AdminBrowser createTwoStepMember(String name) {
        AdminBrowser member = createMember(name);
        assertThat(turn(member, name, true)).as("2단계 로그인 활성화의 결과")
                .isEqualTo("200 ");
        afterMailLimit();
        return member;
    }

    /** 메일의 시간당 한도를 지나 보낸다. 앞에서 연 세션은 비활동으로 끝난다. */
    private void afterMailLimit() {
        outbox.deliverPending();
        clock.advance(Duration.ofHours(2));
        mails.clear();
    }

    private String turn(AdminBrowser member, String name, boolean enabled) {
        requestCheck(member, MemberFixtures.PASSWORD, enabled ? "TWO_STEP_ENABLE" : "TWO_STEP_DISABLE");
        return result(member, confirmSetting(member, lastCode(name), enabled));
    }

    private static MockHttpServletResponse requestSetting(AdminBrowser member, String password) {
        return requestCheck(member, password, "TWO_STEP_ENABLE");
    }

    /** 로그인 수단을 바꾸기 전에 확인할 코드를 받는다. */
    private static MockHttpServletResponse requestCheck(AdminBrowser member, String password, String action) {
        return member.postJson(SETTING + "/code", "{\"currentPassword\":" + MemberFixtures.json(password)
                + ",\"action\":\"" + action + "\"}");
    }

    /** 등록한 패스키로 확인하는 응답({@code credential}의 값). */
    private static String signCheck(AdminBrowser member, TestAuthenticator authenticator, String action) {
        return authenticator.get(member.publicKey(member.postJson(SETTING + "/passkey/options",
                "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"action\":\"" + action
                        + "\"}")));
    }

    private static MockHttpServletResponse passkeyOptions(AdminBrowser member, String proof) {
        return member.postJson(ME + "/passkeys/options", "{" + (proof.isEmpty() ? passwordOnly() : proof) + "}");
    }

    private static MockHttpServletResponse changeEmail(AdminBrowser member, String newName, String proof) {
        return member.postJson(ME + "/email",
                "{\"newEmail\":" + MemberFixtures.json(MemberFixtures.email(newName)) + ","
                        + (proof.isEmpty() ? passwordOnly() : proof) + "}");
    }

    private static MockHttpServletResponse withdraw(AdminBrowser member, String proof) {
        return member.postJson(ME + "/withdrawal", "{\"contentChoice\":\"KEEP\"," + proof + "}");
    }

    private static String passwordOnly() {
        return "\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD);
    }

    private static String codeProof(String code) {
        return "\"code\":" + MemberFixtures.json(code);
    }

    private static String passkeyProof(AdminBrowser member, TestAuthenticator authenticator, String action) {
        return "\"credential\":" + signCheck(member, authenticator, action);
    }

    private static MockHttpServletResponse confirmSetting(AdminBrowser member, String code, boolean enabled) {
        return member.postJson(SETTING + "/confirm", "{\"code\":" + MemberFixtures.json(code) + ",\"enabled\":"
                + enabled + "}");
    }

    private static MockHttpServletResponse login(AdminBrowser browser, String name, String password) {
        return browser.postJson(LOGIN, MemberFixtures.loginBody(MemberFixtures.email(name), password));
    }

    /** 비밀번호를 확인하고 두 번째 확인을 기다리는 브라우저. */
    private AdminBrowser createWaiting(String name) {
        AdminBrowser browser = admins.newBrowser();
        assertThat(result(browser, login(browser, name, MemberFixtures.PASSWORD))).as("비밀번호 로그인의 결과")
                .isEqualTo(REQUIRED);
        return browser;
    }

    private static String keepLoginBody(String name) {
        return "{\"email\":" + MemberFixtures.json(MemberFixtures.email(name)) + ",\"password\":" + MemberFixtures.json(
                MemberFixtures.PASSWORD) + ",\"keepLogin\":true}";
    }

    /** 로그인 유지를 골라 비밀번호를 확인하고 두 번째 확인을 기다리는 브라우저. */
    private AdminBrowser createWaitingWithKeepLogin(String name) {
        AdminBrowser browser = admins.newBrowser();
        assertThat(result(browser, browser.postJson(LOGIN, keepLoginBody(name)))).as("비밀번호 로그인의 결과")
                .isEqualTo(REQUIRED);
        return browser;
    }

    /** 코드를 받아 돌려준다. */
    private String receiveCode(AdminBrowser browser, String name) {
        assertThat(result(browser, browser.post(CODE))).as("로그인 코드 요청의 결과")
                .isEqualTo("200 ");
        return lastCode(name);
    }

    private String lastCode(String name) {
        return mails.codeOf(mails.lastTo(MemberFixtures.email(name)));
    }

    private static MockHttpServletResponse verify(AdminBrowser browser, String code) {
        return browser.postJson(VERIFY, codeBody(code));
    }

    private static String codeBody(String code) {
        return "{\"code\":" + MemberFixtures.json(code) + "}";
    }

    /** 맞는 코드가 아닌 6자리. */
    private static String wrong(String code) {
        return code.startsWith("1") ? "2" + code.substring(1) : "1" + code.substring(1);
    }

    private static String result(AdminBrowser browser, MockHttpServletResponse response) {
        String body = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
        return response.getStatus() + (body.isEmpty()
                ? ""
                : " " + browser.json(response)
                        .path("code")
                        .asString());
    }

    private static String me(AdminBrowser browser) {
        return Integer.toString(browser.get(ME)
                .getStatus());
    }

    private static void registerPasskey(AdminBrowser member, TestAuthenticator authenticator) {
        assertThat(storePasskey(member, authenticator, passkeyOptions(member, "")).getStatus()).as("패스키 등록의 상태 코드")
                .isEqualTo(201);
    }

    private static MockHttpServletResponse storePasskey(AdminBrowser member, TestAuthenticator authenticator,
            MockHttpServletResponse options) {
        return member.postJson(ME + "/passkeys", "{\"credential\":" + authenticator.create(member.publicKey(
                options)) + ",\"name\":\"시험 인증기\"}");
    }

    private static MockHttpServletResponse loginWithPasskey(AdminBrowser browser, TestAuthenticator authenticator) {
        return browser.postJson("/api/member/auth/passkey/verify", "{\"credential\":" + authenticator.get(browser
                .publicKey(browser.post("/api/member/auth/passkey/options"))) + "}");
    }

    private static MockHttpServletResponse verifyPasskey(AdminBrowser browser, TestAuthenticator authenticator) {
        return browser.postJson(PASSKEY + "/verify", "{\"credential\":" + authenticator.get(browser.publicKey(browser
                .post(PASSKEY + "/options"))) + "}");
    }

    private static void linkSocial(long memberId, String socialId) {
        LogLeakMarkers.register(socialId);
        MemberFixtures.superuser()
                .sql("""
                        INSERT INTO kasl.member_social (member_id, provider, provider_user_id, linked_at)
                        VALUES (:id, :provider, :socialId, now())
                        """)
                .param("id", memberId)
                .param("provider", FakeSocialProvider.KEY)
                .param("socialId", socialId)
                .update();
    }

    private static MockHttpServletResponse loginWithSocial(AdminBrowser browser, String socialId) {
        String social = "/api/member/auth/social/" + FakeSocialProvider.KEY;
        String url = browser.json(browser.post(social + "/start"))
                .get("authorizationUrl")
                .asString();
        String state = url.substring(url.indexOf("state=") + "state=".length(), url.indexOf("&redirect_uri="));
        LogLeakMarkers.register(state);
        return browser.postJson(social + "/callback", "{\"code\":\"code-" + socialId + "\",\"state\":\"" + state
                + "\"}");
    }

    private static long number(String sql, long memberId) {
        return MemberFixtures.superuser()
                .sql(sql)
                .param("id", memberId)
                .query(Long.class)
                .single();
    }

    private static boolean enabled(long memberId) {
        return number("SELECT (two_step_enabled_at IS NOT NULL)::int FROM kasl.member WHERE id = :id", memberId) == 1;
    }

    private static long loginCodes(long memberId) {
        return number("SELECT count(*) FROM kasl.member_email_code WHERE member_id = :id AND purpose = 'LOGIN'",
                memberId);
    }

    private static List<String> auditDetails(String action, String key) {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(detail ->> :key, '없음') FROM kasl_audit.audit_log WHERE action = :action ORDER BY id")
                .param("key", key)
                .param("action", action)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private List<String> subjectsTo(String name) {
        outbox.deliverPending();
        return mails.to(MemberFixtures.email(name))
                .stream()
                .map(MailMessage::subject)
                .toList();
    }

    /** 이 브라우저의 쿠키를 그대로 가진 브라우저들(같은 브라우저의 동시 요청). */
    private List<AdminBrowser> copies(AdminBrowser browser, int count) {
        List<AdminBrowser> copies = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            AdminBrowser copy = admins.newBrowser();
            for (String name : List.of("KASL-SESSION", "__Host-KASL-SESSION", "XSRF-TOKEN", "__Host-XSRF-TOKEN")) {
                String value = browser.cookie(name);
                if (value != null) {
                    copy.setCookie(name, value);
                }
            }
            copies.add(copy);
        }
        return copies;
    }

    /** 여러 요청을 한꺼번에 보내고 결과를 모은다. */
    private static List<String> together(int count, IntFunction<String> request) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(count);
        List<Future<String>> running = new ArrayList<>();
        try {
            for (int index = 0; index < count; index++) {
                int number = index;
                running.add(pool.submit(() -> {
                    start.await();
                    return request.apply(number);
                }));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> future : running) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static <T> T whileBlocked(String changeSql, Callable<T> job) {
        return RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                .database()
                .superuserDataSource(), changeSql, job);
    }

    @Nested
    @DisplayName("켜고 끄기 테스트")
    class SettingTest {

        @Test
        @DisplayName("현재 비밀번호가 틀리면 400이고 메일이 나가지 않으며, 다섯 번째에는 이 세션을 끝낸다")
        void requestCode_wrongPassword_isLimitedPerSession() {
            // Given
            AdminBrowser member = createMember("setting-wrong");
            mails.clear();

            // When
            List<String> results = new ArrayList<>();
            for (int count = 0; count < 5; count++) {
                results.add(result(member, requestSetting(member, MemberFixtures.OTHER_PASSWORD)));
            }

            // Then
            assertThat(results.subList(0, 4)).allMatch(result -> result.startsWith("400 "));
            assertThat(results.get(4)).isEqualTo("401 self-check-limit");
            assertThat(mails.all()).isEmpty();
        }

        @Test
        @DisplayName("코드를 넣기 전에는 꺼져 있고, 틀린 코드로는 켜지지 않으며, 맞는 코드를 넣어야 켜진다")
        void confirm_code_isRequiredToEnable() {
            // Given
            AdminBrowser member = createMember("setting-code");
            long id = MemberFixtures.memberId(MemberFixtures.email("setting-code"));
            requestSetting(member, MemberFixtures.PASSWORD);
            String code = lastCode("setting-code");
            boolean before = enabled(id);

            // When
            MockHttpServletResponse failed = confirmSetting(member, wrong(code), true);
            boolean afterWrong = enabled(id);
            MockHttpServletResponse confirmed = confirmSetting(member, code, true);

            // Then
            assertThat(List.of(before, afterWrong, enabled(id))).containsExactly(false, false, true);
            assertThat(result(member, failed) + " " + member.json(failed)
                    .get("attemptsLeft")).isEqualTo("400 code-invalid 4");
            assertThat(member.json(confirmed)
                    .at("/twoStep/enabled")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("켜면 다른 기기의 세션과 이 기기를 포함한 모든 로그인 유지가 끊기고 이 세션은 남는다")
        void confirm_enable_endsOtherSessionsAndKeepLogins() {
            // Given
            createMember("setting-others");
            String email = MemberFixtures.email("setting-others");
            String keepBody = "{\"email\":" + MemberFixtures.json(email) + ",\"password\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"keepLogin\":true}";
            AdminBrowser here = admins.newBrowser();
            here.postJson(LOGIN, keepBody);
            AdminBrowser other = admins.newBrowser();
            other.postJson(LOGIN, keepBody);

            // When
            turn(here, "setting-others", true);

            // Then
            assertThat(List.of(me(here), me(other), String.valueOf(here.cookie(KEEP_COOKIE)))).containsExactly("200",
                    "401", "null");
            assertThat(number("SELECT count(*) FROM kasl.member_keep_login WHERE member_id = :id", MemberFixtures
                    .memberId(email))).isZero();
        }

        @Test
        @DisplayName("켜고 끄면 알림 메일과 감사 기록이 남고, 기록에 이메일과 코드가 없다")
        void confirm_change_isNotifiedAndAudited() {
            // Given
            AdminBrowser member = createMember("setting-notice");
            mails.clear();

            // When
            turn(member, "setting-notice", true);
            String code = lastCode("setting-notice");
            turn(member, "setting-notice", false);

            // Then
            assertThat(subjectsTo("setting-notice")).anyMatch(subject -> subject.contains("2단계 로그인을 활성화했습니다"))
                    .anyMatch(subject -> subject.contains("2단계 로그인을 비활성화했습니다"));
            assertThat(auditDetails("member.two-step.enable", "endedSessions")).containsExactly("0");
            assertThat(auditDetails("member.two-step.disable", "by")).containsExactly("member");
            String details = String.join("\n", MemberFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action LIKE 'member.two-step.%'")
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list());
            assertThat(details).doesNotContain(MemberFixtures.email("setting-notice"), code);
        }

        @Test
        @DisplayName("켤 때 등록된 패스키가 있으면 알림 메일이 개수와 등록일을 적고 모르는 패스키를 삭제하라고 알린다")
        void confirm_enableWithPasskeys_mailNamesThem() {
            // Given
            AdminBrowser member = createMember("setting-passkey");
            registerPasskey(member, new TestAuthenticator());
            AdminBrowser plain = createMember("setting-plain");
            mails.clear();

            // When
            turn(member, "setting-passkey", true);
            turn(plain, "setting-plain", true);

            // Then
            assertThat(enabledMail("setting-passkey")).contains("패스키 1개가 등록되어 있습니다(등록일: 2026. 1. 1.)",
                    "회원님이 등록하지 않은 패스키가 있으면");
            assertThat(enabledMail("setting-plain")).doesNotContain("등록되어 있습니다(등록일");
        }

        private String enabledMail(String name) {
            outbox.deliverPending();
            return mails.to(MemberFixtures.email(name))
                    .stream()
                    .filter(mail -> mail.subject()
                            .contains("2단계 로그인을 활성화했습니다"))
                    .map(MailMessage::text)
                    .collect(Collectors.joining());
        }

        @Test
        @DisplayName("끄면 비밀번호만으로 로그인된다")
        void confirm_disable_letsPasswordAloneLogIn() {
            // Given
            AdminBrowser member = createMember("setting-off");
            turn(member, "setting-off", true);

            // When
            turn(member, "setting-off", false);

            // Then
            AdminBrowser browser = admins.newBrowser();
            assertThat(result(browser, login(browser, "setting-off", MemberFixtures.PASSWORD))).isEqualTo("200 ");
        }

        @Test
        @DisplayName("다른 브라우저의 세션에서는 같은 설정 코드가 맞지 않는다")
        void confirm_otherBrowser_isExpired() {
            // Given
            AdminBrowser member = createMember("setting-browser");
            requestSetting(member, MemberFixtures.PASSWORD);
            String code = lastCode("setting-browser");
            AdminBrowser other = admins.newBrowser();
            login(other, "setting-browser", MemberFixtures.PASSWORD);

            // When
            MockHttpServletResponse response = confirmSetting(other, code, true);

            // Then
            assertThat(result(other, response)).isEqualTo("400 code-expired");
            assertThat(enabled(MemberFixtures.memberId(MemberFixtures.email("setting-browser")))).isFalse();
        }

        @Test
        @DisplayName("켜려고 받은 코드로는 끄지 못하고 끄려고 받은 코드로는 켜지 못하며, 이메일이 무엇을 하는 코드인지 알린다")
        void confirm_otherDirection_isExpired() {
            // Given
            AdminBrowser off = createMember("direction-off");
            requestCheck(off, MemberFixtures.PASSWORD, "TWO_STEP_DISABLE");
            String disableCode = lastCode("direction-off");
            AdminBrowser on = createMember("direction-on");
            turn(on, "direction-on", true);
            requestCheck(on, MemberFixtures.PASSWORD, "TWO_STEP_ENABLE");
            String enableCode = lastCode("direction-on");

            // When
            List<String> results = List.of(result(off, confirmSetting(off, disableCode, true)), result(on,
                    confirmSetting(on, enableCode, false)));

            // Then
            assertThat(results).containsExactly("400 code-expired", "400 code-expired");
            assertThat(List.of(enabled(MemberFixtures.memberId(MemberFixtures.email("direction-off"))), enabled(
                    MemberFixtures.memberId(MemberFixtures.email("direction-on"))))).containsExactly(false, true);
            assertThat(subjectsTo("direction-off")).anyMatch(subject -> subject.contains("2단계 로그인을 비활성화하는 인증 코드"));
            assertThat(subjectsTo("direction-on")).anyMatch(subject -> subject.contains("2단계 로그인을 활성화하는 인증 코드"));
        }

        @Test
        @DisplayName("이미 켠 회원이 켜기를 다시 확인하면 이 기기의 로그인 유지와 응답이 그대로다")
        void confirm_enableAgain_changesNothing() {
            // Given
            createTwoStepMember("setting-again");
            AdminBrowser browser = createWaitingWithKeepLogin("setting-again");
            verify(browser, receiveCode(browser, "setting-again"));
            String cookie = browser.cookie(KEEP_COOKIE);
            requestSetting(browser, MemberFixtures.PASSWORD);

            // When
            MockHttpServletResponse response = confirmSetting(browser, lastCode("setting-again"), true);

            // Then
            assertThat(cookie).isNotNull();
            assertThat(browser.cookie(KEEP_COOKIE)).isEqualTo(cookie);
            assertThat(browser.json(response)
                    .at("/session/keepLogin")
                    .asBoolean()).isTrue();
            assertThat(auditDetails("member.two-step.enable", "endedSessions")).hasSize(1);
        }

        @Test
        @DisplayName("켜는 일과 다른 기기가 로그인 유지로 세션을 이어 가는 일이 겹쳐도, 켠 세션 말고는 세션과 로그인 유지가 남지 않는다")
        void confirm_enableWhileResuming_leavesOnlyThisSession() throws Exception {
            for (int round = 0; round < 8; round++) {
                // Given
                String name = "resume-race-" + round;
                AdminBrowser here = createMember(name);
                long id = MemberFixtures.memberId(MemberFixtures.email(name));
                AdminBrowser other = admins.newBrowser();
                other.postJson(LOGIN, keepLoginBody(name));
                AdminBrowser resuming = admins.newBrowser();
                resuming.setCookie(KEEP_COOKIE, String.valueOf(other.cookie(KEEP_COOKIE)));
                requestSetting(here, MemberFixtures.PASSWORD);
                String code = lastCode(name);

                // When
                List<String> results = together(2, index -> index == 0
                        ? result(here, confirmSetting(here, code, true))
                        : me(resuming));

                // Then
                assertThat(results.get(0)).as("%d번째 켜기의 결과", round)
                        .isEqualTo("200 ");
                assertThat(List.of(me(here), me(resuming), me(other))).as("%d번째 뒤의 브라우저들", round)
                        .containsExactly("200", "401", "401");
                assertThat(number("SELECT count(*) FROM kasl.member_session WHERE member_id = :id", id)).as(
                        "%d번째 뒤의 세션 수", round)
                        .isEqualTo(1);
                assertThat(number("SELECT count(*) FROM kasl.member_keep_login WHERE member_id = :id", id)).as(
                        "%d번째 뒤의 로그인 유지 수", round)
                        .isZero();
            }
        }

        @Test
        @DisplayName("설정 코드는 로그인의 두 번째 확인에 쓸 수 없다")
        void settingCode_atLogin_isNotAccepted() {
            // Given
            AdminBrowser member = createMember("setting-purpose");
            turn(member, "setting-purpose", true);
            requestSetting(member, MemberFixtures.PASSWORD);
            String code = lastCode("setting-purpose");
            login(member, "setting-purpose", MemberFixtures.PASSWORD);

            // When
            MockHttpServletResponse response = verify(member, code);

            // Then
            assertThat(result(member, response)).isEqualTo("400 code-expired");
        }
    }

    @Nested
    @DisplayName("로그인 수단을 바꾸기 전의 확인 테스트")
    class SecondCheckTest {

        private static final String CHECK_REQUIRED = "403 second-check-required";

        private AdminBrowser createLoggedInWithPasskey(String name, TestAuthenticator authenticator) {
            AdminBrowser member = createMember(name);
            registerPasskey(member, authenticator);
            turn(member, name, true);
            mails.clear();
            return member;
        }

        private static String emailOf(long memberId) {
            return MemberFixtures.superuser()
                    .sql("SELECT email FROM kasl.member WHERE id = :id")
                    .param("id", memberId)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("2단계 로그인을 켠 회원이 비밀번호만으로 패스키 등록과 이메일 변경을 요청하면 403이고 아무 이메일도 나가지 않는다")
        void change_withoutSecondCheck_isRefused() {
            // Given
            AdminBrowser member = createMember("check-none");
            turn(member, "check-none", true);
            outbox.deliverPending();
            mails.clear();

            // When
            List<String> results = List.of(result(member, passkeyOptions(member, "")), result(member, changeEmail(
                    member, "check-none-new", "")));

            // Then
            assertThat(results).containsExactly(CHECK_REQUIRED, CHECK_REQUIRED);
            outbox.deliverPending();
            assertThat(mails.all()).isEmpty();
        }

        @Test
        @DisplayName("2단계 로그인을 켠 회원은 비밀번호만으로 탈퇴하지 못하고, 지금 이메일로 받은 탈퇴 코드를 보내야 탈퇴한다")
        void withdraw_enabled_needsWithdrawalCode() {
            // Given
            AdminBrowser member = createMember("check-leave");
            long id = MemberFixtures.memberId(MemberFixtures.email("check-leave"));
            turn(member, "check-leave", true);
            requestCheck(member, MemberFixtures.PASSWORD, "EMAIL_CHANGE");
            String other = lastCode("check-leave");

            // When
            String passwordOnly = result(member, withdraw(member, passwordOnly()));
            String otherAction = result(member, withdraw(member, codeProof(other)));
            long before = number("SELECT count(*) FROM kasl.member WHERE id = :id", id);
            requestCheck(member, MemberFixtures.PASSWORD, "WITHDRAW");
            String withCode = result(member, withdraw(member, codeProof(lastCode("check-leave"))));

            // Then
            assertThat(List.of(passwordOnly, otherAction, String.valueOf(before), withCode)).containsExactly(
                    CHECK_REQUIRED, "400 code-expired", "1", "204");
            assertThat(subjectsTo("check-leave")).anyMatch(subject -> subject.contains("회원 탈퇴를 확인하는 인증 코드"));
        }

        @Test
        @DisplayName("2단계 로그인을 켠 회원은 등록한 패스키로 확인하고도 탈퇴한다")
        void withdraw_withPasskey_needsNoCode() {
            // Given
            TestAuthenticator mine = new TestAuthenticator();
            AdminBrowser member = createLoggedInWithPasskey("check-leave-key", mine);

            // When
            String withdrawn = result(member, withdraw(member, passkeyProof(member, mine, "WITHDRAW")));

            // Then
            assertThat(withdrawn).isEqualTo("204");
        }

        @Test
        @DisplayName("탈퇴를 요청하는 사이에 2단계 로그인을 켜면, 비밀번호만 확인한 그 요청은 거절되고 계정이 남는다")
        void withdraw_enabledMeanwhile_isRefused() {
            // Given
            AdminBrowser member = createMember("check-leave-race");
            long id = MemberFixtures.memberId(MemberFixtures.email("check-leave-race"));
            String enable = "UPDATE kasl.member SET two_step_enabled_at = now() WHERE id = " + id;

            // When
            MockHttpServletResponse response = whileBlocked(enable, () -> withdraw(member, passwordOnly()));

            // Then
            assertThat(result(member, response)).isEqualTo(CHECK_REQUIRED);
            assertThat(number("SELECT count(*) FROM kasl.member WHERE id = :id", id)).isOne();
        }

        @Test
        @DisplayName("켜지 않은 회원은 지금처럼 비밀번호만으로 패스키 등록과 이메일 변경을 요청한다")
        void change_notEnabled_needsPasswordOnly() {
            // Given
            AdminBrowser member = createMember("check-off");

            // When
            registerPasskey(member, new TestAuthenticator());
            String email = result(member, changeEmail(member, "check-off-new", ""));

            // Then
            assertThat(email).isEqualTo("204");
        }

        @Test
        @DisplayName("지금 이메일로 받은 코드를 함께 보내면 패스키를 등록할 수 있고, 같은 코드는 다시 쓸 수 없다")
        void registerPasskey_withCode_registersOnce() {
            // Given
            AdminBrowser member = createMember("check-passkey");
            turn(member, "check-passkey", true);
            requestCheck(member, MemberFixtures.PASSWORD, "PASSKEY_REGISTER");
            String code = lastCode("check-passkey");

            // When
            String wrong = result(member, passkeyOptions(member, codeProof(wrong(code))));
            MockHttpServletResponse options = passkeyOptions(member, codeProof(code));
            int stored = storePasskey(member, new TestAuthenticator(), options).getStatus();
            String again = result(member, passkeyOptions(member, codeProof(code)));

            // Then
            assertThat(List.of(wrong, String.valueOf(stored), again)).containsExactly("400 code-invalid", "201",
                    "400 code-expired");
        }

        @Test
        @DisplayName("이미 등록한 패스키로 확인하면 이메일 코드 없이 다른 패스키를 등록하고 이메일을 변경하고 2단계 로그인을 끈다")
        void change_withPasskey_needsNoCode() {
            // Given
            TestAuthenticator mine = new TestAuthenticator();
            AdminBrowser member = createLoggedInWithPasskey("check-key", mine);

            // When
            MockHttpServletResponse options = passkeyOptions(member, passkeyProof(member, mine,
                    "PASSKEY_REGISTER"));
            int stored = storePasskey(member, new TestAuthenticator(), options).getStatus();
            String email = result(member, changeEmail(member, "check-key-new", passkeyProof(member,
                    mine, "EMAIL_CHANGE")));
            String off = result(member, member.postJson(SETTING + "/confirm", "{\"enabled\":false,\"credential\":"
                    + signCheck(member, mine, "TWO_STEP_DISABLE") + "}"));

            // Then
            assertThat(List.of(String.valueOf(stored), email, off)).containsExactly("201", "204", "200 ");
            assertThat(enabled(MemberFixtures.memberId(MemberFixtures.email("check-key")))).isFalse();
        }

        @Test
        @DisplayName("다른 회원의 패스키나 다른 일로 받은 옵션의 서명으로는 확인되지 않고, 로그인은 유지된다")
        void change_withOtherPasskeyOrPurpose_isRefused() {
            // Given
            TestAuthenticator others = new TestAuthenticator();
            registerPasskey(createMember("check-key-other"), others);
            TestAuthenticator mine = new TestAuthenticator();
            AdminBrowser member = createLoggedInWithPasskey("check-key-mine", mine);

            // When
            MockHttpServletResponse otherMember = passkeyOptions(member, passkeyProof(member,
                    others, "PASSKEY_REGISTER"));
            MockHttpServletResponse otherPurpose = passkeyOptions(member, passkeyProof(member, mine,
                    "EMAIL_CHANGE"));

            // Then
            assertThat(List.of(otherMember.getStatus(), otherPurpose.getStatus())).containsExactly(400, 400);
            assertThat(me(member)).isEqualTo("200");
        }

        @Test
        @DisplayName("한 가지 일로 받은 코드는 다른 일에 쓸 수 없다")
        void change_withCodeForOtherAction_isExpired() {
            // Given
            AdminBrowser member = createMember("check-purpose");
            turn(member, "check-purpose", true);
            requestCheck(member, MemberFixtures.PASSWORD, "PASSKEY_REGISTER");
            String code = lastCode("check-purpose");

            // When
            List<String> results = List.of(result(member, changeEmail(member, "check-purpose-new", codeProof(code))),
                    result(member, confirmSetting(member, code, false)));

            // Then
            assertThat(results).containsExactly("400 code-expired", "400 code-expired");
        }

        @Test
        @DisplayName("지금 이메일의 코드와 새 주소의 코드를 모두 확인해야 이메일이 바뀌고, 2단계 로그인은 켜진 채로 남는다")
        void changeEmail_withBothCodes_changes() {
            // Given
            AdminBrowser member = createMember("check-email");
            long id = MemberFixtures.memberId(MemberFixtures.email("check-email"));
            turn(member, "check-email", true);
            requestCheck(member, MemberFixtures.PASSWORD, "EMAIL_CHANGE");
            String current = lastCode("check-email");

            // When
            String requested = result(member, changeEmail(member, "check-email-new", codeProof(current)));
            String before = emailOf(id);
            String confirmed = result(member, member.postJson(ME + "/email/confirm", codeBody(lastCode(
                    "check-email-new"))));

            // Then
            assertThat(List.of(requested, before, confirmed)).containsExactly("204", MemberFixtures.email(
                    "check-email"), "204");
            assertThat(emailOf(id)).isEqualTo(MemberFixtures.email("check-email-new"));
            assertThat(enabled(id)).isTrue();
        }

        @Test
        @DisplayName("비밀번호만 확인하고 시작한 패스키 등록과 이메일 변경은, 그사이 2단계 로그인을 켜면 이어 갈 수 없다")
        void change_startedBeforeEnable_cannotFinish() {
            // Given
            AdminBrowser member = createMember("check-before");
            long id = MemberFixtures.memberId(MemberFixtures.email("check-before"));
            changeEmail(member, "check-before-new", "");
            String newCode = lastCode("check-before-new");
            requestSetting(member, MemberFixtures.PASSWORD);
            MockHttpServletResponse options = passkeyOptions(member, "");
            confirmSetting(member, lastCode("check-before"), true);

            // When
            int stored = storePasskey(member, new TestAuthenticator(), options).getStatus();
            String email = result(member, member.postJson(ME + "/email/confirm", codeBody(newCode)));

            // Then
            assertThat(List.of(String.valueOf(stored), email)).containsExactly("400", "400 code-expired");
            assertThat(number("SELECT count(*) FROM kasl.member_credential WHERE member_id = :id", id)).isZero();
            assertThat(emailOf(id)).isEqualTo(MemberFixtures.email("check-before"));
        }

        @Test
        @DisplayName("이메일 변경을 요청하는 사이에 2단계 로그인을 켜면, 비밀번호만 확인한 그 요청은 거절된다")
        void changeEmail_enabledMeanwhile_isRefused() {
            // Given
            AdminBrowser member = createMember("check-race");
            long id = MemberFixtures.memberId(MemberFixtures.email("check-race"));
            String enable = "UPDATE kasl.member SET two_step_enabled_at = now() WHERE id = " + id;

            // When
            MockHttpServletResponse response = whileBlocked(enable, () -> changeEmail(member, "check-race-new", ""));

            // Then
            assertThat(result(member, response)).isEqualTo(CHECK_REQUIRED);
            assertThat(number("SELECT count(*) FROM kasl.member_email_code WHERE member_id = :id", id)).isZero();
        }

        @Test
        @DisplayName("2단계 로그인은 패스키로 켤 수 없다: 이메일로 코드를 받을 수 있는지 확인해야 한다")
        void enable_withPasskey_isRefused() {
            // Given
            AdminBrowser member = createMember("check-enable");
            registerPasskey(member, new TestAuthenticator());

            // When
            MockHttpServletResponse options = member.postJson(SETTING + "/passkey/options", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"action\":\"TWO_STEP_ENABLE\"}");
            MockHttpServletResponse confirm = member.postJson(SETTING + "/confirm",
                    "{\"enabled\":true,\"credential\":{}}");

            // Then
            assertThat(options.getStatus()).isEqualTo(404);
            assertThat(result(member, confirm)).isEqualTo(CHECK_REQUIRED);
        }
    }

    @Nested
    @DisplayName("첫 확인 테스트")
    class FirstStepTest {

        @Test
        @DisplayName("켠 회원의 비밀번호 로그인은 403이고 회원 세션이 없으며, 어떤 회원 주소도 쓸 수 없고 메일도 나가지 않는다")
        void login_enabled_opensNothing() {
            // Given
            createTwoStepMember("first");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = login(browser, "first", MemberFixtures.PASSWORD);

            // Then
            JsonNode problem = browser.json(response);
            assertThat(result(browser, response)).isEqualTo(REQUIRED);
            assertThat(problem.get("methods")
                    .toString() + " " + problem.get("expiresInSeconds")).isEqualTo("[\"email-code\"] 6000");
            assertThat(String.valueOf(browser.cookie(SESSION_COOKIE))).isEqualTo("null");
            assertThat(List.of(
                    browser.get(ME)
                            .getStatus(),
                    browser.get(ME + "/devices")
                            .getStatus(),
                    browser.get(ME + "/passkeys")
                            .getStatus(),
                    browser.get(ME + "/inquiries")
                            .getStatus(),
                    browser.get("/api/member/uploads/usage")
                            .getStatus(),
                    browser.post(ME + "/keepalive")
                            .getStatus(),
                    requestSetting(browser, MemberFixtures.PASSWORD).getStatus(),
                    confirmSetting(browser, "123456", false).getStatus(),
                    browser.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                            MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                            .getStatus()))
                    .containsOnly(401);
            outbox.deliverPending();
            assertThat(mails.all()).isEmpty();
        }

        @Test
        @DisplayName("표를 두면 세션 id와 CSRF 토큰이 바뀌고, 앞서 알던 세션 id로는 이어 갈 수 없다")
        void login_enabled_changesSessionIdAndCsrfToken() {
            // Given
            createTwoStepMember("fixation");
            AdminBrowser browser = admins.newBrowser();
            browser.get(TWO_STEP);
            browser.get("/api/public/csrf-token");
            browser.post("/api/member/auth/passkey/options");
            String session = String.valueOf(browser.sessionCookie());
            String csrf = String.valueOf(browser.csrfToken());

            // When
            login(browser, "fixation", MemberFixtures.PASSWORD);

            // Then
            AdminBrowser attacker = admins.newBrowser();
            attacker.setCookie("KASL-SESSION", session);
            attacker.setCookie("__Host-KASL-SESSION", session);
            assertThat(browser.sessionCookie()).isNotEqualTo(session);
            assertThat(browser.csrfToken()).isNotEqualTo(csrf);
            assertThat(List.of(browser.get(TWO_STEP)
                    .getStatus(),
                    attacker.get(TWO_STEP)
                            .getStatus()))
                    .containsExactly(200, 204);
        }

        @Test
        @DisplayName("틀린 비밀번호의 응답은 2단계 로그인을 켠 회원과 켜지 않은 회원, 없는 계정이 같다")
        void login_wrongPassword_looksTheSame() {
            // Given
            createTwoStepMember("same-on");
            createMember("same-off");
            AdminBrowser browser = admins.newBrowser();

            // When
            List<JsonNode> responses = List.of("same-on", "same-off", "same-nobody")
                    .stream()
                    .map(name -> browser.json(login(browser, name, MemberFixtures.OTHER_PASSWORD)))
                    .toList();

            // Then
            assertThat(responses.get(0)).isEqualTo(responses.get(1))
                    .isEqualTo(responses.get(2));
            assertThat(browser.get(TWO_STEP)
                    .getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("비밀번호를 비교하는 사이에 2단계 로그인을 켰으면 비밀번호만 확인한 로그인으로는 세션이 열리지 않는다")
        void login_enabledMeanwhile_opensNoSession() {
            // Given
            createMember("enabling");
            long id = MemberFixtures.memberId(MemberFixtures.email("enabling"));
            AdminBrowser browser = admins.newBrowser();
            browser.get("/api/public/csrf-token");
            String change = "UPDATE kasl.member SET two_step_enabled_at = now() WHERE id = " + id;

            // When
            MockHttpServletResponse response = whileBlocked(change, () -> login(browser, "enabling",
                    MemberFixtures.PASSWORD));

            // Then
            assertThat(List.of(result(browser, response), me(browser))).doesNotContain("200 ", "200");
        }

        @Test
        @DisplayName("같은 브라우저에서 새로 로그인을 시작하면 앞의 표는 사라진다")
        void login_again_clearsTicket() {
            // Given
            createTwoStepMember("again");
            AdminBrowser browser = createWaiting("again");

            // When
            login(browser, "again", MemberFixtures.OTHER_PASSWORD);

            // Then
            assertThat(browser.get(TWO_STEP)
                    .getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("소셜 로그인도 한 번 더 확인하고, 응답의 주소는 가려져 있다")
        void socialLogin_enabled_asksAgain() {
            // Given
            createTwoStepMember("social");
            linkSocial(MemberFixtures.memberId(MemberFixtures.email("social")), "social-two-step");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = loginWithSocial(browser, "social-two-step");

            // Then
            assertThat(List.of(result(browser, response), me(browser))).containsExactly(REQUIRED, "401");
            JsonNode sent = browser.json(browser.post(CODE));
            assertThat(sent.get("emailHint")
                    .asString()).contains("*")
                    .doesNotContain("member-social-0199");
            assertThat(browser.json(browser.get(TWO_STEP))
                    .get("firstStep")
                    .asString()).isEqualTo("social");
            assertThat(result(browser, verify(browser, lastCode("social")))).isEqualTo("200 ");
        }

        @Test
        @DisplayName("주소만 아는 사람이 비밀번호를 거듭 틀려 잠가도, 소셜 로그인과 기다리던 두 번째 확인은 막히지 않는다")
        void secondStep_passwordLocked_isNotBlocked() {
            // Given
            createTwoStepMember("social-open");
            linkSocial(MemberFixtures.memberId(MemberFixtures.email("social-open")), "social-two-step-open");
            AdminBrowser waiting = createWaiting("social-open");
            AdminBrowser stranger = admins.newBrowser();
            for (int count = 0; count < 5; count++) {
                login(stranger, "social-open", MemberFixtures.OTHER_PASSWORD);
            }
            String password = result(stranger, login(stranger, "social-open", MemberFixtures.PASSWORD));
            AdminBrowser social = admins.newBrowser();

            // When
            String bySocial = result(social, loginWithSocial(social, "social-two-step-open"));
            String byWaiting = result(waiting, verify(waiting, receiveCode(waiting, "social-open")));

            // Then
            assertThat(List.of(password, bySocial, byWaiting)).containsExactly(LOGIN_FAILED, REQUIRED, "200 ");
        }

        @Test
        @DisplayName("인증 코드를 한도만큼 틀려 잠긴 동안에는 소셜 로그인으로도 두 번째 확인을 시작하지 못한다")
        void socialLogin_secondStepLocked_isRefused() {
            // Given
            createTwoStepMember("social-locked");
            linkSocial(MemberFixtures.memberId(MemberFixtures.email("social-locked")), "social-two-step-locked");
            AdminBrowser waiting = createWaiting("social-locked");
            String code = receiveCode(waiting, "social-locked");
            for (int count = 0; count < 5; count++) {
                verify(waiting, wrong(code));
            }
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = loginWithSocial(browser, "social-two-step-locked");

            // Then
            assertThat(result(browser, response) + " " + browser.get(TWO_STEP)
                    .getStatus()).isEqualTo(LOCKED + " 204");
        }

        @Test
        @DisplayName("패스키 로그인은 두 번째 확인을 묻지 않는다")
        void passkeyLogin_enabled_doesNotAskAgain() {
            // Given
            AdminBrowser member = createMember("passkey-only");
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(member, authenticator);
            turn(member, "passkey-only", true);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = loginWithPasskey(browser, authenticator);

            // Then
            assertThat(List.of(result(browser, response), me(browser))).containsExactly("200 ", "200");
        }
    }

    @Nested
    @DisplayName("이메일 코드 테스트")
    class EmailCodeTest {

        @Test
        @DisplayName("맞는 코드를 넣으면 세션이 열리고 감사 기록에 두 번째 확인의 방법이 남는다")
        void verify_correctCode_logsIn() {
            // Given
            createTwoStepMember("code");
            AdminBrowser browser = createWaiting("code");
            String code = receiveCode(browser, "code");

            // When
            MockHttpServletResponse response = verify(browser, code);

            // Then
            assertThat(List.of(result(browser, response), me(browser), Integer.toString(browser.get(TWO_STEP)
                    .getStatus()))).containsExactly("200 ", "200", "204");
            assertThat(auditDetails("member.login", "secondStep")).containsExactly("없음", "email-code");
        }

        @Test
        @DisplayName("로그인 화면에서 고른 로그인 유지는 두 번째 확인 뒤에 발급되고, 그 쿠키로 이어질 때는 다시 묻지 않는다")
        void verify_keepLogin_isIssuedAfterSecondStep() {
            // Given
            createTwoStepMember("keep");
            AdminBrowser browser = admins.newBrowser();
            browser.postJson(LOGIN, "{\"email\":" + MemberFixtures.json(MemberFixtures.email("keep"))
                    + ",\"password\":" + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"keepLogin\":true}");
            String before = String.valueOf(browser.cookie(KEEP_COOKIE));

            // When
            verify(browser, receiveCode(browser, "keep"));

            // Then
            assertThat(before).isEqualTo("null");
            assertThat(browser.cookie(KEEP_COOKIE)).isNotNull();
            browser.removeCookie(SESSION_COOKIE);
            assertThat(me(browser)).isEqualTo("200");
        }

        @Test
        @DisplayName("새 기기 알림과 마지막 로그인 시각은 두 번째 확인 뒤에만 생긴다")
        void verify_newIp_isNoticedAfterSecondStep() {
            // Given
            createTwoStepMember("notice");
            long id = MemberFixtures.memberId(MemberFixtures.email("notice"));
            String lastLogin = "SELECT extract(epoch FROM last_login_at)::bigint FROM kasl.member WHERE id = :id";
            long before = number(lastLogin, id);
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.41");
            login(browser, "notice", MemberFixtures.PASSWORD);
            long waiting = number(lastLogin, id);
            List<String> subjectsWhileWaiting = subjectsTo("notice");

            // When
            verify(browser, receiveCode(browser, "notice"));

            // Then
            assertThat(subjectsWhileWaiting).isEmpty();
            assertThat(List.of(waiting == before, number(lastLogin, id) > before)).containsExactly(true, true);
            assertThat(subjectsTo("notice")).anyMatch(subject -> subject.contains("새 기기에서 로그인"));
        }

        @Test
        @DisplayName("틀린 코드는 남은 횟수를 알리고, 다섯 번째에는 비밀번호 로그인을 잠그고 본인에게 알리며, 기록은 커밋된다")
        void verify_fiveWrongCodes_locksPasswordLogin() {
            // Given
            createTwoStepMember("lock");
            AdminBrowser browser = createWaiting("lock");
            String code = receiveCode(browser, "lock");

            // When
            List<String> results = new ArrayList<>();
            for (int count = 0; count < 5; count++) {
                MockHttpServletResponse response = verify(browser, wrong(code));
                results.add(result(browser, response) + " " + browser.json(response)
                        .path("attemptsLeft"));
            }

            // Then
            assertThat(results.subList(0, 4)).containsExactly("400 code-invalid 4", "400 code-invalid 3",
                    "400 code-invalid 2", "400 code-invalid 1");
            assertThat(results.get(4)).startsWith(LOCKED);
            assertThat(result(browser, verify(browser, code))).isEqualTo(EXPIRED);
            AdminBrowser other = admins.newBrowser();
            assertThat(result(other, login(other, "lock", MemberFixtures.PASSWORD))).isEqualTo(LOGIN_FAILED);
            assertThat(subjectsTo("lock")).anyMatch(subject -> subject.contains("비밀번호와 소셜 계정 로그인을 잠갔습니다"));
            assertThat(auditDetails("member.lock", "reason")).containsExactly("two-step");
            assertThat(auditDetails("member.login.failure", "reason")).filteredOn("two-step-bad-code"::equals)
                    .hasSize(5);
        }

        @Test
        @DisplayName("다른 브라우저에서 코드를 틀려 잠기면, 기다리던 브라우저도 맞는 코드로 로그인하지 못한다")
        void verify_lockedMeanwhile_isRefused() {
            // Given
            createTwoStepMember("lock-other");
            AdminBrowser waiting = createWaiting("lock-other");
            AdminBrowser other = createWaiting("lock-other");
            String code = receiveCode(other, "lock-other");
            for (int count = 0; count < 5; count++) {
                verify(other, wrong(code));
            }

            // When
            MockHttpServletResponse response = waiting.post(CODE);

            // Then
            assertThat(result(waiting, response)).isEqualTo(LOCKED);
        }

        @Test
        @DisplayName("비밀번호를 비교하는 사이에 두 번째 확인이 잠기면, 맞는 비밀번호로도 두 번째 확인을 시작하지 못하고 그 잠금이 풀리지 않는다")
        void login_lockedMeanwhile_keepsLock() {
            // Given
            createTwoStepMember("lock-race");
            long id = MemberFixtures.memberId(MemberFixtures.email("lock-race"));
            AdminBrowser browser = admins.newBrowser();
            browser.get("/api/public/csrf-token");
            String lock = "UPDATE kasl.member SET two_step_locked_until = timestamptz '" + clock.instant()
                    .plus(Duration.ofMinutes(30)) + "' WHERE id = " + id;

            // When
            MockHttpServletResponse response = whileBlocked(lock, () -> login(browser, "lock-race",
                    MemberFixtures.PASSWORD));

            // Then
            assertThat(result(browser, response)).isEqualTo(LOCKED);
            assertThat(number("SELECT (two_step_locked_until IS NOT NULL)::int FROM kasl.member WHERE id = :id", id))
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("다른 기기가 로그인 유지로 세션을 이어 가도 코드를 틀려 걸린 잠금은 풀리지 않는다")
        void resumeKeepLogin_whileLocked_keepsLocks() {
            // Given
            createTwoStepMember("lock-resume");
            long id = MemberFixtures.memberId(MemberFixtures.email("lock-resume"));
            AdminBrowser kept = createWaitingWithKeepLogin("lock-resume");
            verify(kept, receiveCode(kept, "lock-resume"));
            AdminBrowser waiting = createWaiting("lock-resume");
            String code = receiveCode(waiting, "lock-resume");
            for (int count = 0; count < 5; count++) {
                verify(waiting, wrong(code));
            }
            AdminBrowser resuming = admins.newBrowser();
            resuming.setCookie(KEEP_COOKIE, String.valueOf(kept.cookie(KEEP_COOKIE)));

            // When
            String resumed = me(resuming);

            // Then
            assertThat(resumed).isEqualTo("200");
            assertThat(number("""
                    SELECT (locked_until IS NOT NULL AND two_step_locked_until IS NOT NULL
                            AND failed_login_count = 5)::int
                      FROM kasl.member WHERE id = :id
                    """, id)).isEqualTo(1);
        }

        @Test
        @DisplayName("잠긴 동안에도 패스키로는 로그인되고, 로그인하면 잠금이 풀린다")
        void passkeyLogin_whileLocked_unlocks() {
            // Given
            AdminBrowser member = createMember("lock-passkey");
            TestAuthenticator authenticator = new TestAuthenticator();
            registerPasskey(member, authenticator);
            turn(member, "lock-passkey", true);
            afterMailLimit();
            AdminBrowser browser = createWaiting("lock-passkey");
            String code = receiveCode(browser, "lock-passkey");
            for (int count = 0; count < 5; count++) {
                verify(browser, wrong(code));
            }

            // When
            MockHttpServletResponse response = loginWithPasskey(browser, authenticator);

            // Then
            assertThat(result(browser, response)).isEqualTo("200 ");
            createWaiting("lock-passkey");
        }

        @Test
        @DisplayName("같은 코드로 동시에 보낸 요청 열 개가 세션을 하나만 연다")
        void verify_sameCodeTogether_opensOneSession() throws Exception {
            // Given
            createTwoStepMember("together");
            AdminBrowser browser = createWaiting("together");
            String code = receiveCode(browser, "together");
            List<AdminBrowser> browsers = copies(browser, 10);

            // When
            List<String> results = together(10, index -> result(browsers.get(index), verify(browsers.get(index),
                    code)));

            // Then
            assertThat(results).filteredOn("200 "::equals)
                    .hasSize(1);
            assertThat(auditDetails("member.login", "secondStep")).containsExactly("없음", "email-code");
        }

        @Test
        @DisplayName("틀린 코드를 동시에 열 개 보내도 비교하는 횟수가 다섯을 넘지 않고 한 번만 잠근다")
        void verify_wrongCodesTogether_comparesAtMostLimit() throws Exception {
            // Given
            createTwoStepMember("together-wrong");
            AdminBrowser browser = createWaiting("together-wrong");
            String wrong = wrong(receiveCode(browser, "together-wrong"));
            List<AdminBrowser> browsers = copies(browser, 10);

            // When
            List<String> results = together(10, index -> result(browsers.get(index), verify(browsers.get(index),
                    wrong)));

            // Then
            assertThat(results).filteredOn("400 code-invalid"::equals)
                    .hasSize(4);
            assertThat(auditDetails("member.login.failure", "reason")).filteredOn("two-step-bad-code"::equals)
                    .hasSize(5);
            assertThat(auditDetails("member.lock", "reason")).containsExactly("two-step");
        }

        @Test
        @DisplayName("두 브라우저가 코드를 동시에 요청해도 회원의 로그인 코드는 하나뿐이다")
        void sendCode_twoBrowsersTogether_leavesOneCode() throws Exception {
            // Given
            createTwoStepMember("together-send");
            List<AdminBrowser> browsers = List.of(createWaiting("together-send"), createWaiting("together-send"));

            // When
            List<String> results = together(2, index -> result(browsers.get(index), browsers.get(index)
                    .post(CODE)));

            // Then
            assertThat(results).containsOnly("200 ");
            assertThat(loginCodes(MemberFixtures.memberId(MemberFixtures.email("together-send")))).isEqualTo(1);
        }

        @Test
        @DisplayName("다른 브라우저에서 코드를 새로 받으면 앞 브라우저의 코드는 쓸 수 없다")
        void sendCode_otherBrowser_discardsFirstCode() {
            // Given
            createTwoStepMember("two-browsers");
            AdminBrowser first = createWaiting("two-browsers");
            String firstCode = receiveCode(first, "two-browsers");
            AdminBrowser second = createWaiting("two-browsers");

            // When
            String secondCode = receiveCode(second, "two-browsers");

            // Then
            assertThat(List.of(result(first, verify(first, firstCode)), result(second, verify(second, secondCode))))
                    .containsExactly("400 code-expired", "200 ");
        }

        @Test
        @DisplayName("표가 없는 브라우저는 두 번째 확인의 모든 주소가 401이고 메일이 나가지 않는다")
        void require_withoutTicket_isExpired() {
            // Given
            createTwoStepMember("no-ticket");
            AdminBrowser browser = admins.newBrowser();

            // When
            List<String> results = List.of(result(browser, browser.post(CODE)), result(browser, verify(browser,
                    "123456")), result(browser, browser.post(CODE + "/extend")), result(browser,
                            browser.post(PASSKEY
                                    + "/options")),
                    result(browser, browser.postJson(PASSKEY + "/verify",
                            "{\"credential\":{}}")));

            // Then
            assertThat(results).containsOnly(EXPIRED);
            assertThat(mails.all()).isEmpty();
        }

        @Test
        @DisplayName("첫 확인에서 100분이 지나면 이어 갈 수 없다")
        void require_afterValidity_isExpired() {
            // Given
            createTwoStepMember("late");
            AdminBrowser browser = createWaiting("late");
            clock.advance(Duration.ofMinutes(100));

            // When
            int status = browser.get(TWO_STEP)
                    .getStatus();
            MockHttpServletResponse response = browser.post(CODE);

            // Then
            assertThat(status + " " + result(browser, response)).isEqualTo("204 " + EXPIRED);
        }

        @Test
        @DisplayName("한 주소로 가는 로그인 코드는 한 시간에 열 번까지이고, 넘으면 429이며 표는 남는다")
        void sendCode_overMailLimit_isTooManyRequests() {
            // Given
            createTwoStepMember("limit");
            AdminBrowser browser = createWaiting("limit");
            receiveCodes(browser, "limit", 10);

            // When
            MockHttpServletResponse response = browser.post(CODE);

            // Then
            assertThat(List.of(response.getStatus(), browser.get(TWO_STEP)
                    .getStatus())).containsExactly(429, 200);
        }

        @Test
        @DisplayName("누가 그 주소로 재설정 메일을 한도만큼 요청해도 로그인 코드는 나간다")
        void sendCode_resetMailLimitUsedUp_stillSends() {
            // Given
            createTwoStepMember("separate");
            AdminBrowser other = admins.newBrowser();
            String body = "{\"email\":" + MemberFixtures.json(MemberFixtures.email("separate")) + "}";
            for (int count = 0; count < 5; count++) {
                other.postJson("/api/member/auth/password-reset/request", body);
            }
            int blocked = other.postJson("/api/member/auth/password-reset/request", body)
                    .getStatus();
            AdminBrowser browser = createWaiting("separate");

            // When
            MockHttpServletResponse response = browser.post(CODE);

            // Then
            assertThat(List.of(blocked, response.getStatus())).containsExactly(429, 200);
        }

        @Test
        @DisplayName("관리자가 그 주소의 한도를 초기화하면 로그인 코드도 다시 받을 수 있다")
        void sendCode_afterAdminReset_sendsAgain() {
            // Given
            createTwoStepMember("limit-reset");
            AdminBrowser browser = createWaiting("limit-reset");
            receiveCodes(browser, "limit-reset", 10);
            int blocked = browser.post(CODE)
                    .getStatus();
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            int reset = admin.postJson("/api/admin/members/mail-limits/reset", "{\"email\":" + MemberFixtures.json(
                    MemberFixtures.email("limit-reset")) + ",\"reason\":\"본인 확인 뒤 코드 재발송 요청\"}")
                    .getStatus();

            // Then
            assertThat(List.of(blocked, reset, browser.post(CODE)
                    .getStatus())).containsExactly(429, 204, 200);
        }

        /** 코드를 그 수만큼 받는다. IP마다의 10분 한도에 걸리지 않게 다섯 번마다 11분을 지나 보낸다. */
        private void receiveCodes(AdminBrowser browser, String name, int count) {
            for (int sent = 1; sent <= count; sent++) {
                receiveCode(browser, name);
                if (sent % 5 == 0) {
                    clock.advance(Duration.ofMinutes(11));
                }
            }
        }

        @Test
        @DisplayName("코드의 연장은 열 번까지이고 새 메일이 나가지 않으며, 늘린 코드로 로그인된다")
        void extend_tenTimes_thenIsLimited() {
            // Given
            createTwoStepMember("extend");
            AdminBrowser browser = createWaiting("extend");
            String code = receiveCode(browser, "extend");

            // When
            List<String> results = new ArrayList<>();
            for (int count = 0; count < 11; count++) {
                clock.advance(Duration.ofMinutes(5));
                results.add(result(browser, browser.post(CODE + "/extend")));
            }

            // Then
            assertThat(results.subList(0, 10)).containsOnly("200 ");
            assertThat(results.get(10)).isEqualTo("409 code-extension-limit");
            assertThat(mails.all()).hasSize(1);
            assertThat(result(browser, verify(browser, code))).isEqualTo("200 ");
        }

        @Test
        @DisplayName("메일을 보내지 못하면 코드가 남지 않고 표는 남는다")
        void sendCode_mailFailure_discardsCode() {
            // Given
            createTwoStepMember("unsent");
            AdminBrowser browser = createWaiting("unsent");
            mails.failing(true);

            // When
            browser.post(CODE);

            // Then
            assertThat(loginCodes(MemberFixtures.memberId(MemberFixtures.email("unsent")))).isZero();
            assertThat(browser.get(TWO_STEP)
                    .getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("두 번째 확인을 기다리는 동안 비밀번호를 바꾸면 맞는 코드로도 로그인되지 않는다")
        void verify_passwordChangedMeanwhile_isExpired() {
            // Given
            createTwoStepMember("changed");
            AdminBrowser owner = createWaiting("changed");
            verify(owner, receiveCode(owner, "changed"));
            AdminBrowser browser = createWaiting("changed");
            String code = receiveCode(browser, "changed");
            assertThat(owner.postJson(ME + "/password", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"newPassword\":"
                    + MemberFixtures.json(
                            MemberFixtures.OTHER_PASSWORD)
                    + "}")
                    .getStatus()).isEqualTo(204);

            // When
            MockHttpServletResponse response = verify(browser, code);

            // Then
            assertThat(result(browser, response)).startsWith("40");
            assertThat(List.of(result(browser, response), me(browser))).doesNotContain("200 ", "200");
        }

        @Test
        @DisplayName("코드를 맞힌 뒤 세션을 열기 전에 비밀번호가 바뀌어도 로그인되지 않고 표가 사라진다")
        void verify_passwordChangedAtTheEnd_isExpired() {
            // Given
            createTwoStepMember("changed-end");
            long id = MemberFixtures.memberId(MemberFixtures.email("changed-end"));
            AdminBrowser browser = createWaiting("changed-end");
            String code = receiveCode(browser, "changed-end");
            String change = "UPDATE kasl.member SET password_hash = NULL WHERE id = " + id;

            // When
            MockHttpServletResponse response = whileBlocked(change, () -> verify(browser, code));

            // Then
            assertThat(List.of(result(browser, response), me(browser), Integer.toString(browser.get(TWO_STEP)
                    .getStatus()))).containsExactly(EXPIRED, "401", "204");
        }

        @Test
        @DisplayName("기다리는 동안 이메일이 바뀌면 이전 주소로 받은 코드는 쓸 수 없다")
        void verify_emailChangedMeanwhile_isRefused() {
            // Given
            createTwoStepMember("moved");
            AdminBrowser browser = createWaiting("moved");
            String code = receiveCode(browser, "moved");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET email = :email WHERE id = :id")
                    .param("email", MemberFixtures.email("moved-new"))
                    .param("id", MemberFixtures.memberId(MemberFixtures.email("moved")))
                    .update();

            // When
            MockHttpServletResponse response = verify(browser, code);

            // Then
            assertThat(List.of(result(browser, response), me(browser))).containsExactly("400 code-expired", "401");
        }

        @Test
        @DisplayName("소셜 계정으로 시작한 뒤 그 연결을 해제하거나 다른 계정으로 바꾸면 맞는 코드로도 로그인되지 않는다")
        void verify_socialUnlinkedMeanwhile_isExpired() {
            // Given
            createTwoStepMember("unlinked");
            long id = MemberFixtures.memberId(MemberFixtures.email("unlinked"));
            linkSocial(id, "social-before");
            AdminBrowser browser = admins.newBrowser();
            loginWithSocial(browser, "social-before");
            String code = receiveCode(browser, "unlinked");
            MemberFixtures.superuser()
                    .sql("DELETE FROM kasl.member_social WHERE member_id = :id")
                    .param("id", id)
                    .update();
            linkSocial(id, "social-after");

            // When
            MockHttpServletResponse response = verify(browser, code);

            // Then
            assertThat(List.of(result(browser, response), me(browser))).containsExactly(EXPIRED, "401");
        }

        @Test
        @DisplayName("기다리는 상태를 물으면 방법과 이미 보낸 코드의 남은 시간을 알려 주고 메일은 다시 보내지 않는다")
        void status_afterCodeSent_returnsRemainingTime() {
            // Given
            createTwoStepMember("status");
            AdminBrowser browser = createWaiting("status");
            JsonNode beforeCode = browser.json(browser.get(TWO_STEP));
            receiveCode(browser, "status");
            clock.advance(Duration.ofMinutes(3));

            // When
            JsonNode status = browser.json(browser.get(TWO_STEP));

            // Then
            assertThat(beforeCode.get("emailCode")
                    .isNull()).isTrue();
            assertThat(status.get("firstStep")
                    .asString() + " " + status.get("methods") + " " + status.get("expiresInSeconds") + " "
                    + status.at(
                            "/emailCode/expiresInSeconds")
                    + " " + status.at("/emailCode/extensionsLeft"))
                    .isEqualTo("password [\"email-code\"] 5820 420 10");
            assertThat(mails.all()).hasSize(1);
        }

        @Test
        @DisplayName("로그아웃하면 표가 사라진다")
        void logout_waiting_clearsTicket() {
            // Given
            createTwoStepMember("logout");
            AdminBrowser browser = createWaiting("logout");

            // When
            browser.post("/api/member/auth/logout");

            // Then
            assertThat(browser.get(TWO_STEP)
                    .getStatus() + " " + result(browser, browser.post(CODE))).isEqualTo("204 " + EXPIRED);
        }
    }

    @Nested
    @DisplayName("패스키로 확인 테스트")
    class PasskeyTest {

        private AdminBrowser createWithPasskey(String name, TestAuthenticator authenticator) {
            AdminBrowser member = createMember(name);
            registerPasskey(member, authenticator);
            turn(member, name, true);
            afterMailLimit();
            return createWaiting(name);
        }

        @Test
        @DisplayName("등록한 패스키로 확인하면 메일 없이 세션이 열린다")
        void verify_ownPasskey_logsIn() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            AdminBrowser browser = createWithPasskey("passkey", authenticator);
            String methods = browser.json(browser.get(TWO_STEP))
                    .get("methods")
                    .toString();

            // When
            MockHttpServletResponse response = verifyPasskey(browser, authenticator);

            // Then
            assertThat(methods).isEqualTo("[\"passkey\",\"email-code\"]");
            assertThat(List.of(result(browser, response), me(browser))).containsExactly("200 ", "200");
            assertThat(auditDetails("member.login", "secondStep")).last()
                    .isEqualTo("passkey");
            assertThat(mails.all()).isEmpty();
        }

        @Test
        @DisplayName("다른 회원의 패스키로는 확인되지 않고, 이메일 코드로는 이어 갈 수 있다")
        void verify_otherMembersPasskey_isRefused() {
            // Given
            TestAuthenticator others = new TestAuthenticator();
            registerPasskey(createMember("passkey-other"), others);
            AdminBrowser browser = createWithPasskey("passkey-mine", new TestAuthenticator());

            // When
            MockHttpServletResponse response = verifyPasskey(browser, others);

            // Then
            assertThat(List.of(result(browser, response), me(browser))).containsExactly(LOGIN_FAILED, "401");
            assertThat(auditDetails("member.login.failure", "reason")).last()
                    .isEqualTo("two-step-other-member");
            assertThat(result(browser, verify(browser, receiveCode(browser, "passkey-mine")))).isEqualTo("200 ");
        }

        @Test
        @DisplayName("패스키 로그인의 옵션으로 만든 응답은 두 번째 확인에 쓸 수 없다")
        void verify_loginOptions_areNotAccepted() {
            // Given
            TestAuthenticator authenticator = new TestAuthenticator();
            AdminBrowser browser = createWithPasskey("passkey-mixed", authenticator);
            String publicKey = browser.publicKey(browser.post("/api/member/auth/passkey/options"));

            // When
            MockHttpServletResponse response = browser.postJson(PASSKEY + "/verify", "{\"credential\":"
                    + authenticator.get(publicKey) + "}");

            // Then
            assertThat(List.of(result(browser, response), me(browser))).containsExactly(LOGIN_FAILED, "401");
        }

        @Test
        @DisplayName("등록한 패스키가 없으면 패스키 옵션은 404다")
        void options_withoutPasskey_isNotFound() {
            // Given
            createTwoStepMember("passkey-none");
            AdminBrowser browser = createWaiting("passkey-none");

            // When
            MockHttpServletResponse response = browser.post(PASSKEY + "/options");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("활성이 아닌 회원 테스트")
    class InactiveTest {

        private void changeStatus(String name, String status, boolean identityCheck) {
            MemberFixtures.superuser()
                    .sql("""
                            UPDATE kasl.member
                               SET status = :status, identity_check = :identityCheck,
                                   suspended_at = CASE WHEN :status = 'SUSPENDED' THEN CAST(:now AS timestamptz) END
                             WHERE id = :id
                            """)
                    .param("status", status)
                    .param("identityCheck", identityCheck)
                    .param("now", clock.instant()
                            .toString())
                    .param("id", MemberFixtures.memberId(MemberFixtures.email(name)))
                    .update();
        }

        @Test
        @DisplayName("정지된 회원은 두 번째 확인을 마친 뒤에야 탈퇴·삭제를 할 수 있다")
        void suspended_opensAfterSecondStep() {
            // Given
            createTwoStepMember("suspended");
            changeStatus("suspended", "SUSPENDED", false);
            AdminBrowser browser = createWaiting("suspended");
            String before = result(browser, browser.get(SUSPENDED_CONTENT));

            // When
            MockHttpServletResponse response = verify(browser, receiveCode(browser, "suspended"));

            // Then
            assertThat(before).isEqualTo("401 suspended-login-again");
            assertThat(result(browser, response) + " " + browser.json(response)
                    .path("selfServiceAvailable")).isEqualTo("403 member-not-active true");
            assertThat(List.of(result(browser, browser.get(SUSPENDED_CONTENT)), me(browser))).containsExactly("200 ",
                    "401");
        }

        @Test
        @DisplayName("복원 뒤 본인 확인이 필요한 정지는 코드를 보내지 않고 바로 403이다")
        void identityCheck_isRefusedWithoutCode() {
            // Given
            createTwoStepMember("identity");
            changeStatus("identity", "SUSPENDED", true);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = login(browser, "identity", MemberFixtures.PASSWORD);

            // Then
            assertThat(result(browser, response) + " " + browser.json(response)
                    .path("identityCheck")).isEqualTo("403 member-not-active true");
            assertThat(result(browser, browser.post(CODE))).isEqualTo(EXPIRED);
        }

        @Test
        @DisplayName("보호자 동의가 필요한 회원은 두 번째 확인을 마친 뒤에야 그렇다고 알려 준다")
        void guardianRequired_isToldAfterSecondStep() {
            // Given
            createTwoStepMember("guardian");
            changeStatus("guardian", "GUARDIAN_REQUIRED", false);
            AdminBrowser browser = createWaiting("guardian");

            // When
            MockHttpServletResponse response = verify(browser, receiveCode(browser, "guardian"));

            // Then
            assertThat(result(browser, response) + " " + browser.json(response)
                    .path("memberStatus")
                    .asString()).isEqualTo("403 member-not-active GUARDIAN_REQUIRED");
        }

        @Test
        @DisplayName("비밀번호를 재설정해도 2단계 로그인은 사용 중이고 안내 메일에 그렇게 적는다")
        void passwordReset_keepsTwoStep() {
            // Given
            createTwoStepMember("reset");
            String email = MemberFixtures.email("reset");
            AdminBrowser browser = admins.newBrowser();
            browser.postJson("/api/member/auth/password-reset/request", "{\"email\":" + MemberFixtures.json(email)
                    + "}");
            String token = MemberFixtures.tokenOf(mails, email);

            // When
            int status = browser.postJson("/api/member/auth/password-reset/confirm", "{\"token\":" + MemberFixtures
                    .json(token) + ",\"password\":" + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}")
                    .getStatus();

            // Then
            outbox.deliverPending();
            assertThat(status).isEqualTo(204);
            assertThat(mails.lastTo(email)
                    .text()).contains("2단계 로그인은 계속 사용 중입니다");
            assertThat(result(browser, login(browser, "reset", MemberFixtures.OTHER_PASSWORD))).isEqualTo(REQUIRED);
        }

        @Test
        @DisplayName("코드를 받은 채 탈퇴해도 그 회원의 행이 남지 않는다")
        void withdraw_withCodes_leavesNoRow() {
            // Given
            createTwoStepMember("leave");
            long id = MemberFixtures.memberId(MemberFixtures.email("leave"));
            AdminBrowser browser = createWaiting("leave");
            verify(browser, receiveCode(browser, "leave"));
            requestSetting(browser, MemberFixtures.PASSWORD);
            receiveCode(createWaiting("leave"), "leave");

            // When
            requestCheck(browser, MemberFixtures.PASSWORD, "WITHDRAW");
            int status = withdraw(browser, codeProof(lastCode("leave"))).getStatus();

            // Then
            assertThat(status).isEqualTo(204);
            assertThat(new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource()).remainingRows(id)).isEmpty();
        }
    }

    @Nested
    @DisplayName("관리자가 끄기 테스트")
    class AdminDisableTest {

        private static MockHttpServletResponse disable(AdminBrowser admin, long id, String reason,
                String verification) {
            long version = number("SELECT version FROM kasl.member WHERE id = :id", id);
            return admin.postJson("/api/admin/members/" + id + "/two-step/disable", "{\"version\":" + version
                    + ",\"reason\":" + MemberFixtures.json(reason) + ",\"verification\":" + MemberFixtures.json(
                            verification)
                    + "}");
        }

        @Test
        @DisplayName("사유나 본인을 확인한 방법이 비었거나 주민등록번호가 있으면 400이고 꺼지지 않는다")
        void disable_missingOrIdNumber_isBadRequest() {
            // Given
            createTwoStepMember("off-blank");
            long id = MemberFixtures.memberId(MemberFixtures.email("off-blank"));
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            List<Integer> statuses = List.of(disable(admin, id, " ", "신분증 대면 확인").getStatus(), disable(admin, id,
                    "메일함을 잃어버림", "").getStatus(), disable(admin, id, "메일함을 잃어버림", "주민등록번호 900101-1234568 확인")
                            .getStatus());

            // Then
            assertThat(statuses).containsOnly(400);
            assertThat(enabled(id)).isTrue();
        }

        @Test
        @DisplayName("재인증하지 않았거나 수정 권한이 없으면 끌 수 없다")
        void disable_withoutReauthOrPermission_isRefused() {
            // Given
            createTwoStepMember("off-refused");
            long id = MemberFixtures.memberId(MemberFixtures.email("off-refused"));
            AdminBrowser stale = admins.loginWith("members:VIEW", "members:UPDATE");
            AdminBrowser viewer = admins.loginWith("members:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse withoutReauth = disable(stale, id, "메일함을 잃어버림", "대면 확인");
            MockHttpServletResponse withoutPermission = disable(viewer, id, "메일함을 잃어버림", "대면 확인");

            // Then
            assertThat(withoutReauth.getStatus()).isEqualTo(403);
            assertThat(stale.json(withoutReauth)
                    .get("code")
                    .asString()).isEqualTo("reauth-required");
            assertThat(withoutPermission.getStatus()).isEqualTo(403);
            assertThat(viewer.json(withoutPermission)
                    .get("code")
                    .asString()).isNotEqualTo("reauth-required");
            assertThat(enabled(id)).isTrue();
        }

        @Test
        @DisplayName("끄면 비밀번호만으로 로그인되고, 감사 기록과 회원에게 보낸 알림 메일이 남으며, 다시 끄면 409다")
        void disable_enabled_isAuditedAndNotified() {
            // Given
            createTwoStepMember("off-done");
            long id = MemberFixtures.memberId(MemberFixtures.email("off-done"));
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = disable(admin, id, "메일함을 잃어버림", "신분증으로 대면 확인");

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("twoStepEnabledAt")
                    .isNull()).isEqualTo("200 true");
            assertThat(List.of(auditDetails("member.two-step.disable", "by"), auditDetails("member.two-step.disable",
                    "verification"))).containsExactly(List.of("admin"), List.of("신분증으로 대면 확인"));
            assertThat(subjectsTo("off-done")).anyMatch(subject -> subject.contains("사이트 관리자가 2단계 로그인을 비활성화했습니다"));
            assertThat(mails.lastTo(MemberFixtures.email("off-done"))
                    .text()).contains("관리자에게 요청한 적이 없다면", "연결된 소셜 계정과 패스키", "개인정보 보호책임자 연락처")
                    .doesNotContain("본인이 한 일이 아니면");
            AdminBrowser browser = admins.newBrowser();
            assertThat(result(browser, login(browser, "off-done", MemberFixtures.PASSWORD))).isEqualTo("200 ");
            assertThat(disable(admin, id, "다시", "대면 확인").getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("감사 로그 화면은 관리자가 끈 기록의 상세를 이름으로 보인다")
        void disable_auditLog_showsNamesOfDetails() {
            // Given
            createTwoStepMember("off-names");
            long id = MemberFixtures.memberId(MemberFixtures.email("off-names"));
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            disable(admin, id, "메일함을 잃어버림", "신분증으로 대면 확인");

            // When
            JsonNode details = admin.json(admin.get("/api/admin/audit-logs?targetType=member"))
                    .path("items")
                    .path(0)
                    .path("details");

            // Then
            List<String> shown = details.valueStream()
                    .map(detail -> detail.path("label")
                            .asString() + "="
                            + detail.path("text")
                                    .asString())
                    .toList();
            assertThat(shown).contains("비활성화한 사람=관리자", "관리자가 본인을 확인한 방법=신분증으로 대면 확인");
        }
    }
}
