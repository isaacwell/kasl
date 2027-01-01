package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.member.internal.MemberAuditAction;
import dev.isaacwell.kasl.member.internal.PasswordHasher;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RowLockRace;
import java.time.Duration;
import java.sql.Timestamp;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberEmailCodes;
import dev.isaacwell.kasl.member.internal.MemberIpHasher;
import dev.isaacwell.kasl.member.internal.MemberPepperRotation;
import dev.isaacwell.kasl.member.internal.MemberRepository;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import org.springframework.jdbc.core.simple.JdbcClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 페퍼를 바꾼 뒤의 로그인: 예전 값은 {@code previous-peppers.<라벨>}에 있고, 예전 페퍼로 저장된 해시의 회원이 로그인하면 지금 페퍼로 다시 저장된다. 예전 페퍼가 설정에서 빠졌는데 그
 * 페퍼의 회원이 남아 있으면 운영 환경에서 시작을 막고, 지워도 되는 때와 남은 회원 수를 운영자에게 알린다.
 *
 * <p>
 * 페퍼로 쓰는 글자는 테스트용으로 지어낸 값이다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {
        "kasl.member.password-pepper=" + MemberPepperRotationTest.NEW_PEPPER,
        "kasl.member.previous-peppers.20261224=" + MemberPepperRotationTest.OLD_PEPPER,
        "kasl.ops-alert.recipients=" + MemberPepperRotationTest.OPS_EMAIL})
class MemberPepperRotationTest {

    static final String OLD_PEPPER = "test-old-member-pepper-0123456789abcdef-0031";

    static final String NEW_PEPPER = "test-new-member-pepper-fedcba9876543210-0032";

    private static final String OTHER_PEPPER = "test-other-member-pepper-0123456789abcdef-0033";

    static final String OPS_EMAIL = "ops-0231@example.com";

    private static final String OLD_ID = PasswordHasher.pepperIdOf(OLD_PEPPER);

    private static final String NEW_ID = PasswordHasher.pepperIdOf(NEW_PEPPER);

    private static final String LOGIN = "/api/member/auth/login";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberPepperRotation rotation;

    @Autowired
    private MemberRepository members;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void resetSharedTestState() {
        LogLeakMarkers.register(OLD_PEPPER, NEW_PEPPER, OTHER_PEPPER);
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    /** 가입한 회원의 해시를 예전 페퍼로 만든 값으로 바꿔 "페퍼를 바꾸기 전에 가입한 회원"을 만든다. */
    private static void createOldPepperHash(String email) {
        String oldHash = new PasswordHasher(OLD_PEPPER, List.of(), new Argon2Hashing(1))
                .hash(MemberFixtures.PASSWORD);
        MemberFixtures.superuser()
                .sql("UPDATE kasl.member SET password_hash = :hash WHERE email = :email")
                .param("hash", oldHash)
                .param("email", email)
                .update();
    }

    private static String storedHash(String email) {
        return MemberFixtures.superuser()
                .sql("SELECT password_hash FROM kasl.member WHERE email = :email")
                .param("email", email)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("login 테스트")
    class LoginTest {

        @Test
        @DisplayName("새로 가입한 회원의 해시는 지금 페퍼의 지문을 붙여 저장된다")
        void signUp_afterRotation_storesCurrentPepperId() {
            // Given
            String email = MemberFixtures.email("pepper-new");

            // When
            MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, "새 페퍼");

            // Then
            assertThat(storedHash(email)).startsWith("{argon2id-p" + NEW_ID + "}");
        }

        @Test
        @DisplayName("비밀번호를 확인한 뒤 세션을 열기 전에 비밀번호가 바뀌면 예전 비밀번호로 로그인되지 않는다")
        void login_passwordChangedMeanwhile_doesNotStartSession() {
            // Given
            String email = MemberFixtures.email("race-changed");
            MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, "바꾼 회원");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = loginWhileStoring(browser, email, MemberFixtures.OTHER_PASSWORD);

            // Then
            assertThat(List.of(response.getStatus(), browser.get("/api/member/me")
                    .getStatus())).containsExactly(401, 401);
        }

        @Test
        @DisplayName("비밀번호를 확인한 뒤 같은 비밀번호의 해시만 다시 저장됐으면 로그인된다")
        void login_rehashedMeanwhile_startsSession() {
            // Given
            String email = MemberFixtures.email("race-rehashed");
            MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, "다시 저장된 회원");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = loginWhileStoring(browser, email, MemberFixtures.PASSWORD);

            // Then
            assertThat(List.of(response.getStatus(), browser.get("/api/member/me")
                    .getStatus())).containsExactly(200, 200);
        }

        /** 예전 비밀번호로 로그인하는 요청이 회원을 읽은 뒤에, 다른 요청이 이 비밀번호의 해시를 저장하게 한다. */
        private MockHttpServletResponse loginWhileStoring(AdminBrowser browser, String email, String password) {
            String hash = new PasswordHasher(NEW_PEPPER, List.of(), new Argon2Hashing(1)).hash(password);
            String change = "UPDATE kasl.member SET password_hash = '" + hash + "' WHERE id = "
                    + MemberFixtures.memberId(email);
            return RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                    .database()
                    .superuserDataSource(), change,
                    () -> browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                            MemberFixtures.PASSWORD)));
        }

        @Test
        @DisplayName("예전 페퍼로 저장된 해시의 회원도 같은 비밀번호로 로그인된다")
        void login_hashWithPreviousPepper_succeeds() {
            // Given
            String email = MemberFixtures.email("pepper-old");
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.signUpAndVerify(browser, mails, email, "옛 페퍼");
            createOldPepperHash(email);

            // When
            MockHttpServletResponse response = browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("예전 페퍼의 해시로 로그인에 성공하면 해시가 지금 페퍼로 다시 저장된다")
        void login_hashWithPreviousPepper_rehashesToCurrentPepper() {
            // Given
            String email = MemberFixtures.email("pepper-rehash");
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.signUpAndVerify(browser, mails, email, "다시 해시");
            createOldPepperHash(email);
            String before = storedHash(email);

            // When
            browser.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));

            // Then
            assertThat(before.substring(11, 19) + " -> " + storedHash(email).substring(11, 19)).isEqualTo(OLD_ID
                    + " -> " + NEW_ID);
        }

        @Test
        @DisplayName("다시 저장된 뒤에도 같은 비밀번호로 로그인된다")
        void login_afterRehash_succeedsAgain() {
            // Given
            String email = MemberFixtures.email("pepper-again");
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.signUpAndVerify(browser, mails, email, "또 로그인");
            createOldPepperHash(email);
            browser.postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("예전 페퍼의 해시에 틀린 비밀번호로는 로그인되지 않고 해시도 그대로다")
        void login_wrongPasswordOnOldHash_failsAndKeepsHash() {
            // Given
            String email = MemberFixtures.email("pepper-wrong");
            AdminBrowser browser = admins.newBrowser();
            MemberFixtures.signUpAndVerify(browser, mails, email, "틀린 비밀번호");
            createOldPepperHash(email);
            String before = storedHash(email);

            // When
            MockHttpServletResponse response = browser.postJson(LOGIN, MemberFixtures.loginBody(email,
                    MemberFixtures.OTHER_PASSWORD));

            // Then
            assertThat(response.getStatus() + " " + storedHash(email).equals(before)).isEqualTo("401 true");
        }
    }

    @Nested
    @DisplayName("rehash 테스트")
    class RehashTest {

        private long memberId(String email) {
            return MemberFixtures.superuser()
                    .sql("SELECT id FROM kasl.member WHERE email = :email")
                    .param("email", email)
                    .query(Long.class)
                    .single();
        }

        @Test
        @DisplayName("로그인이 비밀번호를 확인한 뒤 다른 요청이 비밀번호를 바꿨으면 예전 비밀번호의 해시로 덮어쓰지 않는다")
        void rehash_passwordChangedMeanwhile_keepsNewPassword() {
            // Given
            String email = createOldMember("pepper-race");
            String confirmed = storedHash(email);
            PasswordHasher hasher = new PasswordHasher(NEW_PEPPER, List.of(OLD_PEPPER), new Argon2Hashing(1));
            String changed = hasher.hash(MemberFixtures.OTHER_PASSWORD);
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET password_hash = :hash WHERE email = :email")
                    .param("hash", changed)
                    .param("email", email)
                    .update();

            // When
            members.rehash(memberId(email), confirmed, hasher.hash(MemberFixtures.PASSWORD));

            // Then
            assertThat(storedHash(email)).isEqualTo(changed);
        }
    }

    @Nested
    @DisplayName("verifySignupCode 테스트")
    class VerifySignupCodeTest {

        @Test
        @DisplayName("페퍼를 변경하기 직전에 보낸 인증 코드도 맞는다")
        void verifySignupCode_codeHashedWithPreviousPepper_succeeds() {
            // Given
            AdminBrowser browser = admins.newBrowser();
            String code = MemberFixtures.requestSignupCode(browser, mails, MemberFixtures.email("pepper-code"));
            String id = MemberFixtures.superuser()
                    .sql("SELECT id::text FROM kasl.member_email_code")
                    .query(String.class)
                    .single();
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member_email_code SET code_hash = :hash")
                    .param("hash", new MemberIpHasher(OLD_PEPPER, List.of()).hash(MemberEmailCodes.HASH_PURPOSE, id
                            + ":" + code))
                    .update();

            // When
            MockHttpServletResponse response = MemberFixtures.verifySignupCode(browser, code);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    /** 예전 페퍼로 저장한 회원 하나. */
    private String createOldMember(String name) {
        String email = MemberFixtures.email(name);
        MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, "옛 페퍼 " + name);
        createOldPepperHash(email);
        return email;
    }

    /** 예전 페퍼 없이 뜬 앱. */
    private MemberPepperRotation withoutOldPepper(List<String> abandoned) {
        return new MemberPepperRotation(new PasswordHasher(NEW_PEPPER, List.of(), new Argon2Hashing(1)), Map.of(),
                abandoned, jdbcClient, auditLog, () -> null, clock);
    }

    private List<String> opsMails(String subject) {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL)
                .stream()
                .filter(mail -> mail.subject()
                        .contains(subject))
                .map(mail -> String.valueOf(mail.text()))
                .toList();
    }

    @Nested
    @DisplayName("checkAtStart 테스트")
    class CheckAtStartTest {

        @Test
        @DisplayName("운영 환경에서 예전 페퍼가 빠졌는데 그 페퍼의 회원이 남아 있으면 지문과 회원 수를 알리고 시작을 막는다. 페퍼는 나오지 않는다")
        void checkAtStart_missingPepperInProduction_throws() {
            // Given
            createOldMember("pepper-missing");

            // When & Then
            assertThatThrownBy(() -> withoutOldPepper(List.of()).checkAtStart(true)).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("지문 " + OLD_ID + "의 예전 페퍼로 저장한 비밀번호를 가진 회원이 1명 있습니다")
                    .hasMessageContaining("kasl.member.previous-peppers.<라벨>")
                    .message()
                    .doesNotContain(OLD_PEPPER, NEW_PEPPER);
        }

        @Test
        @DisplayName("개발 환경이거나, 예전 페퍼가 설정에 있거나, 남은 회원이 없으면 막지 않는다")
        void checkAtStart_developmentOrConfiguredOrNoneLeft_passes() {
            // Given
            String email = createOldMember("pepper-passes");

            // When & Then
            assertThatCode(() -> {
                withoutOldPepper(List.of()).checkAtStart(false);
                rotation.checkAtStart(true);
                admins.newBrowser()
                        .postJson(LOGIN, MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));
                withoutOldPepper(List.of()).checkAtStart(true);
            }).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("지문 자리가 16진수가 아닌 값은 저장 형식이 아닌 것으로 세고 막지 않는다: 그런 지문의 페퍼는 없어 넣으라고 할 수 없다")
        void checkAtStart_pepperIdNotHex_countsAsUnknownFormat() {
            // Given
            String email = createOldMember("pepper-not-hex");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET password_hash = overlay(password_hash PLACING 'ZZZZZZZZ' FROM 12)"
                            + " WHERE email = :email")
                    .param("email", email)
                    .update();

            // When & Then
            assertThatCode(() -> withoutOldPepper(List.of()).checkAtStart(true)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("더 두지 않기로 적은 페퍼면 시작하고 지문과 회원 수를 감사 기록에 남긴다")
        void checkAtStart_abandonedPepper_startsAndAudits() {
            // Given
            createOldMember("pepper-abandoned");

            // When
            withoutOldPepper(List.of(OLD_ID)).checkAtStart(true);

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", MemberAuditAction.PEPPER_ABANDONED.code())
                    .query(String.class)
                    .single()).contains(OLD_ID, "\"count\": 1")
                    .doesNotContain(OLD_PEPPER);
        }

        @Test
        @DisplayName("더 두지 않기로 적은 것과 다른 페퍼가 빠졌으면 그래도 막는다")
        void checkAtStart_otherPepperAbandoned_throws() {
            // Given
            createOldMember("pepper-other");

            // When & Then
            assertThatThrownBy(() -> withoutOldPepper(List.of(PasswordHasher.pepperIdOf(OTHER_PEPPER))).checkAtStart(
                    true)).hasMessageContaining(OLD_ID);
        }
    }

    @Nested
    @DisplayName("alert 테스트")
    class AlertTest {

        @Test
        @DisplayName("예전 페퍼의 회원이 남아 있지 않으면 지워도 된다고 처음 한 번, 그 뒤 7일마다 알린다. 메일에 페퍼는 나오지 않는다")
        void alert_nobodyLeft_alertsRemovableEverySevenDays() {
            // Given
            String subject = "예전 회원 비밀번호 페퍼를 삭제해도 됩니다";

            // When
            rotation.alert();
            int first = opsMails(subject).size();
            clock.advance(Duration.ofDays(6));
            rotation.alert();
            int within = opsMails(subject).size();
            clock.advance(Duration.ofDays(1));
            rotation.alert();

            // Then
            List<String> sent = opsMails(subject);
            assertThat(first + " " + within + " " + sent.size()).isEqualTo("1 1 2");
            assertThat(sent.getFirst()).contains(OLD_ID + "(20261224)")
                    .doesNotContain(OLD_PEPPER, NEW_PEPPER);
        }

        @Test
        @DisplayName("남아 있으면 지워도 된다고 하지 않고, 남은 회원과 90일 넘게 로그인하지 않은 회원의 수를 30일마다 알린다")
        void alert_membersLeft_alertsCountsEveryThirtyDays() {
            // Given
            String longAbsent = createOldMember("pepper-absent");
            createOldMember("pepper-recent");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET last_login_at = :at WHERE email = :email")
                    .param("at", Timestamp.from(clock.instant()
                            .minus(Duration.ofDays(91))))
                    .param("email", longAbsent)
                    .update();
            String subject = "예전 페퍼로 저장한 회원 비밀번호가 남아 있습니다";

            // When
            rotation.alert();
            int first = opsMails(subject).size();
            clock.advance(Duration.ofDays(29));
            rotation.alert();
            int within = opsMails(subject).size();
            clock.advance(Duration.ofDays(1));
            rotation.alert();

            // Then
            List<String> sent = opsMails(subject);
            assertThat(first + " " + within + " " + sent.size()).isEqualTo("1 1 2");
            assertThat(sent.getFirst()).contains("남은 회원(명): 2", "로그인하지 않은 회원(명): 1", OLD_ID)
                    .doesNotContain(OLD_PEPPER, NEW_PEPPER);
            assertThat(opsMails("페퍼를 삭제해도 됩니다")).isEmpty();
        }
    }
}
