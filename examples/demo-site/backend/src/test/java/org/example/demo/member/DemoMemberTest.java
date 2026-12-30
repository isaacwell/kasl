package org.example.demo.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.MemberPurgeInspector;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.ArrayList;
import java.util.List;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원 모듈을 켠 데모 사이트: 의존성 하나로 가입 → 이메일 확인 → 로그인 → 탈퇴가 되고, 탈퇴 뒤 회원 파기 검사를 통과하는지 본다.
 *
 * <p>
 * 이메일과 비밀번호는 지어낸 값이고 로그 누출 검사에 알린다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class DemoMemberTest {

    private static final String EMAIL_ID = "demo-member-0199";

    private static final String EMAIL = EMAIL_ID + "@example.org";

    private static final String PASSWORD = "Maple-Harbor-Lantern-27";

    private static final String CLUB_PROFILE = "{\"region\":\"SOUTH\",\"term\":7,\"intro\":\"주말에 산책해요.\\n반갑습니다.\"}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        // 처리방침을 시행하기 전에는 가입·문의를 받지 않는다
        admins.enforceRequiredDocuments();
        LogLeakMarkers.register(EMAIL_ID, PASSWORD);
    }

    /** 코드로 이메일을 확인하고 가입한 뒤 로그인한 브라우저. */
    private AdminBrowser createLoggedInMember() {
        AdminBrowser browser = admins.newBrowser();
        // 가입은 이메일 → 6자리 코드 → 정보 순서다
        browser.postJson("/api/member/auth/signup/code", "{\"email\":\"" + EMAIL + "\"}");
        String code = mails.codeOf(mails.lastTo(EMAIL));
        browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":\"" + code + "\"}");
        browser.postJson("/api/member/auth/signup", "{\"password\":\"" + PASSWORD + "\",\"nickname\":\"" + "데모 회원"
                + "\",\"ageOver14\":true,\"termsVersion\":1}");
        browser.postJson("/api/member/auth/login", "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}");
        return browser;
    }

    private static MockHttpServletResponse saveClubProfile(AdminBrowser member) {
        long version = member.json(member.get("/api/member/me"))
                .get("version")
                .asLong();
        return member.putJson("/api/member/me/extensions/club?version=" + version, CLUB_PROFILE);
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    @Nested
    @DisplayName("가입부터 탈퇴까지 테스트")
    class LifecycleTest {

        @Test
        @DisplayName("가입 → 이메일 확인 → 로그인을 마치면 내 정보를 볼 수 있다")
        void me_afterSignupVerifyLogin_returnsProfile() {
            // Given
            AdminBrowser member = createLoggedInMember();

            // When
            MockHttpServletResponse response = member.get("/api/member/me");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(member.json(response)
                    .get("nickname")
                    .asString()).isEqualTo("데모 회원");
        }

        @Test
        @DisplayName("탈퇴하면 데모 사이트의 어느 테이블에도 그 회원을 가리키는 행이 남지 않는다(회원 파기 검사)")
        void withdraw_leavesNoRowReferencingMember() {
            // Given
            AdminBrowser member = createLoggedInMember();
            saveClubProfile(member);
            long memberId = superuser().sql("SELECT id FROM kasl.member")
                    .query(Long.class)
                    .single();
            MemberPurgeInspector inspector = new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            MockHttpServletResponse response = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":\""
                    + PASSWORD + "\",\"contentChoice\":\"DELETE\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(inspector.remainingRows(memberId)).isEmpty();
        }

        @Test
        @DisplayName("부가 정보를 저장하면 내 정보가 저장한 값을 돌려준다")
        void updateExtension_clubProfile_isReturnedByMe() {
            // Given
            AdminBrowser member = createLoggedInMember();

            // When
            MockHttpServletResponse response = saveClubProfile(member);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(member.json(member.get("/api/member/me"))
                    .get("extensions")
                    .get("club")
                    .toString()).isEqualTo(CLUB_PROFILE);
        }

        @Test
        @DisplayName("회원 세션으로는 관리자 API를 부를 수 없다")
        void adminApi_withMemberSession_isUnauthorized() {
            // Given
            AdminBrowser member = createLoggedInMember();

            // When
            MockHttpServletResponse response = member.get("/api/admin/auth/me");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("관리자 화면 연결 테스트")
    class AdminTest {

        @Test
        @DisplayName("회원 관리 메뉴가 개인정보 처리 메뉴로 등록돼 있고 이름이 문구 사전의 글로 나온다")
        void me_superAdmin_hasMembersMenu() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            List<String> menus = new ArrayList<>();
            for (JsonNode menu : admin.json(admin.get("/api/admin/auth/me"))
                    .get("menus")) {
                menus.add(menu.get("key")
                        .asString() + "="
                        + menu.get("label")
                                .asString());
            }

            // Then
            assertThat(menus).contains("members=회원 관리");
        }

        @Test
        @DisplayName("회원 목록은 이메일을 가려서 낸다")
        void list_members_masksEmail() {
            // Given
            createLoggedInMember();
            AdminBrowser admin = admins.loginWith("members:VIEW");

            // When
            JsonNode item = admin.json(admin.get("/api/admin/members"))
                    .get("items")
                    .get(0);

            // Then
            assertThat(item.get("maskedEmail")
                    .asString()).isEqualTo("de***@example.org");
        }
    }
}
