package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberScheduledSuspensions;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RowLockRace;
import dev.isaacwell.kasl.test.TestAuthenticator;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 이용이 정지된 회원이 로그인 화면에서 본인 확인을 한 뒤 탈퇴와 자기 글 삭제만 할 수 있는 길. 누구에게 여는지, 무엇만 되는지, 언제 닫히는지를 본다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
@DisplayName("정지된 회원의 탈퇴·삭제 테스트")
class MemberSuspendedAccessTest {

    private static final String LOGIN = "/api/member/auth/login";

    private static final String SUSPENDED = "/api/member/auth/suspended/";

    private static final String CONTENT = SUSPENDED + "content";

    private static final String WITHDRAWAL = SUSPENDED + "withdrawal";

    private static final String NOTES = CONTENT + "/member-note/";

    private static final String AGAIN = "401 suspended-login-again";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private List<ReplayHandler> handlers;

    @Autowired
    private MemberScheduledSuspensions scheduledSuspensions;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private long createMember(String name) {
        MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
        return MemberFixtures.memberId(MemberFixtures.email(name));
    }

    /** 관리자가 정지한 회원. */
    private long createSuspended(String name) {
        long id = createMember(name);
        suspend(id);
        return id;
    }

    private void suspend(long id) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        assertThat(admin.postJson("/api/admin/members/" + id + "/suspend", "{\"version\":" + version(id)
                + ",\"reason\":\"신고 확인\",\"memberNotice\":\"이용약관 제10조에 따라 정지합니다.\"}")
                .getStatus()).as("정지의 상태 코드")
                .isEqualTo(200);
    }

    private void resume(long id) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        assertThat(admin.postJson("/api/admin/members/" + id + "/resume", "{\"version\":" + version(id)
                + ",\"reason\":\"확인함\"}")
                .getStatus()).as("정지 해제의 상태 코드")
                .isEqualTo(200);
    }

    private static MockHttpServletResponse login(AdminBrowser browser, String name) {
        return browser.postJson(LOGIN, MemberFixtures.loginBody(MemberFixtures.email(name), MemberFixtures.PASSWORD));
    }

    /** 정지된 회원으로 본인 확인을 마친 브라우저. */
    private AdminBrowser createConfirmed(String name) {
        AdminBrowser browser = admins.newBrowser();
        assertThat(browser.json(login(browser, name))
                .path("selfServiceAvailable")
                .asBoolean()).as("표를 받았는지")
                .isTrue();
        return browser;
    }

    private static long createNote(long memberId, String body) {
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (:member, :body) RETURNING id")
                .param("member", memberId)
                .param("body", body)
                .query(Long.class)
                .single();
    }

    private static List<String> notes() {
        return MemberFixtures.superuser()
                .sql("SELECT body || ' ' || coalesce(member_id::text, '없음') || ' ' || hidden FROM site.member_note ORDER BY id")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static long version(long id) {
        return number("SELECT version FROM kasl.member WHERE id = :id", id);
    }

    private static long number(String sql, long id) {
        return MemberFixtures.superuser()
                .sql(sql)
                .param("id", id)
                .query(Long.class)
                .single();
    }

    private static boolean identityCheck(long id) {
        return number("SELECT identity_check::int FROM kasl.member WHERE id = :id", id) == 1;
    }

    private static String result(AdminBrowser browser, MockHttpServletResponse response) {
        String body = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
        return response.getStatus() + (body.isEmpty()
                ? ""
                : " " + browser.json(response)
                        .path("code")
                        .asString());
    }

    private static List<String> all(AdminBrowser browser, long noteId) {
        return List.of(result(browser, browser.get(CONTENT)), result(browser, browser.delete(NOTES + noteId)), result(
                browser, browser.postJson(WITHDRAWAL, "{\"contentChoice\":\"KEEP\"}")));
    }

    private void replay(String kind, long memberId, Map<String, Object> payload) {
        handlers.stream()
                .filter(handler -> handler.kind()
                        .equals(kind))
                .findFirst()
                .orElseThrow()
                .apply(new ReplayRecord(clock.instant(), "test-writer", 1, kind, new ReplayTarget(
                        MemberFeature.MEMBER_TYPE, Long.toString(memberId)), "tx-1", new LinkedHashMap<>(payload)));
    }

    @Nested
    @DisplayName("login 테스트")
    class LoginTest {

        @Test
        @DisplayName("정지된 회원이 맞는 비밀번호로 로그인하면 403 그대로이고 탈퇴·삭제를 할 수 있다고 알린다")
        void login_suspended_isForbiddenWithSelfService() {
            // Given
            createSuspended("open");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = login(browser, "open");

            // Then
            JsonNode problem = browser.json(response);
            assertThat(response.getStatus() + " " + problem.get("code")
                    .asString() + " "
                    + problem.get("memberStatus")
                            .asString()
                    + " " + problem.get("selfServiceAvailable") + " " + problem.has("identityCheck"))
                    .isEqualTo("403 member-not-active SUSPENDED true false");
        }

        @Test
        @DisplayName("비밀번호가 틀리면 정지된 계정도 없는 계정과 응답이 같고 표를 주지 않는다")
        void login_wrongPassword_looksLikeUnknownAccount() {
            // Given
            createSuspended("wrong");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse suspended = browser.postJson(LOGIN, MemberFixtures.loginBody(MemberFixtures.email(
                    "wrong"), MemberFixtures.OTHER_PASSWORD));
            MockHttpServletResponse unknown = browser.postJson(LOGIN, MemberFixtures.loginBody(MemberFixtures.email(
                    "nobody"), MemberFixtures.OTHER_PASSWORD));

            // Then
            assertThat(browser.json(suspended)).isEqualTo(browser.json(unknown));
            assertThat(result(browser, browser.get(CONTENT))).isEqualTo(AGAIN);
        }

        @Test
        @DisplayName("비밀번호를 여러 번 틀려 잠긴 정지 회원은 맞는 비밀번호로도 표를 받지 못한다")
        void login_lockedSuspended_getsNoTicket() {
            // Given
            createSuspended("locked");
            AdminBrowser browser = admins.newBrowser();
            for (int count = 0; count < 5; count++) {
                browser.postJson(LOGIN, MemberFixtures.loginBody(MemberFixtures.email("locked"),
                        MemberFixtures.OTHER_PASSWORD));
            }

            // When
            MockHttpServletResponse response = login(browser, "locked");

            // Then
            assertThat(List.of(result(browser, response), result(browser, browser.get(CONTENT)))).containsExactly(
                    "401 login-failed", AGAIN);
        }

        @Test
        @DisplayName("비밀번호를 비교한 뒤 표를 주기 전에 비밀번호가 바뀌면 표를 주지 않는다")
        void login_passwordChangedMeanwhile_getsNoTicket() {
            // Given
            long id = createSuspended("race");
            AdminBrowser browser = admins.newBrowser();
            browser.get(CONTENT);
            String changed = "UPDATE kasl.member SET password_hash = NULL WHERE id = " + id;

            // When
            MockHttpServletResponse response = RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                    .database()
                    .superuserDataSource(), changed, () -> login(browser, "race"));

            // Then
            assertThat(browser.json(response)
                    .has("selfServiceAvailable") + " " + result(browser, browser.get(CONTENT))).isEqualTo("false "
                            + AGAIN);
        }

        @Test
        @DisplayName("표를 주면 세션 id와 CSRF 토큰이 바뀌고, 앞서 알던 세션 id로는 쓸 수 없다")
        void login_suspended_changesSessionIdAndCsrfToken() {
            // Given
            createSuspended("fixation");
            AdminBrowser browser = admins.newBrowser();
            browser.get("/api/public/csrf-token");
            String session = String.valueOf(browser.sessionCookie());
            String csrf = String.valueOf(browser.csrfToken());

            // When
            login(browser, "fixation");

            // Then
            AdminBrowser attacker = admins.newBrowser();
            attacker.setCookie("KASL-SESSION", session);
            attacker.setCookie("__Host-KASL-SESSION", session);
            assertThat(browser.sessionCookie()).isNotEqualTo(session);
            assertThat(browser.csrfToken()).isNotEqualTo(csrf);
            assertThat(List.of(result(browser, browser.get(CONTENT)), result(attacker, attacker.get(CONTENT))))
                    .containsExactly("200 ", AGAIN);
        }

        @ParameterizedTest
        @ValueSource(strings = {"APPROVAL_PENDING", "GUARDIAN_REQUIRED"})
        @DisplayName("승인을 기다리거나 보호자 동의가 필요한 회원은 표를 받지 못한다")
        void login_otherInactive_getsNoTicket(String status) {
            // Given
            long id = createMember("inactive");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET status = :status WHERE id = :id")
                    .param("status", status)
                    .param("id", id)
                    .update();
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = login(browser, "inactive");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .has("selfServiceAvailable") + " " + result(browser, browser.get(CONTENT))).isEqualTo("403 false "
                            + AGAIN);
        }

        @Test
        @DisplayName("활성 회원은 로그인해도 정지된 회원의 주소를 쓸 수 없다")
        void login_active_getsNoTicket() {
            // Given
            createMember("active");
            AdminBrowser browser = admins.newBrowser();

            // When
            login(browser, "active");

            // Then
            assertThat(result(browser, browser.get(CONTENT))).isEqualTo(AGAIN);
        }

        @Test
        @DisplayName("이 브라우저에서 다른 회원으로 로그인하면 앞의 표는 사라진다")
        void login_otherMember_clearsTicket() {
            // Given
            createSuspended("first");
            createMember("second");
            AdminBrowser browser = createConfirmed("first");

            // When
            login(browser, "second");

            // Then
            assertThat(result(browser, browser.get(CONTENT))).isEqualTo(AGAIN);
        }

        @Test
        @DisplayName("정지된 회원이 등록해 둔 패스키로 로그인해도 표를 받는다")
        void login_suspendedWithPasskey_getsTicket() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("passkey"), "패스키");
            TestAuthenticator authenticator = new TestAuthenticator();
            MockHttpServletResponse options = member.postJson("/api/member/me/passkeys/options",
                    "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD) + "}");
            member.postJson("/api/member/me/passkeys", "{\"credential\":" + authenticator.create(member.publicKey(
                    options)) + ",\"name\":\"시험 인증기\"}");
            suspend(MemberFixtures.memberId(MemberFixtures.email("passkey")));
            AdminBrowser browser = admins.newBrowser();
            String publicKey = browser.publicKey(browser.post("/api/member/auth/passkey/options"));

            // When
            MockHttpServletResponse response = browser.postJson("/api/member/auth/passkey/verify", "{\"credential\":"
                    + authenticator.get(publicKey) + "}");

            // Then
            assertThat(browser.json(response)
                    .path("selfServiceAvailable") + " " + result(browser, browser.get(CONTENT))).isEqualTo(
                            "true 200 ");
        }

        @Test
        @DisplayName("비밀번호가 없는 정지 회원도 연결해 둔 소셜 계정으로 표를 받는다")
        void login_suspendedWithSocial_getsTicket() {
            // Given
            long id = createSuspended("social");
            String provider = MemberTestApplication.FakeSocialProvider.KEY;
            MemberFixtures.superuser()
                    .sql("""
                            WITH gone AS (UPDATE kasl.member SET password_hash = NULL WHERE id = :id)
                            INSERT INTO kasl.member_social (member_id, provider, provider_user_id, linked_at)
                            VALUES (:id, :provider, 'social-suspended', now())
                            """)
                    .param("id", id)
                    .param("provider", provider)
                    .update();
            AdminBrowser browser = admins.newBrowser();
            String url = browser.json(browser.post("/api/member/auth/social/" + provider + "/start"))
                    .get("authorizationUrl")
                    .asString();
            String state = url.substring(url.indexOf("state=") + "state=".length(), url.indexOf("&redirect_uri="));

            // When
            MockHttpServletResponse response = browser.postJson("/api/member/auth/social/" + provider + "/callback",
                    "{\"code\":\"code-social-suspended\",\"state\":\"" + state + "\"}");

            // Then
            assertThat(browser.json(response)
                    .path("selfServiceAvailable") + " " + result(browser, browser.get(CONTENT))).isEqualTo(
                            "true 200 ");
        }
    }

    @Nested
    @DisplayName("require 테스트")
    class RequireTest {

        @Test
        @DisplayName("본인 확인을 하지 않은 브라우저는 세 주소 모두 401이다")
        void require_withoutTicket_isUnauthorized() {
            // Given
            long id = createSuspended("none");
            long note = createNote(id, "남의 브라우저");

            // When
            List<String> results = all(admins.newBrowser(), note);

            // Then
            assertThat(results).containsExactly(AGAIN, AGAIN, AGAIN);
        }

        @Test
        @DisplayName("15분이 지나면 세 주소 모두 401이고 글과 계정은 그대로다")
        void require_afterValidity_isUnauthorized() {
            // Given
            long id = createSuspended("late");
            long note = createNote(id, "남는 글");
            AdminBrowser browser = createConfirmed("late");

            // When
            clock.advance(Duration.ofMinutes(15));
            List<String> results = all(browser, note);

            // Then
            assertThat(results).containsExactly(AGAIN, AGAIN, AGAIN);
            assertThat(notes()).containsExactly("남는 글 " + id + " false");
        }

        @Test
        @DisplayName("관리자가 정지를 풀면 받아 둔 표를 쓸 수 없다")
        void require_afterResume_isUnauthorized() {
            // Given
            long id = createSuspended("resumed");
            long note = createNote(id, "남는 글");
            AdminBrowser browser = createConfirmed("resumed");

            // When
            resume(id);

            // Then
            assertThat(all(browser, note)).containsExactly(AGAIN, AGAIN, AGAIN);
        }

        @Test
        @DisplayName("정지를 풀었다가 다시 정지하면 앞 정지 때 받은 표를 쓸 수 없다")
        void require_afterSuspendedAgain_isUnauthorized() {
            // Given
            long id = createSuspended("again");
            AdminBrowser browser = createConfirmed("again");
            resume(id);
            clock.advance(Duration.ofMinutes(1));

            // When
            suspend(id);

            // Then
            assertThat(result(browser, browser.get(CONTENT))).isEqualTo(AGAIN);
        }

        @Test
        @DisplayName("로그아웃하면 표가 사라진다")
        void require_afterLogout_isUnauthorized() {
            // Given
            createSuspended("leave");
            AdminBrowser browser = createConfirmed("leave");

            // When
            browser.post("/api/member/auth/logout");

            // Then
            assertThat(result(browser, browser.get(CONTENT))).isEqualTo(AGAIN);
        }

        @Test
        @DisplayName("표가 있어도 다른 회원 주소는 로그인하지 않은 것과 같다(401)")
        void require_otherMemberPaths_stayUnauthorized() {
            // Given
            createSuspended("others");
            AdminBrowser browser = createConfirmed("others");

            // When
            List<Integer> statuses = List.of(browser.get("/api/member/me")
                    .getStatus(),
                    browser.get("/api/member/me/devices")
                            .getStatus(),
                    browser.get("/api/member/me/inquiries")
                            .getStatus(),
                    browser.postJson("/api/member/me/password", "{\"currentPassword\":" + MemberFixtures.json(
                            MemberFixtures.PASSWORD) + ",\"newPassword\":"
                            + MemberFixtures.json(
                                    MemberFixtures.OTHER_PASSWORD)
                            + "}")
                            .getStatus(),
                    browser.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                            MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                            .getStatus());

            // Then
            assertThat(statuses).containsOnly(401);
        }

        @Test
        @DisplayName("CSRF 토큰 없이는 삭제와 탈퇴를 할 수 없다(403)")
        void require_withoutCsrf_isForbidden() {
            // Given
            long id = createSuspended("csrf");
            long note = createNote(id, "남는 글");
            AdminBrowser browser = createConfirmed("csrf");

            // When
            int deletion = browser.performWithoutCsrf(
                    delete(NOTES + note))
                    .getStatus();
            int withdrawal = browser.performWithoutCsrf(post(WITHDRAWAL).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"contentChoice\":\"DELETE\"}"))
                    .getStatus();

            // Then
            assertThat(List.of(deletion, withdrawal)).containsExactly(403, 403);
            assertThat(notes()).containsExactly("남는 글 " + id + " false");
        }
    }

    @Nested
    @DisplayName("content 테스트")
    class ContentTest {

        @Test
        @DisplayName("글이 있는 기능만 이름과 함께 최근 것부터 나오고 남의 글은 없으며 응답을 저장하지 않는다")
        void content_ownNotes_listsOnlyOwn() {
            // Given
            long id = createSuspended("list");
            long other = createMember("list-other");
            createNote(id, "먼저 쓴 글");
            createNote(other, "남의 글");
            createNote(id, "나중에\n 쓴   글");
            AdminBrowser browser = createConfirmed("list");

            // When
            MockHttpServletResponse response = browser.get(CONTENT);

            // Then
            JsonNode groups = browser.json(response)
                    .get("groups");
            List<String> found = new ArrayList<>();
            groups.get(0)
                    .get("items")
                    .forEach(item -> found.add(item.get("summary")
                            .asString()));
            assertThat(groups.size() + " " + groups.at("/0/handler")
                    .asString() + " "
                    + groups.at("/0/name")
                            .asString()
                    + " " + found + " " + groups.at("/0/hasNext") + " " + response.getHeader("Cache-Control"))
                    .isEqualTo("1 member-note 회원 글 [나중에 쓴 글, 먼저 쓴 글] false no-store");
        }

        @Test
        @DisplayName("한 쪽보다 많으면 다음 쪽이 있다고 알리고 그 기능의 다음 쪽을 준다")
        void content_manyNotes_pages() {
            // Given
            long id = createSuspended("pages");
            IntStream.rangeClosed(1, 21)
                    .forEach(number -> createNote(id, "글 " + number));
            AdminBrowser browser = createConfirmed("pages");

            // When
            JsonNode first = browser.json(browser.get(CONTENT))
                    .at("/groups/0");
            JsonNode second = browser.json(browser.get(CONTENT + "?handler=member-note&page=2"))
                    .at("/groups/0");

            // Then
            assertThat(first.get("items")
                    .size() + " " + first.get("hasNext") + " "
                    + second.at("/items/0/summary")
                            .asString()
                    + " " + second.get("page") + " " + second.get("hasNext")).isEqualTo("20 true 글 1 2 false");
        }

        @Test
        @DisplayName("자기 글을 지우면 204이고, 남의 글·없는 글·없는 기능은 404다")
        void deleteContent_ownAndOthers_deletesOnlyOwn() {
            // Given
            long id = createSuspended("delete");
            long other = createMember("delete-other");
            long own = createNote(id, "내 글");
            long others = createNote(other, "남의 글");
            AdminBrowser browser = createConfirmed("delete");

            // When
            List<Integer> statuses = List.of(browser.delete(NOTES + own)
                    .getStatus(),
                    browser.delete(NOTES + others)
                            .getStatus(),
                    browser.delete(NOTES + own)
                            .getStatus(),
                    browser.delete(CONTENT + "/form-inquiries/1")
                            .getStatus(),
                    browser.delete(CONTENT + "/nothing/1")
                            .getStatus(),
                    browser.get(CONTENT + "?handler=nothing")
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(204, 404, 404, 404, 404, 404);
            assertThat(notes()).containsExactly("남의 글 " + other + " false");
        }

        @Test
        @DisplayName("기능이 남긴 삭제의 감사 기록에 행위자가 그 회원으로 남는다")
        void deleteContent_ownNote_auditsMemberAsActor() {
            // Given
            long id = createSuspended("actor");
            long note = createNote(id, "내 글");
            AdminBrowser browser = createConfirmed("actor");

            // When
            browser.delete(NOTES + note);

            // Then
            String actor = MemberFixtures.superuser()
                    .sql("SELECT actor_type || ' ' || actor_id FROM kasl_audit.audit_log WHERE action = 'member.content.purge'")
                    .query(String.class)
                    .single();
            assertThat(actor).isEqualToIgnoringCase("MEMBER " + id);
        }
    }

    @Nested
    @DisplayName("withdrawSuspended 테스트")
    class WithdrawSuspendedTest {

        @ParameterizedTest
        @ValueSource(strings = {"KEEP", "DELETE"})
        @DisplayName("탈퇴하면 회원 행이 없어지고 글은 선택한 대로 남거나 빠지며 표도 사라진다")
        void withdrawSuspended_eachChoice_destroysMember(String choice) {
            // Given
            long id = createSuspended("withdraw");
            createNote(id, "내 글");
            AdminBrowser browser = createConfirmed("withdraw");

            // When
            int status = browser.postJson(WITHDRAWAL, "{\"contentChoice\":\"" + choice + "\"}")
                    .getStatus();

            // Then
            assertThat(status + " " + number("SELECT count(*) FROM kasl.member WHERE id = :id", id) + " " + notes()
                    + " " + result(browser, browser.get(CONTENT))).isEqualTo("204 0 [내 글 없음 "
                            + choice.equals(
                                    "DELETE")
                            + "] " + AGAIN);
        }

        @Test
        @DisplayName("감사 로그에는 그 회원이 정지된 동안 스스로 탈퇴했다고 남는다")
        void withdrawSuspended_always_auditsMemberAsActor() {
            // Given
            long id = createSuspended("audit");
            clock.advance(Duration.ofDays(3));
            AdminBrowser browser = createConfirmed("audit");

            // When
            browser.postJson(WITHDRAWAL, "{\"contentChoice\":\"DELETE\"}");

            // Then
            String row = MemberFixtures.superuser()
                    .sql("""
                            SELECT actor_type || ' ' || actor_id || ' ' || (detail ->> 'contentChoice') || ' '
                                   || (detail ->> 'whileSuspended') || ' ' || (detail ->> 'suspendedDays')
                              FROM kasl_audit.audit_log WHERE action = 'member.withdraw'
                            """)
                    .query(String.class)
                    .single();
            assertThat(row).isEqualToIgnoringCase("MEMBER " + id + " DELETE true 3");
        }

        @Test
        @DisplayName("게시물을 어떻게 할지 고르지 않으면 400이고 탈퇴하지 않는다")
        void withdrawSuspended_withoutChoice_isBadRequest() {
            // Given
            long id = createSuspended("choice");
            AdminBrowser browser = createConfirmed("choice");

            // When
            int status = browser.postJson(WITHDRAWAL, "{}")
                    .getStatus();

            // Then
            assertThat(List.of((long) status, number("SELECT count(*) FROM kasl.member WHERE id = :id", id)))
                    .containsExactly(400L, 1L);
        }

        @Test
        @DisplayName("표를 확인한 뒤 탈퇴하기 전에 정지가 풀리면 409이고 회원은 남는다")
        void withdrawSuspended_resumedMeanwhile_isConflict() {
            // Given
            long id = createSuspended("conflict");
            AdminBrowser browser = createConfirmed("conflict");
            String resumed = "UPDATE kasl.member SET status = 'ACTIVE', suspended_at = NULL WHERE id = " + id;

            // When
            MockHttpServletResponse response = RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                    .database()
                    .superuserDataSource(), resumed,
                    () -> browser.postJson(WITHDRAWAL,
                            "{\"contentChoice\":\"DELETE\"}"));

            // Then
            assertThat(List.of((long) response.getStatus(), number("SELECT count(*) FROM kasl.member WHERE id = :id",
                    id))).containsExactly(409L, 1L);
        }

        @Test
        @DisplayName("기관 요청으로 정지된 회원이 탈퇴해도 예약의 끝 처리가 깨지지 않는다")
        void withdrawSuspended_scheduledSuspension_leavesNothingToFinish() {
            // Given
            long id = createMember("agency");
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            scheduledSuspensions.schedule(id, start, start.plus(Duration.ofDays(2)), "legal-request", 1);
            scheduledSuspensions.schedule(id, start.plus(Duration.ofDays(1)), start.plus(Duration.ofDays(4)),
                    "legal-request", 2);
            clock.set(start);
            scheduledSuspensions.apply();
            AdminBrowser browser = createConfirmed("agency");

            // When
            int status = browser.postJson(WITHDRAWAL, "{\"contentChoice\":\"KEEP\"}")
                    .getStatus();
            clock.set(start.plus(Duration.ofDays(5)));
            scheduledSuspensions.apply();
            int cancelled = scheduledSuspensions.cancel("legal-request", 1);

            // Then
            assertThat(status + " " + cancelled + " " + number(
                    "SELECT count(*) FROM kasl.member_scheduled_suspension WHERE member_id = :id", id)).isEqualTo(
                            "204 0 0");
        }
    }

    @Nested
    @DisplayName("identityCheck 테스트")
    class IdentityCheckTest {

        @Test
        @DisplayName("복원 뒤 이메일이 이전 값으로 돌아가 정지된 회원에게는 표를 주지 않고 본인 확인이 필요하다고 알린다")
        void identityCheck_afterEmailReplay_getsNoTicket() {
            // Given
            long id = createMember("restored");
            replay("member.credential.close", id, Map.of("method", "EMAIL_CHANGE"));
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = login(browser, "restored");

            // Then
            JsonNode problem = browser.json(response);
            assertThat(response.getStatus() + " " + problem.path("identityCheck") + " " + problem.has(
                    "selfServiceAvailable") + " " + result(browser, browser.get(CONTENT))).isEqualTo("403 true false "
                            + AGAIN);
        }

        @Test
        @DisplayName("백업에 이미 정지로 남아 있던 회원도 이메일 변경을 다시 적용하면 본인 확인이 필요하다")
        void identityCheck_alreadySuspended_isMarked() {
            // Given
            long id = createSuspended("restored-suspended");
            AdminBrowser browser = createConfirmed("restored-suspended");

            // When
            replay("member.credential.close", id, Map.of("method", "EMAIL_CHANGE"));

            // Then
            assertThat(identityCheck(id) + " " + result(browser, browser.get(CONTENT))).isEqualTo("true " + AGAIN);
        }

        @Test
        @DisplayName("기관 요청 정지가 끝나도 본인 확인이 필요한 정지는 저절로 풀리지 않는다")
        void identityCheck_scheduledSuspensionEnds_staysSuspended() {
            // Given
            long id = createMember("restored-agency");
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            scheduledSuspensions.schedule(id, start, start.plus(Duration.ofDays(1)), "legal-request", 3);
            clock.set(start);
            scheduledSuspensions.apply();
            replay("member.credential.close", id, Map.of("method", "EMAIL_CHANGE"));

            // When
            clock.set(start.plus(Duration.ofDays(1)));
            scheduledSuspensions.apply();

            // Then
            assertThat(identityCheck(id)).isTrue();
        }

        @Test
        @DisplayName("관리자 상세에 본인 확인이 필요하다고 나오고, 정지를 풀면 표시도 거둔다")
        void identityCheck_resumed_isCleared() {
            // Given
            long id = createMember("restored-resume");
            replay("member.credential.close", id, Map.of("method", "EMAIL_CHANGE"));
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            boolean before = admin.json(admin.get("/api/admin/members/" + id))
                    .get("identityCheck")
                    .asBoolean();

            // When
            resume(id);

            // Then
            assertThat(List.of(before, identityCheck(id))).containsExactly(true, false);
        }
    }

    @Nested
    @DisplayName("suspended 메일 테스트")
    class SuspendedMailTest {

        @Test
        @DisplayName("정지 알림 메일은 정지된 동안에도 자기 글 삭제와 탈퇴를 할 수 있다고 알린다")
        void suspended_mail_tellsSelfService() {
            // Given
            long id = createMember("mail");
            outbox.deliverPending();
            mails.clear();

            // When
            suspend(id);
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(MemberFixtures.email("mail"))
                    .text()).contains("정지된 동안에도 로그인 화면에서 로그인하면 내가 작성한 글과 댓글을 삭제하거나 탈퇴할 수 있습니다.");
        }
    }
}
