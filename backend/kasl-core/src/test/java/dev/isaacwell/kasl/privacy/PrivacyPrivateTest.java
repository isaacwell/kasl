package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.legal.RetentionChoices;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 정보주체 요구 기록·유출 사고 기록·제공 대장: 종결하면 요구한 사람의 이름·연락처를 비우고, 처리가 끝난 뒤 보관 기간(테스트 설정은 3년)이 지나면 자동으로 파기한다. 공공기관만 쓰는 근거(제18조 ②
 * 5~9호)는 고를 수 없다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.legal.organization-type=nonprofit")
class PrivacyPrivateTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private PrivacyRequests requests;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private static long createClosedRequest(AdminBrowser admin) {
        long id = admin.json(admin.postJson(PrivacyRequestsTest.BASE, PrivacyRequestsTest.ACCESS))
                .get("id")
                .asLong();
        admin.postJson(PrivacyRequestsTest.BASE + "/" + id + "/decision",
                "{\"identityCheck\":\"가입 이메일로 확인\",\"outcome\":\"DONE\",\"version\":0}");
        admin.postJson(PrivacyRequestsTest.BASE + "/" + id + "/notice", "{\"notifiedOn\":\""
                + PrivacyRequestsTest.TODAY + "\",\"method\":\"이메일\",\"version\":1}");
        return id;
    }

    @Nested
    @DisplayName("notify 테스트")
    class NotifyTest {

        @Test
        @DisplayName("결과를 알려 종결하면 요구한 사람의 이름·연락처 원문을 비운다")
        void notify_closed_clearsContact() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");

            // When
            long id = createClosedRequest(admin);

            // Then
            JsonNode closed = admin.json(admin.get(PrivacyRequestsTest.BASE + "/" + id));
            assertThat(List.of(closed.get("state")
                    .asString(),
                    String.valueOf(closed.get("requesterContact")
                            .isNull())))
                    .containsExactly("CLOSED", "true");
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("종결 뒤 3년이 지난 요구는 자동 파기되고 건수가 감사 로그에 남는다. 3년이 안 된 것은 남는다")
        void purgeExpired_afterThreeYears_deletesClosed() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            createClosedRequest(admin);
            clock.advance(Duration.ofDays(365 * 3 - 1));
            long early = requests.purgeExpired();
            clock.advance(Duration.ofDays(3));

            // When
            long purged = requests.purgeExpired();

            // Then
            assertThat(List.of(early, purged, PrivacyRequestsTest.auditCount("privacy.request.purge"), requests
                    .count(null))).containsExactly(0L, 1L, 1L, 0L);
        }
    }

    @Nested
    @DisplayName("provision 테스트")
    class ProvisionTest {

        @Test
        @DisplayName("공공기관만 쓰는 5~9호는 고를 수 없다")
        void provision_publicOnlyBasis_isRejected() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(ProvisionLedgerTest.BASE,
                    ProvisionLedgerTest.INVESTIGATION);

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 basisItem");
        }

        @Test
        @DisplayName("제공 대장 프로필은 모든 호를 내주되 공공기관 전용과 계약(제15조 ① 4호)은 고를 수 없다고 표시한다(ComplianceDefaults)")
        void profile_publicOnlyBases_areUnselectable() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode profile = admin.json(admin.get(ProvisionLedgerTest.BASE + "/profile"));

            // Then
            StringBuilder unselectable = new StringBuilder();
            for (JsonNode basis : profile.get("bases")) {
                if (!basis.get("selectable")
                        .asBoolean()) {
                    unselectable.append(basis.get("article")
                            .asString())
                            .append('.')
                            .append(basis.get("item")
                                    .asInt())
                            .append(' ');
                }
            }
            assertThat(profile.get("bases")
                    .size() + " "
                    + unselectable.toString()
                            .trim())
                    .isEqualTo("18 A17_1_2.3 A17_1_2.4 A18_2.5 A18_2.6 A18_2.7 A18_2.8 A18_2.9");
        }

        @Test
        @DisplayName("제공 대장 프로필은 제공 기록의 보관 해 수를 사이트가 고른 값으로 내준다")
        void profile_returnsChosenRetentionYears() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode profile = admin.json(admin.get(ProvisionLedgerTest.BASE + "/profile"));

            // Then
            assertThat(profile.get("retentionYears")
                    .asInt()).isEqualTo(RetentionChoices.RECOMMENDED_RECORD_YEARS);
        }
    }
}
