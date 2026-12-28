package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.sql.Connection;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import dev.isaacwell.kasl.test.KaslPostgres;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 사이트 부가 정보의 연결 지점과 민감정보 분류. 테스트용 앱의 부가 정보 {@code profile}은 소속(일반)과 직분(민감정보)이다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberExtensionTest {

    private static final String SIGNUP = "/api/member/auth/signup";

    private static final String ME = "/api/member/me";

    private static final String PROFILE = ME + "/extensions/profile";

    private static final String SENSITIVE_CONSENT = "sensitive-profile";

    /** 직분을 흉내 낸 테스트 값. 민감정보라 로그에 나오면 안 된다. */
    private static final String POSITION = "sample-position-7731";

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
        LogLeakMarkers.register(POSITION);
    }

    /** 코드로 이메일을 확인한 브라우저(가입의 마지막 단계를 보낼 수 있다). */
    private AdminBrowser createVerifiedBrowser(String email) {
        AdminBrowser browser = admins.newBrowser();
        MemberFixtures.verifyEmail(browser, mails, email);
        return browser;
    }

    private static String signUpBody(String profileJson, String consentsJson) {
        return "{\"password\":" + MemberFixtures.json(
                MemberFixtures.PASSWORD) + ",\"nickname\":\"부가 정보\",\"ageOver14\":true,\"termsVersion\":1,\"consents\":"
                + consentsJson
                + ",\"extensions\":{\"profile\":" + profileJson + "}}";
    }

    private static String profileJson(String department, @Nullable String position) {
        return "{\"department\":" + MemberFixtures.json(department) + ",\"position\":" + (position == null
                ? "null"
                : MemberFixtures.json(position)) + "}";
    }

    private static String storedProfile(String email) {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT coalesce(string_agg(p.department || '/' || coalesce(p.position, '-'), ','), 'none')
                          FROM site.member_profile p JOIN kasl.member m ON m.id = p.member_id
                         WHERE m.email = :email
                        """)
                .param("email", email)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    /** 가입·확인·로그인을 마친 회원. 가입할 때 소속만 낸다. */
    private AdminBrowser activeMemberWithDepartment(String email) {
        AdminBrowser browser = createVerifiedBrowser(email);
        browser.postJson(SIGNUP, signUpBody(profileJson("청년부", null), "[]"));
        MockHttpServletResponse login = browser.postJson("/api/member/auth/login", MemberFixtures.loginBody(email,
                MemberFixtures.PASSWORD));
        assertThat(login.getStatus()).isEqualTo(200);
        return browser;
    }

    @Nested
    @DisplayName("signupOptions 테스트")
    class SignupOptionsTest {

        @Test
        @DisplayName("가입 화면에 부가 정보의 칸과 분류, 민감정보 동의 항목의 이름을 알려 준다")
        void signupOptions_withExtension_listsFieldsAndSensitiveConsent() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode extension = browser.json(browser.get("/api/member/auth/signup-options"))
                    .get("extensions")
                    .get(0);

            // Then
            assertThat(extension.get("key")
                    .asString() + " "
                    + extension.get("sensitiveConsent")
                            .asString()
                    + " " + extension.get("fields")
                            .get(1)
                            .get("name")
                            .asString()
                    + "=" + extension.get("fields")
                            .get(1)
                            .get("sensitive")
                            .asBoolean())
                    .isEqualTo("profile sensitive-profile position=true");
        }

        @Test
        @DisplayName("민감정보 동의 항목은 사이트가 등록하지 않아도 동의 목록에 들어 있고, 문구에 칸의 이름이 있다")
        void signupOptions_withSensitiveField_addsConsentItemWithFieldLabel() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode consents = browser.json(browser.get("/api/member/auth/signup-options"))
                    .get("consents");

            // Then
            String label = "";
            for (JsonNode consent : consents) {
                if (SENSITIVE_CONSENT.equals(consent.get("item")
                        .asString())) {
                    label = consent.get("label")
                            .asString();
                }
            }
            assertThat(label).contains("민감정보")
                    .contains("직분");
        }
    }

    @Nested
    @DisplayName("signUp 테스트")
    class SignUpTest {

        @Test
        @DisplayName("가입 요청의 부가 정보가 사이트의 테이블에 저장된다")
        void signUp_withGeneralFieldsOnly_storesExtension() {
            // Given
            String email = MemberFixtures.email("ext-general");

            // When
            MockHttpServletResponse response = createVerifiedBrowser(email).postJson(SIGNUP, signUpBody(profileJson(
                    "청년부", null), "[]"));

            // Then
            assertThat(response.getStatus() + " " + storedProfile(email)).isEqualTo("200 청년부/-");
        }

        @Test
        @DisplayName("민감정보 동의 없이 민감정보 칸에 값을 보내면 400(consents)이고 아무것도 저장하지 않는다")
        void signUp_sensitiveValueWithoutConsent_isRejected() {
            // Given
            String email = MemberFixtures.email("ext-noconsent");
            AdminBrowser browser = createVerifiedBrowser(email);

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, signUpBody(profileJson("청년부", POSITION),
                    "[]"));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString() + " " + storedProfile(email)).isEqualTo("400 consents none");
        }

        @Test
        @DisplayName("민감정보 동의와 함께 보내면 저장되고 동의 기록이 남는다")
        void signUp_sensitiveValueWithConsent_storesValueAndConsent() {
            // Given
            String email = MemberFixtures.email("ext-consent");

            // When
            MockHttpServletResponse response = createVerifiedBrowser(email).postJson(SIGNUP, signUpBody(profileJson(
                    "청년부", POSITION), "[\"" + SENSITIVE_CONSENT + "\"]"));

            // Then
            Long consents = MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_consent WHERE item = :item AND withdrawn_at IS NULL")
                    .param("item", SENSITIVE_CONSENT)
                    .query(Long.class)
                    .single();
            assertThat(response.getStatus() + " " + storedProfile(email) + " " + consents).isEqualTo("200 청년부/"
                    + POSITION + " 1");
        }

        @Test
        @DisplayName("칸의 검증을 어기면 400이고 오류의 field가 extensions.profile.<칸>이다")
        void signUp_invalidFieldValue_reportsFieldPath() {
            // Given
            AdminBrowser browser = createVerifiedBrowser(MemberFixtures.email("ext-invalid"));

            // When
            MockHttpServletResponse response = browser.postJson(SIGNUP, signUpBody(profileJson(" ", null), "[]"));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("400 extensions.profile.department");
        }

        @Test
        @DisplayName("등록되지 않은 부가 정보 이름을 보내면 400이다")
        void signUp_unknownExtension_isRejected() {
            // Given
            String body = "{\"password\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"nickname\":\"모르는 항목\",\"ageOver14\":true,\"termsVersion\":1,\"extensions\":{\"shipping\":{}}}";

            // When
            MockHttpServletResponse response = createVerifiedBrowser(MemberFixtures.email("ext-unknown")).postJson(
                    SIGNUP, body);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("updateExtension 테스트")
    class UpdateExtensionTest {

        @Test
        @DisplayName("내 정보에 부가 정보가 들어 있다")
        void me_withStoredExtension_includesIt() {
            // Given
            AdminBrowser member = activeMemberWithDepartment(MemberFixtures.email("ext-me"));

            // When
            JsonNode me = member.json(member.get(ME));

            // Then
            assertThat(me.get("extensions")
                    .get("profile")
                    .get("department")
                    .asString()).isEqualTo("청년부");
        }

        @Test
        @DisplayName("내 정보에서 부가 정보를 고친다")
        void updateExtension_generalField_updatesValue() {
            // Given
            String email = MemberFixtures.email("ext-update");
            AdminBrowser member = activeMemberWithDepartment(email);

            // When
            MockHttpServletResponse response = member.putJson(PROFILE + "?version=" + MemberFixtures.version(member),
                    profileJson("장년부", null));

            // Then
            assertThat(response.getStatus() + " " + storedProfile(email)).isEqualTo("200 장년부/-");
        }

        @Test
        @DisplayName("두 탭에서 연 부가 정보를 차례로 고치면 나중 저장은 409이고 먼저 저장한 값이 남는다. 버전이 없어도 409다")
        void updateExtension_staleVersion_isConflictAndKeepsFirstSave() {
            // Given
            String email = MemberFixtures.email("ext-two-tabs");
            AdminBrowser member = activeMemberWithDepartment(email);
            String stale = PROFILE + "?version=" + MemberFixtures.version(member);
            int first = member.putJson(stale, profileJson("장년부", null))
                    .getStatus();

            // When
            int second = member.putJson(stale, profileJson("유년부", null))
                    .getStatus();
            int without = member.putJson(PROFILE, profileJson("유년부", null))
                    .getStatus();

            // Then
            assertThat(first + " " + second + " " + without + " " + storedProfile(email)).isEqualTo(
                    "200 409 409 장년부/-");
        }

        @Test
        @DisplayName("동의하지 않은 채 민감정보 칸을 채우려 하면 400이고 값은 그대로다")
        void updateExtension_sensitiveWithoutConsent_isRejected() {
            // Given
            String email = MemberFixtures.email("ext-update-noconsent");
            AdminBrowser member = activeMemberWithDepartment(email);

            // When
            MockHttpServletResponse response = member.putJson(PROFILE + "?version=" + MemberFixtures.version(member),
                    profileJson("청년부", POSITION));

            // Then
            assertThat(response.getStatus() + " " + storedProfile(email)).isEqualTo("400 청년부/-");
        }

        @Test
        @DisplayName("민감정보 동의를 한 뒤에는 민감정보 칸을 채울 수 있다")
        void updateExtension_sensitiveAfterConsent_storesValue() {
            // Given
            String email = MemberFixtures.email("ext-update-consent");
            AdminBrowser member = activeMemberWithDepartment(email);
            member.putJson(ME + "/consents/" + SENSITIVE_CONSENT, "{}");

            // When
            MockHttpServletResponse response = member.putJson(PROFILE + "?version=" + MemberFixtures.version(member),
                    profileJson("청년부", POSITION));

            // Then
            assertThat(response.getStatus() + " " + storedProfile(email)).isEqualTo("200 청년부/" + POSITION);
        }

        @Test
        @DisplayName("동의를 확인한 뒤 저장하기 전에 동의가 철회되면 400이고 민감정보가 저장되지 않는다")
        void updateExtension_consentWithdrawnBeforeStore_isRejected() throws Exception {
            // Given
            String email = MemberFixtures.email("ext-consent-race");
            AdminBrowser member = activeMemberWithDepartment(email);
            member.putJson(ME + "/consents/" + SENSITIVE_CONSENT, "{}");
            String url = PROFILE + "?version=" + MemberFixtures.version(member);
            ExecutorService pool = Executors.newSingleThreadExecutor();
            try (Connection withdrawing = KaslPostgres.shared()
                    .database()
                    .superuserDataSource()
                    .getConnection()) {
                withdrawing.setAutoCommit(false);
                JdbcClient other = JdbcClient.create(new SingleConnectionDataSource(withdrawing, true));
                other.sql("SELECT id FROM kasl.member WHERE email = :email FOR UPDATE")
                        .param("email", email)
                        .query(Long.class)
                        .single();

                // When
                Future<Integer> saving = pool.submit(() -> member.putJson(url, profileJson("청년부", POSITION))
                        .getStatus());
                awaitBlocked(saving);
                other.sql("UPDATE kasl.member_consent SET withdrawn_at = now() WHERE item = :item")
                        .param("item", SENSITIVE_CONSENT)
                        .update();
                withdrawing.commit();

                // Then
                assertThat(saving.get(60, TimeUnit.SECONDS) + " " + storedProfile(email)).isEqualTo("400 청년부/-");
            } finally {
                pool.shutdownNow();
            }
        }

        /** 저장이 회원 행의 잠금을 기다릴 때까지 기다린다: 트랜잭션 밖의 동의 확인은 이미 지났다. */
        private static void awaitBlocked(Future<Integer> saving) throws InterruptedException {
            for (int count = 0; count < 3000 && !saving.isDone(); count++) {
                Integer waiting = MemberFixtures.superuser()
                        .sql("""
                                SELECT count(*) FROM pg_stat_activity
                                 WHERE datname = current_database() AND cardinality(pg_blocking_pids(pid)) > 0
                                """)
                        .query(Integer.class)
                        .single();
                if (waiting > 0) {
                    return;
                }
                Thread.sleep(10);
            }
            throw new AssertionError("저장이 회원 행의 잠금을 기다리지 않았습니다");
        }

        @Test
        @DisplayName("비울 민감정보가 없어도 동의를 철회하면 버전이 올라, 그 전에 연 탭의 저장은 409다")
        void withdrawConsent_nothingToClear_rejectsStaleTab() {
            // Given
            String email = MemberFixtures.email("ext-withdraw-empty");
            AdminBrowser member = activeMemberWithDepartment(email);
            member.putJson(ME + "/consents/" + SENSITIVE_CONSENT, "{}");
            String stale = PROFILE + "?version=" + MemberFixtures.version(member);

            // When
            member.delete(ME + "/consents/" + SENSITIVE_CONSENT);

            // Then
            assertThat(member.putJson(stale, profileJson("장년부", null))
                    .getStatus() + " " + storedProfile(email)).isEqualTo("409 청년부/-");
        }

        @Test
        @DisplayName("민감정보 동의를 철회하면 민감정보 칸이 바로 비워지고 일반 칸은 남는다")
        void withdrawConsent_sensitiveConsent_clearsSensitiveFieldsOnly() {
            // Given
            String email = MemberFixtures.email("ext-withdraw");
            AdminBrowser member = activeMemberWithDepartment(email);
            member.putJson(ME + "/consents/" + SENSITIVE_CONSENT, "{}");
            member.putJson(PROFILE + "?version=" + MemberFixtures.version(member), profileJson("청년부", POSITION));

            // When
            member.delete(ME + "/consents/" + SENSITIVE_CONSENT);

            // Then
            assertThat(storedProfile(email)).isEqualTo("청년부/-");
        }

        @Test
        @DisplayName("없는 부가 정보 이름은 404다")
        void updateExtension_unknownKey_isNotFound() {
            // Given
            AdminBrowser member = activeMemberWithDepartment(MemberFixtures.email("ext-update-unknown"));

            // When
            MockHttpServletResponse response = member
                    .putJson(ME + "/extensions/shipping?version=" + MemberFixtures.version(member), "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("관리자 회원 상세 테스트")
    class AdminDetailTest {

        private AdminBrowser memberWithPosition(String email) {
            AdminBrowser member = activeMemberWithDepartment(email);
            member.putJson(ME + "/consents/" + SENSITIVE_CONSENT, "{}");
            member.putJson(PROFILE + "?version=" + MemberFixtures.version(member), profileJson("청년부", POSITION));
            return member;
        }

        @Test
        @DisplayName("관리자의 회원 상세에 부가 정보가 보인다")
        void get_memberWithExtension_showsExtension() {
            // Given
            String email = MemberFixtures.email("ext-admin");
            memberWithPosition(email);
            AdminBrowser admin = admins.loginWith("members:VIEW")
                    .reauthenticate();

            // When
            JsonNode detail = admin.json(admin.get("/api/admin/members/" + MemberFixtures.memberId(email)));

            // Then
            assertThat(detail.get("extensions")
                    .get("profile")
                    .get("position")
                    .asString()).isEqualTo(POSITION);
        }

        @Test
        @DisplayName("민감정보가 든 상세를 열람하면 어느 칸을 봤는지 감사 로그에 남고 값은 남지 않는다")
        void get_memberWithSensitiveValue_recordsSensitiveViewWithoutValue() {
            // Given
            String email = MemberFixtures.email("ext-admin-audit");
            memberWithPosition(email);
            AdminBrowser admin = admins.loginWith("members:VIEW")
                    .reauthenticate();

            // When
            admin.get("/api/admin/members/" + MemberFixtures.memberId(email));

            // Then
            List<String> details = MemberFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'member.sensitive.view'")
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();
            assertThat(details).hasSize(1)
                    .allMatch(detail -> detail.contains("profile.position") && !detail.contains(POSITION));
        }

        @Test
        @DisplayName("민감정보 칸이 비어 있는 회원의 상세는 민감정보 열람으로 남기지 않는다")
        void get_memberWithoutSensitiveValue_recordsNoSensitiveView() {
            // Given
            String email = MemberFixtures.email("ext-admin-nosensitive");
            activeMemberWithDepartment(email);
            AdminBrowser admin = admins.loginWith("members:VIEW")
                    .reauthenticate();

            // When
            admin.get("/api/admin/members/" + MemberFixtures.memberId(email));

            // Then
            assertThat(MemberFixtures.auditActions()).doesNotContain("member.sensitive.view");
        }
    }

    @Nested
    @DisplayName("탈퇴 테스트")
    class WithdrawalTest {

        @Test
        @DisplayName("탈퇴하면 부가 정보도 함께 사라지고 회원 파기 검사에 남는 행이 없다")
        void withdraw_memberWithExtension_leavesNoRows() {
            // Given
            String email = MemberFixtures.email("ext-withdrawal");
            AdminBrowser member = activeMemberWithDepartment(email);
            long id = MemberFixtures.memberId(email);

            // When
            member.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                    + ",\"contentChoice\":\"KEEP\"}");

            // Then
            assertThat(new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource()).remainingRows(id)).isEmpty();
        }

        @Test
        @DisplayName("사이트의 테이블이 회원을 외래 키로 참조하지 않아도 탈퇴하면 부가 정보가 지워진다")
        void withdraw_extensionTableWithoutForeignKey_deletesValues() {
            // Given
            String email = MemberFixtures.email("ext-no-fk");
            AdminBrowser member = activeMemberWithDepartment(email);
            long id = MemberFixtures.memberId(email);
            MemberFixtures.superuser()
                    .sql("ALTER TABLE site.member_profile DROP CONSTRAINT member_profile_member_id_fkey")
                    .update();
            try {
                // When
                MockHttpServletResponse response = member.postJson(ME + "/withdrawal", "{\"currentPassword\":"
                        + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}");

                // Then
                Long rows = MemberFixtures.superuser()
                        .sql("SELECT count(*) FROM site.member_profile WHERE member_id = :id")
                        .param("id", id)
                        .query(Long.class)
                        .single();
                assertThat(response.getStatus() + " " + rows).isEqualTo("204 0");
            } finally {
                MemberFixtures.superuser()
                        .sql("TRUNCATE site.member_profile")
                        .update();
                MemberFixtures.superuser()
                        .sql("""
                                ALTER TABLE site.member_profile ADD CONSTRAINT member_profile_member_id_fkey
                                    FOREIGN KEY (member_id) REFERENCES kasl.member (id) ON DELETE CASCADE
                                """)
                        .update();
            }
        }
    }
}
