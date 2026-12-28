package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.internal.MemberTokens;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 로그인 유지를 끈 사이트 ({@code kasl.member.keep-login.enabled=false}): 로그인 요청의 {@code keepLogin}은 무시하고, 끄기 전에 받은 쿠키로는 세션을 열지
 * 않고 지우며, 기기 목록 API는 없고, 남은 행은 정리 작업이 지운다.
 */
// 로그인 잠금 시간도 기본값(30분)과 다르게 둔다: 화면의 로그인 실패 안내가 설정값을 받는지 함께 본다
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.member.keep-login.enabled=false",
        "kasl.member.login-lock-duration=45m"})
class MemberKeepLoginDisabledTest {

    private static final String ME = "/api/member/me";

    private static final String KEEP_COOKIE = "KASL-MEMBER-KEEP";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberJobs jobs;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    /** 가입만 마친 회원(로그인한 브라우저는 버린다). */
    private String createMember(String name) {
        String email = MemberFixtures.email(name);
        MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, name);
        return email;
    }

    /** 로그인 유지를 끄기 전에 만든 로그인 유지 행과 그 쿠키 값("시리즈.토큰"). */
    private static String createLeftoverKeepLogin(long memberId, String series) {
        String token = series + "-token";
        MemberFixtures.superuser()
                .sql("""
                        INSERT INTO kasl.member_keep_login (member_id, series_hash, token_hash, created_at, last_used_at,
                                                            expires_at)
                        VALUES (:memberId, :series, :token, now(), now(), now() + interval '30 days')
                        """)
                .param("memberId", memberId)
                .param("series", MemberTokens.hash(series))
                .param("token", MemberTokens.hash(token))
                .update();
        return series + "." + token;
    }

    private static long keepLoginRows(long memberId) {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member_keep_login WHERE member_id = :id")
                .param("id", memberId)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("login 테스트")
    class LoginTest {

        @Test
        @DisplayName("keepLogin을 보내도 오류 없이 로그인되고, 로그인 유지 쿠키도 행도 만들지 않는다")
        void login_withKeepLogin_ignoresIt() {
            // Given
            String email = createMember("off-login");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.perform(post("/api/member/auth/login").contentType(
                    MediaType.APPLICATION_JSON)
                    .content("{\"email\":" + MemberFixtures.json(email) + ",\"password\":" + MemberFixtures.json(
                            MemberFixtures.PASSWORD) + ",\"keepLogin\":true}"));

            // Then
            assertThat(List.of(response.getStatus(), String.valueOf(browser.cookie(KEEP_COOKIE)), keepLoginRows(
                    MemberFixtures.memberId(email)))).containsExactly(200, "null", 0L);
        }

        @Test
        @DisplayName("로그인 응답의 세션 상태는 로그인 유지가 꺼져 있다고 알린다")
        void login_withKeepLogin_reportsSessionWithoutKeepLogin() {
            // Given
            String email = createMember("off-state");
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode me = browser.json(browser.perform(post("/api/member/auth/login").contentType(
                    MediaType.APPLICATION_JSON)
                    .content("{\"email\":" + MemberFixtures.json(email) + ",\"password\":" + MemberFixtures.json(
                            MemberFixtures.PASSWORD) + ",\"keepLogin\":true}")));

            // Then
            assertThat(me.path("session")
                    .path("keepLogin")
                    .asBoolean(true)).isFalse();
        }
    }

    @Nested
    @DisplayName("me 테스트")
    class MeTest {

        @Test
        @DisplayName("끄기 전에 받은 로그인 유지 쿠키로는 세션을 열지 않고 쿠키를 지운다")
        void me_withLeftoverKeepCookie_isUnauthorizedAndClearsCookie() {
            // Given
            String email = createMember("off-cookie");
            String cookie = createLeftoverKeepLogin(MemberFixtures.memberId(email), "off-series-a");
            AdminBrowser browser = admins.newBrowser();
            browser.setCookie(KEEP_COOKIE, cookie);

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(List.of(response.getStatus(), String.valueOf(browser.cookie(KEEP_COOKIE)))).containsExactly(
                    401, "null");
        }
    }

    @Nested
    @DisplayName("devices 테스트")
    class DevicesTest {

        @Test
        @DisplayName("기기 목록 API는 404다")
        void devices_whenDisabled_isNotFound() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("off-devices"),
                    "기기 없음");

            // When
            List<Integer> statuses = List.of(member.get(ME + "/devices")
                    .getStatus(),
                    member.delete(ME + "/devices")
                            .getStatus(),
                    member.delete(ME + "/devices/1")
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(404, 404, 404);
        }
    }

    @Nested
    @DisplayName("signupOptions 테스트")
    class SignupOptionsTest {

        @Test
        @DisplayName("화면에 로그인 유지가 꺼져 있다고 알린다")
        void signupOptions_whenDisabled_reportsKeepLoginDisabled() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode options = browser.json(browser.get("/api/member/auth/signup-options"));

            // Then
            assertThat(options.path("keepLoginEnabled")
                    .asBoolean(true)).isFalse();
        }

        @Test
        @DisplayName("로그인 잠금 시간을 설정값 그대로 분으로 알린다")
        void signupOptions_reportsConfiguredLoginLockMinutes() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode options = browser.json(browser.get("/api/member/auth/signup-options"));

            // Then
            assertThat(options.path("loginLockMinutes")
                    .asInt()).isEqualTo(45);
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("정리 작업이 기한이 남은 로그인 유지까지 모두 지우고 한 번 기록한다")
        void purgeExpired_whenDisabled_removesAllKeepLoginsAndAudits() {
            // Given
            long memberId = MemberFixtures.memberId(createMember("off-purge"));
            createLeftoverKeepLogin(memberId, "off-series-b");
            createLeftoverKeepLogin(memberId, "off-series-c");

            // When
            jobs.purgeExpired();

            // Then
            String audit = MemberFixtures.superuser()
                    .sql("""
                            SELECT (detail ->> 'scope') || ':' || (detail ->> 'count') FROM kasl_audit.audit_log
                             WHERE action = 'member.keep-login.end' ORDER BY id DESC LIMIT 1
                            """)
                    .query(String.class)
                    .single();
            assertThat(List.of(String.valueOf(keepLoginRows(memberId)), audit)).containsExactly("0", "disabled:2");
        }
    }
}
