package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.policy.PrivacyPolicyRequiredException;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 처리방침을 시행하기 전에는 회원 가입을 받지 않는다. 가입의 필수 항목은 동의 없이 처리하므로 그 근거를 처리방침으로 공개해야 한다(보호법 제22조 ③·제30조). 이 클래스만 처리방침을 시행하지 않은 빈
 * DB에서 시작한다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberPrivacyPolicyPendingTest {

    private static final String OPTIONS = "/api/member/auth/signup-options";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
    }

    private static List<String> rejection(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> result = new ArrayList<>();
        result.add(Integer.toString(response.getStatus()));
        result.add(browser.json(response)
                .get("code")
                .asString());
        return result;
    }

    @Nested
    @DisplayName("signupOptions 테스트")
    class SignupOptionsTest {

        @Test
        @DisplayName("가입 화면의 설정은 시행 전에 privacyPolicyPending이 참이고, 처리방침을 시행하면 거짓이다")
        void signupOptions_untilEnforced_isPending() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            List<String> result = new ArrayList<>();
            result.add(visitor.json(visitor.get(OPTIONS))
                    .get("privacyPolicyPending")
                    .asString());

            // When
            admins.enforceRequiredDocuments();

            // Then
            result.add(visitor.json(visitor.get(OPTIONS))
                    .get("privacyPolicyPending")
                    .asString());
            assertThat(result).containsExactly("true", "false");
        }
    }

    @Nested
    @DisplayName("requestSignupCode 테스트")
    class RequestSignupCodeTest {

        @Test
        @DisplayName("시행 전에는 가입의 첫 단계(인증 코드 요청)부터 409 privacy-policy-required이고 메일을 보내지 않는다")
        void requestSignupCode_withoutPolicy_rejectsWithoutMail() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson("/api/member/auth/signup/code", "{\"email\":"
                    + MemberFixtures.json(MemberFixtures.email("pending")) + "}");

            // Then
            List<String> result = rejection(visitor, response);
            result.add(Integer.toString(mails.all()
                    .size()));
            assertThat(result).containsExactly("409", PrivacyPolicyRequiredException.CODE, "0");
        }

        @Test
        @DisplayName("처리방침을 시행하면 인증 코드를 보내고 가입할 수 있다")
        void requestSignupCode_afterEnforced_signsUp() {
            // Given
            admins.enforceRequiredDocuments();
            AdminBrowser visitor = admins.newBrowser();

            // When
            String status = MemberFixtures.signUpAndVerify(visitor, mails, MemberFixtures.email("enforced"),
                    "시행 뒤 회원");

            // Then
            assertThat(status).isEqualTo("ACTIVE");
        }
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("시행 전에는 가입의 마지막 단계도 409 privacy-policy-required이고 계정을 만들지 않는다")
        void signUp_withoutPolicy_rejects() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson("/api/member/auth/signup", MemberFixtures
                    .signUpBody("시행 전 회원"));

            // Then
            List<String> result = rejection(visitor, response);
            result.add(Long.toString(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member")
                    .query(Long.class)
                    .single()));
            assertThat(result).containsExactly("409", PrivacyPolicyRequiredException.CODE, "0");
        }
    }
}
