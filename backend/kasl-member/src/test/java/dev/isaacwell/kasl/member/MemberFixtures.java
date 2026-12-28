package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * 회원 모듈 테스트의 공통 데이터와 흐름. 가입(인증 코드)·로그인은 실제 API를 거친다(인증을 우회하지 않는다).
 *
 * <p>
 * 이메일과 비밀번호는 지어낸 값이고 로그 누출 검사에 알린다: 테스트 출력에 나오면 빌드가 실패한다.
 */
final class MemberFixtures {

    /** 규칙을 지키는 테스트용 비밀번호. */
    static final String PASSWORD = "Maple-Harbor-Lantern-27";

    /** 규칙을 지키는 또 다른 테스트용 비밀번호. */
    static final String OTHER_PASSWORD = "Cedar-Window-Pebble-63";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private MemberFixtures() {
    }

    /** 테스트용 이메일. 아이디 부분을 로그 누출 검사에 알린다. */
    static String email(String name) {
        String local = "member-" + name + "-0199";
        LogLeakMarkers.register(local, PASSWORD, OTHER_PASSWORD);
        return local + "@example.org";
    }

    static String json(Object value) {
        return JSON.writeValueAsString(value);
    }

    /** 가입의 마지막 단계의 본문(이메일은 코드로 확인한 것을 쓴다). 이용약관은 처음 시행한 버전에 동의한다. */
    static String signUpBody(String nickname) {
        return signUpBody(nickname, 1);
    }

    /** 이용약관의 그 버전에 동의한 가입의 본문. */
    static String signUpBody(String nickname, int termsVersion) {
        return "{\"password\":" + json(PASSWORD) + ",\"nickname\":" + json(nickname)
                + ",\"ageOver14\":true,\"termsVersion\":" + termsVersion + "}";
    }

    static String loginBody(String email, String password) {
        return "{\"email\":" + json(email) + ",\"password\":" + json(password) + "}";
    }

    /** 가입 코드를 요청하고(204) 그 주소로 간 메일의 코드를 돌려준다. */
    static String requestSignupCode(AdminBrowser browser, CapturedMails mails, String email) {
        MockHttpServletResponse response = browser.postJson("/api/member/auth/signup/code", "{\"email\":" + json(
                email) + "}");
        assertThat(response.getStatus()).as("가입 코드 요청의 상태 코드")
                .isEqualTo(204);
        return mails.codeOf(mails.lastTo(email));
    }

    /** 가입 코드를 보낸다. */
    static MockHttpServletResponse verifySignupCode(AdminBrowser browser, String code) {
        return browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":" + json(code) + "}");
    }

    /** 가입 코드를 받아 맞힌다(같은 브라우저). 이 브라우저는 30분 안에 가입을 마칠 수 있다. */
    static void verifyEmail(AdminBrowser browser, CapturedMails mails, String email) {
        MockHttpServletResponse response = verifySignupCode(browser, requestSignupCode(browser, mails, email));
        assertThat(response.getStatus()).as("가입 코드 확인의 상태 코드")
                .isEqualTo(200);
    }

    /** 그 주소로 간 마지막 메일의 링크 토큰. */
    static String tokenOf(CapturedMails mails, String email) {
        MailMessage mail = mails.lastTo(email);
        String token = mails.tokenOf(mail);
        LogLeakMarkers.register(token);
        return token;
    }

    /** 코드로 이메일을 확인하고 가입한다. 만든 계정의 상태(ACTIVE 또는 APPROVAL_PENDING)를 돌려준다. */
    static String signUpAndVerify(AdminBrowser browser, CapturedMails mails, String email, String nickname) {
        verifyEmail(browser, mails, email);
        MockHttpServletResponse response = browser.postJson("/api/member/auth/signup", signUpBody(nickname));
        assertThat(response.getStatus()).as("가입의 상태 코드")
                .isEqualTo(200);
        return browser.json(response)
                .get("status")
                .asString();
    }

    /** 가입·확인·로그인까지 마친 브라우저. */
    static AdminBrowser activeMember(AdminTestClient admins, CapturedMails mails, String email, String nickname) {
        AdminBrowser browser = admins.newBrowser();
        signUpAndVerify(browser, mails, email, nickname);
        MockHttpServletResponse response = browser.postJson("/api/member/auth/login", loginBody(email, PASSWORD));
        assertThat(response.getStatus()).isEqualTo(200);
        return browser;
    }

    /** 본인인증을 시작하고 서버가 만든 요청 번호를 돌려준다. */
    static String startIdentity(AdminBrowser member, String provider) {
        MockHttpServletResponse response = member.postJson("/api/member/me/identity/start", "{\"provider\":" + json(
                provider) + "}");
        assertThat(response.getStatus()).as("본인인증 시작의 상태 코드")
                .isEqualTo(200);
        return member.json(response)
                .get("requestId")
                .asString();
    }

    /** 업체가 돌려준 값(테스트용 업체의 모양)을 보낸다. */
    static MockHttpServletResponse sendIdentity(AdminBrowser member, String provider, String token) {
        return member.postJson("/api/member/me/identity", "{\"provider\":" + json(provider)
                + ",\"response\":{\"token\":" + json(token) + "}}");
    }

    /** 내 정보의 지금 버전(고칠 때 함께 보낸다). */
    static long version(AdminBrowser member) {
        return member.json(member.get("/api/member/me"))
                .get("version")
                .asLong();
    }

    static long memberId(String email) {
        return superuser().sql("SELECT id FROM kasl.member WHERE email = :email")
                .param("email", email)
                .query(Long.class)
                .single();
    }

    static List<String> auditActions() {
        return superuser().sql("SELECT action FROM kasl_audit.audit_log ORDER BY id")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /**
     * DB를 비우고 개인정보 처리방침과 이용약관을 시행해 둔다: 시행하기 전에는 가입을 받지 않는다.
     */
    static void cleanUp(CapturedMails mails, AdminTestClient admins) {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        admins.enforceRequiredDocuments();
    }

    /** 사이트 이름을 정하지 않은 상태로 되돌린다. 한 번 정하면 비울 수 없는 설정이라 테이블에서 지운다. */
    static void clearSiteName(Settings settings) {
        superuser().sql("DELETE FROM kasl.setting WHERE key = :key")
                .param("key", SiteSettings.SITE_NAME.name())
                .update();
        settings.invalidate();
    }
}
