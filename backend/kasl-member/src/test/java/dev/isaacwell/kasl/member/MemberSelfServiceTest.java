package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 회원 본인이 하는 일: 재설정, 내 정보, 비밀번호 변경, 동의와 철회, 탈퇴.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberSelfServiceTest {

    private static final String ME = "/api/member/me";

    private static final String LOGIN = "/api/member/auth/login";

    private static final String SESSION_COOKIE = "KASL-MEMBER";

    private static final String RESET_REQUEST = "/api/member/auth/password-reset/request";

    private static final String RESET_CONFIRM = "/api/member/auth/password-reset/confirm";

    private static final String RESET_CHECK = "/api/member/auth/password-reset/check";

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

    /** 비밀번호 변경의 본문. 새 비밀번호는 늘 규칙을 지키는 값이다. */
    private static String passwordBody(String currentPassword) {
        return "{\"currentPassword\":" + MemberFixtures.json(currentPassword) + ",\"newPassword\":" + MemberFixtures
                .json(MemberFixtures.OTHER_PASSWORD) + "}";
    }

    private static String wrongPassword(int index) {
        return "Wrong-Password-" + index + "-Lantern";
    }

    private static String resetBody(String token, String password) {
        return "{\"token\":" + MemberFixtures.json(token) + ",\"password\":" + MemberFixtures.json(password) + "}";
    }

    @Nested
    @DisplayName("resetPassword 테스트")
    class ResetPasswordTest {

        @Test
        @DisplayName("재설정 링크로 새 비밀번호를 정하면 이전 비밀번호로는 로그인할 수 없고 새 비밀번호로는 된다")
        void resetPassword_validToken_replacesPassword() {
            // Given
            String email = MemberFixtures.email("reset");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "재설정");
            AdminBrowser other = admins.newBrowser();
            other.postJson(RESET_REQUEST, "{\"email\":" + MemberFixtures.json(email) + "}");
            String token = MemberFixtures.tokenOf(mails, email);

            // When
            MockHttpServletResponse response = other.postJson(RESET_CONFIRM, resetBody(token,
                    MemberFixtures.OTHER_PASSWORD));

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(List.of(other.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                    .getStatus(),
                    other.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.OTHER_PASSWORD))
                            .getStatus(),
                    member.get(ME)
                            .getStatus()))
                    .as("옛 비밀번호 로그인, 새 비밀번호 로그인, 재설정 전에 로그인해 둔 세션")
                    .containsExactly(401, 200, 401);
        }

        @Test
        @DisplayName("재설정 링크는 30분이 지나면 쓸 수 없다")
        void resetPassword_expiredToken_isNotFound() {
            // Given
            String email = MemberFixtures.email("slow");
            MemberFixtures.activeMember(admins, mails, email, "늦은 재설정");
            AdminBrowser browser = admins.newBrowser();
            browser.postJson(RESET_REQUEST, "{\"email\":" + MemberFixtures.json(email) + "}");
            String token = MemberFixtures.tokenOf(mails, email);
            clock.advance(Duration.ofMinutes(30)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = browser.postJson(RESET_CONFIRM, resetBody(token,
                    MemberFixtures.OTHER_PASSWORD));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        private String issueResetToken(String name) {
            String email = MemberFixtures.email(name);
            MemberFixtures.activeMember(admins, mails, email, name);
            admins.newBrowser()
                    .postJson(RESET_REQUEST, "{\"email\":" + MemberFixtures.json(email) + "}");
            return MemberFixtures.tokenOf(mails, email);
        }

        private static String checkBody(String token) {
            return "{\"token\":" + MemberFixtures.json(token) + "}";
        }

        @Test
        @DisplayName("링크를 열 때 확인하면 쓸 수 있는 링크는 200과 기한이 오고 토큰은 쓰이지 않는다")
        void checkPasswordReset_validToken_returnsExpiryWithoutConsuming() {
            // Given
            String token = issueResetToken("check-ok");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse check = browser.postJson(RESET_CHECK, checkBody(token));
            MockHttpServletResponse confirm = browser.postJson(RESET_CONFIRM, resetBody(token,
                    MemberFixtures.OTHER_PASSWORD));

            // Then
            assertThat(List.of(String.valueOf(check.getStatus()), browser.json(check)
                    .get("expiresAt")
                    .asString(), check.getHeader("Cache-Control"), String.valueOf(confirm.getStatus())))
                    .containsExactly("200", "2026-01-01T00:30:00Z", "no-store", "204");
        }

        @Test
        @DisplayName("기한이 지났거나 이미 쓴 링크, 없는 토큰은 까닭과 관계없이 같은 404다")
        void checkPasswordReset_unusableTokens_answerSameNotFound() throws Exception {
            // Given
            String used = issueResetToken("check-used");
            AdminBrowser browser = admins.newBrowser();
            browser.postJson(RESET_CONFIRM, resetBody(used, MemberFixtures.OTHER_PASSWORD));
            String expired = issueResetToken("check-late");
            clock.advance(Duration.ofMinutes(31));

            // When
            List<String> answers = new ArrayList<>();
            for (String token : List.of(used, expired, "no-such-token-0123456789")) {
                answers.add(visible(browser.postJson(RESET_CHECK, checkBody(token))));
            }

            // Then
            assertThat(answers).allMatch(answer -> answer.startsWith("404 "))
                    .containsOnly(answers.get(0));
        }

        @Test
        @DisplayName("CSRF 토큰 없이 보낸 링크 확인은 거부된다")
        void checkPasswordReset_withoutCsrfToken_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(MockMvcRequestBuilders.post(RESET_CHECK)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(checkBody("anything")));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("없는 주소의 재설정 요청도 204이고 메일은 가지 않는다")
        void requestPasswordReset_unknownEmail_answersSameWithoutMail() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String email = MemberFixtures.email("ghost");

            // When
            MockHttpServletResponse response = browser.postJson(RESET_REQUEST, "{\"email\":" + MemberFixtures.json(
                    email) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(mails.to(email)).isEmpty();
        }

        /** 상태 코드, 캐시 지시, 본문: 화면이나 공격자가 볼 수 있는 응답의 전부. */
        private String visible(MockHttpServletResponse response) throws Exception {
            return response.getStatus() + " " + response.getHeader("Cache-Control") + " [" + response
                    .getContentAsString() + "]";
        }

        @Test
        @DisplayName("가입된 주소와 없는 주소의 재설정 요청은 상태 코드·헤더·본문이 같다")
        void requestPasswordReset_registeredAndUnknown_answerIdentically() throws Exception {
            // Given
            String registered = MemberFixtures.email("reset-same");
            MemberFixtures.activeMember(admins, mails, registered, "같은 응답");
            String unknown = MemberFixtures.email("reset-none");

            // When
            MockHttpServletResponse forRegistered = admins.newBrowser()
                    .postJson(RESET_REQUEST, "{\"email\":" + MemberFixtures.json(registered) + "}");
            MockHttpServletResponse forUnknown = admins.newBrowser()
                    .postJson(RESET_REQUEST, "{\"email\":" + MemberFixtures.json(unknown) + "}");

            // Then
            assertThat(visible(forRegistered)).isEqualTo(visible(forUnknown));
        }

        @Test
        @DisplayName("가입된 주소도 없는 주소와 똑같이 여섯 번째 요청이 429다")
        void requestPasswordReset_sixthRequest_throttledRegardlessOfAccount() {
            // Given
            String registered = MemberFixtures.email("reset-flood");
            MemberFixtures.activeMember(admins, mails, registered, "한도");
            String unknown = MemberFixtures.email("reset-flood-none");
            AdminBrowser browser = admins.newBrowser();
            List<Integer> statuses = new ArrayList<>();

            // When
            for (String email : List.of(registered, unknown)) {
                // 가입하며 쓴 메일 한도와 같은 IP의 한도를 비우고 두 주소를 같은 조건에서 비교한다
                MemberFixtures.superuser()
                        .sql("TRUNCATE kasl.rate_limit")
                        .update();
                String body = "{\"email\":" + MemberFixtures.json(email) + "}";
                for (int attempt = 0; attempt < 6; attempt++) {
                    statuses.add(browser.postJson(RESET_REQUEST, body)
                            .getStatus());
                }
            }

            // Then
            assertThat(statuses.subList(0, 6)).isEqualTo(statuses.subList(6, 12));
        }

        @Test
        @DisplayName("한 주소로 가는 메일은 한 시간에 5통까지다: 여섯 번째 요청은 429다")
        void requestPasswordReset_sixthRequestInAnHour_isThrottled() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String body = "{\"email\":" + MemberFixtures.json(MemberFixtures.email("flood")) + "}";
            for (int attempt = 0; attempt < 5; attempt++) {
                browser.postJson(RESET_REQUEST, body);
            }

            // When
            MockHttpServletResponse response = browser.postJson(RESET_REQUEST, body);

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }
    }

    @Nested
    @DisplayName("내 정보 테스트")
    class MeTest {

        @Test
        @DisplayName("내 정보에는 이메일, 닉네임, 동의 상태, 세션의 만료 시각이 있다")
        void me_loggedIn_returnsProfileConsentsAndSession() {
            // Given
            String email = MemberFixtures.email("me");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "내 정보");

            // When
            JsonNode me = member.json(member.get(ME));

            // Then
            assertThat(List.of(me.get("email")
                    .asString(),
                    me.get("nickname")
                            .asString(),
                    me.get("consents")
                            .get(0)
                            .get("item")
                            .asString(),
                    me.get("session")
                            .get("idleExpiresAt")
                            .asString()))
                    .containsExactly(email, "내 정보", MemberTestApplication.CONSENT, "2026-01-01T01:00:00Z");
        }

        @Test
        @DisplayName("닉네임과 언어를 바꿀 수 있다")
        void update_nicknameAndLocale_areStored() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("edit"), "바꾸기 전");

            // When
            JsonNode me = member.json(member.putJson(ME,
                    "{\"nickname\":\"바꾼 뒤\",\"locale\":\"en\",\"version\":" + MemberFixtures.version(member) + "}"));

            // Then
            assertThat(me.get("nickname")
                    .asString() + "/"
                    + me.get("locale")
                            .asString())
                    .isEqualTo("바꾼 뒤/en");
        }

        @Test
        @DisplayName("두 탭에서 연 내 정보를 차례로 바꾸면 나중 저장은 409이고 먼저 저장한 값이 남는다. 버전이 없어도 409다")
        void update_staleVersion_isConflictAndKeepsFirstSave() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("two-tabs"), "바꾸기 전");
            long version = MemberFixtures.version(member);
            int first = member.putJson(ME, "{\"nickname\":\"첫 탭\",\"version\":" + version + "}")
                    .getStatus();

            // When
            MockHttpServletResponse second = member.putJson(ME, "{\"nickname\":\"둘째 탭\",\"version\":" + version + "}");
            int without = member.putJson(ME, "{\"nickname\":\"버전 없음\"}")
                    .getStatus();

            // Then
            assertThat(first + " " + second.getStatus() + " " + member.json(second)
                    .get("code")
                    .asString() + " " + without + " "
                    + member.json(member.get(ME))
                            .get("nickname")
                            .asString())
                    .isEqualTo("200 409 conflict 409 첫 탭");
        }

        @ParameterizedTest
        @ValueSource(strings = {"관리자", "관 리 자", "우리 운영자", "ａｄｍｉｎ"})
        @DisplayName("관리자로 보이는 닉네임으로는 바꿀 수 없다: 띄어쓰기와 전각 글자로 꾸며도 같다")
        void update_reservedNickname_isRejected(String nickname) {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("edit-reserved"),
                    "바꾸기 전");

            // When
            MockHttpServletResponse response = member.putJson(ME, "{\"nickname\":" + MemberFixtures.json(nickname)
                    + "}");

            // Then
            assertThat(response.getStatus() + " " + member.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 nickname");
        }

        @Test
        @DisplayName("쓰던 닉네임이 나중에 사이트 이름과 같아져도 그대로 두고 언어만 바꿀 수 있다")
        void update_unchangedNicknameNowReserved_isAccepted() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("edit-kept"),
                    "데모재단");
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단", SettingChange.withoutReason());

            // When
            MockHttpServletResponse kept = member.putJson(ME,
                    "{\"nickname\":\"데모재단\",\"locale\":\"en\",\"version\":" + MemberFixtures.version(member) + "}");
            MemberFixtures.clearSiteName(settings);

            // Then
            assertThat(kept.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("지금 비밀번호가 틀리면 비밀번호를 바꿀 수 없다")
        void changePassword_wrongCurrentPassword_isRejected() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("pw"), "비밀번호");

            // When
            MockHttpServletResponse response = member.postJson(ME + "/password", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + ",\"newPassword\":" + MemberFixtures.json(
                            MemberFixtures.OTHER_PASSWORD)
                    + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(member.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("currentPassword");
        }

        @Test
        @DisplayName("새 비밀번호가 지금과 같으면 400이고 알림 메일도 가지 않는다")
        void changePassword_sameAsCurrent_isRejectedWithoutMail() {
            // Given
            String email = MemberFixtures.email("same");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "같은 비밀번호");
            outbox.deliverPending();
            mails.clear();

            // When
            MockHttpServletResponse response = member.postJson(ME + "/password", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"newPassword\":" + MemberFixtures.json(
                            MemberFixtures.PASSWORD)
                    + "}");
            outbox.deliverPending();

            // Then
            JsonNode error = member.json(response)
                    .get("errors")
                    .get(0);
            assertThat(response.getStatus() + " " + error.get("field")
                    .asString() + " "
                    + error.get("message")
                            .asString()
                    + " " + mails.to(email)
                            .size())
                    .isEqualTo("400 newPassword 지금 사용하는 비밀번호와 같습니다. 다른 비밀번호를 입력해 주세요. 0");
        }

        @Test
        @DisplayName("비밀번호 변경 알림은 로그인하지 못해도 따라 할 수 있는 재설정을 안내한다")
        void changePassword_valid_mailGuidesToReset() {
            // Given
            String email = MemberFixtures.email("change-guide");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "변경 안내");

            // When
            member.postJson(ME + "/password", passwordBody(MemberFixtures.PASSWORD));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .text()).contains("로그인 화면의 \"비밀번호 찾기\"에서", "로그인하지 못해도 할 수 있습니다")
                    .doesNotContain("이메일 계정의 비밀번호도");
        }

        @Test
        @DisplayName("비밀번호를 바꾸면 다른 기기의 세션은 끝나고 알림 메일이 간다")
        void changePassword_valid_endsOtherSessionsAndNotifies() {
            // Given
            String email = MemberFixtures.email("change");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "변경");
            AdminBrowser otherDevice = admins.newBrowser();
            otherDevice.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));
            mails.clear();

            // When
            MockHttpServletResponse response = member.postJson(ME + "/password", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"newPassword\":" + MemberFixtures.json(
                            MemberFixtures.OTHER_PASSWORD)
                    + "}");
            outbox.deliverPending();

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(List.of(member.get(ME)
                    .getStatus(),
                    otherDevice.get(ME)
                            .getStatus()))
                    .containsExactly(200, 401);
            assertThat(mails.lastTo(email)
                    .subject()).contains("비밀번호가 변경되었습니다");
        }
    }

    @Nested
    @DisplayName("requireCurrentPassword 테스트")
    class RequireCurrentPasswordTest {

        @Test
        @DisplayName("남이 로그인 화면에서 잠금을 걸어도 로그인한 회원은 맞는 지금 비밀번호로 비밀번호를 바꿀 수 있다")
        void changePassword_whileLoginLocked_succeedsWithCorrectCurrentPassword() {
            // Given
            String email = MemberFixtures.email("self-locked");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "잠금 중 변경");
            AdminBrowser stranger = admins.newBrowser();
            for (int attempt = 0; attempt < 5; attempt++) {
                stranger.postJson(LOGIN, MemberFixtures.loginBody(email, wrongPassword(attempt)));
            }

            // When
            MockHttpServletResponse response = member.postJson(ME + "/password", passwordBody(
                    MemberFixtures.PASSWORD));

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("지금 비밀번호 확인의 실패는 로그인 잠금의 횟수에 들어가지 않는다: 로그인 실패 4번 뒤에 본인 확인을 틀려도 로그인은 잠기지 않는다")
        void changePassword_wrongCurrentPassword_doesNotCountTowardLoginLock() {
            // Given
            String email = MemberFixtures.email("self-separate");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "따로 세기");
            AdminBrowser other = admins.newBrowser();
            for (int attempt = 0; attempt < 4; attempt++) {
                other.postJson(LOGIN, MemberFixtures.loginBody(email, wrongPassword(attempt)));
            }
            member.postJson(ME + "/password", passwordBody(wrongPassword(9)));

            // When
            MockHttpServletResponse response = other.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("한 세션에서 지금 비밀번호를 5번 틀리면 다섯 번째 응답이 401 self-check-limit이고 그 세션이 끝난다")
        void changePassword_fifthWrongCurrentPassword_endsSession() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("self-limit"),
                    "세션 한도");
            int fourth = 0;
            for (int attempt = 0; attempt < 4; attempt++) {
                fourth = member.postJson(ME + "/password", passwordBody(wrongPassword(attempt)))
                        .getStatus();
            }

            // When
            MockHttpServletResponse fifth = member.postJson(ME + "/password", passwordBody(wrongPassword(4)));

            // Then
            assertThat(List.of(String.valueOf(fourth), String.valueOf(fifth.getStatus()), member.json(fifth)
                    .path("code")
                    .asString(""),
                    String.valueOf(member.get(ME)
                            .getStatus())))
                    .as("네 번째 응답, 다섯 번째 응답과 그 code, 그 뒤의 내 정보")
                    .containsExactly("400", "401", "self-check-limit", "401");
        }

        @Test
        @DisplayName("본인 확인 한도로 끝나는 것은 그 세션뿐이다: 다른 기기의 세션은 남고 로그인도 잠기지 않는다")
        void changePassword_fifthWrongCurrentPassword_keepsOtherSessionsAndLogin() {
            // Given
            String email = MemberFixtures.email("self-other");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "다른 기기");
            AdminBrowser otherDevice = admins.newBrowser();
            otherDevice.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));

            // When
            for (int attempt = 0; attempt < 5; attempt++) {
                member.postJson(ME + "/password", passwordBody(wrongPassword(attempt)));
            }

            // Then
            assertThat(List.of(otherDevice.get(ME)
                    .getStatus(),
                    member.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                            .getStatus()))
                    .as("다른 기기의 내 정보, 끝난 브라우저에서 다시 로그인")
                    .containsExactly(200, 200);
        }

        @Test
        @DisplayName("지금 비밀번호를 맞히면 그 세션에서 센 것을 지운다: 4번 틀리고 맞힌 뒤 다시 4번 틀려도 세션이 남는다")
        void requestEmailChange_correctPasswordBetweenFailures_resetsSessionCount() {
            // Given
            String email = MemberFixtures.email("self-reset");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "다시 세기");
            for (int attempt = 0; attempt < 4; attempt++) {
                member.postJson(ME + "/password", passwordBody(wrongPassword(attempt)));
            }
            int confirmed = member.postJson(ME + "/email", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"newEmail\":"
                    + MemberFixtures.json(MemberFixtures.email(
                            "self-reset-new"))
                    + "}")
                    .getStatus();

            // When
            for (int attempt = 4; attempt < 8; attempt++) {
                member.postJson(ME + "/password", passwordBody(wrongPassword(attempt)));
            }

            // Then
            assertThat(List.of(confirmed, member.get(ME)
                    .getStatus())).as("맞는 비밀번호의 이메일 변경 요청, 그 뒤 4번 틀린 다음의 내 정보")
                    .containsExactly(204, 200);
        }

        @Test
        @DisplayName("한 세션으로 틀린 지금 비밀번호 15개를 동시에 보내도 해시 비교까지 가는 것(bad-current-password 기록)은 한도(5) 이하다")
        void changePassword_concurrentWrongCurrentPasswords_comparesAtMostLimit() throws Exception {
            // Given: 같은 세션 쿠키를 가진 브라우저 15개(CSRF 토큰은 미리 받는다)
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("self-race"),
                    "동시 확인");
            String session = String.valueOf(member.cookie(SESSION_COOKIE));
            int requests = 15;
            List<AdminBrowser> browsers = new ArrayList<>();
            for (int index = 0; index < requests; index++) {
                AdminBrowser browser = admins.newBrowser();
                browser.get("/api/public/csrf-token");
                browser.setCookie(SESSION_COOKIE, session);
                browsers.add(browser);
            }
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(requests);
            List<Future<Integer>> results = new ArrayList<>();

            // When
            try {
                for (int index = 0; index < requests; index++) {
                    AdminBrowser browser = browsers.get(index);
                    String body = passwordBody(wrongPassword(index));
                    results.add(pool.submit(() -> {
                        start.await();
                        return browser.postJson(ME + "/password", body)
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
                             WHERE action = 'member.login.failure' AND detail->>'reason' = 'bad-current-password'
                            """)
                    .query(Integer.class)
                    .single();
            assertThat(compared).isBetween(1, 5);
        }

        @Test
        @DisplayName("본인 확인 한도로 세션이 끝나면 본인에게 보안 알림 메일이 간다")
        void changePassword_fifthWrongCurrentPassword_notifiesMember() {
            // Given
            String email = MemberFixtures.email("self-mail");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "알림");
            mails.clear();

            // When
            for (int attempt = 0; attempt < 5; attempt++) {
                member.postJson(ME + "/password", passwordBody(wrongPassword(attempt)));
            }
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .subject()).contains("로그아웃");
        }

        @Test
        @DisplayName("본인 확인 한도로 세션을 끝낸 것은 감사 로그(member.self-check.limit)에 남고 계정 잠금(member.lock)은 남지 않는다")
        void changePassword_fifthWrongCurrentPassword_recordsAudit() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("self-audit"),
                    "감사");

            // When
            for (int attempt = 0; attempt < 5; attempt++) {
                member.postJson(ME + "/password", passwordBody(wrongPassword(attempt)));
            }

            // Then
            assertThat(MemberFixtures.auditActions()).contains("member.self-check.limit")
                    .doesNotContain("member.lock");
        }
    }

    @Nested
    @DisplayName("동의 테스트")
    class ConsentTest {

        @Test
        @DisplayName("선택 항목에 동의하면 시각과 문구의 버전이 남는다")
        void agree_optionalItem_recordsVersionAndTime() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("agree"), "동의");

            // When
            JsonNode consent = member.json(member.perform(MockMvcRequestBuilders
                    .put(ME + "/consents/" + MemberTestApplication.CONSENT)))
                    .get("consents")
                    .get(0);

            // Then
            assertThat(consent.get("agreed")
                    .asBoolean() + "/"
                    + consent.get("agreedVersion")
                            .asString()
                    + "/" + consent.get("agreedAt")
                            .asString())
                    .isEqualTo("true/1/2026-01-01T00:00:00Z");
        }

        @Test
        @DisplayName("동의는 언제든 철회할 수 있고 기록은 철회 시각과 함께 남는다")
        void withdraw_agreedItem_keepsRowWithWithdrawnAt() {
            // Given
            String email = MemberFixtures.email("revoke");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "철회");
            member.perform(MockMvcRequestBuilders.put(ME + "/consents/"
                    + MemberTestApplication.CONSENT));

            // When
            JsonNode consent = member.json(member.delete(ME + "/consents/" + MemberTestApplication.CONSENT))
                    .get("consents")
                    .get(0);

            // Then
            assertThat(consent.get("agreed")
                    .asBoolean()).isFalse();
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_consent WHERE withdrawn_at IS NOT NULL")
                    .query(Long.class)
                    .single()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("withdraw 테스트")
    class WithdrawTest {

        private long createNote(long memberId) {
            return MemberFixtures.superuser()
                    .sql("INSERT INTO site.member_note (member_id, body) VALUES (:memberId, '회원이 쓴 글') RETURNING id")
                    .param("memberId", memberId)
                    .query(Long.class)
                    .single();
        }

        @Test
        @DisplayName("게시물 처리를 고르지 않은 탈퇴 요청은 400이다(기본 선택 없음)")
        void withdraw_withoutContentChoice_isRejected() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("choice"), "선택 없음");

            // When
            MockHttpServletResponse response = member.postJson(ME + "/withdrawal",
                    "{\"currentPassword\":" + MemberFixtures
                            .json(MemberFixtures.PASSWORD) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("탈퇴하면 회원을 참조하는 모든 테이블에서 그 회원의 행이 사라진다(회원 파기 검사)")
        void withdraw_valid_leavesNoRowReferencingMember() {
            // Given
            String email = MemberFixtures.email("leave");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "탈퇴");
            long memberId = MemberFixtures.memberId(email);
            member.perform(MockMvcRequestBuilders.put(ME + "/consents/"
                    + MemberTestApplication.CONSENT));
            createNote(memberId);
            MemberPurgeInspector inspector = new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            MockHttpServletResponse response = member.postJson(ME + "/withdrawal",
                    "{\"currentPassword\":" + MemberFixtures
                            .json(MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(inspector.remainingRows(memberId)).isEmpty();
        }

        @Test
        @DisplayName("탈퇴하고 보낼 메일을 다 보내면 발송 대기에 그 회원의 주소가 평문으로 남지 않는다(받는 사람 키만 남는다)")
        void withdraw_afterDelivery_leavesNoOutboxAddress() {
            // Given
            String email = MemberFixtures.email("leave-outbox");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "탈퇴 메일");
            MemberPurgeInspector inspector = new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            member.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"contentChoice\":\"KEEP\"}");

            // When
            outbox.deliverPending();

            // Then
            assertThat(inspector.remainingOutboxAddresses(email)).isZero();
        }

        @Test
        @DisplayName("회원 파기 검사는 사이트 테이블의 참조까지 카탈로그에서 찾는다")
        void references_catalog_includesSiteTable() {
            // Given
            MemberPurgeInspector inspector = new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            List<String> tables = inspector.references()
                    .stream()
                    .map(reference -> reference.schema() + "." + reference.table())
                    .toList();

            // Then
            assertThat(tables).contains("site.member_note", "kasl.member_session", "kasl.member_token",
                    "kasl.member_consent", "kasl.member_incident_recipient");
        }

        @Test
        @DisplayName("\"게시물 삭제\"를 고르면 글이 바로 숨겨지고, 야간 작업이 내용을 바꾼다")
        void withdraw_deleteChoice_hidesContentNowAndPurgesLater(@Autowired MemberJobs jobs) {
            // Given
            String email = MemberFixtures.email("erase");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "삭제 선택");
            long noteId = createNote(MemberFixtures.memberId(email));
            member.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"contentChoice\":\"DELETE\"}");
            String before = noteState(noteId);

            // When
            jobs.purgeWithdrawnContent();

            // Then
            assertThat(List.of(before, noteState(noteId))).containsExactly("true|회원이 쓴 글", "true|삭제된 게시물입니다");
        }

        @Test
        @DisplayName("탈퇴한 뒤에는 그 세션으로 부를 수 없고 같은 주소로 로그인할 수도 없다")
        void withdraw_valid_endsSessionAndLogin() {
            // Given
            String email = MemberFixtures.email("gone");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "떠난 회원");
            member.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"contentChoice\":\"KEEP\"}");

            // When
            List<Integer> statuses = List.of(member.get(ME)
                    .getStatus(),
                    member.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(401, 401);
        }

        private String noteState(long noteId) {
            return MemberFixtures.superuser()
                    .sql("SELECT hidden || '|' || body FROM site.member_note WHERE id = :id")
                    .param("id", noteId)
                    .query(String.class)
                    .single();
        }
    }
}
