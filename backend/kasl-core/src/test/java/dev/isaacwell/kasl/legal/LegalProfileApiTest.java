package dev.isaacwell.kasl.legal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.legal.internal.LegalProfileRecorder;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 운영 주체의 법적 성격: 답은 설정 파일에만 있고 관리 API는 보기만 한다. 테스트의 설정 파일은 의무가 있는 쪽으로 답한 영리 목적의 운영 주체이다. 앱이 시작할 때 마지막으로 적용한 답과 비교해 바뀐 것을
 * 감사 로그에 남긴다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class LegalProfileApiTest {

    private static final String BASE = "/api/admin/legal-profile";

    private static final String CHANGE = "legal.profile.change";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private Clock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    private LegalProfileRecorder createRecorder(SiteLegalProfile profile) {
        return new LegalProfileRecorder(profile, jdbc, auditLog, new TransactionTemplate(transactionManager), clock);
    }

    private static SiteLegalProfile createProfile(OrganizationType type) {
        return new SiteLegalProfile(type, List.of(), SensitiveMembership.NO, TelecomBusiness.NO, DamageGuarantee.BELOW,
                CisoDesignation.NOT_PROVIDER, PreventiveMeasureOperator.NO, SiteSales.NONE);
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    private static String appliedType() {
        return TestArticles.db()
                .sql("SELECT organization_type FROM kasl.legal_profile_applied")
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("설정 파일의 답과 그 답에서 끌어낸 판단을 보인다")
        void get_answers_showsAnswersAndNotices() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode view = admin.json(admin.get(BASE));

            // Then
            JsonNode notices = view.get("notices");
            assertThat(List.of(view.get("organizationType")
                    .asString(),
                    view.get("childProtectionFacilities")
                            .get(0)
                            .asString(),
                    view.get("sensitiveMembership")
                            .asString(),
                    view.get("telecomBusiness")
                            .asString(),
                    view.get("damageGuarantee")
                            .asString(),
                    view.get("ciso")
                            .asString(),
                    view.get("preventiveMeasureOperator")
                            .asString(),
                    String.valueOf(notices.get("childProtectionReporter")
                            .asBoolean()),
                    String.valueOf(notices.get("damageGuaranteeDuty")
                            .asBoolean()),
                    String.valueOf(notices.get("cisoDuty")
                            .asBoolean())))
                    .containsExactly("COMMERCIAL", "ACADEMY", "YES", "NO", "REQUIRED", "REPORT", "NO", "true", "true",
                            "true");
            // 팔지 않는 사이트의 응답에는 판매가 없다
            assertThat(view.hasNonNull("sales")).isFalse();
        }

        @Test
        @DisplayName("최고관리자가 아니면 답을 볼 수 없지만 안내용 판단은 읽는다")
        void get_ordinaryAdmin_readsNoticesOnly() {
            // Given
            AdminBrowser admin = admins.loginWith();

            // When
            List<Integer> statuses = List.of(admin.get(BASE)
                    .getStatus(),
                    admin.get(BASE + "/notices")
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(403, 200);
        }

        @Test
        @DisplayName("답을 바꾸는 API는 없다(설정 파일에서만 바꾼다)")
        void put_anyAdmin_isNotAllowed() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            int status = admin.putJson(BASE, "{\"organizationType\":\"NONPROFIT\"}")
                    .getStatus();

            // Then
            assertThat(status).isIn(403, 404, 405);
        }
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("처음 시작하면 답을 적기만 하고 감사 로그에 남기지 않는다")
        void record_firstTime_storesWithoutAudit() {
            // Given
            LegalProfileRecorder recorder = createRecorder(createProfile(OrganizationType.COMMERCIAL));

            // When
            boolean changed = recorder.record();

            // Then
            assertThat(List.of(String.valueOf(changed), appliedType(), String.valueOf(auditCount(CHANGE))))
                    .containsExactly("false", "commercial", "0");
        }

        @Test
        @DisplayName("설정 파일의 답이 바뀌었으면 옛 답과 새 답을 감사 로그에 남기고 적용한 답을 고친다")
        void record_changed_auditsBeforeAndAfter() {
            // Given
            createRecorder(createProfile(OrganizationType.COMMERCIAL)).record();
            LegalProfileRecorder next = createRecorder(createProfile(OrganizationType.NONPROFIT));

            // When
            boolean changed = next.record();

            // Then
            String detail = TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", CHANGE)
                    .query(String.class)
                    .single();
            assertThat(List.of(String.valueOf(changed), appliedType(), detail.contains(
                    "\"organization_type\": \"nonprofit\"") ? "after" : detail,
                    detail.contains(
                            "\"organization_type_before\": \"commercial\"") ? "before" : detail))
                    .containsExactly("true", "nonprofit", "after", "before");
        }

        @Test
        @DisplayName("판매의 선언이 바뀌면 옛 값과 새 값을 감사 로그에 남긴다")
        void record_salesChanged_auditsBeforeAndAfter() {
            // Given
            createRecorder(createProfile(OrganizationType.NONPROFIT)).record();
            LegalProfileRecorder next = createRecorder(new SiteLegalProfile(OrganizationType.NONPROFIT, List.of(),
                    SensitiveMembership.NO, TelecomBusiness.NO, DamageGuarantee.BELOW, CisoDesignation.NOT_PROVIDER,
                    PreventiveMeasureOperator.NO, new SiteSales(List.of(SalesKind.SERVICE, SalesKind.GOODS),
                            SalesBuyers.MEMBERS, RecurringPayment.PRORATED_REFUND)));

            // When
            next.record();

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", CHANGE)
                    .query(String.class)
                    .single()).contains("\"sales_kinds\": \"goods,service\"", "\"sales_kinds_before\": \"none\"",
                            "\"sales_buyers\": \"members\"", "\"sales_recurring\": \"prorated-refund\"");
        }

        @Test
        @DisplayName("질문 5·6의 답이 바뀌면 옛 답과 새 답을 감사 로그에 남긴다")
        void record_scaleDutiesChanged_auditsBeforeAndAfter() {
            // Given
            createRecorder(createProfile(OrganizationType.NONPROFIT)).record();
            LegalProfileRecorder next = createRecorder(new SiteLegalProfile(OrganizationType.NONPROFIT, List.of(),
                    SensitiveMembership.NO, TelecomBusiness.NO, DamageGuarantee.REQUIRED, CisoDesignation.REPORT,
                    PreventiveMeasureOperator.NO, SiteSales.NONE));

            // When
            next.record();

            // Then
            String detail = TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", CHANGE)
                    .query(String.class)
                    .single();
            assertThat(List.of(detail.contains("\"damage_guarantee\": \"required\"") ? "damage" : detail,
                    detail.contains("\"damage_guarantee_before\": \"below\"") ? "damage-before" : detail,
                    detail.contains("\"ciso\": \"report\"") ? "ciso" : detail,
                    detail.contains("\"ciso_before\": \"not-provider\"") ? "ciso-before" : detail))
                    .containsExactly("damage", "damage-before", "ciso", "ciso-before");
        }

        @Test
        @DisplayName("질문 7의 답이 바뀌면 옛 답과 새 답을 감사 로그에 남긴다")
        void record_preventiveChanged_auditsBeforeAndAfter() {
            // Given
            createRecorder(createProfile(OrganizationType.NONPROFIT)).record();
            LegalProfileRecorder next = createRecorder(new SiteLegalProfile(OrganizationType.NONPROFIT, List.of(),
                    SensitiveMembership.NO, TelecomBusiness.YES, DamageGuarantee.BELOW, CisoDesignation.NOT_PROVIDER,
                    PreventiveMeasureOperator.YES, SiteSales.NONE));

            // When
            next.record();

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", CHANGE)
                    .query(String.class)
                    .single()).contains("\"preventive_measure_operator\": \"yes\"",
                            "\"preventive_measure_operator_before\": \"no\"");
        }

        @Test
        @DisplayName("답이 그대로면 아무것도 남기지 않는다")
        void record_unchanged_auditsNothing() {
            // Given
            createRecorder(createProfile(OrganizationType.NONPROFIT)).record();
            LegalProfileRecorder again = createRecorder(createProfile(OrganizationType.NONPROFIT));

            // When
            boolean changed = again.record();

            // Then
            assertThat(List.of(String.valueOf(changed), String.valueOf(auditCount(CHANGE))))
                    .containsExactly("false", "0");
        }
    }
}
