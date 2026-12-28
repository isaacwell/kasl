package dev.isaacwell.kasl.privacy;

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
 * 제공받는 자 목록과 대장의 제17조 회차 (개인정보 보호법 제17조·제18조).
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ProvisionRecipientsTest {

    private static final String RECIPIENTS = ProvisionLedgerTest.BASE + "/recipients";

    private static final String POLICY_DOCUMENTS = "/api/admin/policy-documents";

    /** 사이트 밖에서 받은 동의로 회차마다 주는 항목(제17조 ① 1호). */
    private static final String CONSENT_OUTSIDE = "{\"thirdPartyConfirmed\":true,\"name\":\"가상 협력기관\","
            + "\"contact\":\"02-000-0000\",\"purpose\":\"공동 행사 운영\",\"items\":\"이름, 이메일\","
            + "\"recipientRetention\":\"행사 뒤 1년\",\"basisArticle\":\"A17_1_1\",\"basisReason\":\"종이 동의서를 받음\","
            + "\"consentSource\":\"OUTSIDE\",\"consentOutsideNote\":\"행사 신청서의 동의란\","
            + "\"refusalDisadvantageExists\":false,\"delivery\":\"PER_ROUND\",\"deliveryReason\":\"행사마다 따로 준다\","
            + "\"overseas\":false,\"visibility\":\"SHOWN\",\"startedOn\":\"" + PrivacyRequestsTest.TODAY
            + "\",\"version\":0}";

    /** 제15조 ① 2호(법률의 특별한 규정)로 모은 정보를 동의 없이 주는 항목(제17조 ① 2호). */
    private static final String SPECIAL_LAW = "{\"thirdPartyConfirmed\":true,\"name\":\"가상 감독청\","
            + "\"purpose\":\"법정 보고\",\"items\":\"회원 수\",\"basisArticle\":\"A17_1_2\",\"basisItem\":2,"
            + "\"legalBasisNote\":\"가상법 제10조\",\"basisReason\":\"법정 보고 의무\",\"delivery\":\"PER_ROUND\","
            + "\"deliveryReason\":\"보고마다\",\"overseas\":false,\"visibility\":\"SHOWN\",\"startedOn\":\""
            + PrivacyRequestsTest.TODAY + "\",\"version\":0}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ProvisionRecipients recipients;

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

    private static long register(AdminBrowser admin, String body) {
        MockHttpServletResponse response = admin.postJson(RECIPIENTS, body);
        assertThat(response.getStatus()).as("목록 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    /** 목록 항목의 회차 하나(대상은 사이트 기록 밖의 사람). */
    private static String round(long recipientId, String providedOn, String extra) {
        return "{\"recipientId\":" + recipientId + ",\"providedOn\":\"" + providedOn + "\"," + extra
                + ProvisionLedgerTest.UNLISTED + ",\"version\":0}";
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("계약(제15조 ① 4호)으로 모은 정보는 동의 없이 줄 수 없어 등록하지 않는다")
        void register_contractItem_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(RECIPIENTS, SPECIAL_LAW.replace("\"basisItem\":2",
                    "\"basisItem\":4"));

            // Then
            assertThat(List.<Object>of(PrivacyRequestsTest.errorField(admin, response), admin.json(response)
                    .path("errors")
                    .path(0)
                    .path("message")
                    .asString()
                    .contains("계약")))
                    .containsExactly("400 basisItem", true);
        }

        @Test
        @DisplayName("정당한 이익(제15조 ① 6호)과 추가적인 제공(제17조 ④)은 판단 글이 없으면 등록하지 않는다")
        void register_withoutJudgement_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            String legitimate = PrivacyRequestsTest.errorField(admin, admin.postJson(RECIPIENTS, SPECIAL_LAW.replace(
                    "\"basisItem\":2", "\"basisItem\":6")));
            String additional = PrivacyRequestsTest.errorField(admin, admin.postJson(RECIPIENTS, SPECIAL_LAW.replace(
                    "\"basisArticle\":\"A17_1_2\",\"basisItem\":2", "\"basisArticle\":\"A17_4\"")
                    .replace("\"legalBasisNote\":\"가상법 제10조\",", "")));

            // Then
            assertThat(List.of(legitimate, additional)).containsExactly("400 basisJudgement.legitimateInterest",
                    "400 basisJudgement.relevance");
        }

        @Test
        @DisplayName("동의 근거는 보유·이용 기간과 거부할 때의 불이익(있는지)이 없으면 등록하지 않는다 (제17조 ②)")
        void register_consentWithoutNotice_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            String retention = PrivacyRequestsTest.errorField(admin, admin.postJson(RECIPIENTS, CONSENT_OUTSIDE.replace(
                    "\"recipientRetention\":\"행사 뒤 1년\",", "")));
            String disadvantage = PrivacyRequestsTest.errorField(admin, admin.postJson(RECIPIENTS, CONSENT_OUTSIDE
                    .replace("\"refusalDisadvantageExists\":false,", "")));

            // Then
            assertThat(List.of(retention, disadvantage)).containsExactly("400 recipientRetention",
                    "400 refusalDisadvantageExists");
        }

        @Test
        @DisplayName("동의 기록을 둘 수 없는 정보주체 종류에는 이 사이트의 동의 항목을 고를 수 없다")
        void register_memberItemWithoutConsentKind_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(RECIPIENTS, CONSENT_OUTSIDE.replace(
                    "\"consentSource\":\"OUTSIDE\",\"consentOutsideNote\":\"행사 신청서의 동의란\",",
                    "\"consentSource\":\"MEMBER_ITEM\",\"subjectType\":\"form-submission\","));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 consentSource");
        }

        @Test
        @DisplayName("위탁이 아닌지 확인하지 않으면 등록하지 않는다")
        void register_withoutThirdPartyConfirmation_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(RECIPIENTS, CONSENT_OUTSIDE.replace(
                    "\"thirdPartyConfirmed\":true,", ""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 thirdPartyConfirmed");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("동의 고지 사항을 고치면 버전이 오르고, 그 밖의 칸만 고치면 버전이 그대로다")
        void update_noticeField_bumpsRevision() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = register(admin, CONSENT_OUTSIDE);

            // When
            JsonNode reason = admin.json(admin.putJson(RECIPIENTS + "/" + id, CONSENT_OUTSIDE.replace(
                    "행사마다 따로 준다", "행사마다 명단을 따로 준다")
                    .replace("\"version\":0", "\"version\":0,\"reason\":\"사유 다듬기\"")));
            JsonNode notice = admin.json(admin.putJson(RECIPIENTS + "/" + id, CONSENT_OUTSIDE.replace("행사 뒤 1년",
                    "행사 뒤 2년")
                    .replace("\"version\":0", "\"version\":" + reason.get("version")
                            .asLong() + ",\"reason\":\"보유 기간 변경\"")));

            // Then
            assertThat(List.of(reason.get("revision")
                    .asInt(),
                    notice.get("revision")
                            .asInt()))
                    .containsExactly(1, 2);
        }

        @Test
        @DisplayName("근거 조문은 고칠 수 없고, 끝낸 항목은 고칠 수 없다")
        void update_fixedOrEnded_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = register(admin, CONSENT_OUTSIDE);

            // When
            String fixed = PrivacyRequestsTest.errorField(admin, admin.putJson(RECIPIENTS + "/" + id, SPECIAL_LAW
                    .replace("\"version\":0", "\"version\":0,\"reason\":\"근거 바꾸기\"")));
            JsonNode ended = admin.json(admin.postJson(RECIPIENTS + "/" + id + "/end", "{\"endedOn\":\""
                    + PrivacyRequestsTest.TODAY + "\",\"reason\":\"약정 종료\",\"version\":0}"));
            int afterEnd = admin.putJson(RECIPIENTS + "/" + id, CONSENT_OUTSIDE.replace("\"version\":0",
                    "\"version\":" + ended.get("version")
                            .asLong() + ",\"reason\":\"고치기\""))
                    .getStatus();

            // Then
            assertThat(List.of(fixed, ended.get("endedOn")
                    .asString(), String.valueOf(afterEnd),
                    String.valueOf(PrivacyRequestsTest.auditCount(
                            "privacy.recipient.end"))))
                    .containsExactly("400 basisArticle", PrivacyRequestsTest.TODAY, "409", "1");
        }
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("제17조 근거는 대장에 바로 적지 않고 목록 항목을 골라 적는다")
        void record_article17Direct_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(ProvisionLedgerTest.BASE, ProvisionLedgerTest.SPECIAL_LAW
                    .replace("\"basisArticle\":\"A18_2\",\"basisItem\":2", "\"basisArticle\":\"A17_1_1\""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 basisArticle");
        }

        @Test
        @DisplayName("회차는 목록의 값을 복사하고, 목록을 뒤에 고쳐도 회차의 값은 그대로다. 제17조 회차는 제한 요청이 없어도 된다")
        void record_round_copiesValues() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long recipientId = register(admin, CONSENT_OUTSIDE);
            long rowId = admin.json(admin.postJson(ProvisionLedgerTest.BASE, round(recipientId,
                    PrivacyRequestsTest.TODAY, "")))
                    .get("id")
                    .asLong();

            // When
            admin.putJson(RECIPIENTS + "/" + recipientId, CONSENT_OUTSIDE.replace("공동 행사 운영", "공동 연구")
                    .replace("\"version\":0", "\"version\":0,\"reason\":\"목적 변경\""));
            JsonNode row = admin.json(admin.get(ProvisionLedgerTest.BASE + "/" + rowId));

            // Then
            assertThat(List.of(row.get("recipientOrg")
                    .asString(),
                    row.get("purpose")
                            .asString(),
                    row.get("basisArticle")
                            .asString(),
                    row.get("recipientRevision")
                            .asString()))
                    .containsExactly("가상 협력기관", "공동 행사 운영", "A17_1_1", "1");
        }

        @Test
        @DisplayName("제공한 날이 목록 항목의 시작일 전이면 적지 않는다")
        void record_beforeStart_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long recipientId = register(admin, CONSENT_OUTSIDE);

            // When
            MockHttpServletResponse response = admin.postJson(ProvisionLedgerTest.BASE, round(recipientId,
                    "2025-12-31", ""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 providedOn");
        }

        @Test
        @DisplayName("목적 외 이용은 제한 요청이 없어도 적는다(제18조 ⑤는 제3자 제공에만)")
        void record_purposeOutUseWithoutLimitation_isAccepted() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(ProvisionLedgerTest.BASE, ProvisionLedgerTest.SPECIAL_LAW
                    .replace("\"useType\":\"THIRD_PARTY\"", "\"useType\":\"PURPOSE_OUT_USE\"")
                    .replace("\"limitationRequest\":\"감독 목적 외 사용 금지\",", ""));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("끝난 항목은 기록 보관 기간 뒤 지우되, 이어진 대장의 회차가 남아 있으면 지우지 않는다")
        void purge_endedItems_keepsReferenced() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long referenced = register(admin, CONSENT_OUTSIDE);
            long unreferenced = register(admin, SPECIAL_LAW);
            admin.postJson(ProvisionLedgerTest.BASE, round(referenced, PrivacyRequestsTest.TODAY, ""));
            for (long id : List.of(referenced, unreferenced)) {
                admin.postJson(RECIPIENTS + "/" + id + "/end", "{\"endedOn\":\"" + PrivacyRequestsTest.TODAY
                        + "\",\"reason\":\"약정 종료\",\"version\":0}");
            }
            clock.advance(Duration.ofDays(366L * 11));

            // When
            int deleted = recipients.purgeExpired();

            // Then
            assertThat(List.of(String.valueOf(deleted), String.valueOf(recipients.find(referenced)
                    .isPresent()), String.valueOf(
                            recipients.find(unreferenced)
                                    .isPresent()),
                    String.valueOf(PrivacyRequestsTest.auditCount("privacy.recipient.purge"))))
                    .containsExactly("1", "true", "false", "1");
        }
    }

    @Nested
    @DisplayName("facts 테스트")
    class FactsTest {

        @Test
        @DisplayName("목록에 더하면 처리방침에 갱신 필요가 뜨고, 사실에는 버전만 있고 연락처가 없다")
        void facts_afterRegister_changesPolicyWithoutContact() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long draftId = admin.json(admin.postJson(POLICY_DOCUMENTS, "{\"kind\":\"PRIVACY_POLICY\"}"))
                    .get("id")
                    .asLong();

            // When
            long id = register(admin, CONSENT_OUTSIDE);
            JsonNode draft = admin.json(admin.get(POLICY_DOCUMENTS + "/" + draftId));

            // Then
            StringBuilder changed = new StringBuilder();
            for (JsonNode fact : draft.get("facts")) {
                if (fact.get("changed")
                        .asBoolean()) {
                    changed.append(fact.get("key")
                            .asString())
                            .append('=')
                            .append(fact.get("currentValue")
                                    .asString())
                            .append(' ');
                }
            }
            assertThat(changed.toString()
                    .trim()).isEqualTo(ProvisionRecipients.FACT_PREFIX + id + "=v0");
        }
    }

    @Nested
    @DisplayName("noticeReview 테스트")
    class NoticeReviewTest {

        @Test
        @DisplayName("통지 점검 표는 법률의 특별한 규정(제18조 ② 2호)을 법령상 의무 후보로, 동의 제공은 후보가 아닌 것으로 묶는다")
        void noticeReview_marksLegalDutyCandidate() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            admin.postJson(ProvisionLedgerTest.BASE, ProvisionLedgerTest.SPECIAL_LAW);
            long recipientId = register(admin, CONSENT_OUTSIDE);
            admin.postJson(ProvisionLedgerTest.BASE, round(recipientId, PrivacyRequestsTest.TODAY, ""));

            // When
            JsonNode review = admin.json(admin.get(ProvisionLedgerTest.BASE + "/notice-review?from=2025-01-02&to="
                    + PrivacyRequestsTest.TODAY));

            // Then
            StringBuilder groups = new StringBuilder();
            for (JsonNode group : review.get("groups")) {
                groups.append(group.get("key")
                        .asString())
                        .append('=')
                        .append(group.get("candidate")
                                .isNull()
                                        ? "-"
                                        : group.get("candidate")
                                                .asString())
                        .append(' ');
            }
            assertThat(groups.toString()
                    .trim()).contains("A18_2.2=LEGAL_DUTY", "A17_1_1=-");
        }
    }
}
