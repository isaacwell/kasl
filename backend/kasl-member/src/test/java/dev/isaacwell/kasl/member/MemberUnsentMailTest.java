package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.internal.MemberEmailCodes;
import dev.isaacwell.kasl.member.internal.MemberTokens;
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

/**
 * 메일을 보내지 못한 인증 코드와 재설정 링크: 받지 못한 그 값만 버리고, 그사이 새로 받은 값과 마친 확인은 남긴다. 발송은 요청 처리 밖에서 하므로 실패가 늦게 돌아올 수 있다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberUnsentMailTest {

    private static final String BINDING = "늦은 실패를 보는 브라우저";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberEmailCodes codes;

    @Autowired
    private MemberTokens tokens;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static int count(String table) {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl." + table)
                .query(Integer.class)
                .single();
    }

    private static int post(AdminBrowser browser, String path, String body) {
        return browser.postJson(path, body)
                .getStatus();
    }

    private static String emailBody(String email) {
        return "{\"email\":" + MemberFixtures.json(email) + "}";
    }

    private MemberEmailCodes.Issued issueSignup() {
        return codes.issue(BINDING, MemberEmailCodes.Purpose.SIGNUP, null, MemberFixtures.email("unsent"), "ko");
    }

    private MemberEmailCodes.Outcome check(MemberEmailCodes.Issued issued) {
        return codes.check(BINDING, MemberEmailCodes.Purpose.SIGNUP, null, issued.code())
                .outcome();
    }

    @Nested
    @DisplayName("보내지 못한 메일 테스트")
    class UnsentTest {

        @Test
        @DisplayName("가입·이메일 변경의 코드 메일이나 이미 가입됐다는 안내를 보내지 못하면 코드 행이, 재설정 메일을 보내지 못하면 링크가 남지 않는다")
        void request_mailFailure_discardsIssued() {
            // Given
            String taken = MemberFixtures.email("unsent-taken");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, taken, "받는 회원");
            AdminBrowser other = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("unsent-other"),
                    "다른 회원");
            AdminBrowser visitor = admins.newBrowser();
            mails.failing(true);

            // When
            List<Integer> statuses = List.of(
                    post(visitor, "/api/member/auth/signup/code", emailBody(MemberFixtures.email("unsent-new"))),
                    post(admins.newBrowser(), "/api/member/auth/signup/code", emailBody(taken)),
                    post(member, "/api/member/me/email", changeBody(MemberFixtures.email("unsent-change"))),
                    post(other, "/api/member/me/email", changeBody(taken)),
                    post(visitor, "/api/member/auth/password-reset/request", emailBody(taken)));

            // Then
            assertThat(statuses).containsOnly(204);
            assertThat(count("member_email_code") + " " + count("member_token")).isEqualTo("0 0");
        }

        private static String changeBody(String newEmail) {
            return "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"newEmail\":"
                    + MemberFixtures.json(newEmail) + "}";
        }
    }

    @Nested
    @DisplayName("discard 테스트")
    class DiscardTest {

        @Test
        @DisplayName("앞 코드의 발송 실패가 늦게 돌아와도 그사이 새로 받은 코드는 남아 맞는다")
        void discardCode_afterNewCode_keepsNewCode() {
            // Given
            MemberEmailCodes.Issued first = issueSignup();
            MemberEmailCodes.Issued second = issueSignup();

            // When
            codes.discard(first);

            // Then
            assertThat(check(second)).isEqualTo(MemberEmailCodes.Outcome.MATCHED);
        }

        @Test
        @DisplayName("발송 실패가 늦게 돌아와도 그 코드로 마친 가입의 확인은 남는다")
        void discardCode_afterVerified_keepsVerification() {
            // Given
            MemberEmailCodes.Issued issued = issueSignup();
            check(issued);

            // When
            codes.discard(issued);

            // Then
            assertThat(codes.verifiedSignupEmail(BINDING)).contains(MemberFixtures.email("unsent"));
        }

        @Test
        @DisplayName("앞 재설정 메일의 발송 실패가 늦게 돌아와도 그사이 새로 받은 링크는 쓸 수 있다")
        void discardToken_afterNewToken_keepsNewToken() {
            // Given
            String email = MemberFixtures.email("unsent-reset");
            MemberFixtures.activeMember(admins, mails, email, "재설정 회원");
            long memberId = MemberFixtures.superuser()
                    .sql("SELECT id FROM kasl.member WHERE email = :email")
                    .param("email", email)
                    .query(Long.class)
                    .single();
            MemberTokens.Issued first = tokens.issue(memberId, MemberTokens.RESET, Duration.ofMinutes(30));
            MemberTokens.Issued second = tokens.issue(memberId, MemberTokens.RESET, Duration.ofMinutes(30));

            // When
            tokens.discard(first);

            // Then
            assertThat(tokens.consume(second.token(), MemberTokens.RESET)).contains(memberId);
        }
    }
}
