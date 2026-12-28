package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberAdminService;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.Instant;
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
 * 회원 세션의 최대 유지 시간과 로그인 유지: 24시간 상한, 쓸 때마다 바뀌는 토큰, 바뀐 토큰의 재사용 감지, 닫는 변경의 일괄 끊기, 기기 목록과 끊기.
 *
 * <p>
 * 브라우저를 닫는 것은 세션 쿠키({@code KASL-MEMBER})만 버리는 것으로 흉내 낸다. 로그인 유지 쿠키({@code KASL-MEMBER-KEEP})는 남는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberKeepLoginTest {

    private static final String ME = "/api/member/me";

    private static final String DEVICES = ME + "/devices";

    private static final String SESSION_COOKIE = "KASL-MEMBER";

    private static final String KEEP_COOKIE = "KASL-MEMBER-KEEP";

    private static final String WINDOWS_CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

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

    @Autowired
    private MemberAdminService adminService;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static String loginBody(String email, boolean keepLogin) {
        return "{\"email\":" + MemberFixtures.json(email) + ",\"password\":" + MemberFixtures.json(
                MemberFixtures.PASSWORD) + ",\"keepLogin\":" + keepLogin + "}";
    }

    /** 가입한 회원으로, 새 브라우저에서 "로그인 유지"를 켜고 로그인한다. */
    private AdminBrowser createKeptBrowser(String email) {
        AdminBrowser browser = admins.newBrowser();
        MockHttpServletResponse response = browser.perform(post("/api/member/auth/login").contentType(
                MediaType.APPLICATION_JSON)
                .header("User-Agent", WINDOWS_CHROME)
                .content(loginBody(email, true)));
        assertThat(response.getStatus()).as("로그인 유지 로그인의 상태 코드")
                .isEqualTo(200);
        return browser;
    }

    /** 가입만 마친 회원(로그인한 브라우저는 버린다). */
    private String createMember(String name) {
        String email = MemberFixtures.email(name);
        MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, name);
        return email;
    }

    /** 로그인 유지 쿠키만 가진 새 브라우저(다른 곳에 복사된 쿠키). */
    private AdminBrowser createBrowserWithKeepCookie(String value) {
        AdminBrowser browser = admins.newBrowser();
        browser.setCookie(KEEP_COOKIE, value);
        return browser;
    }

    private static long keepLoginRows(long memberId) {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member_keep_login WHERE member_id = :id")
                .param("id", memberId)
                .query(Long.class)
                .single();
    }

    private static void closeBrowser(AdminBrowser browser) {
        browser.removeCookie(SESSION_COOKIE);
    }

    @Nested
    @DisplayName("최대 유지 시간 테스트")
    class MaxLifetimeTest {

        @Test
        @DisplayName("활동을 계속해도 로그인한 지 24시간이 지나면 세션이 끝난다")
        void me_after24HoursOfActivity_isUnauthorized() {
            // Given: 50분마다 활동 신호를 보내 비활동 만료에는 걸리지 않는다
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("max-life"), "하루");
            for (int i = 0; i < 28; i++) {
                clock.advance(Duration.ofMinutes(50));
                assertThat(member.post(ME + "/keepalive")
                        .getStatus()).isEqualTo(200);
            }
            clock.advance(Duration.ofMinutes(50));

            // When
            MockHttpServletResponse response = member.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("최대 유지 시간이 가까우면 만료 시각은 비활동 만료가 아니라 최대 유지 시간으로 온다")
        void keepalive_nearMaxLifetime_capsIdleExpiry() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("max-cap"), "상한");
            Instant loggedInAt = clock.instant();
            for (int i = 0; i < 28; i++) {
                clock.advance(Duration.ofMinutes(50));
                member.post(ME + "/keepalive");
            }

            // When
            JsonNode session = member.json(member.post(ME + "/keepalive"));

            // Then
            Instant max = loggedInAt.plus(Duration.ofHours(24));
            assertThat(List.of(session.get("idleExpiresAt")
                    .asString(),
                    session.get("maxExpiresAt")
                            .asString()))
                    .containsExactly(max.toString(), max.toString());
        }
    }

    @Nested
    @DisplayName("login 테스트")
    class LoginTest {

        @Test
        @DisplayName("로그인 유지를 고르지 않으면 로그인 유지 쿠키도 행도 없다")
        void login_withoutKeepLogin_issuesNothing() {
            // Given
            String email = MemberFixtures.email("no-keep");

            // When
            AdminBrowser browser = MemberFixtures.activeMember(admins, mails, email, "안 유지");

            // Then
            assertThat(List.of(String.valueOf(browser.cookie(KEEP_COOKIE)), keepLoginRows(MemberFixtures.memberId(
                    email)))).containsExactly("null", 0L);
        }

        @Test
        @DisplayName("로그인 유지를 고르면 브라우저를 닫았다 열어도 다음 요청에서 새 세션이 열린다")
        void me_afterBrowserClosed_resumesWithNewSession() {
            // Given
            String email = createMember("keep-resume");
            AdminBrowser browser = createKeptBrowser(email);
            String firstKeep = browser.cookie(KEEP_COOKIE);
            closeBrowser(browser);

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then: 세션이 새로 열리고 로그인 유지 토큰은 바뀌었다
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(List.of(browser.cookie(SESSION_COOKIE) != null, !String.valueOf(firstKeep)
                    .equals(browser.cookie(KEEP_COOKIE)))).containsExactly(true, true);
        }

        @Test
        @DisplayName("로그인 유지로 연 세션도 24시간이 지나면 끝나고, 그다음 요청에서 다시 새 세션이 열린다")
        void me_afterMaxLifetimeWithKeepLogin_resumesAgain() {
            // Given
            String email = createMember("keep-max");
            AdminBrowser browser = createKeptBrowser(email);
            clock.advance(Duration.ofHours(25));

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(MemberFixtures.auditActions()).contains("member.login");
        }

        @Test
        @DisplayName("로그인 유지 기간(30일)이 지나면 새 세션을 열지 않고 쿠키를 지운다")
        void me_afterKeepLoginExpired_isUnauthorized() {
            // Given
            String email = createMember("keep-expired");
            AdminBrowser browser = createKeptBrowser(email);
            closeBrowser(browser);
            clock.advance(Duration.ofDays(30));

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(List.of(response.getStatus(), String.valueOf(browser.cookie(KEEP_COOKIE)))).containsExactly(
                    401, "null");
        }

        @Test
        @DisplayName("로그인 유지로 세션을 열면 그 수단을 감사 로그에 남긴다")
        void me_resumedSession_isAuditedAsKeepLoginLogin() {
            // Given
            String email = createMember("keep-audit");
            AdminBrowser browser = createKeptBrowser(email);
            closeBrowser(browser);

            // When
            browser.get(ME);

            // Then
            String method = MemberFixtures.superuser()
                    .sql("""
                            SELECT detail ->> 'method' FROM kasl_audit.audit_log
                             WHERE action = 'member.login' ORDER BY id DESC LIMIT 1
                            """)
                    .query(String.class)
                    .single();
            assertThat(method).isEqualTo("keep-login");
        }
    }

    @Nested
    @DisplayName("토큰 재사용 감지 테스트")
    class ReuseTest {

        @Test
        @DisplayName("이미 바뀐 토큰이 다시 오면 새 세션을 열지 않고 그 로그인 유지와 그것으로 연 세션을 모두 끊는다")
        void me_withReplacedToken_revokesSeriesAndSessions() {
            // Given: 진짜 기기가 토큰을 한 번 써서 바꿨다. 바뀌기 전의 값을 복사해 둔 쪽이 나중에 쓴다
            String email = createMember("keep-stolen");
            AdminBrowser owner = createKeptBrowser(email);
            String copied = String.valueOf(owner.cookie(KEEP_COOKIE));
            closeBrowser(owner);
            assertThat(owner.get(ME)
                    .getStatus()).isEqualTo(200);
            clock.advance(Duration.ofMinutes(5));
            AdminBrowser thief = createBrowserWithKeepCookie(copied);

            // When
            MockHttpServletResponse stolen = thief.get(ME);

            // Then: 훔친 쪽은 401, 진짜 기기의 세션도 끝났고 로그인 유지 행이 없다
            assertThat(List.of(stolen.getStatus(), owner.get(ME)
                    .getStatus())).containsExactly(401, 401);
            assertThat(keepLoginRows(MemberFixtures.memberId(email))).isZero();
        }

        @Test
        @DisplayName("재사용을 감지하면 보안 감사 기록과 본인에게 가는 알림을 남긴다")
        void me_withReplacedToken_auditsAndNotifies() {
            // Given
            String email = createMember("keep-stolen-mail");
            AdminBrowser owner = createKeptBrowser(email);
            String copied = String.valueOf(owner.cookie(KEEP_COOKIE));
            closeBrowser(owner);
            owner.get(ME);
            clock.advance(Duration.ofMinutes(5));

            // When
            createBrowserWithKeepCookie(copied).get(ME);
            outbox.deliverPending();

            // Then
            assertThat(MemberFixtures.auditActions()).contains("member.keep-login.reuse");
            assertThat(mails.lastTo(email)
                    .subject()).endsWith("로그인 유지를 해제했습니다");
        }

        @Test
        @DisplayName("방금 바뀐 앞 토큰이 30초 안에 오면(한 화면의 동시 요청) 끊지 않고 방금 연 세션으로 처리한다")
        void me_withJustReplacedTokenWithinGrace_isServed() {
            // Given
            String email = createMember("keep-concurrent");
            AdminBrowser owner = createKeptBrowser(email);
            String before = String.valueOf(owner.cookie(KEEP_COOKIE));
            closeBrowser(owner);
            owner.get(ME);
            clock.advance(Duration.ofSeconds(10));

            // When
            MockHttpServletResponse late = createBrowserWithKeepCookie(before).get(ME);

            // Then
            assertThat(List.of(late.getStatus(), owner.get(ME)
                    .getStatus())).containsExactly(200, 200);
            assertThat(keepLoginRows(MemberFixtures.memberId(email))).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("닫는 변경의 일괄 끊기 테스트")
    class RevokeOnCloseTest {

        @Test
        @DisplayName("비밀번호를 바꾸면 이 기기를 포함해 모든 로그인 유지가 끊긴다")
        void changePassword_revokesAllKeepLogins() {
            // Given
            String email = createMember("keep-password");
            AdminBrowser other = createKeptBrowser(email);
            AdminBrowser here = createKeptBrowser(email);

            // When
            here.postJson(ME + "/password", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"newPassword\":" + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}");

            // Then
            closeBrowser(other);
            assertThat(List.of(keepLoginRows(MemberFixtures.memberId(email)), (long) other.get(ME)
                    .getStatus())).containsExactly(0L, 401L);
        }

        @Test
        @DisplayName("메일 링크로 비밀번호를 재설정하면 모든 로그인 유지가 끊긴다")
        void resetPassword_revokesAllKeepLogins() {
            // Given
            String email = createMember("keep-reset");
            createKeptBrowser(email);
            AdminBrowser browser = admins.newBrowser();
            browser.postJson("/api/member/auth/password-reset/request", "{\"email\":" + MemberFixtures.json(email)
                    + "}");
            String token = MemberFixtures.tokenOf(mails, email);

            // When
            browser.postJson("/api/member/auth/password-reset/confirm", "{\"token\":" + MemberFixtures.json(token)
                    + ",\"password\":" + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}");

            // Then
            assertThat(keepLoginRows(MemberFixtures.memberId(email))).isZero();
        }

        @Test
        @DisplayName("이메일을 바꾸면 모든 로그인 유지가 끊긴다")
        void confirmEmailChange_revokesAllKeepLogins() {
            // Given
            String email = createMember("keep-email");
            long id = MemberFixtures.memberId(email);
            AdminBrowser browser = createKeptBrowser(email);
            String newEmail = MemberFixtures.email("keep-email-new");
            browser.postJson(ME + "/email", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"newEmail\":" + MemberFixtures.json(newEmail) + "}");
            String code = mails.codeOf(mails.lastTo(newEmail));

            // When
            MockHttpServletResponse response = browser.postJson(ME + "/email/confirm", "{\"code\":" + MemberFixtures
                    .json(code) + "}");

            // Then
            assertThat(List.of((long) response.getStatus(), keepLoginRows(id))).containsExactly(204L, 0L);
        }

        @Test
        @DisplayName("관리자가 정지하면 모든 로그인 유지가 끊긴다")
        void suspend_revokesAllKeepLogins() {
            // Given
            String email = createMember("keep-suspend");
            long id = MemberFixtures.memberId(email);
            AdminBrowser browser = createKeptBrowser(email);
            long version = MemberFixtures.superuser()
                    .sql("SELECT version FROM kasl.member WHERE id = :id")
                    .param("id", id)
                    .query(Long.class)
                    .single();

            // When
            adminService.suspend(id, version, "시험용 정지", "안내");

            // Then
            closeBrowser(browser);
            assertThat(List.of(keepLoginRows(id), (long) browser.get(ME)
                    .getStatus())).containsExactly(0L, 401L);
        }

        @Test
        @DisplayName("로그인한 세션에서 지금 비밀번호를 한도만큼 틀리면 그 세션과 거기에 묶인 로그인 유지만 끊긴다: 그 브라우저는 로그인 유지로 새 세션을 열지 못하고 다른 기기의 것은 남는다")
        void changePassword_fifthWrongCurrentPassword_revokesKeepLoginOfThatSessionOnly() {
            // Given
            String email = createMember("keep-lock-session");
            long id = MemberFixtures.memberId(email);
            AdminBrowser other = createKeptBrowser(email);
            AdminBrowser here = createKeptBrowser(email);

            // When: 세션의 본인 확인 한도(5번)만큼 지금 비밀번호를 틀린다
            for (int i = 0; i < 5; i++) {
                here.postJson(ME + "/password", "{\"currentPassword\":\"Wrong-Password-000\",\"newPassword\":"
                        + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}");
            }

            // Then
            closeBrowser(other);
            assertThat(List.of(keepLoginRows(id), (long) here.get(ME)
                    .getStatus(),
                    (long) other.get(ME)
                            .getStatus()))
                    .as("남은 로그인 유지 수, 한도에 닿은 브라우저의 내 정보, 다른 기기(브라우저를 닫고 다시 연 뒤)의 내 정보")
                    .containsExactly(1L, 401L, 200L);
        }

        @Test
        @DisplayName("로그인 화면에서 비밀번호를 거듭 틀려 잠겨도 로그인 유지는 끊기지 않고 잠긴 동안에도 새 세션을 연다(주소만 알면 걸 수 있는 잠금이다)")
        void login_lockedByWrongPassword_keepsKeepLogins() {
            // Given
            String email = createMember("keep-lock-login");
            AdminBrowser kept = createKeptBrowser(email);
            AdminBrowser stranger = admins.newBrowser();
            for (int i = 0; i < 5; i++) {
                stranger.postJson("/api/member/auth/login", "{\"email\":" + MemberFixtures.json(email)
                        + ",\"password\":\"Wrong-Password-000\"}");
            }
            closeBrowser(kept);

            // When
            MockHttpServletResponse response = kept.get(ME);

            // Then
            assertThat(List.of((long) response.getStatus(), keepLoginRows(MemberFixtures.memberId(email))))
                    .containsExactly(200L, 1L);
        }

        @Test
        @DisplayName("탈퇴하면 로그인 유지 행도 함께 지워진다")
        void withdraw_removesKeepLogins() {
            // Given
            String email = createMember("keep-withdraw");
            long id = MemberFixtures.memberId(email);
            AdminBrowser browser = createKeptBrowser(email);

            // When
            browser.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"contentChoice\":\"KEEP\"}");

            // Then
            assertThat(keepLoginRows(id)).isZero();
        }

        @Test
        @DisplayName("로그아웃하면 이 기기의 로그인 유지가 끊기고 쿠키가 지워진다")
        void logout_revokesThisDevice() {
            // Given
            String email = createMember("keep-logout");
            long id = MemberFixtures.memberId(email);
            AdminBrowser other = createKeptBrowser(email);
            AdminBrowser here = createKeptBrowser(email);

            // When
            here.post("/api/member/auth/logout");

            // Then: 다른 기기의 것은 남는다
            assertThat(List.of(String.valueOf(here.cookie(KEEP_COOKIE)), keepLoginRows(id))).containsExactly("null",
                    1L);
            assertThat(other.cookie(KEEP_COOKIE)).isNotNull();
        }
    }

    @Nested
    @DisplayName("기기 목록 테스트")
    class DevicesTest {

        @Test
        @DisplayName("기기 목록에는 브라우저·운영체제 이름과 시각, 이 기기 표시가 오고 IP는 없다")
        void devices_listsKeptDevices() {
            // Given
            String email = createMember("devices-list");
            createKeptBrowser(email);
            clock.advance(Duration.ofMinutes(1));
            AdminBrowser here = createKeptBrowser(email);

            // When
            JsonNode devices = here.json(here.get(DEVICES));

            // Then
            assertThat(List.of(devices.size(), devices.get(0)
                    .get("current")
                    .asBoolean(),
                    devices.get(1)
                            .get("current")
                            .asBoolean(),
                    devices.get(0)
                            .get("label")
                            .asString(),
                    devices.get(0)
                            .has("ip")))
                    .containsExactly(2, true, false, "Chrome · Windows", false);
        }

        @Test
        @DisplayName("다른 기기를 끊으면 그 기기의 세션과 로그인 유지가 끝나고 이 기기의 세션은 남는다")
        void endDevice_otherDevice_endsItsSessionOnly() {
            // Given
            String email = createMember("devices-end");
            AdminBrowser other = createKeptBrowser(email);
            AdminBrowser here = createKeptBrowser(email);
            JsonNode devices = here.json(here.get(DEVICES));
            long otherId = devices.get(0)
                    .get("current")
                    .asBoolean()
                            ? devices.get(1)
                                    .get("id")
                                    .asLong()
                            : devices.get(0)
                                    .get("id")
                                    .asLong();

            // When
            MockHttpServletResponse response = here.delete(DEVICES + "/" + otherId);

            // Then
            assertThat(List.of(response.getStatus(), other.get(ME)
                    .getStatus(),
                    here.get(ME)
                            .getStatus()))
                    .containsExactly(204, 401, 200);
        }

        @Test
        @DisplayName("다른 회원의 기기는 끊을 수 없다(404)")
        void endDevice_otherMembersDevice_isNotFound() {
            // Given
            String owner = createMember("devices-owner");
            createKeptBrowser(owner);
            long ownerDevice = MemberFixtures.superuser()
                    .sql("SELECT id FROM kasl.member_keep_login WHERE member_id = :id")
                    .param("id", MemberFixtures.memberId(owner))
                    .query(Long.class)
                    .single();
            AdminBrowser stranger = createKeptBrowser(createMember("devices-stranger"));

            // When
            MockHttpServletResponse response = stranger.delete(DEVICES + "/" + ownerDevice);

            // Then
            assertThat(List.of((long) response.getStatus(), keepLoginRows(MemberFixtures.memberId(owner))))
                    .containsExactly(404L, 1L);
        }

        @Test
        @DisplayName("모두 끊으면 모든 기기의 로그인 유지와 다른 기기의 세션이 끝나고 지금 세션은 남는다")
        void endAllDevices_endsEverythingButThisSession() {
            // Given
            String email = createMember("devices-all");
            AdminBrowser other = createKeptBrowser(email);
            AdminBrowser here = createKeptBrowser(email);

            // When
            MockHttpServletResponse response = here.delete(DEVICES);

            // Then
            assertThat(List.of((long) response.getStatus(), (long) other.get(ME)
                    .getStatus(),
                    (long) here.get(ME)
                            .getStatus(),
                    keepLoginRows(MemberFixtures.memberId(email)))).containsExactly(204L, 401L,
                            200L, 0L);
        }

        @Test
        @DisplayName("기기를 끊으면 감사 기록을 남긴다")
        void endAllDevices_isAudited() {
            // Given
            String email = createMember("devices-replay");
            AdminBrowser here = createKeptBrowser(email);

            // When
            here.delete(DEVICES);

            // Then
            assertThat(MemberFixtures.auditActions()).contains("member.keep-login.end");
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("예약 작업이 기한이 지난 로그인 유지를 지운다")
        void purgeExpired_removesExpiredKeepLogins() {
            // Given
            String email = createMember("keep-purge");
            createKeptBrowser(email);
            clock.advance(Duration.ofDays(31));

            // When
            jobs.purgeExpired();

            // Then
            assertThat(keepLoginRows(MemberFixtures.memberId(email))).isZero();
        }
    }
}
