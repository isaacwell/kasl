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
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 대리인의 대리권을 확인한 서류 (시행령 제45조 ②): 본인이 아니면 결정 전에 서류의 종류가 꼭 있고, 위임받은 대리인은 위임장, 법정대리인은 사례마다 고른다. 화면과 같은 규칙을 서버가 지킨다. 결정한
 * 뒤에는 본인 확인 방법도 비울 수 없고, 결과가 "취하함"이면 둘 다 비워 둘 수 있되 거둬들인 경로와 사유가 꼭 있다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyRequestProofTest {

    static final String BASE = PrivacyRequestsTest.BASE;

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

    /** 접수 본문. {@code extra}는 {@code ,"이름":값} 형식으로 더할 칸이다. */
    static String createEntry(String relation, String extra) {
        return "{\"receivedOn\":\"" + PrivacyRequestsTest.TODAY + "\",\"channel\":\"LETTER\",\"kinds\":[\"ACCESS\"],"
                + "\"relation\":\"" + relation + "\",\"requestDetail\":\"가입 정보 열람\",\"version\":0" + extra + "}";
    }

    /** 결정 본문(요구대로 처리함). */
    static String createDecision(String extra) {
        return "{\"identityCheck\":\"서면으로 받은 서류로 확인\",\"outcome\":\"DONE\",\"version\":0" + extra + "}";
    }

    static AdminBrowser loginStaff(AdminTestClient admins) {
        return admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE", "privacy-requests:UPDATE");
    }

    static long register(AdminBrowser admin, String body) {
        return admin.json(admin.postJson(BASE, body))
                .get("id")
                .asLong();
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("본인의 요구에는 대리권 확인 서류를 고르지 않는다")
        void register_selfWithProof_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("SELF",
                    ",\"representativeProof\":\"POWER_OF_ATTORNEY\""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 representativeProof");
        }

        @Test
        @DisplayName("위임받은 대리인은 서류를 보내지 않아도 위임장(고시 별지 제11호서식)으로 기록된다")
        void register_delegateWithoutProof_recordsPowerOfAttorney() {
            // Given
            AdminBrowser admin = loginStaff(admins);

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("DELEGATE", ""));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), admin.json(response)
                    .get("representativeProof")
                    .asString())).containsExactly("201", "POWER_OF_ATTORNEY");
        }

        @Test
        @DisplayName("위임받은 대리인에게는 위임장 말고 다른 서류를 고를 수 없다")
        void register_delegateWithOtherDocument_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("DELEGATE",
                    ",\"representativeProof\":\"LEGAL_REPRESENTATION_DOCUMENT\""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 representativeProof");
        }

        @Test
        @DisplayName("만 14세 미만 아동의 법정대리인은 접수할 때 서류를 비워 둘 수 있다(결정 전에 고른다)")
        void register_childRepresentativeWithoutProof_isAccepted() {
            // Given
            AdminBrowser admin = loginStaff(admins);

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("LEGAL_REPRESENTATIVE", ""));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(admin.json(response)
                    .get("representativeProof")
                    .isNull()))).containsExactly("201", "true");
        }

        @Test
        @DisplayName("그 밖의 법정대리인이 \"그 밖의 방법\"을 고르면 방법을 비워 둘 수 없다")
        void register_otherProofWithoutNote_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("OTHER_LEGAL_REPRESENTATIVE",
                    ",\"representativeProof\":\"OTHER\",\"representativeProofNote\":\"  \""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 representativeProofNote");
        }

        @Test
        @DisplayName("\"그 밖의 방법\"의 설명은 200자를 넘길 수 없다")
        void register_otherProofWithLongNote_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("OTHER_LEGAL_REPRESENTATIVE",
                    ",\"representativeProof\":\"OTHER\",\"representativeProofNote\":\"" + "가".repeat(201) + "\""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 representativeProofNote");
        }

        @Test
        @DisplayName("\"그 밖의 방법\"이 아닌데 방법을 적으면 받지 않는다")
        void register_noteWithoutOtherProof_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createEntry("LEGAL_REPRESENTATIVE",
                    ",\"representativeProof\":\"LEGAL_REPRESENTATION_DOCUMENT\",\"representativeProofNote\":\"메모\""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 representativeProofNote");
        }
    }

    @Nested
    @DisplayName("decide 테스트")
    class DecideTest {

        @Test
        @DisplayName("본인의 요구는 대리권 확인 서류 없이 결과를 정한다")
        void decide_self_needsNoProof() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("위임받은 대리인의 요구는 위임장이 기록된 채로 결과를 정한다")
        void decide_delegate_keepsPowerOfAttorney() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("DELEGATE", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), admin.json(response)
                    .get("representativeProof")
                    .asString())).containsExactly("200", "POWER_OF_ATTORNEY");
        }

        @Test
        @DisplayName("만 14세 미만 아동의 법정대리인이 낸 서류를 고르지 않았으면 결과를 정할 수 없다")
        void decide_childRepresentativeWithoutProof_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("LEGAL_REPRESENTATIVE", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 representativeProof");
        }

        @Test
        @DisplayName("만 14세 미만 아동의 법정대리인이 낸 서류를 결정 때 고르면 기록하고 감사 로그에 종류만 남긴다")
        void decide_childRepresentativeWithDocument_recordsProof() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("LEGAL_REPRESENTATIVE", ""));

            // When
            JsonNode decided = admin.json(admin.postJson(BASE + "/" + id + "/decision", createDecision(
                    ",\"representativeProof\":\"LEGAL_REPRESENTATION_DOCUMENT\"")));

            // Then
            String audited = TestArticles.db()
                    .sql("SELECT detail ->> 'representative_proof' FROM kasl_audit.audit_log"
                            + " WHERE action = 'privacy.request.decide'")
                    .query(String.class)
                    .single();
            assertThat(List.of(decided.get("representativeProof")
                    .asString(), audited)).containsExactly("LEGAL_REPRESENTATION_DOCUMENT",
                            "LEGAL_REPRESENTATION_DOCUMENT");
        }

        @Test
        @DisplayName("그 밖의 법정대리인은 위임장을 고를 수도 있다")
        void decide_otherRepresentativeWithPowerOfAttorney_isAccepted() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("OTHER_LEGAL_REPRESENTATIVE", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createDecision(
                    ",\"representativeProof\":\"POWER_OF_ATTORNEY\""));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), admin.json(response)
                    .get("representativeProof")
                    .asString())).containsExactly("200", "POWER_OF_ATTORNEY");
        }

        @Test
        @DisplayName("그 밖의 법정대리인에게 \"그 밖의 방법\"을 고르면 적은 방법을 함께 기록한다")
        void decide_otherRepresentativeWithOtherProof_recordsNote() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("OTHER_LEGAL_REPRESENTATIVE", ""));

            // When
            JsonNode decided = admin.json(admin.postJson(BASE + "/" + id + "/decision", createDecision(
                    ",\"representativeProof\":\"OTHER\",\"representativeProofNote\":\"법원 결정문 사본을 보고 돌려줌\"")));

            // Then
            assertThat(List.of(decided.get("representativeProof")
                    .asString(),
                    decided.get("representativeProofNote")
                            .asString()))
                    .containsExactly("OTHER", "법원 결정문 사본을 보고 돌려줌");
        }

        @Test
        @DisplayName("그 밖의 법정대리인에게 \"그 밖의 방법\"을 고르고 방법을 비우면 결과를 정할 수 없다")
        void decide_otherRepresentativeWithOtherProofWithoutNote_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("OTHER_LEGAL_REPRESENTATIVE", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createDecision(
                    ",\"representativeProof\":\"OTHER\""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 representativeProofNote");
        }

        @Test
        @DisplayName("접수 때 고른 서류가 있으면 결정 때 다시 보내지 않아도 된다")
        void decide_proofChosenAtIntake_isKept() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("LEGAL_REPRESENTATIVE",
                    ",\"representativeProof\":\"POWER_OF_ATTORNEY\""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), admin.json(response)
                    .get("representativeProof")
                    .asString())).containsExactly("200", "POWER_OF_ATTORNEY");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("결과를 정한 뒤 접수 내용을 고쳐 법정대리인의 서류를 비울 수 없다")
        void update_decidedWithoutProof_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("LEGAL_REPRESENTATIVE",
                    ",\"representativeProof\":\"POWER_OF_ATTORNEY\""));
            admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/" + id, createEntry("LEGAL_REPRESENTATIVE",
                    ",\"identityCheck\":\"서면으로 받은 서류로 확인\"")
                    .replace("\"version\":0", "\"version\":1"));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 representativeProof");
        }

        @Test
        @DisplayName("결과를 정한 뒤 접수 내용을 고쳐 본인 확인 방법을 비울 수 없다")
        void update_decidedWithoutIdentityCheck_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));
            admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/" + id, createEntry("SELF",
                    ",\"identityCheck\":\"  \"")
                    .replace("\"version\":0", "\"version\":1"));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 identityCheck");
        }

        @Test
        @DisplayName("확인하기 전에 거둬들인 요구는 고칠 때도 확인 방법과 서류를 비워 두고, 거둬들인 경로와 사유는 남는다")
        void update_withdrawnWithoutIdentityCheck_keepsNote() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("LEGAL_REPRESENTATIVE", ""));
            admin.postJson(BASE + "/" + id + "/decision", createWithdrawal(""));

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/" + id, createEntry("LEGAL_REPRESENTATIVE",
                    "")
                    .replace("\"version\":0", "\"version\":1"));

            // Then
            JsonNode updated = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(updated.get("identityCheck")
                    .isNull()), updated.get("actionNote")
                            .asString()))
                    .containsExactly("200", "true", WITHDRAWAL_NOTE);
        }
    }

    /** 거둬들인 경로와 사유. */
    static final String WITHDRAWAL_NOTE = "12월 10일 전화로 요구한 사람이 거둬들임";

    /** 결정 본문(거둬들임, 본인 확인 방법 없이). {@code extra}는 더할 칸이다. */
    static String createWithdrawal(String extra) {
        return "{\"outcome\":\"WITHDRAWN\",\"actionNote\":\"" + WITHDRAWAL_NOTE + "\",\"version\":0" + extra + "}";
    }

    @Nested
    @DisplayName("decide 테스트 (거둬들임)")
    class DecideWithdrawnTest {

        @Test
        @DisplayName("결과가 거둬들임이면 본인 확인 방법과 법정대리인의 서류 없이 결과를 정한다")
        void decide_withdrawnWithoutIdentityOrProof_isAccepted() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("LEGAL_REPRESENTATIVE", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createWithdrawal(""));

            // Then
            JsonNode decided = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), decided.get("outcome")
                    .asString(),
                    String.valueOf(decided.get("identityCheck")
                            .isNull()),
                    String.valueOf(decided.get("representativeProof")
                            .isNull())))
                    .containsExactly("200", "WITHDRAWN", "true", "true");
        }

        @Test
        @DisplayName("거둬들임은 거둬들인 경로와 사유 없이 정할 수 없다(다른 사람이 본인인 척 거둬들였는지 보려고)")
        void decide_withdrawnWithoutNote_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"outcome\":\"WITHDRAWN\",\"version\":0}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 actionNote");
        }

        @Test
        @DisplayName("감사 로그에는 본인 확인 방법을 적었는지만 남는다")
        void decide_withdrawn_auditsIdentityRecordedOnly() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));

            // When
            admin.postJson(BASE + "/" + id + "/decision", createWithdrawal(""));

            // Then
            String audited = TestArticles.db()
                    .sql("SELECT detail ->> 'identity_recorded' FROM kasl_audit.audit_log"
                            + " WHERE action = 'privacy.request.decide'")
                    .query(String.class)
                    .single();
            assertThat(audited).isEqualTo("false");
        }

        @Test
        @DisplayName("\"처리하는 정보가 없음\"은 본인 확인 방법이 있어야 정한다(그 사람이 없다는 사실도 정보다)")
        void decide_noDataWithoutIdentity_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"outcome\":\"NO_DATA\",\"version\":0}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 identityCheck");
        }

        @Test
        @DisplayName("거둬들인 요구를 다시 정해 처리함으로 바꾸면 본인 확인 방법이 있어야 한다")
        void decide_againFromWithdrawnWithoutIdentity_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));
            admin.postJson(BASE + "/" + id + "/decision", createWithdrawal(""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"outcome\":\"DONE\",\"version\":1}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 identityCheck");
        }
    }

    @Nested
    @DisplayName("decide 테스트 (다시 결정)")
    class DecideAgainTest {

        @Test
        @DisplayName("다시 결정할 때 조치 내역을 비워 저장하면 앞서 적은 글이 남지 않고 보인 대로 비워진다")
        void decide_againWithEmptyNote_clearsNote() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));
            admin.postJson(BASE + "/" + id + "/decision", createDecision(",\"actionNote\":\"잘못 적은 조치\""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createDecision("")
                    .replace("\"version\":0", "\"version\":1"));

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("actionNote")
                    .isNull()).isEqualTo("200 true");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(delimiter = '|', value = {"\"actionNote\":\"회원 홍길동의 기록을 정정\", | true true",
                "'' | false true", "\"actionNote\":\"잘못 적은 조치\", | true false"})
        @DisplayName("다시 결정하며 조치 내역을 바꾸거나 비우면 바꿨다는 것이 감사 로그에 남고, 글은 개인정보가 있을 수 있어 남기지 않는다")
        void decide_again_recordsReplacedNoteWithoutText(String note, String expected) {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));
            admin.postJson(BASE + "/" + id + "/decision", createDecision(",\"actionNote\":\"잘못 적은 조치\""));

            // When
            admin.postJson(BASE + "/" + id + "/decision", createDecision("").replace("\"version\":0", note
                    + "\"version\":1"));

            // Then
            List<String> details = TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'privacy.request.decide'"
                            + " ORDER BY id")
                    .query((result, row) -> String.valueOf(result.getString(1)))
                    .list();
            JsonNode last = JsonMapper.shared()
                    .readTree(details.getLast());
            assertThat(last.path("action_recorded")
                    .asString() + " "
                    + last.path("action_replaced")
                            .asString())
                    .isEqualTo(expected);
            assertThat(String.join(" ", details)).doesNotContain("홍길동", "잘못 적은 조치");
        }

        @Test
        @DisplayName("다시 거둬들임으로 정할 때 본인 확인 방법을 비워 저장하면 앞서 적은 방법이 남지 않는다")
        void decide_withdrawnAgainWithEmptyIdentity_clearsIdentity() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));
            admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision", createWithdrawal("")
                    .replace("\"version\":0", "\"version\":1"));

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("identityCheck")
                    .isNull()).isEqualTo("200 true");
        }

        @Test
        @DisplayName("거둬들임으로 정할 때 확인 서류를 비워 저장하면 앞서 고른 법정대리인의 서류는 남지 않고, 위임받은 대리인의 위임장은 남는다")
        void decide_withdrawnWithEmptyProof_clearsOnlyChosenProof() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long guardian = register(admin, createEntry("LEGAL_REPRESENTATIVE",
                    ",\"representativeProof\":\"POWER_OF_ATTORNEY\""));
            long delegate = register(admin, createEntry("DELEGATE", ""));

            // When
            JsonNode guardianDecided = admin.json(admin.postJson(BASE + "/" + guardian + "/decision",
                    createWithdrawal("")));
            JsonNode delegateDecided = admin.json(admin.postJson(BASE + "/" + delegate + "/decision",
                    createWithdrawal("")));

            // Then
            assertThat(List.of(guardianDecided.get("representativeProof")
                    .isNull(),
                    delegateDecided.get("representativeProof")
                            .asString()))
                    .containsExactly(true, "POWER_OF_ATTORNEY");
        }

        @Test
        @DisplayName("앞서 조치 내역을 적었어도 거둬들임으로 다시 정하면서 경로와 사유를 비우면 받지 않는다")
        void decide_withdrawnAgainWithoutNote_isRejected() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));
            admin.postJson(BASE + "/" + id + "/decision", createDecision(",\"actionNote\":\"열람하게 함\""));

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"outcome\":\"WITHDRAWN\",\"version\":1}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 actionNote");
        }
    }

    @Nested
    @DisplayName("DB 검사 테스트")
    class DatabaseCheckTest {

        @Test
        @DisplayName("화면과 서버를 거치지 않아도 DB가 결정한 요구의 본인 확인 방법을 비우지 못하게 막는다")
        void update_decidedIdentityCleared_isRejectedByDatabase() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));
            admin.postJson(BASE + "/" + id + "/decision", createDecision(""));

            // When
            ThrowingCallable clear = () -> TestArticles.db()
                    .sql("UPDATE kasl.privacy_request SET identity_check = NULL WHERE id = :id")
                    .param("id", id)
                    .update();

            // Then
            assertThatThrownBy(clear).isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("DB가 거둬들인 경로와 사유 없는 거둬들임을 막는다")
        void update_withdrawnNoteCleared_isRejectedByDatabase() {
            // Given
            AdminBrowser admin = loginStaff(admins);
            long id = register(admin, createEntry("SELF", ""));
            admin.postJson(BASE + "/" + id + "/decision", createWithdrawal(""));

            // When
            ThrowingCallable clear = () -> TestArticles.db()
                    .sql("UPDATE kasl.privacy_request SET action_note = NULL WHERE id = :id")
                    .param("id", id)
                    .update();

            // Then
            assertThatThrownBy(clear).isInstanceOf(DataIntegrityViolationException.class);
        }
    }
}
