package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 기기 추가 링크: 로그인한 기기에서 발급한 10분짜리 일회용 링크로 새 기기의 패스키를 등록한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminDeviceLinkTest {

    private static final String LINK = "/api/admin/me/device-link";

    private static final String OPTIONS = "/api/admin/device/options";

    private static final String REGISTER = "/api/admin/device/register";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
        mails.clear();
    }

    /** 재인증한 브라우저로 기기 추가 링크를 발급받아 토큰을 꺼낸다. */
    private static String createDeviceToken(AdminBrowser browser) {
        MockHttpServletResponse response = browser.reauthenticate()
                .post(LINK);
        String url = browser.json(response)
                .get("url")
                .asString();
        return url.substring(url.indexOf('#') + 1);
    }

    private static String createTokenBody(String token) {
        return "{\"token\":\"" + token + "\"}";
    }

    private static MockHttpServletResponse registerDevice(AdminBrowser device, String token,
            TestAuthenticator authenticator) {
        MockHttpServletResponse options = device.postJson(OPTIONS, createTokenBody(token));
        if (options.getStatus() != 200) {
            return options;
        }
        return device.postJson(REGISTER, "{\"token\":\"" + token + "\",\"name\":\"내 휴대폰\",\"credential\":"
                + authenticator.create(device.publicKey(options)) + "}");
    }

    @Nested
    @DisplayName("deviceLink 테스트")
    class DeviceLinkTest {

        @Test
        @DisplayName("재인증한 관리자에게 관리자 주소의 기기 추가 화면으로 가는 10분짜리 링크를 준다")
        void deviceLink_reauthenticated_returnsTenMinuteLink() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.post(LINK);

            // Then
            assertThat(List.of(browser.json(response)
                    .get("url")
                    .asString()
                    .startsWith("https://www.example.org/kasl-admin/device#")
                            ? "device-url"
                            : "other",
                    browser.json(response)
                            .get("expiresAt")
                            .asString()))
                    .containsExactly("device-url", "2026-01-01T00:10:00Z");
        }

        @Test
        @DisplayName("재인증하지 않으면 기기 추가 링크를 발급하지 않는다")
        void deviceLink_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = browser.post(LINK);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("링크를 다시 발급하면 앞의 링크는 쓸 수 없다")
        void deviceLink_reissued_revokesPreviousLink() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String first = createDeviceToken(browser);
            createDeviceToken(browser);

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(OPTIONS, createTokenBody(first));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("새 기기가 링크로 등록한 패스키로 그 계정에 로그인할 수 있다")
        void register_validLink_addsPasskeyToIssuingAccount() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String token = createDeviceToken(browser);
            TestAuthenticator phone = new TestAuthenticator();

            // When
            MockHttpServletResponse registered = registerDevice(admins.newBrowser(), token, phone);

            // Then
            AdminBrowser device = admins.newBrowser();
            MockHttpServletResponse login = device.login(phone);
            assertThat(List.of(String.valueOf(registered.getStatus()), device.json(login)
                    .get("username")
                    .asString())).containsExactly("204", browser.admin()
                            .username());
        }

        @Test
        @DisplayName("기기 추가 링크는 한 번만 쓸 수 있다")
        void register_usedLink_returnsNotFound() {
            // Given
            String token = createDeviceToken(admins.loginWith());
            registerDevice(admins.newBrowser(), token, new TestAuthenticator());

            // When
            MockHttpServletResponse again = registerDevice(admins.newBrowser(), token, new TestAuthenticator());

            // Then
            assertThat(again.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("같은 링크로 두 기기가 동시에 등록해도 패스키는 많아야 하나만 생긴다(낙관적 잠금이 둘째 커밋을 되돌린다)")
        void register_sameLinkConcurrently_addsAtMostOnePasskey() throws Exception {
            // Given
            AdminBrowser owner = admins.loginWith();
            long adminId = owner.admin()
                    .id();
            int before = AuthTestSupport.credentialIds(adminId)
                    .size();
            String token = createDeviceToken(owner);
            List<Callable<Integer>> registers = new ArrayList<>();
            CyclicBarrier start = new CyclicBarrier(2);
            for (int i = 0; i < 2; i++) {
                AdminBrowser device = admins.newBrowser();
                MockHttpServletResponse options = device.postJson(OPTIONS, createTokenBody(token));
                String body = "{\"token\":\"" + token + "\",\"name\":\"동시 기기\",\"credential\":"
                        + new TestAuthenticator().create(device.publicKey(options)) + "}";
                registers.add(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    return device.postJson(REGISTER, body)
                            .getStatus();
                });
            }

            // When
            List<Integer> statuses = new ArrayList<>();
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                for (Future<Integer> result : pool.invokeAll(registers)) {
                    statuses.add(result.get(30, TimeUnit.SECONDS));
                }
            } finally {
                pool.shutdownNow();
            }

            // Then
            long succeeded = statuses.stream()
                    .filter(status -> status == 204)
                    .count();
            int added = AuthTestSupport.credentialIds(adminId)
                    .size() - before;
            assertThat(List.of(succeeded <= 1, added <= 1)).containsOnly(true);
        }

        @Test
        @DisplayName("기기 추가 링크는 10분이 지나면 쓸 수 없다")
        void register_expiredLink_returnsNotFound() {
            // Given
            String token = createDeviceToken(admins.loginWith());
            clock.advance(Duration.ofMinutes(10)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = registerDevice(admins.newBrowser(), token, new TestAuthenticator());

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("한 계정의 링크로 받은 등록 옵션을 다른 계정의 링크와 섞어 보내면 거부한다")
        void register_optionsFromAnotherAccountsLink_isRejected() {
            // Given
            String mine = createDeviceToken(admins.loginWith());
            String others = createDeviceToken(admins.loginWith());
            AdminBrowser device = admins.newBrowser();
            MockHttpServletResponse options = device.postJson(OPTIONS, createTokenBody(mine));
            String credential = new TestAuthenticator().create(device.publicKey(options));

            // When
            MockHttpServletResponse response = device.postJson(REGISTER,
                    "{\"token\":\"" + others + "\",\"name\":\"남의 계정\",\"credential\":" + credential + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("기기 추가 링크로는 다른 계정에 패스키가 생기지 않는다")
        void register_validLink_doesNotTouchOtherAccounts() {
            // Given
            TestAdmin other = admins.createAdmin();
            String token = createDeviceToken(admins.loginWith());

            // When
            registerDevice(admins.newBrowser(), token, new TestAuthenticator());

            // Then
            assertThat(AuthTestSupport.credentialIds(other.id())).hasSize(1);
        }

        @Test
        @DisplayName("초대 링크를 받는 설정 API는 기기 추가 링크의 토큰을 받지 않는다")
        void setupOptions_deviceToken_returnsNotFound() {
            // Given
            String token = createDeviceToken(admins.loginWith());

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson("/api/admin/setup/options", createTokenBody(token));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("새 기기의 패스키가 등록되면 본인에게 보낼 알림 메일이 쌓인다")
        void register_validLink_enqueuesNotification() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String token = createDeviceToken(browser);
            AuthTestSupport.db()
                    .sql("DELETE FROM kasl.mail_outbox")
                    .update();

            // When
            registerDevice(admins.newBrowser(), token, new TestAuthenticator());

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.passkey-registered"))
                    .containsExactly(AuthTestSupport.emailOf(browser.admin()));
        }
    }
}
