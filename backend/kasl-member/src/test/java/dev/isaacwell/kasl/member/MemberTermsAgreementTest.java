package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.policy.PolicyKind;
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
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 가입할 때의 이용약관 동의: 화면이 보여 준 버전이 지금 시행 중인 버전일 때만 가입시키고, 그 버전과 시각을 회원 행과 감사 로그에 적는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberTermsAgreementTest {

    private static final String SIGNUP = "/api/member/auth/signup";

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

    private static long memberCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("동의한 버전이 없으면 400이고 termsVersion 칸의 오류로 이용약관에 동의해야 한다고 알린다")
        void signUp_withoutTermsVersion_isRejected() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            MemberFixtures.verifyEmail(visitor, mails, MemberFixtures.email("no-terms"));

            // When
            MockHttpServletResponse response = visitor.postJson(SIGNUP, "{\"password\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"nickname\":\"동의 없음\",\"ageOver14\":true}");

            // Then
            JsonNode error = visitor.json(response)
                    .at("/errors/0");
            assertThat(List.of(response.getStatus(), error.get("field")
                    .asString(),
                    error.get("message")
                            .asString(),
                    memberCount())).containsExactly(400, "termsVersion",
                            "이용약관에 동의해야 가입할 수 있습니다.", 0L);
        }

        @Test
        @DisplayName("화면을 연 뒤에 새 버전이 시행됐으면 409 terms-changed이고, 새 버전에 동의하면 이어서 가입한다")
        void signUp_afterTermsChanged_requiresNewVersion() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            MemberFixtures.verifyEmail(visitor, mails, MemberFixtures.email("old-terms"));
            admins.enforceDocument(PolicyKind.TERMS);

            // When
            MockHttpServletResponse old = visitor.postJson(SIGNUP, MemberFixtures.signUpBody("바뀐 약관", 1));

            // Then
            String code = visitor.json(old)
                    .get("code")
                    .asString();
            int retried = visitor.postJson(SIGNUP, MemberFixtures.signUpBody("바뀐 약관", 2))
                    .getStatus();
            assertThat(List.of(old.getStatus(), code, retried)).containsExactly(409, "terms-changed", 200);
        }

        @Test
        @DisplayName("가입하면 동의한 버전과 시각이 회원 행에, 버전이 감사 기록에 남고 내 정보와 관리자의 회원 상세에 보인다")
        void signUp_withCurrentVersion_recordsAgreement() {
            // Given
            String email = MemberFixtures.email("agreed");

            // When
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "동의한 회원");

            // Then
            long id = MemberFixtures.memberId(email);
            String audited = MemberFixtures.superuser()
                    .sql("SELECT detail ->> 'termsVersion' FROM kasl_audit.audit_log WHERE action = 'member.signup'")
                    .query(String.class)
                    .single();
            JsonNode mine = member.json(member.get("/api/member/me"))
                    .get("terms");
            AdminBrowser admin = admins.loginWith("members:VIEW")
                    .reauthenticate();
            JsonNode detail = admin.json(admin.get("/api/admin/members/" + id))
                    .get("terms");
            boolean agreedAtSignup = MemberFixtures.superuser()
                    .sql("SELECT terms_version = 1 AND terms_agreed_at = created_at FROM kasl.member WHERE id = :id")
                    .param("id", id)
                    .query(Boolean.class)
                    .single();
            assertThat(List.of(agreedAtSignup, audited, mine.get("currentVersion")
                    .asInt(),
                    mine.get("agreedVersion")
                            .asInt(),
                    detail.get("agreedVersion")
                            .asInt(),
                    detail.get("agreedAt")
                            .asString()
                            .equals(mine.get("agreedAt")
                                    .asString())))
                    .containsExactly(true, "1", 1, 1, 1, true);
        }
    }
}
