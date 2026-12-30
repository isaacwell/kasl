package dev.isaacwell.kasl.retention;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 자동 삭제 보류가 운영 주체의 법적 성격(설정 파일 {@code kasl.legal})을 따르는지: 사이트가 {@link RetentionSiteProfile} 빈을 두지 않으면 질문 1의 답이 운영 주체가
 * 되고, 영리가 아닌 운영 주체에 보전요청(근거 "법령상 보존 의무")의 보류가 살아 있으면 점검 알림을 띄운다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.legal.organization-type=nonprofit")
class RetentionLegalProfileTest {

    private static final String BASE = "/api/admin/retention-holds";

    private static final String ALERT = "retention-preservation-not-commercial";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestArticles articles;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    /** 근거가 법령상 보존 의무(보전요청)인 보류의 등록 요청. 수사기관과 맞춘 것과 본인에게 드러낼지, 그 까닭을 넣는다. */
    private String createStatutoryBody(long id) {
        return "{\"targetType\":\"" + TestContentFeatures.ARTICLE + "\",\"targetId\":" + id
                + ",\"basis\":\"STATUTORY\",\"reason\":\"보전 요청 공문에 따른 보류\",\"reference\":\"시험-2026-0299\","
                + "\"expiresOn\":\"" + today().plusDays(30) + "\",\"scope\":\"게시글과 작성 기록\","
                + "\"accessHandling\":\"수사관에게 먼저 연락\",\"noticePlan\":\"수사 종결 뒤\","
                + "\"releaseContactRequested\":true,\"disclosure\":\"HIDE_WHILE_HELD\","
                + "\"choiceReason\":\"수사기관이 비밀유지를 요청함\"}";
    }

    private int alertCount() {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        int count = 0;
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
            if (ALERT.equals(alert.get("kind")
                    .asString())) {
                count++;
            }
        }
        return count;
    }

    @Nested
    @DisplayName("profile 테스트")
    class ProfileTest {

        @Test
        @DisplayName("사이트가 운영 주체 빈을 두지 않으면 운영 주체의 법적 성격의 답(비영리)을 따라 보전요청 경고를 켠다")
        void profile_nonprofitLegalProfile_followsConfiguredAnswer() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode profile = admin.json(admin.get(BASE + "/profile"));

            // Then
            assertThat(profile.get("operatorKind")
                    .asString() + " "
                    + profile.get("preservationRequestWarning")
                            .asBoolean())
                    .isEqualTo("NON_PROFIT true");
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("영리가 아닌 운영 주체에 근거가 법령상 보존 의무인 보류가 살아 있으면 점검 알림이 뜨고, 해제하면 지금 상태에서 다시 셈해 사라진다")
        void reviewAlerts_statutoryHoldOnNonprofit_alertsUntilReleased() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            MockHttpServletResponse created = admin.postJson(BASE, createStatutoryBody(articles.create("보전할 글")));
            long holdId = admin.json(created)
                    .get("id")
                    .asLong();
            int before = alertCount();

            // When
            AdminBrowser releaser = createSuperAdmin();
            int status = releaser.postJson(BASE + "/" + holdId + "/release",
                    "{\"reason\":\"수사기관의 종결 연락\",\"version\":0}")
                    .getStatus();

            // Then
            assertThat(created.getStatus() + " " + before + " " + status + " " + alertCount())
                    .isEqualTo("201 1 200 0");
        }

        @Test
        @DisplayName("근거가 기타인 보류만 있으면 보전요청의 점검 알림을 띄우지 않는다")
        void reviewAlerts_noStatutoryHold_noAlert() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            MockHttpServletResponse created = admin.postJson(BASE, "{\"targetType\":\""
                    + TestContentFeatures.ARTICLE + "\",\"targetId\":7,\"basis\":\"OTHER\",\"reason\":\"분쟁 중\","
                    + "\"expiresOn\":\"" + today().plusDays(30) + "\",\"reasonType\":\"LITIGATION\"}");

            // When
            int count = alertCount();

            // Then
            assertThat(created.getStatus() + " " + count).isEqualTo("201 0");
        }
    }
}
