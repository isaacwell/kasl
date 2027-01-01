package dev.isaacwell.kasl.legal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.review.internal.ScaleDuties;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 비영리 사이트: 관리 화면의 판단과 점검 알림. 이 테스트의 설정은 질문 5·6을 면제·제공자 아님으로 적어, 이행 점검이 두 규모 의무를 묻지 않는 경우도 함께 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {"kasl.legal.organization-type=nonprofit",
        "kasl.legal.child-protection-facilities=none", "kasl.legal.sensitive-membership=no",
        "kasl.legal.telecom-business=no", "kasl.legal.damage-guarantee=exempt", "kasl.legal.ciso=not-provider"})
class LegalProfileNonprofitTest {

    private static final String BASE = "/api/admin/legal-profile";

    private static final String SCALE_DUTIES = "/api/admin/legal-profile/scale-duties";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private SiteLegalProfiles profiles;

    @Autowired
    private ScaleDuties scaleDuties;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("비영리 단체에는 영리 목적의 운영 주체의 의무를 지우지 않는다")
        void get_nonprofit_isNotCommercial() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode view = admin.json(admin.get(BASE));

            // Then
            JsonNode notices = view.get("notices");
            assertThat(List.of(view.get("organizationType")
                    .asString(),
                    String.valueOf(notices.get("provider")
                            .asBoolean())))
                    .containsExactly("NONPROFIT", "false");
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("비영리 단체이면 점검 알림이 없다")
        void reviewAlerts_nonprofit_hasNone() {
            // Given

            // When
            List<String> codes = profiles.reviewAlerts()
                    .stream()
                    .map(alert -> alert.type()
                            .code() + ":" + alert.reason())
                    .toList();

            // Then
            assertThat(codes).isEmpty();
        }
    }

    @Nested
    @DisplayName("scaleDuties 테스트")
    class ScaleDutiesTest {

        @Test
        @DisplayName("질문 5·6이 대상이 아니면 두 의무를 묻지 않고, 답을 보내도 409로 거부하며 알림도 없다")
        void scaleDuties_notDuty_isNotAskedNorStored() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String asked = admin.json(admin.get(SCALE_DUTIES))
                    .toString();

            // When
            int status = admin.postJson(SCALE_DUTIES, """
                    {"duty":"DAMAGE_GUARANTEE","status":"NOT_YET"}
                    """)
                    .getStatus();

            // Then
            assertThat(List.of(asked, String.valueOf(status), String.valueOf(scaleDuties.alerts()))).containsExactly(
                    "[]", "409", "[]");
        }
    }
}
