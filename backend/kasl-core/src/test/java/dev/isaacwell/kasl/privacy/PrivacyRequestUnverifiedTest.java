package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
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
 * 본인(대리인) 확인이 되지 않아 닫기 (시행령 제46조 ①·제45조 ②, 표준 개인정보 보호지침 제34조): 거절이 아닌 따로 된 결과로, 확인을 요청한 기록·까닭·이의제기 방법·알린 날을 받아 한 번에
 * 종결한다. 같은 사람의 다시 요구는 막지 않는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyRequestUnverifiedTest {

    static final String BASE = PrivacyRequestsTest.BASE;

    /** 받은 날(2026-01-01)에서 닷새 지난 날에 닫는다. */
    static final String CLOSE = "{\"verificationRequests\":["
            + "{\"requestedOn\":\"2026-01-04\",\"channel\":\"PHONE\",\"method\":\"가입 때 등록한 생년월일 확인 요청\"},"
            + "{\"requestedOn\":\"2026-01-02\",\"channel\":\"EMAIL\",\"method\":\"가입 이메일로 확인 회신 요청\"}],"
            + "\"reason\":\"NO_RESPONSE\",\"objectionMethod\":\"개인정보 보호책임자에게 이메일로 이의제기\","
            + "\"closingNote\":\"기한이 지나도록 두 번의 확인 요청에 응답이 없어 닫음\",\"acknowledged\":true,"
            + "\"notifiedOn\":\"2026-01-06\",\"noticeMethod\":\"이메일\",\"version\":0}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private PrivacyRequests requests;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private AdminBrowser admin() {
        return admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE", "privacy-requests:UPDATE");
    }

    private static long register(AdminBrowser admin, String body) {
        return admin.json(admin.postJson(BASE, body))
                .get("id")
                .asLong();
    }

    private static String closeBody(String from, String to) {
        return CLOSE.replace(from, to);
    }

    private static String auditDetail(String action) {
        return TestArticles.db()
                .sql("SELECT coalesce(string_agg(detail::text, '|'), '') FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("closeUnverified 테스트")
    class CloseUnverifiedTest {

        @Test
        @DisplayName("확인 요청 기록과 까닭을 적어 닫으면 거절이 아닌 \"확인되지 않음\"으로 종결하고 이름·연락처를 비운다")
        void closeUnverified_valid_closesWithoutRefusal() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified", CLOSE);

            // Then
            JsonNode closed = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), closed.get("state")
                    .asString(),
                    closed.get("outcome")
                            .asString(),
                    closed.get("unverifiedReason")
                            .asString(),
                    closed.get("verificationRequests")
                            .path(0)
                            .get("requestedOn")
                            .asString() + "/"
                            + closed.get("verificationRequests")
                                    .path(1)
                                    .get("channel")
                                    .asString(),
                    String.valueOf(closed.get("refusalBasis")
                            .isNull()),
                    String.valueOf(closed.get("requesterName")
                            .isNull()
                            && closed.get("requesterContact")
                                    .isNull()),
                    closed.get("notifiedOn")
                            .asString(),
                    closed.get("actionNote")
                            .asString()))
                    .containsExactly("200", "CLOSED", "UNVERIFIED", "NO_RESPONSE", "2026-01-02/PHONE", "true",
                            "true", "2026-01-06", "기한이 지나도록 두 번의 확인 요청에 응답이 없어 닫음");
        }

        @Test
        @DisplayName("감사 로그에 까닭·요청한 날과 경로·안내 확인·알린 날이 남고 이름·연락처·방법의 글은 남지 않는다")
        void closeUnverified_valid_auditsWithoutPersonalData() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            admin.postJson(BASE + "/" + id + "/close-unverified", CLOSE);

            // Then
            String audit = auditDetail("privacy.request.close-unverified");
            assertThat(audit).contains("NO_RESPONSE", "2026-01-02:EMAIL", "2026-01-04:PHONE", "\"acknowledged\": true",
                    "2026-01-06")
                    .doesNotContain("홍길동", "hong-0199", "생년월일");
        }

        @Test
        @DisplayName("대리권을 확인하지 못한 법정대리인의 요구도 서류 없이 닫을 수 있다(위임장 미제출)")
        void closeUnverified_representativeWithoutProof_closes() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS.replace("\"SELF\"",
                    "\"OTHER_LEGAL_REPRESENTATIVE\""));
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified", closeBody(
                    "NO_RESPONSE", "INSUFFICIENT"));

            // Then
            JsonNode closed = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), closed.get("unverifiedReason")
                    .asString(),
                    String.valueOf(closed.get("representativeProof")
                            .isNull())))
                    .containsExactly("200", "INSUFFICIENT", "true");
        }

        @Test
        @DisplayName("수집 때 받지 않은 서류에 관한 안내를 확인하지 않으면 400이다")
        void closeUnverified_notAcknowledged_isRejected() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified", closeBody(
                    "\"acknowledged\":true", "\"acknowledged\":false"));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 acknowledged");
        }

        @Test
        @DisplayName("확인을 요청한 기록이 없으면 400이다")
        void closeUnverified_noVerificationRequests_isRejected() {
            // Given
            AdminBrowser admin = admin();
            long id = register(admin, PrivacyRequestsTest.ACCESS);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified",
                    "{\"verificationRequests\":[],\"reason\":\"NO_RESPONSE\",\"objectionMethod\":\"이메일\","
                            + "\"closingNote\":\"응답 없음\",\"acknowledged\":true,\"notifiedOn\":\"2026-01-01\","
                            + "\"noticeMethod\":\"이메일\",\"version\":0}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 verificationRequests");
        }

        @Test
        @DisplayName("확인을 요청한 날이 받은 날보다 앞서면 400이다")
        void closeUnverified_requestedBeforeReceived_isRejected() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified", closeBody(
                    "2026-01-04", "2025-12-30"));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo(
                    "400 verificationRequests[0].requestedOn");
        }

        @Test
        @DisplayName("알린 날이 마지막 확인 요청보다 앞서면 400이다")
        void closeUnverified_notifiedBeforeRequest_isRejected() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified", closeBody(
                    "\"notifiedOn\":\"2026-01-06\"", "\"notifiedOn\":\"2026-01-03\""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 notifiedOn");
        }

        @Test
        @DisplayName("지금 닫는 까닭이 없으면 400이다(기다리는 기간이 법에 없어 관리자의 판단을 남긴다)")
        void closeUnverified_noClosingNote_isRejected() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified", closeBody(
                    "기한이 지나도록 두 번의 확인 요청에 응답이 없어 닫음", " "));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 closingNote");
        }

        @Test
        @DisplayName("결과를 정한 요구는 확인되지 않아 닫을 수 없다(409)")
        void closeUnverified_decided_isConflict() {
            // Given
            AdminBrowser first = admin();
            long id = register(first, PrivacyRequestsTest.ACCESS);
            first.postJson(BASE + "/" + id + "/decision",
                    "{\"identityCheck\":\"가입 이메일로 확인\",\"outcome\":\"DONE\",\"version\":0}");
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified", closeBody(
                    "\"version\":0", "\"version\":1"));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("본인 확인 방법을 적은 본인의 요구는 닫을 수 없다(409)")
        void closeUnverified_selfIdentityRecorded_isConflict() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS.replace("\"relation\"",
                    "\"identityCheck\":\"가입 이메일로 확인\",\"relation\""));
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/close-unverified", CLOSE);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("결과 선택(결정)으로는 \"확인되지 않음\"을 고를 수 없다(400)")
        void decide_unverifiedOutcome_isRejected() {
            // Given
            AdminBrowser admin = admin();
            long id = register(admin, PrivacyRequestsTest.ACCESS);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"outcome\":\"UNVERIFIED\",\"version\":0}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 outcome");
        }

        @Test
        @DisplayName("보기 권한만 있으면 닫을 수 없다(403)")
        void closeUnverified_viewOnly_isForbidden() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser viewer = admins.loginWith("privacy-requests:VIEW");

            // When
            MockHttpServletResponse response = viewer.postJson(BASE + "/" + id + "/close-unverified", CLOSE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("reRequest 테스트")
    class ReRequestTest {

        @Test
        @DisplayName("확인되지 않아 닫은 뒤 같은 사람이 홈페이지로 다시 요구해도 받는다")
        void receiveOnline_afterUnverified_isAccepted() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();
            admin.postJson(BASE + "/" + id + "/close-unverified", CLOSE);

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(PrivacyRequestOnlineTest.SUBMIT, PrivacyRequestOnlineTest.BODY.replace("김방문", "홍길동")
                            .replace("visitor-0119@example.com", "hong-0199@example.com"));

            // Then
            assertThat(response.getStatus() + " " + requests.count(null)).isEqualTo("201 2");
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("확인되지 않아 닫은 요구도 처리 기록 보관 기간(권장 3년)이 지나면 자동 파기된다")
        void purgeExpired_unverified_followsRecordsRetention() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));
            AdminBrowser admin = admin();
            admin.postJson(BASE + "/" + id + "/close-unverified", CLOSE);
            clock.advance(Duration.ofDays(365 * 3 - 1));
            long early = requests.purgeExpired();
            clock.advance(Duration.ofDays(3));

            // When
            long purged = requests.purgeExpired();

            // Then
            assertThat(List.of(early, purged, requests.count(null))).containsExactly(0L, 1L, 0L);
        }
    }

    @Nested
    @DisplayName("schema 테스트")
    class SchemaTest {

        @Test
        @DisplayName("DB도 \"확인되지 않음\"에 확인 요청 기록이 없으면 받지 않는다(privacy_request_identity_decided_ck)")
        void update_unverifiedWithoutRequests_isRejectedByDatabase() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);

            // When, Then
            assertThatThrownBy(() -> TestArticles.db()
                    .sql("""
                            UPDATE kasl.privacy_request
                               SET outcome = 'UNVERIFIED', unverified_reason = 'NO_RESPONSE',
                                   objection_method = '이메일', action_note = '응답 없음', notified_on = received_on,
                                   notice_method = '이메일', closed_at = now()
                             WHERE id = :id
                            """)
                    .param("id", id)
                    .update()).hasMessageContaining("privacy_request_");
        }

        @Test
        @DisplayName("DB는 \"확인되지 않음\"에 확인 방법 대신 요청한 방법과 날짜가 있으면 받는다")
        void update_unverifiedWithRequests_isAcceptedByDatabase() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);

            // When
            int updated = TestArticles.db()
                    .sql("""
                            UPDATE kasl.privacy_request
                               SET outcome = 'UNVERIFIED', unverified_reason = 'MISMATCH',
                                   verification_requests = '[{"requestedOn":"2026-01-01","channel":"PHONE","method":"생년월일"}]',
                                   objection_method = '이메일', action_note = '일치하지 않음', notified_on = received_on,
                                   notice_method = '이메일', closed_at = now()
                             WHERE id = :id
                            """)
                    .param("id", id)
                    .update();

            // Then
            assertThat(updated).isEqualTo(1);
        }

        @Test
        @DisplayName("DB는 \"확인되지 않음\"에 거절 근거를 함께 두지 않는다")
        void update_unverifiedWithRefusalBasis_isRejectedByDatabase() {
            // Given
            long id = register(admin(), PrivacyRequestsTest.ACCESS);

            // When, Then
            assertThatThrownBy(() -> TestArticles.db()
                    .sql("""
                            UPDATE kasl.privacy_request
                               SET outcome = 'UNVERIFIED', unverified_reason = 'MISMATCH', refusal_basis = 'A35_4_1',
                                   verification_requests = '[{"requestedOn":"2026-01-01","channel":"PHONE","method":"생년월일"}]',
                                   objection_method = '이메일', action_note = '일치하지 않음', notified_on = received_on,
                                   notice_method = '이메일', closed_at = now()
                             WHERE id = :id
                            """)
                    .param("id", id)
                    .update()).hasMessageContaining("privacy_request_");
        }
    }
}
