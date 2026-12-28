package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.FakeIdentityVerifier;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.TermsRequiredException;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 이용약관을 시행하기 전에는 회원 가입을 받지 않는다. 가입은 이용약관에 동의하는 계약이라 동의할 약관이 있어야 한다. 이 클래스는 처리방침만 시행한 DB에서 시작한다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.under-14=guardian-consent")
class MemberTermsPendingTest {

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
        admins.enforceDocument(PolicyKind.PRIVACY_POLICY);
    }

    private static String rejection(AdminBrowser browser, MockHttpServletResponse response) {
        return response.getStatus() + " " + browser.json(response)
                .get("code")
                .asString();
    }

    private static long memberCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("signupOptions 테스트")
    class SignupOptionsTest {

        @Test
        @DisplayName("시행 전에는 termsPending이 참이고 버전이 없으며, 시행하면 그 버전과 시행 시각이 온다")
        void signupOptions_untilEnforced_isPending() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            JsonNode before = visitor.json(visitor.get(OPTIONS));

            // When
            admins.enforceDocument(PolicyKind.TERMS);

            // Then
            JsonNode after = visitor.json(visitor.get(OPTIONS));
            assertThat(List.of(before.get("termsPending")
                    .asBoolean(),
                    before.get("termsVersion")
                            .isNull(),
                    before.get("termsEffectiveFrom")
                            .isNull(),
                    after.get("termsPending")
                            .asBoolean(),
                    after.get("termsVersion")
                            .asInt(),
                    after.get("termsEffectiveFrom")
                            .isNull()))
                    .containsExactly(true, true, true, false, 1,
                            false);
        }
    }

    @Nested
    @DisplayName("requestSignupCode 테스트")
    class RequestSignupCodeTest {

        @Test
        @DisplayName("시행 전에는 가입의 첫 단계(인증 코드 요청)부터 409 terms-required이고 메일을 보내지 않는다")
        void requestSignupCode_withoutTerms_rejectsWithoutMail() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson("/api/member/auth/signup/code", "{\"email\":"
                    + MemberFixtures.json(MemberFixtures.email("terms-pending")) + "}");

            // Then
            assertThat(rejection(visitor, response) + " " + mails.all()
                    .size()).isEqualTo("409 " + TermsRequiredException.CODE + " 0");
        }
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("시행 전에는 가입의 마지막 단계도 409 terms-required이고 계정을 만들지 않는다")
        void signUp_withoutTerms_rejects() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson("/api/member/auth/signup", MemberFixtures
                    .signUpBody("시행 전 회원"));

            // Then
            assertThat(rejection(visitor, response) + " " + memberCount()).isEqualTo("409 "
                    + TermsRequiredException.CODE + " 0");
        }
    }

    @Nested
    @DisplayName("startGuardian 테스트")
    class StartGuardianTest {

        @Test
        @DisplayName("시행 전에는 만 14세 미만 가입을 위한 보호자 본인인증도 409 terms-required로 시작하지 않는다")
        void startGuardian_withoutTerms_rejects() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson("/api/member/auth/guardian/start",
                    "{\"purpose\":\"SIGNUP\",\"provider\":" + MemberFixtures.json(FakeIdentityVerifier.PROVIDER)
                            + ",\"statementVersion\":\"3\"}");

            // Then
            assertThat(rejection(visitor, response)).isEqualTo("409 " + TermsRequiredException.CODE);
        }
    }

    @Nested
    @DisplayName("이미 가입한 회원 테스트")
    class ExistingMemberTest {

        @Test
        @DisplayName("시행 중인 이용약관이 없어도 로그인, 재설정 요청, 내 정보, 탈퇴는 된다")
        void existingMember_withoutTerms_keepsAccess() {
            // Given
            admins.enforceDocument(PolicyKind.TERMS);
            String email = MemberFixtures.email("terms-existing");
            AdminBrowser member = admins.newBrowser();
            MemberFixtures.signUpAndVerify(member, mails, email, "먼저 가입한 회원");
            MemberFixtures.superuser()
                    .sql("DELETE FROM kasl.policy_document WHERE kind = 'TERMS'")
                    .update();

            // When
            int reset = member.postJson("/api/member/auth/password-reset/request", "{\"email\":"
                    + MemberFixtures.json(email) + "}")
                    .getStatus();
            int login = member.postJson("/api/member/auth/login", MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD))
                    .getStatus();
            JsonNode terms = member.json(member.get("/api/member/me"))
                    .get("terms");
            int withdrawal = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures
                    .json(MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                    .getStatus();

            // Then
            assertThat(List.of(reset, login, terms.get("currentVersion")
                    .isNull(),
                    terms.get("agreedVersion")
                            .asInt(),
                    withdrawal, memberCount())).containsExactly(204, 200, true, 1, 204, 0L);
        }
    }
}
