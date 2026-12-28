package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberIpHasher;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 가입(인증 코드), 로그인, 잠금. 가입 방식은 기본값({@code open})이다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberSignupLoginTest {

    private static final String SIGNUP = "/api/member/auth/signup";

    private static final String SIGNUP_CODE = "/api/member/auth/signup/code";

    private static final String SIGNUP_CODE_EXTEND = "/api/member/auth/signup/code/extend";

    private static final String SIGNUP_EXTEND = "/api/member/auth/signup/extend";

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
    private Settings settings;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    @Nested
    @DisplayName("requestSignupCode 테스트")
    class RequestSignupCodeTest {

        @Test
        @DisplayName("이메일을 넣으면 204이고 그 주소로 6자리 코드가 가며 계정은 아직 생기지 않는다")
        void requestSignupCode_newEmail_sendsCodeWithoutAccount() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("hong");

            // When
            String code = MemberFixtures.requestSignupCode(browser, mails, email);

            // Then
            assertThat(List.of(String.valueOf(code.matches("\\d{6}")), String.valueOf(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member")
                    .query(Long.class)
                    .single()))).containsExactly("true", "0");
        }

        @Test
        @DisplayName("표시 이름이나 주석으로 꾸며 실제 받는 사람이 달라지는 주소는 400이고 메일이 나가지 않는다")
        void requestSignupCode_decoratedAddress_isRejectedWithoutMail() {
            // Given
            String victim = MemberFixtures.email("victim");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse named = browser.postJson(SIGNUP_CODE, "{\"email\":" + MemberFixtures.json("1<"
                    + victim + ">") + "}");
            MockHttpServletResponse commented = browser.postJson(SIGNUP_CODE, "{\"email\":" + MemberFixtures.json(
                    "(3)" + victim) + "}");

            // Then
            assertThat(List.of(named.getStatus(), commented.getStatus(), mails.all()
                    .size())).containsExactly(400, 400, 0);
        }

        @Test
        @DisplayName("이미 가입된 주소면 응답은 같고(204) 코드 대신 이미 가입됐다는 안내가 그 주소로 간다")
        void requestSignupCode_existingEmail_answersSameAndSendsNotice() {
            // Given
            String email = MemberFixtures.email("kim");
            MemberFixtures.activeMember(admins, mails, email, "김회원");
            mails.clear();
            AdminBrowser other = admins.newBrowser();

            // When
            MockHttpServletResponse response = other.postJson(SIGNUP_CODE, "{\"email\":" + MemberFixtures.json(email)
                    + "}");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), mails.lastTo(email)
                    .text()
                    .contains("이미 가입된 주소입니다. 로그인하시거나 로그인 화면의 \"비밀번호 찾기\""))).containsExactly("204", true);
        }

        @Test
        @DisplayName("이미 가입된 주소로 간 안내에는 인증 코드가 없다")
        void requestSignupCode_existingEmail_noticeHasNoCode() {
            // Given
            String email = MemberFixtures.email("kim-nocode");
            MemberFixtures.activeMember(admins, mails, email, "김회원");
            mails.clear();

            // When
            admins.newBrowser()
                    .postJson(SIGNUP_CODE, "{\"email\":" + MemberFixtures.json(email) + "}");

            // Then
            assertThat(mails.lastTo(email)
                    .text()).doesNotContainPattern("\\d{6}(?!\\d)");
        }

        @Test
        @DisplayName("한 주소로는 한 시간에 다섯 번까지만 보내고 여섯 번째는 429다")
        void requestSignupCode_sixthWithinHour_isThrottled() {
            // Given
            String email = MemberFixtures.email("many");
            for (int request = 0; request < 5; request++) {
                MemberFixtures.requestSignupCode(admins.newBrowser(), mails, email);
            }

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(SIGNUP_CODE, "{\"email\":" + MemberFixtures.json(email) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("한 시간 한도가 다시 열려도 하루에 서른 번을 넘으면 429다")
        void requestSignupCode_thirtyFirstWithinDay_isThrottled() {
            // Given
            String email = MemberFixtures.email("daily");
            for (int request = 0; request < 30; request++) {
                if (request > 0 && request % 5 == 0) {
                    clock.advance(Duration.ofMinutes(61));
                }
                MemberFixtures.requestSignupCode(admins.newBrowser(), mails, email);
            }
            clock.advance(Duration.ofMinutes(61));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(SIGNUP_CODE, "{\"email\":" + MemberFixtures.json(email) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("CSRF 토큰 없이 보낸 코드 요청은 거부된다")
        void requestSignupCode_withoutCsrfToken_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(MockMvcRequestBuilders.post(SIGNUP_CODE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":" + MemberFixtures.json(MemberFixtures.email("csrf")) + "}"));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("verifySignupCode 테스트")
    class VerifySignupCodeTest {

        @Test
        @DisplayName("메일의 코드를 같은 브라우저에서 보내면 200과 확인한 주소가 온다")
        void verifySignupCode_rightCodeSameBrowser_returnsEmail() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("lee");
            String code = MemberFixtures.requestSignupCode(browser, mails, email);

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, code);

            // Then
            assertThat(browser.json(response)
                    .get("email")
                    .asString()).isEqualTo(email);
        }

        @Test
        @DisplayName("다른 브라우저(세션)에서는 맞는 코드도 쓸 수 없다(400 code-expired)")
        void verifySignupCode_otherBrowser_isExpired() {
            // Given
            String email = MemberFixtures.email("other-session");
            String code = MemberFixtures.requestSignupCode(admins.newBrowser(), mails, email);
            AdminBrowser other = admins.newBrowser();

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(other, code);

            // Then
            assertThat(other.json(response)
                    .get("code")
                    .asString()).isEqualTo("code-expired");
        }

        @Test
        @DisplayName("틀린 코드는 400 code-invalid와 남은 입력 수다")
        void verifySignupCode_wrongCode_returnsAttemptsLeft() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String code = MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("wrong"));

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, otherCode(code));

            // Then
            JsonNode problem = browser.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), problem.get("code")
                    .asString(),
                    String.valueOf(problem.get("attemptsLeft")
                            .asInt())))
                    .containsExactly("400", "code-invalid", "4");
        }

        @Test
        @DisplayName("다섯 번 틀리면 그 코드는 맞는 값이어도 쓸 수 없다")
        void verifySignupCode_afterFiveWrong_rightCodeIsExpired() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String code = MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("five"));
            for (int attempt = 0; attempt < 5; attempt++) {
                MemberFixtures.verifySignupCode(browser, otherCode(code));
            }

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, code);

            // Then
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("code-expired");
        }

        @Test
        @DisplayName("10분이 지난 코드는 쓸 수 없다")
        void verifySignupCode_afterTenMinutes_isExpired() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String code = MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("late"));
            clock.advance(Duration.ofMinutes(10)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, code);

            // Then
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("code-expired");
        }

        @Test
        @DisplayName("새 코드를 요청하면 앞 코드는 쓸 수 없다")
        void verifySignupCode_previousCodeAfterNewRequest_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("again");
            String first = MemberFixtures.requestSignupCode(browser, mails, email);
            String second = MemberFixtures.requestSignupCode(browser, mails, email);

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, first);

            // Then
            assertThat(response.getStatus()).isEqualTo(first.equals(second) ? 200 : 400);
        }

        @Test
        @DisplayName("코드는 DB에 원문으로 남지 않는다")
        void verifySignupCode_storedCode_isHashedOnly() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String code = MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("hashed"));

            // When
            String stored = MemberFixtures.superuser()
                    .sql("SELECT code_hash FROM kasl.member_email_code")
                    .query(String.class)
                    .single();

            // Then
            assertThat(stored).hasSize(64)
                    .doesNotContain(code);
        }

        private static String otherCode(String code) {
            return code.equals("000000") ? "111111" : "000000";
        }
    }

    @Nested
    @DisplayName("extendSignup 테스트")
    class ExtendSignupTest {

        private MockHttpServletResponse extend(AdminBrowser browser) {
            return browser.postJson(SIGNUP_EXTEND, "{}");
        }

        private AdminBrowser verified(String name) {
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email(name));
            return browser;
        }

        @Test
        @DisplayName("코드를 맞히면 가입을 마쳐야 하는 기한(30분)과 남은 연장 수가 함께 온다")
        void verifySignupCode_rightCode_returnsDeadline() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String code = MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("deadline"));

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, code);

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(body.get("expiresInSeconds")
                    .asInt(),
                    body.get("extensionsLeft")
                            .asInt()))
                    .containsExactly(1800, 10);
        }

        @Test
        @DisplayName("늘리면 확인된 상태의 기한이 지금부터 30분이 되고 남은 연장 수가 하나 준다")
        void extendSignup_beforeExpiry_returnsNewExpiry() {
            // Given
            AdminBrowser browser = verified("verified-extend");
            clock.advance(Duration.ofMinutes(28));

            // When
            MockHttpServletResponse response = extend(browser);

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(response.getStatus(), body.get("expiresInSeconds")
                    .asInt(),
                    body.get("extensionsLeft")
                            .asInt()))
                    .containsExactly(200, 1800, 9);
        }

        @Test
        @DisplayName("늘린 뒤에는 처음 기한(30분)이 지나도 가입을 마칠 수 있다")
        void extendSignup_afterOriginalExpiry_signUpWorks() {
            // Given
            AdminBrowser browser = verified("verified-late");
            clock.advance(Duration.ofMinutes(28));
            extend(browser);
            clock.advance(Duration.ofMinutes(28));

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, MemberFixtures.signUpBody("늦은가입"));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("늘리지 않으면 30분 뒤의 가입은 409 verification-required다")
        void signUp_withoutExtensionAfterDeadline_isRejected() {
            // Given
            AdminBrowser browser = verified("verified-expired");
            clock.advance(Duration.ofMinutes(31));

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, MemberFixtures.signUpBody("지각"));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("409 verification-required");
        }

        @Test
        @DisplayName("열 번 늘린 뒤의 열한 번째는 409 code-extension-limit다")
        void extendSignup_eleventhTime_isRefused() {
            // Given
            AdminBrowser browser = verified("verified-many");
            for (int count = 0; count < 10; count++) {
                clock.advance(Duration.ofMinutes(1));
                assertThat(extend(browser).getStatus()).as("%d번째 연장", count + 1)
                        .isEqualTo(200);
            }
            clock.advance(Duration.ofMinutes(1));

            // When
            MockHttpServletResponse response = extend(browser);

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("409 code-extension-limit");
        }

        @Test
        @DisplayName("늘린 기한은 코드를 맞힌 때부터 300분(30분의 10배)을 넘지 않는다")
        void extendSignup_nearMaxLifetime_isCapped() {
            // Given
            AdminBrowser browser = verified("verified-cap");
            for (int count = 0; count < 9; count++) {
                clock.advance(Duration.ofMinutes(29));
                extend(browser);
            }
            clock.advance(Duration.ofMinutes(29));

            // When
            int secondsLeft = browser.json(extend(browser))
                    .get("expiresInSeconds")
                    .asInt();

            // Then: 맞힌 때부터 290분이 지났으므로 남은 것은 10분이다
            assertThat(secondsLeft).isEqualTo(600);
        }

        @Test
        @DisplayName("기한이 지난 뒤나 코드를 맞히지 않은 브라우저의 연장은 409 verification-required다")
        void extendSignup_expiredOrUnverified_isRejected() {
            // Given
            AdminBrowser expired = verified("verified-gone");
            clock.advance(Duration.ofMinutes(31));
            AdminBrowser unverified = admins.newBrowser();
            MemberFixtures.requestSignupCode(unverified, mails, MemberFixtures.email("verified-not"));

            // When
            MockHttpServletResponse late = extend(expired);
            MockHttpServletResponse early = extend(unverified);

            // Then
            assertThat(List.of(late.getStatus() + " " + expired.json(late)
                    .get("code")
                    .asString(),
                    early.getStatus() + " " + unverified.json(early)
                            .get("code")
                            .asString()))
                    .containsExactly("409 verification-required", "409 verification-required");
        }

        @Test
        @DisplayName("다른 브라우저는 남의 확인된 상태를 늘리지 못한다")
        void extendSignup_otherBrowser_isRejected() {
            // Given
            verified("verified-owner");
            AdminBrowser other = admins.newBrowser();

            // When
            MockHttpServletResponse response = extend(other);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("CSRF 토큰 없이 보낸 연장 요청은 거부된다")
        void extendSignup_withoutCsrfToken_isRejected() {
            // Given
            AdminBrowser browser = verified("verified-csrf");

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(MockMvcRequestBuilders.post(SIGNUP_EXTEND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("extendSignupCode 테스트")
    class ExtendSignupCodeTest {

        private MockHttpServletResponse extend(AdminBrowser browser) {
            return browser.postJson(SIGNUP_CODE_EXTEND, "{}");
        }

        @Test
        @DisplayName("연장하면 같은 코드의 기한이 지금부터 10분이 되고 남은 연장 수가 하나 준다")
        void extendSignupCode_beforeExpiry_returnsNewExpiry() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("extend"));
            clock.advance(Duration.ofMinutes(9));

            // When
            MockHttpServletResponse response = extend(browser);

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(response.getStatus(), body.get("expiresInSeconds")
                    .asInt(),
                    body.get("extensionsLeft")
                            .asInt()))
                    .containsExactly(200, 600, 9);
        }

        @Test
        @DisplayName("연장한 코드는 처음 기한(10분)이 지나도 늘린 기한 안에는 맞힐 수 있다")
        void extendSignupCode_afterOriginalExpiry_sameCodeStillWorks() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("extend-use");
            String code = MemberFixtures.requestSignupCode(browser, mails, email);
            clock.advance(Duration.ofMinutes(9));
            extend(browser);
            clock.advance(Duration.ofMinutes(9));

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, code);

            // Then
            assertThat(browser.json(response)
                    .get("email")
                    .asString()).isEqualTo(email);
        }

        @Test
        @DisplayName("연장은 코드를 새로 만들거나 메일로 다시 보내지 않는다")
        void extendSignupCode_sendsNoMail() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("extend-mail");
            MemberFixtures.requestSignupCode(browser, mails, email);
            clock.advance(Duration.ofMinutes(5));

            // When
            extend(browser);

            // Then
            assertThat(mails.to(email)).hasSize(1);
        }

        @Test
        @DisplayName("받자마자 연장해도 기한이 늦춰지지 않으므로 연장 수를 쓰지 않는다")
        void extendSignupCode_rightAfterIssue_doesNotCount() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("extend-early"));

            // When
            MockHttpServletResponse response = extend(browser);

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(body.get("expiresInSeconds")
                    .asInt(),
                    body.get("extensionsLeft")
                            .asInt()))
                    .containsExactly(600, 10);
        }

        @Test
        @DisplayName("한 코드에 열 번까지 연장하고 열한 번째는 409 code-extension-limit이다")
        void extendSignupCode_eleventhTime_isRefused() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("extend-limit"));
            for (int count = 0; count < 10; count++) {
                clock.advance(Duration.ofMinutes(5));
                assertThat(extend(browser).getStatus()).as("%d번째 연장", count + 1)
                        .isEqualTo(200);
            }
            clock.advance(Duration.ofMinutes(5));

            // When
            MockHttpServletResponse response = extend(browser);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("409", "code-extension-limit");
        }

        @Test
        @DisplayName("연장해도 코드의 수명은 처음 보낸 때부터 100분(10배)을 넘지 않는다")
        void extendSignupCode_nearMaxLifetime_isCappedAtTenTimes() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("extend-cap"));
            // 기한 1초 전마다 연장하면 아홉 번째 연장 뒤의 기한은 처음부터 100분 - 9초다
            clock.advance(Duration.ofMinutes(10)
                    .minusSeconds(1));
            for (int count = 0; count < 9; count++) {
                extend(browser);
                clock.advance(Duration.ofMinutes(10)
                        .minusSeconds(1));
            }

            // When
            MockHttpServletResponse response = extend(browser);

            // Then
            // 지금은 처음부터 100분 - 10초이므로 남은 시간은 10분이 아니라 10초다
            assertThat(browser.json(response)
                    .get("expiresInSeconds")
                    .asInt()).isEqualTo(10);
        }

        @Test
        @DisplayName("기한이 지난 코드는 연장할 수 없다(400 code-expired)")
        void extendSignupCode_afterExpiry_isExpired() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("extend-late"));
            clock.advance(Duration.ofMinutes(10));

            // When
            MockHttpServletResponse response = extend(browser);

            // Then
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("code-expired");
        }

        @Test
        @DisplayName("다른 브라우저(세션)에서는 연장할 수 없다(400 code-expired)")
        void extendSignupCode_otherBrowser_isExpired() {
            // Given
            MemberFixtures.requestSignupCode(admins.newBrowser(), mails, MemberFixtures.email("extend-other"));
            AdminBrowser other = admins.newBrowser();

            // When
            MockHttpServletResponse response = extend(other);

            // Then
            assertThat(other.json(response)
                    .get("code")
                    .asString()).isEqualTo("code-expired");
        }

        @Test
        @DisplayName("연장해도 틀린 입력의 수는 그대로다: 네 번 틀린 뒤 연장하고 한 번 더 틀리면 코드를 쓸 수 없다")
        void extendSignupCode_keepsWrongAttempts() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String code = MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("extend-attempts"));
            for (int attempt = 0; attempt < 4; attempt++) {
                MemberFixtures.verifySignupCode(browser, otherCode(code));
            }
            clock.advance(Duration.ofMinutes(5));
            extend(browser);
            MemberFixtures.verifySignupCode(browser, otherCode(code));

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, code);

            // Then
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("code-expired");
        }

        @Test
        @DisplayName("한 브라우저의 연장 요청은 10분에 20번까지이고 스물한 번째는 429다")
        void extendSignupCode_twentyFirstWithinWindow_isThrottled() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("extend-throttle"));
            for (int count = 0; count < 20; count++) {
                extend(browser);
            }

            // When
            MockHttpServletResponse response = extend(browser);

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("CSRF 토큰 없이 보낸 연장 요청은 거부된다")
        void extendSignupCode_withoutCsrfToken_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("extend-csrf"));

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(MockMvcRequestBuilders.post(
                    SIGNUP_CODE_EXTEND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        private static String otherCode(String code) {
            return code.equals("000000") ? "111111" : "000000";
        }
    }

    @Nested
    @DisplayName("가입된 주소의 가짜 코드 테스트")
    class RegisteredEmailDecoyTest {

        /** 코드 행의 HMAC 용도. {@code MemberEmailCodes}의 값과 같다. */
        private static final String CODE_HASH_PURPOSE = "email-code";

        @Autowired
        private MemberIpHasher hasher;

        private AdminBrowser requestFor(String email) {
            AdminBrowser browser = admins.newBrowser();
            MockHttpServletResponse response = browser.postJson(SIGNUP_CODE, "{\"email\":" + MemberFixtures.json(email)
                    + "}");
            assertThat(response.getStatus()).as("가입 코드 요청의 상태 코드")
                    .isEqualTo(204);
            return browser;
        }

        private String registered(String name) {
            String email = MemberFixtures.email(name);
            MemberFixtures.activeMember(admins, mails, email, "가입 회원");
            mails.clear();
            return email;
        }

        /** 상태 코드와 문제 응답의 본문. */
        private String answer(AdminBrowser browser, MockHttpServletResponse response) {
            return response.getStatus() + " " + browser.json(response);
        }

        @Test
        @DisplayName("틀린 코드의 응답(400 code-invalid와 남은 입력 수)이 가입 여부와 관계없이 같다")
        void verifySignupCode_wrongCode_sameForRegisteredAndNew() {
            // Given
            String freshEmail = MemberFixtures.email("decoy-new");
            String takenEmail = registered("decoy-taken");
            AdminBrowser fresh = requestFor(freshEmail);
            AdminBrowser taken = requestFor(takenEmail);
            // 넣을 틀린 값(000000~000005)이 우연히 맞지 않게 두 코드를 모두 그 밖의 값으로 둔다
            setCode(freshEmail, "999999");
            setCode(takenEmail, "999999");

            // When
            List<String> freshAnswers = new ArrayList<>();
            List<String> takenAnswers = new ArrayList<>();
            for (int attempt = 0; attempt < 6; attempt++) {
                String wrong = String.format(Locale.ROOT, "%06d", attempt);
                freshAnswers.add(answer(fresh, MemberFixtures.verifySignupCode(fresh, wrong)));
                takenAnswers.add(answer(taken, MemberFixtures.verifySignupCode(taken, wrong)));
            }

            // Then
            assertThat(takenAnswers).containsExactlyElementsOf(freshAnswers)
                    .first()
                    .asString()
                    .contains("code-invalid", "\"attemptsLeft\":4");
        }

        @Test
        @DisplayName("연장의 응답(기한·남은 연장 수, 다 쓴 뒤의 409)이 가입 여부와 관계없이 같다")
        void extendSignupCode_sameForRegisteredAndNew() {
            // Given
            AdminBrowser fresh = requestFor(MemberFixtures.email("decoy-extend-new"));
            AdminBrowser taken = requestFor(registered("decoy-extend-taken"));

            // When
            List<String> freshAnswers = new ArrayList<>();
            List<String> takenAnswers = new ArrayList<>();
            for (int count = 0; count < 11; count++) {
                clock.advance(Duration.ofMinutes(9));
                freshAnswers.add(answer(fresh, fresh.postJson(SIGNUP_CODE_EXTEND, "{}")));
                takenAnswers.add(answer(taken, taken.postJson(SIGNUP_CODE_EXTEND, "{}")));
            }

            // Then
            assertThat(takenAnswers).containsExactlyElementsOf(freshAnswers)
                    .first()
                    .asString()
                    .startsWith("200 ")
                    .contains("\"extensionsLeft\":9");
        }

        @Test
        @DisplayName("가입된 주소에는 코드 없이 이미 가입됐다는 안내만 간다")
        void requestSignupCode_registered_sendsNoticeOnly() {
            // Given
            String email = registered("decoy-mail");

            // When
            requestFor(email);

            // Then
            assertThat(List.of(String.valueOf(mails.to(email)
                    .size()), String.valueOf(
                            mails.lastTo(email)
                                    .text()
                                    .contains("이미 가입된 주소입니다"))))
                    .containsExactly("1", "true");
        }

        @Test
        @DisplayName("가짜 코드를 맞혀도 409 email-taken이고 계정이 새로 생기거나 바뀌지 않는다")
        void verifySignupCode_decoyMatched_createsNothing() {
            // Given
            String email = registered("decoy-match");
            AdminBrowser attacker = requestFor(email);
            // 메일로 가지 않는 가짜 코드를 테스트에서만 아는 값으로 바꾼다(백만 분의 일로 맞힌 경우)
            setCode(email, "123456");
            String before = MemberFixtures.superuser()
                    .sql("SELECT count(*) || ' ' || max(nickname) FROM kasl.member")
                    .query(String.class)
                    .single();

            // When
            MockHttpServletResponse verified = MemberFixtures.verifySignupCode(attacker, "123456");
            MockHttpServletResponse signedUp = attacker.postJson(SIGNUP, MemberFixtures.signUpBody("가로채기"));

            // Then
            String after = MemberFixtures.superuser()
                    .sql("SELECT count(*) || ' ' || max(nickname) FROM kasl.member")
                    .query(String.class)
                    .single();
            assertThat(List.of(String.valueOf(verified.getStatus()), attacker.json(verified)
                    .get("code")
                    .asString(), String.valueOf(signedUp.getStatus()), after)).containsExactly("409", "email-taken",
                            "409", before);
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

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @ParameterizedTest
        @ValueSource(strings = {"관리자", "관 리 자", "ａｄｍｉｎ", "데모재단"})
        @DisplayName("관리자로 보이는 말이나 사이트 이름은 닉네임으로 가입할 수 없고, 닉네임을 바꾸면 이어서 가입한다")
        void signUp_reservedNickname_isRejected(String nickname) {
            // Given
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단", SettingChange.withoutReason());
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email("reserved-nick"));

            // When
            MockHttpServletResponse refused = browser.postJson(SIGNUP, MemberFixtures.signUpBody(nickname));
            MockHttpServletResponse accepted = browser.postJson(SIGNUP, MemberFixtures.signUpBody("데모재단 팬"));
            MemberFixtures.clearSiteName(settings);

            // Then
            assertThat(refused.getStatus() + " " + browser.json(refused)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString() + " " + accepted.getStatus()).isEqualTo("400 nickname 200");
        }

        @Test
        @DisplayName("닉네임이 막히면 걸린 낱말을 오류로 알리고, 그 낱말이 다른 영문 낱말의 일부이면 가입된다")
        void signUp_latinReservedWord_namesWordAndIgnoresPartOfAnotherWord() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email("latin-nick"));

            // When
            MockHttpServletResponse refused = browser.postJson(SIGNUP, MemberFixtures.signUpBody("admin2"));
            MockHttpServletResponse accepted = browser.postJson(SIGNUP, MemberFixtures.signUpBody("badminton"));

            // Then
            assertThat(browser.json(refused)
                    .path("errors")
                    .path(0)
                    .path("message")
                    .asString()).startsWith("닉네임에 사용할 수 없는 말이 들어 있습니다: admin.");
            assertThat(List.of(refused.getStatus(), accepted.getStatus())).containsExactly(400, 200);
        }

        @Test
        @DisplayName("코드로 확인한 브라우저에서 정보를 보내면 바로 활성 계정이 생긴다(open)")
        void signUp_afterVerification_createsActiveMember() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("park-new");

            // When
            String status = MemberFixtures.signUpAndVerify(browser, mails, email, "박새내기");

            // Then
            assertThat(status).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("코드로 확인하지 않은 브라우저의 가입은 409 verification-required이고 아무것도 저장하지 않는다")
        void signUp_withoutVerification_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, MemberFixtures.signUpBody("확인 없음"));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("409", "verification-required");
        }

        @Test
        @DisplayName("코드를 받기만 하고 맞히지 않았으면 가입할 수 없다")
        void signUp_codeRequestedButNotVerified_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("unverified"));

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, MemberFixtures.signUpBody("맞히지 않음"));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("확인한 지 30분이 지나면 가입할 수 없다")
        void signUp_thirtyMinutesAfterVerification_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email("slow"));
            clock.advance(Duration.ofMinutes(30)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, MemberFixtures.signUpBody("늦은 가입"));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("한 번 가입을 마친 확인은 다시 쓸 수 없다(같은 브라우저의 두 번째 가입은 409)")
        void signUp_twiceWithOneVerification_secondIsRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.signUpAndVerify(browser, mails, MemberFixtures.email("once"), "한 번");

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, MemberFixtures.signUpBody("두 번"));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("남이 피해자 주소로 코드를 요청해도 계정은 생기지 않는다: 확인 대기 계정이 없어 선점이 안 된다")
        void signUp_attackerRequestsVictimEmail_createsNothing() {
            // Given
            String victim = MemberFixtures.email("victim");
            AdminBrowser attacker = admins.newBrowser();
            attacker.postJson(SIGNUP_CODE, "{\"email\":" + MemberFixtures.json(victim) + "}");

            // When
            MockHttpServletResponse response = attacker.postJson(SIGNUP, MemberFixtures.signUpBody("가로채기"));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member")
                    .query(Long.class)
                    .single()))).containsExactly("409", "0");
        }

        @Test
        @DisplayName("만 14세 미만이라고 답하면 403이고 아무것도 저장하지 않는다")
        void signUp_under14_isRejectedAndStoresNothing() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email("child"));

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, "{\"password\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"nickname\":\"어린이\",\"ageOver14\":false,\"termsVersion\":1}");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString(),
                    String.valueOf(MemberFixtures.superuser()
                            .sql("SELECT count(*) FROM kasl.member")
                            .query(Long.class)
                            .single())))
                    .containsExactly("403", "under-14-not-allowed", "0");
        }

        @Test
        @DisplayName("규칙을 어긴 비밀번호는 400이고 필드 password의 오류로 알린다. 확인은 그대로라 고쳐서 다시 보낼 수 있다")
        void signUp_weakPassword_isRejectedWithFieldError() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email("weak"));
            MockHttpServletResponse weak = browser.postJson(SIGNUP,
                    "{\"password\":\"short-pw-1\",\"nickname\":\"약한 비밀번호\",\"ageOver14\":true,\"termsVersion\":1}");

            // When
            MockHttpServletResponse retry = browser.postJson(SIGNUP, MemberFixtures.signUpBody("고친 비밀번호"));

            // Then
            assertThat(List.of(browser.json(weak)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString(), String.valueOf(retry.getStatus()))).containsExactly("password", "200");
        }

        @Test
        @DisplayName("코드 메일에는 사이트 이름 말고 신청자가 쓴 글이 없다(이 단계에서는 이메일만 받는다)")
        void requestSignupCode_mail_hasNoRequesterText() {
            // Given
            String email = MemberFixtures.email("nick-mail");

            // When
            MemberFixtures.requestSignupCode(admins.newBrowser(), mails, email);

            // Then
            assertThat(mails.lastTo(email)
                    .text()).doesNotContain("member-nick-mail");
        }
    }

    @Nested
    @DisplayName("login 테스트")
    class LoginTest {

        @Test
        @DisplayName("이메일과 비밀번호로 로그인하면 내 정보가 오고 회원 세션 쿠키가 내려온다")
        void login_correctPassword_returnsMeAndSetsMemberCookie() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("park");
            MemberFixtures.signUpAndVerify(browser, mails, email, "박회원");

            // When
            MockHttpServletResponse response = browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD));

            // Then
            JsonNode me = browser.json(response);
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(me.get("email")
                    .asString()).isEqualTo(email);
            assertThat(response.getHeader("Set-Cookie")).contains("KASL-MEMBER=")
                    .contains("HttpOnly")
                    .contains("SameSite=Lax")
                    .contains("Path=/")
                    .doesNotContain("Max-Age");
        }

        @Test
        @DisplayName("틀린 비밀번호와 없는 주소는 같은 응답(401 login-failed)이다")
        void login_wrongPasswordAndUnknownEmail_answerTheSame() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("same");
            MemberFixtures.signUpAndVerify(browser, mails, email, "같은 응답");

            // When
            MockHttpServletResponse wrong = browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.OTHER_PASSWORD));
            MockHttpServletResponse unknown = browser.postJson(LOGIN, MemberFixtures.loginBody(MemberFixtures.email(
                    "nobody"), MemberFixtures.PASSWORD));

            // Then
            assertThat(wrong.getStatus()).isEqualTo(401);
            assertThat(browser.json(wrong)
                    .get("code")
                    .asString()).isEqualTo("login-failed");
            assertThat(browser.json(unknown)
                    .get("detail")).isEqualTo(browser.json(wrong)
                            .get("detail"));
        }

        @Test
        @DisplayName("5회 실패하면 잠겨서 맞는 비밀번호로도 로그인할 수 없고, 잠금 알림 메일이 간다")
        void login_fiveFailures_locksAccountAndNotifies() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("lock");
            MemberFixtures.signUpAndVerify(browser, mails, email, "잠금");
            for (int attempt = 0; attempt < 5; attempt++) {
                browser.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.OTHER_PASSWORD));
            }

            // When
            MockHttpServletResponse response = browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD));
            outbox.deliverPending();

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(mails.lastTo(email)
                    .subject()).contains("잠겼습니다");
        }

        @Test
        @DisplayName("잠금 알림 메일은 비밀번호가 새어 나갔다고 하지 않고, 변경되지도 로그인되지도 않았다고 알린다")
        void login_fiveFailures_mailExplainsLock() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("lock-mail");
            MemberFixtures.signUpAndVerify(browser, mails, email, "잠금 안내");

            // When
            for (int attempt = 0; attempt < 5; attempt++) {
                browser.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.OTHER_PASSWORD));
            }
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .text()).contains("비밀번호는 변경되지 않았고 로그인도 되지 않았습니다")
                    .doesNotContain("비밀번호를 바로 다시 설정해 주세요");
        }

        @Test
        @DisplayName("틀린 비밀번호 15개를 동시에 보내도 해시 비교까지 가는 것(bad-password 기록)은 한도(5) 이하이고 나머지는 잠김으로 기록된다")
        void login_concurrentWrongPasswords_comparesAtMostLimit() throws Exception {
            // Given
            String email = MemberFixtures.email("race");
            MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, "동시 잠금");
            int requests = 15;
            List<AdminBrowser> browsers = new ArrayList<>();
            for (int index = 0; index < requests; index++) {
                browsers.add(admins.newBrowser());
            }
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(requests);
            List<Future<Integer>> results = new ArrayList<>();

            // When
            try {
                for (int index = 0; index < requests; index++) {
                    AdminBrowser browser = browsers.get(index);
                    String body = MemberFixtures.loginBody(email, "Wrong-Password-" + index + "-Lantern");
                    results.add(pool.submit(() -> {
                        start.await();
                        return browser.postJson(LOGIN, body)
                                .getStatus();
                    }));
                }
                start.countDown();
                for (Future<Integer> result : results) {
                    result.get(60, TimeUnit.SECONDS);
                }
            } finally {
                pool.shutdownNow();
            }

            // Then
            Integer compared = MemberFixtures.superuser()
                    .sql("""
                            SELECT count(*) FROM kasl_audit.audit_log
                             WHERE action = 'member.login.failure' AND detail->>'reason' = 'bad-password'
                            """)
                    .query(Integer.class)
                    .single();
            assertThat(compared).isLessThanOrEqualTo(5);
        }

        @Test
        @DisplayName("잠긴 뒤 30분이 지나면 다시 로그인할 수 있다")
        void login_afterLockDuration_succeedsAgain() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("unlock");
            MemberFixtures.signUpAndVerify(browser, mails, email, "잠금 해제");
            for (int attempt = 0; attempt < 5; attempt++) {
                browser.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.OTHER_PASSWORD));
            }
            clock.advance(Duration.ofMinutes(30)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("로그인 기록에는 이메일이 남지 않고 정보주체 참조만 남는다")
        void login_success_recordsAuditWithoutEmail() {
            // Given
            String email = MemberFixtures.email("audit");
            MemberFixtures.activeMember(admins, mails, email, "감사 기록");

            // When
            String row = MemberFixtures.superuser()
                    .sql("""
                            SELECT actor_type || '|' || subject_ref || '|' || coalesce(actor_name, '') || '|' || coalesce(detail::text, '')
                              FROM kasl_audit.audit_log WHERE action = 'member.login'
                            """)
                    .query(String.class)
                    .single();

            // Then
            assertThat(row).startsWith("MEMBER|member:" + MemberFixtures.memberId(email) + "||")
                    .doesNotContain("example.org");
        }
    }
}
