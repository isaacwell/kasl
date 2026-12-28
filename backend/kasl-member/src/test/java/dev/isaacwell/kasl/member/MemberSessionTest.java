package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원 세션: 관리자 세션과의 분리, 비활동 60분 만료, 활동 신호, 로그아웃.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberSessionTest {

    private static final String ME = "/api/member/me";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    @Nested
    @DisplayName("회원 API의 접근 규칙 테스트")
    class AccessTest {

        @Test
        @DisplayName("로그인하지 않고 부른 /api/member/me는 401이다")
        void me_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("회원 세션으로는 관리자 API를 부를 수 없다")
        void adminApi_withMemberSession_isUnauthorized() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("only"), "회원만");

            // When
            MockHttpServletResponse response = member.get("/api/admin/auth/me");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("관리자 세션으로는 회원 API를 부를 수 없고, 권한 없음(403)이 아니라 로그인이 필요하다(401)고 답한다")
        void memberApi_withAdminSession_isUnauthorized() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("회원 모듈이 열지 않은 /api/member 주소의 쓰기 요청은 로그인 없이 통과하지 못한다")
        void memberApi_unknownWritePath_isNotOpen() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson("/api/member/auth/unknown", "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("비활동 만료 테스트")
    class IdleTimeoutTest {

        @Test
        @DisplayName("60분 동안 활동이 없으면 세션이 끝난다")
        void me_afterSixtyIdleMinutes_isUnauthorized() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("idle"), "비활동");
            clock.advance(Duration.ofMinutes(60));

            // When
            MockHttpServletResponse response = member.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("조회 요청은 세션을 늘리지 않는다")
        void me_readRequests_doNotExtendSession() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("read"), "조회만");
            clock.advance(Duration.ofMinutes(40));
            member.get(ME);
            clock.advance(Duration.ofMinutes(25));

            // When
            MockHttpServletResponse response = member.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("활동 신호를 보내면 그때부터 다시 60분이다")
        void keepalive_extendsSession() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("alive"), "활동");
            clock.advance(Duration.ofMinutes(40));
            member.post(ME + "/keepalive");
            clock.advance(Duration.ofMinutes(25));

            // When
            MockHttpServletResponse response = member.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("CSRF 토큰이 먼저 끝난 요청 테스트")
    class CsrfExpiredFirstTest {

        private static final String KEEPALIVE = ME + "/keepalive";

        private static final String KEEP_COOKIE = "KASL-MEMBER-KEEP";

        private static final String CSRF_TOKEN = "/api/public/csrf-token";

        /** CSRF 토큰이 든 서블릿 세션을 비활동 만료로 끝낸다(회원 로그인보다 먼저 끝난다). */
        private void expireServletSessions() {
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.spring_session SET expiry_time = 0, last_access_time = 0")
                    .update();
        }

        @Test
        @DisplayName("회원 로그인이 살아 있으면 401이 아니라 403 csrf이고, 토큰을 새로 받아 다시 보내면 저장된다")
        void write_withLiveMemberAndExpiredToken_isCsrfRejectedThenSucceeds() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("rested"), "쉬었음");
            expireServletSessions();

            // When
            MockHttpServletResponse rejected = member.post(KEEPALIVE);
            member.get(CSRF_TOKEN);
            MockHttpServletResponse retried = member.post(KEEPALIVE);

            // Then
            assertThat(member.json(rejected)
                    .get("code")
                    .asString()).isEqualTo("csrf");
            assertThat(List.of(rejected.getStatus(), retried.getStatus())).containsExactly(403, 200);
        }

        @Test
        @DisplayName("거부 응답은 새 세션이나 토큰을 내려 주지 않는다(함께 거부된 요청이 새로 받은 토큰의 세션을 덮어쓰지 않게)")
        void write_rejectedForToken_setsNoCookie() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("together"), "함께");
            expireServletSessions();

            // When
            MockHttpServletResponse rejected = member.post(KEEPALIVE);

            // Then
            assertThat(rejected.getHeaders("Set-Cookie")).isEmpty();
        }

        @Test
        @DisplayName("회원 로그인도 함께 끝났으면 401이다")
        void write_withExpiredMemberAndToken_isUnauthorized() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("gone"), "끝났음");
            clock.advance(Duration.ofMinutes(60));
            expireServletSessions();

            // When
            MockHttpServletResponse response = member.post(KEEPALIVE);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("거부된 요청은 회원 로그인의 활동 시각을 갱신하지 않는다")
        void write_rejectedForToken_doesNotExtendSession() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("no-touch"), "그대로");
            clock.advance(Duration.ofMinutes(40));
            expireServletSessions();
            member.post(KEEPALIVE);
            clock.advance(Duration.ofMinutes(25));

            // When
            MockHttpServletResponse response = member.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("로그인 유지 쿠키를 가진 회원은 세션이 끝난 뒤의 첫 저장도 토큰만 새로 받으면 된다")
        void write_withKeepLoginAndExpiredSessions_succeedsAfterNewToken() {
            // Given
            String email = MemberFixtures.email("kept");
            MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, "유지함");
            AdminBrowser member = admins.newBrowser();
            member.postJson("/api/member/auth/login", "{\"email\":" + MemberFixtures.json(email) + ",\"password\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"keepLogin\":true}");
            clock.advance(Duration.ofMinutes(60));
            expireServletSessions();

            // When
            MockHttpServletResponse rejected = member.post(KEEPALIVE);
            member.get(CSRF_TOKEN);
            MockHttpServletResponse retried = member.post(KEEPALIVE);

            // Then
            assertThat(List.of(rejected.getStatus(), retried.getStatus())).containsExactly(403, 200);
        }

        @Test
        @DisplayName("쓸 수 없는 로그인 유지 쿠키면 토큰을 새로 받은 다음 요청이 401이다")
        void write_withUnusableKeepCookie_isUnauthorizedAfterNewToken() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            visitor.get(CSRF_TOKEN);
            visitor.setCookie(KEEP_COOKIE, "none.none");
            expireServletSessions();
            visitor.post(KEEPALIVE);
            visitor.get(CSRF_TOKEN);

            // When
            MockHttpServletResponse response = visitor.post(KEEPALIVE);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("logout 테스트")
    class LogoutTest {

        @Test
        @DisplayName("로그아웃하면 그 세션으로는 더 부를 수 없다")
        void logout_endsSession() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("bye"), "로그아웃");
            member.post("/api/member/auth/logout");

            // When
            MockHttpServletResponse response = member.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_session")
                    .query(Long.class)
                    .single()).isZero();
        }
    }
}
