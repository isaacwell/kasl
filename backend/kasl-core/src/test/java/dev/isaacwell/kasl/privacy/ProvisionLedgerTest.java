package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import dev.isaacwell.kasl.testapp.TestArticles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.JsonNode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 제공 기록·대장 (개인정보 보호법 제18조): 최고관리자가 재인증 뒤 적고 내려받는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ProvisionLedgerTest {

    static final String BASE = "/api/admin/privacy-provisions";

    /** 사이트 기록 밖의 사람 구역 하나. */
    static final String UNLISTED = "\"scopes\":[{\"method\":\"UNLISTED\",\"description\":\"오프라인 행사 참가자\","
            + "\"sourceLocation\":\"총무팀 종이 명부\",\"approxCount\":30}]";

    /** 제18조 ② 7호(범죄 수사)로 수사기관에 준 행. 7호는 공공기관만 쓰는 근거라 고를 수 없다. */
    static final String INVESTIGATION = "{\"useType\":\"THIRD_PARTY\",\"status\":\"PROVIDED\","
            + "\"recipientOrg\":\"가상경찰서\",\"purpose\":\"범죄 수사\",\"basisArticle\":\"A18_2\",\"basisItem\":7,\"items\":\"가입 정보\","
            + "\"providedOn\":\"" + PrivacyRequestsTest.TODAY + "\",\"limitationRequest\":\"수사 목적 외 사용 금지\","
            + "\"visibility\":\"SHOWN\",\"choiceReason\":\"비밀유지 요청 없음\"," + UNLISTED + ",\"version\":0}";

    /** 제18조 ② 2호(다른 법률의 특별한 규정)로 준 행. 근거 조문이 꼭 있다. */
    static final String SPECIAL_LAW = "{\"useType\":\"THIRD_PARTY\",\"status\":\"PROVIDED\","
            + "\"recipientOrg\":\"가상 감독기관\",\"purpose\":\"법정 감독\",\"basisArticle\":\"A18_2\",\"basisItem\":2,"
            + "\"legalBasisNote\":\"가상법 제10조\",\"items\":\"회원 명단\",\"providedOn\":\"" + PrivacyRequestsTest.TODAY
            + "\",\"limitationRequest\":\"감독 목적 외 사용 금지\",\"visibility\":\"SHOWN\","
            + "\"choiceReason\":\"숨길 근거 없음\"," + UNLISTED + ",\"version\":0}";

    /** 임의제출 요청에 주지 않은 행. {@code extra}는 더할 칸이다. */
    static String notProvided(String status, String extra) {
        return "{\"useType\":\"THIRD_PARTY\",\"status\":\"" + status + "\",\"requestType\":\"VOLUNTARY\","
                + "\"recipientOrg\":\"가상경찰서\",\"purpose\":\"범죄 수사\"," + extra + "\"items\":\"가입 정보\"," + UNLISTED
                + ",\"version\":0}";
    }

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("2호로 준 행을 적으면 감사 로그에 남는다")
        void record_specialLaw_isAudited() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, SPECIAL_LAW);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(PrivacyRequestsTest.auditCount(
                    "privacy.provision.register"))))
                    .containsExactly("201", "1");
        }

        @Test
        @DisplayName("영장이 아닌 제공에 받는 자에게 요청한 제한 조치가 없으면 적지 않는다 (제18조 ⑤)")
        void record_withoutLimitation_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, SPECIAL_LAW.replace(
                    "\"limitationRequest\":\"감독 목적 외 사용 금지\",", ""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 limitationRequest");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"REFUSED", "WARRANT_REQUESTED"})
        @DisplayName("수사기관의 임의제출 요청을 거절하거나 영장을 요구한 것은 법적 근거 없이 적는다")
        void record_notProvided_isSavedWithoutBasis(String status) {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, notProvided(status, ""));

            // Then
            JsonNode saved = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), saved.path("status")
                    .asString(),
                    String.valueOf(saved.path("basisArticle")
                            .isNull())))
                    .containsExactly("201", status, "true");
        }

        @ParameterizedTest(name = "요청의 종류 {0}")
        @ValueSource(strings = {"", "\"requestType\":\"WARRANT\","})
        @DisplayName("영장을 요구한 기록은 영장 없이 온 수사기관의 요청에만 적는다")
        void record_warrantRequestedWithoutVoluntaryRequest_isRejected(String requestType) {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, notProvided("WARRANT_REQUESTED", "")
                    .replace("\"requestType\":\"VOLUNTARY\",", requestType));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 status");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"\"basisArticle\":\"A18_2\",\"basisItem\":2,", "\"basisItem\":2,",
                "\"legalBasisNote\":\"가상법 제10조\","})
        @DisplayName("제공하지 않은 기록에 법적 근거를 적으면 받지 않는다")
        void record_notProvidedWithBasis_isRejected(String basis) {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, notProvided("REFUSED", basis));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 basisArticle");
        }

        @Test
        @DisplayName("영장을 요구한 기록을 제공함으로 고치려면 근거가 꼭 있고, 근거를 고르면 저장된다")
        void update_warrantRequestedToProvided_requiresBasis() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = admin.json(admin.postJson(BASE, notProvided("WARRANT_REQUESTED", "")))
                    .path("id")
                    .asLong();
            String provided = SPECIAL_LAW.replace("\"version\":0", "\"reason\":\"영장이 와서 제공\",\"version\":0");

            // When
            MockHttpServletResponse without = admin.putJson(BASE + "/" + id, provided.replace(
                    "\"basisArticle\":\"A18_2\",\"basisItem\":2,", ""));
            MockHttpServletResponse with = admin.putJson(BASE + "/" + id, provided);

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, without) + " " + with.getStatus() + " " + admin.json(with)
                    .path("basisArticle")
                    .asString()).isEqualTo("400 basisArticle 200 A18_2");
        }

        @Test
        @DisplayName("제공한 기록을 거절함으로 고치면 근거가 함께 비워진다")
        void update_providedToRefused_clearsBasis() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = admin.json(admin.postJson(BASE, SPECIAL_LAW))
                    .path("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/" + id, notProvided("REFUSED",
                    "\"reason\":\"제공하지 않은 것을 잘못 적음\","));

            // Then
            JsonNode saved = admin.json(response);
            assertThat(response.getStatus() + " " + saved.path("basisArticle")
                    .isNull() + " "
                    + saved.path("legalBasisNote")
                            .isNull())
                    .isEqualTo("200 true true");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {
                "UPDATE kasl.privacy_provision SET basis_article = NULL, basis_item = NULL, legal_basis_note = NULL"
                        + " WHERE status = 'PROVIDED'",
                "UPDATE kasl.privacy_provision SET basis_item = NULL WHERE status = 'PROVIDED'",
                "UPDATE kasl.privacy_provision SET basis_article = 'A18_2', basis_item = 2 WHERE status = 'REFUSED'",
                "UPDATE kasl.privacy_provision SET basis_item = 2 WHERE status = 'REFUSED'",
                "UPDATE kasl.privacy_provision SET legal_basis_note = '가상법' WHERE status = 'REFUSED'",
                "UPDATE kasl.privacy_provision SET status = 'WARRANT_REQUESTED', request_type = NULL"
                        + " WHERE status = 'REFUSED'"})
        @DisplayName("근거가 없는 제공, 근거가 있는 거절, 수사기관의 요청이 아닌 영장 요구는 DB도 받지 않는다")
        void update_basisAgainstStatus_isRejectedByDatabase(String sql) {
            // Given
            AdminBrowser admin = createSuperAdmin();
            admin.postJson(BASE, SPECIAL_LAW);
            admin.postJson(BASE, notProvided("REFUSED", ""));

            // When
            ThrowingCallable update = () -> TestArticles.db()
                    .sql(sql)
                    .update();

            // Then
            assertThatThrownBy(update).isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("재인증하지 않은 최고관리자는 대장을 볼 수 없다")
        void list_withoutReauth_isRejected() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자가 아니면 대장을 볼 수 없다")
        void list_byAdmin_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("대장을 내려받으려면 사유가 꼭 있고, 내려받으면 사유와 함께 감사 로그에 남는다")
        void export_withReason_returnsCsvAndAudits() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            admin.postJson(BASE, SPECIAL_LAW);

            // When
            int withoutReason = admin.get(BASE + "/export?from=2026-01-01&to=2026-01-31")
                    .getStatus();
            MockHttpServletResponse response = admin.get(BASE
                    + "/export?from=2026-01-01&to=2026-01-31&reason=%EC%A0%95%EA%B8%B0%20%EC%A0%90%EA%B2%80");

            // Then
            assertThat(List.of(String.valueOf(withoutReason), String.valueOf(response.getStatus()), String.valueOf(
                    readCsv(response).contains("가상 감독기관")),
                    String.valueOf(PrivacyRequestsTest.auditCount(
                            "privacy.provision.export"))))
                    .containsExactly("400", "200", "true", "1");
        }

        @Test
        @DisplayName("대장은 한 번에 1년까지만 내려받는다")
        void export_longerThanAYear_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            int oneYear = admin.get(BASE + "/export?from=2025-01-01&to=2025-12-31&reason=%EC%A0%90%EA%B2%80")
                    .getStatus();
            int longer = admin.get(BASE + "/export?from=2025-01-01&to=2026-01-01&reason=%EC%A0%90%EA%B2%80")
                    .getStatus();

            // Then
            assertThat(oneYear + " " + longer).isEqualTo("200 400");
        }

        @Test
        @DisplayName("기록한 시각은 한국 시간으로 적고, 공공기관만 등록하는 개인정보파일의 명칭 열은 없다")
        void export_createdAt_isKoreanTime() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            admin.postJson(BASE, SPECIAL_LAW);

            // When
            String csv = readCsv(admin.get(BASE + "/export?from=2026-01-01&to=2026-01-31&reason=%EC%A0%90%EA%B2%80"));

            // Then: 테스트용 시계는 2026-01-01T00:00:00Z다
            assertThat(csv).contains("2026-01-01 09:00:00")
                    .doesNotContain("00:00:00Z", "개인정보파일");
        }

        @Test
        @DisplayName("제공하지 않은 행의 법적 근거 칸에는 해당 없음을 적는다")
        void export_notProvided_showsNotApplicable() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            admin.postJson(BASE, notProvided("REFUSED", ""));

            // When
            MockHttpServletResponse response = admin.get(BASE
                    + "/export?from=2026-01-01&to=2026-01-31&reason=%EC%A0%90%EA%B2%80");

            // Then
            assertThat(response.getStatus() + " " + readCsv(response)
                    .contains("해당 없음(제공하지 않음)")).isEqualTo("200 true");
        }

        private static String readCsv(MockHttpServletResponse response) {
            try {
                return response.getContentAsString(StandardCharsets.UTF_8);
            } catch (UnsupportedEncodingException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
