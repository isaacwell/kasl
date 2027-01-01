package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.PrivacyRequestProofTest.BASE;
import static dev.isaacwell.kasl.privacy.PrivacyRequestProofTest.createDecision;
import static dev.isaacwell.kasl.privacy.PrivacyRequestProofTest.createEntry;
import static dev.isaacwell.kasl.privacy.PrivacyRequestsTest.errorField;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 확인한 방법을 적는 칸에 신분증의 번호를 적지 못한다 (개인정보 보호법 제24조, 제24조의2). 이미 저장된 요구의 처리는 막지 않는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyRequestIdNumberTest {

    /** 형식만 맞춰 지어낸 값. */
    private static final String NUMBER = "900101-1234560";

    private static final String IDENTITY = ",\"identityCheck\":\"신분증 " + NUMBER + " 확인\"";

    private static final String PROOF_NOTE = ",\"representativeProof\":\"OTHER\",\"representativeProofNote\":\"신분증 "
            + NUMBER + " 확인\"";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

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

    /** 이 검사가 생기기 전에 저장된 값을 흉내 낸다. */
    private static void store(long id, String column) {
        JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("UPDATE kasl.privacy_request SET " + column + " = :value WHERE id = :id")
                .param("value", "신분증 " + NUMBER + " 확인")
                .param("id", id)
                .update();
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @ParameterizedTest(name = "[{index}]") // 값이 테스트 결과에 남지 않게 이름에 넣지 않는다
        @ValueSource(strings = {NUMBER, "9001011234560", "900101-5234560"})
        @DisplayName("본인 확인 방법에 주민·외국인등록번호 형식이 있으면 400이고, 오류에 그 값을 싣지 않는다")
        void register_identityCheckWithNumber_isRejected(String number) throws Exception {
            // Given
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("SELF",
                    ",\"identityCheck\":\"신분증 " + number + " 확인\""));

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 identityCheck");
            assertThat(response.getContentAsString()).contains("번호를 삭제하고 방법만 입력해 주세요.")
                    .doesNotContain(number);
        }

        @Test
        @DisplayName("대리권을 확인한 방법에 번호가 있으면 400이다")
        void register_proofNoteWithNumber_isRejected() {
            // Given
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("LEGAL_REPRESENTATIVE", PROOF_NOTE));

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 representativeProofNote");
        }

        @Test
        @DisplayName("전화번호와 접수 번호가 있는 확인 방법은 받는다")
        void register_phoneAndDocumentNumber_isAccepted() {
            // Given
            AdminBrowser admin = admin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("SELF",
                    ",\"identityCheck\":\"접수 2026-0123호, 010-0000-1234로 전화해 확인\""));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }
    }

    @Nested
    @DisplayName("decide 테스트")
    class DecideTest {

        @Test
        @DisplayName("결정하면서 본인 확인 방법에 번호를 적으면 400이다")
        void decide_identityCheckWithNumber_isRejected() {
            // Given
            AdminBrowser admin = admin();
            long id = register(admin, createEntry("SELF", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"outcome\":\"DONE\",\"version\":0" + IDENTITY + "}");

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 identityCheck");
        }

        @Test
        @DisplayName("결정하면서 대리권을 확인한 방법에 번호를 적으면 400이다")
        void decide_proofNoteWithNumber_isRejected() {
            // Given
            AdminBrowser admin = admin();
            long id = register(admin, createEntry("LEGAL_REPRESENTATIVE", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    createDecision(PROOF_NOTE));

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 representativeProofNote");
        }

        @Test
        @DisplayName("이미 저장된 값에 번호가 있어도, 화면이 그대로 다시 보낸 결정은 막지 않는다")
        void decide_storedNumberUnchanged_isAccepted() {
            // Given
            AdminBrowser admin = admin();
            long id = register(admin, createEntry("SELF", ",\"identityCheck\":\"방문\""));
            store(id, "identity_check");

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"outcome\":\"DONE\",\"version\":0" + IDENTITY + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("저장된 대리권 확인 방법에 번호가 있어도, 서류를 다시 보내지 않은 결정은 막지 않는다")
        void decide_storedProofNoteKept_isAccepted() {
            // Given
            AdminBrowser admin = admin();
            long id = register(admin, createEntry("LEGAL_REPRESENTATIVE",
                    ",\"representativeProof\":\"OTHER\",\"representativeProofNote\":\"방문\""));
            store(id, "representative_proof_note");

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("고치면서 새로 적은 번호는 400이고, 저장된 값을 그대로 보내면 다른 칸을 고칠 수 있다")
        void update_numberNewOrStored_rejectsOnlyNew() {
            // Given
            AdminBrowser admin = admin();
            long id = register(admin, createEntry("SELF", ""));
            String body = createEntry("SELF", IDENTITY);

            // When
            MockHttpServletResponse added = admin.putJson(BASE + "/" + id, body);
            store(id, "identity_check");
            MockHttpServletResponse unchanged = admin.putJson(BASE + "/" + id, body);

            // Then
            assertThat(errorField(admin, added)).isEqualTo("400 identityCheck");
            assertThat(unchanged.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("closeUnverified 테스트")
    class CloseUnverifiedTest {

        @Test
        @DisplayName("통지문에 들어가는 확인 방법에 번호가 있으면 그 줄의 칸에 400이고 요구는 열린 채다")
        void closeUnverified_methodWithNumber_isRejected() {
            // Given
            AdminBrowser admin = admin();
            long id = register(admin, PrivacyRequestsTest.ACCESS);
            clock.advance(Duration.ofDays(5));

            // When
            MockHttpServletResponse response = admin().postJson(BASE + "/" + id + "/close-unverified",
                    PrivacyRequestUnverifiedTest.CLOSE.replace("가입 이메일로 확인 회신 요청", NUMBER + " 대조 요청"));

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 verificationRequests[1].method");
            assertThat(admin().json(admin().get(BASE + "/" + id))
                    .get("outcome")
                    .isNull()).isTrue();
        }
    }
}
