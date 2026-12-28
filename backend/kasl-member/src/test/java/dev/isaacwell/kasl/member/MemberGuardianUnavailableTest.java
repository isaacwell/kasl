package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 법정대리인 동의 가입을 켰지만 본인인증 업체 연동이 없는 사이트: 앱은 뜨고, 만 14세 미만 가입은 받지 않으며 아무것도 저장하지 않는다. 가입 화면과 처리방침 사실은 실제 동작대로 알린다. "만 14세 미만
 * 확인됨"으로 표시된 계정에는 보호자 동의를 받을 수 없어 기한에 삭제된다고 알린다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.member.under-14=guardian-consent",
        MemberTestApplication.FAKE_IDENTITY_PROPERTY + "=false"})
class MemberGuardianUnavailableTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private List<PolicyFactProvider> factProviders;

    @BeforeEach
    void resetSharedTestState() {
        MemberFixtures.cleanUp(mails, admins);
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("본인인증 업체가 없으면 보호자 동의 시작과 만 14세 미만 가입이 403 under-14-not-allowed이고 계정을 만들지 않는다")
        void signUp_childWithoutVerifier_isRejected() {
            // Given
            AdminBrowser child = admins.newBrowser();
            MockHttpServletResponse start = child.postJson("/api/member/auth/guardian/start",
                    "{\"purpose\":\"SIGNUP\",\"provider\":\"fake-identity\",\"statementVersion\":\"3\"}");
            MemberFixtures.verifyEmail(child, mails, MemberFixtures.email("noverifier"));

            // When
            MockHttpServletResponse response = child.postJson("/api/member/auth/signup", "{\"password\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"nickname\":\"아이\",\"ageOver14\":false,\"termsVersion\":1}");

            // Then
            assertThat(List.of(String.valueOf(start.getStatus()), child.json(start)
                    .get("code")
                    .asString(), String.valueOf(response.getStatus()),
                    child.json(response)
                            .get("code")
                            .asString(),
                    String.valueOf(MemberFixtures.superuser()
                            .sql("SELECT count(*) FROM kasl.member")
                            .query(Integer.class)
                            .single())))
                    .containsExactly("403", "under-14-not-allowed", "403", "under-14-not-allowed", "0");
        }

        @Test
        @DisplayName("만 14세 이상의 가입은 그대로 된다")
        void signUp_adultWithoutVerifier_succeeds() {
            // When
            String status = MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, MemberFixtures.email("adult"),
                    "어른");

            // Then
            assertThat(status).isEqualTo("ACTIVE");
        }
    }

    @Nested
    @DisplayName("markUnder14 테스트")
    class MarkUnder14Test {

        @Test
        @DisplayName("보호자 동의를 받을 수 없는 사이트에서 표시하면 기한에 삭제된다고 알리고, 로그인해도 동의 화면을 열지 않는다")
        void mark_withoutVerifier_mailsDeletionAndBlocksRestore() {
            // Given
            String email = MemberFixtures.email("unavailable");
            MemberFixtures.activeMember(admins, mails, email, "회원");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            long version = admin.json(admin.get("/api/admin/members/" + id))
                    .get("version")
                    .asLong();
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse marked = admin.postJson("/api/admin/members/" + id + "/under-14",
                    "{\"version\":" + version + ",\"reason\":\"확인\"}");
            MockHttpServletResponse login = browser.postJson("/api/member/auth/login", MemberFixtures.loginBody(
                    email, MemberFixtures.PASSWORD));
            MockHttpServletResponse restore = browser.postJson("/api/member/auth/guardian/start",
                    "{\"purpose\":\"RESTORE\",\"provider\":\"fake-identity\",\"statementVersion\":\"3\"}");

            // Then
            assertThat(List.of(String.valueOf(marked.getStatus()), browser.json(login)
                    .get("guardianConsentAvailable")
                    .asString(), String.valueOf(restore.getStatus()))).containsExactly("200", "false", "403");
            outbox.deliverPending();
            assertThat(mails.lastTo(email)
                    .text()).contains("만 14세 미만 회원을 받지 않아");
        }
    }

    @Nested
    @DisplayName("signupOptions 테스트")
    class SignupOptionsTest {

        @Test
        @DisplayName("가입 화면에는 설정(GUARDIAN_CONSENT)과 받을 수 없다는 사실(guardianConsentAvailable=false)을 함께 준다")
        void signupOptions_withoutVerifier_reportsUnavailable() {
            // When
            AdminBrowser browser = admins.newBrowser();
            JsonNode options = browser.json(browser.get("/api/member/auth/signup-options"));

            // Then
            assertThat(List.of(options.get("under14")
                    .asString(),
                    options.get("guardianConsentAvailable")
                            .asString()))
                    .containsExactly("GUARDIAN_CONSENT", "false");
        }
    }

    @Nested
    @DisplayName("memberPolicyFacts 테스트")
    class MemberPolicyFactsTest {

        @Test
        @DisplayName("처리방침 사실은 실제 동작대로 block이고 법정대리인 사실을 내지 않는다")
        void facts_withoutVerifier_reportBlock() {
            // When
            Map<String, String> facts = factProviders.stream()
                    .flatMap(provider -> provider.facts()
                            .stream())
                    .collect(Collectors.toMap(PolicyFact::key, PolicyFact::value));

            // Then
            assertThat(List.of(facts.get("member.under-14"), String.valueOf(facts.containsKey(
                    "member.under-14.guardian")))).containsExactly("block", "false");
        }
    }
}
