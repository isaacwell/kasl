package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RowLockRace;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 다른 회원이 사용하는 닉네임은 가입과 닉네임 변경에서 받지 않는다. 초대 가입은 {@link MemberInviteTest}, 승인 대기 회원의 닉네임은 {@link MemberApprovalTest}가 본다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class MemberNicknameDuplicateTest {

    private static final String ME = "/api/member/me";

    private static final String SIGNUP = "/api/member/auth/signup";

    private static final String TAKEN = "400 nickname 다른 회원이 이미 사용하고 있는 닉네임입니다. "
            + "대문자와 소문자, 띄어쓰기만 다른 닉네임도 같은 닉네임으로 봅니다. 다른 닉네임을 입력해 주세요.";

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

    private AdminBrowser createMember(String name, String nickname) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), nickname);
    }

    /** 이메일 확인까지 마치고 가입 정보만 남은 브라우저. */
    private AdminBrowser createVerifiedVisitor(String name) {
        AdminBrowser browser = admins.newBrowser();
        MemberFixtures.verifyEmail(browser, mails, MemberFixtures.email(name));
        return browser;
    }

    private static MockHttpServletResponse signUp(AdminBrowser visitor, String nickname) {
        return visitor.postJson(SIGNUP, MemberFixtures.signUpBody(nickname));
    }

    private static MockHttpServletResponse rename(AdminBrowser member, String nickname) {
        return member.putJson(ME, "{\"nickname\":" + MemberFixtures.json(nickname) + ",\"version\":" + MemberFixtures
                .version(member) + "}");
    }

    /** 상태 코드와 첫 필드 오류의 칸·문구. */
    private static String fieldError(AdminBrowser browser, MockHttpServletResponse response) {
        JsonNode error = browser.json(response)
                .path("errors")
                .path(0);
        return response.getStatus() + " " + error.path("field")
                .asString() + " "
                + error.path("message")
                        .asString();
    }

    /** 다른 요청이 같은 닉네임의 회원을 커밋하기 직전에 작업을 시작해, 미리 보는 조회는 통과하고 DB의 고유 조건에서 만나게 한다. */
    private static MockHttpServletResponse raceWithSameNickname(Callable<MockHttpServletResponse> job) {
        return RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                .database()
                .superuserDataSource(), """
                        INSERT INTO kasl.member (email, nickname, nickname_key, locale, status, email_verified_at,
                                                 status_changed_at, terms_version, terms_agreed_at, created_at,
                                                 updated_at)
                        VALUES ('nickname-race@example.com', '먼저 온 회원', '먼저온회원', 'ko', 'ACTIVE', now(), now(), 1,
                                now(), now(), now())
                        """, job);
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @ParameterizedTest(name = "{2}")
        @CsvSource({"배드민턴,배드민턴,같은 글자", "Badminton,badminton,대소문자", "홍 길동,홍길동,띄어쓰기", "badminton,ｂａｄｍｉｎｔｏｎ,전각 글자",
                "badminton,'bad\u200Bminton',보이지 않는 글자"})
        @DisplayName("다른 회원의 닉네임과 같거나 꾸밈만 다르면 400이고 닉네임 칸의 오류로 알린다")
        void signUp_nicknameTaken_isFieldError(String taken, String nickname, String difference) {
            // Given
            createMember("first", taken);
            AdminBrowser visitor = createVerifiedVisitor("second");

            // When
            MockHttpServletResponse response = signUp(visitor, nickname);

            // Then
            assertThat(fieldError(visitor, response)).as(difference)
                    .isEqualTo(TAKEN);
        }

        @Test
        @DisplayName("닉네임이 겹쳐 거절된 뒤 닉네임만 고쳐 다시 보내면 가입된다")
        void signUp_afterTakenNickname_canRetry() {
            // Given
            createMember("first", "홍길동");
            AdminBrowser visitor = createVerifiedVisitor("second");
            signUp(visitor, "홍길동");

            // When
            MockHttpServletResponse response = signUp(visitor, "홍길동2");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("보이지 않는 글자뿐인 닉네임은 비어 있는 닉네임으로 보고 거절한다")
        void signUp_invisibleNickname_isInvalid() {
            // Given
            AdminBrowser visitor = createVerifiedVisitor("blank");

            // When
            MockHttpServletResponse response = signUp(visitor, "\u3164\u200B");

            // Then
            assertThat(fieldError(visitor, response)).isEqualTo("400 nickname 닉네임은 1자 이상 30자 이하로 입력해 주세요.");
        }

        @Test
        @DisplayName("정지된 회원의 닉네임도 사용할 수 없다")
        void signUp_nicknameOfSuspendedMember_isTaken() {
            // Given
            createMember("halted", "멈춘 회원");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = now()")
                    .update();
            AdminBrowser visitor = createVerifiedVisitor("second");

            // When
            MockHttpServletResponse response = signUp(visitor, "멈춘 회원");

            // Then
            assertThat(fieldError(visitor, response)).isEqualTo(TAKEN);
        }

        @Test
        @DisplayName("회원이 탈퇴하면 그 닉네임으로 바로 가입할 수 있다")
        void signUp_nicknameOfWithdrawnMember_isFree() {
            // Given
            AdminBrowser leaving = createMember("leaving", "떠난 회원");
            int withdrawn = leaving.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                    .getStatus();
            AdminBrowser visitor = createVerifiedVisitor("next");

            // When
            MockHttpServletResponse response = signUp(visitor, "떠난 회원");

            // Then
            assertThat(withdrawn + " " + response.getStatus()).isEqualTo("204 200");
        }

        @Test
        @DisplayName("동시에 같은 닉네임으로 가입하면 늦은 사람은 이메일 중복이 아니라 닉네임 중복 오류를 받는다")
        void signUp_concurrentSameNickname_reportsNickname() {
            // Given
            AdminBrowser visitor = createVerifiedVisitor("late");

            // When
            MockHttpServletResponse response = raceWithSameNickname(() -> signUp(visitor, "먼저 온 회원"));

            // Then
            assertThat(fieldError(visitor, response)).isEqualTo(TAKEN);
        }
    }

    @Nested
    @DisplayName("updateProfile 테스트")
    class UpdateProfileTest {

        @Test
        @DisplayName("다른 회원의 닉네임으로 바꾸면 400이다")
        void updateProfile_nicknameTaken_isFieldError() {
            // Given
            createMember("first", "홍길동");
            AdminBrowser member = createMember("second", "김길동");

            // When
            MockHttpServletResponse response = rename(member, "홍 길동");

            // Then
            assertThat(fieldError(member, response)).isEqualTo(TAKEN);
        }

        @Test
        @DisplayName("자기 닉네임의 대소문자와 띄어쓰기만 바꾸는 것은 된다")
        void updateProfile_ownNicknameRestyled_isAccepted() {
            // Given
            AdminBrowser member = createMember("restyle", "badminton");

            // When
            MockHttpServletResponse response = rename(member, "Bad Minton");

            // Then
            assertThat(response.getStatus() + " " + member.json(response)
                    .get("nickname")
                    .asString()).isEqualTo("200 Bad Minton");
        }

        @Test
        @DisplayName("동시에 다른 회원이 그 닉네임을 먼저 사용하면 닉네임 중복 오류를 받는다")
        void updateProfile_concurrentSameNickname_reportsNickname() {
            // Given
            AdminBrowser member = createMember("late", "늦은 회원");

            // When
            MockHttpServletResponse response = raceWithSameNickname(() -> rename(member, "먼저 온 회원"));

            // Then
            assertThat(fieldError(member, response)).isEqualTo(TAKEN);
        }
    }
}
