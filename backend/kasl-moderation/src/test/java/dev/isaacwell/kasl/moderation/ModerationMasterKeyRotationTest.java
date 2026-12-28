package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.internal.ModerationRekeyTargets;
import dev.isaacwell.kasl.moderation.internal.ReportContacts;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * 마스터 키를 변경한 뒤의 연락처: 변경하기 전에 받은 신고인의 이메일과 기관 요청의 연락처를 다시 잠그기 전에도 뒤에도 읽는다. 키로 쓰는 글자는 테스트용으로 지어낸 값이다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = {
                "kasl.security.master-key=" + ModerationMasterKeyRotationTest.NEW,
                "kasl.security.previous-master-keys.20261224=" + ModerationMasterKeyRotationTest.OLD})
class ModerationMasterKeyRotationTest {

    static final String OLD = "test-old-master-key-not-a-real-secret-0021";

    static final String NEW = "test-new-master-key-not-a-real-secret-0022";

    private static final String EMAIL = "victim-0821@example.com";

    private static final byte[] PDF = "%PDF-1.4 시험 시정요구서 0921".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private ReportContacts contacts;

    @Autowired
    private LegalRequests legalRequests;

    @Autowired
    private List<RekeyTargetProvider> providers;

    @BeforeEach
    void cleanUp() {
        LogLeakMarkers.register(OLD, NEW, "victim-0821");
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** 앱이 새 키로 잠근 연락처를 예전 키로 잠근 것으로 되돌린다: "키를 변경하기 전에 받은 연락처"를 만든다. */
    private static void sealWithOld() {
        ModerationRekeyTargets.of(ModerationRekeyTargets.sealer(new ServerKeys(OLD, List.of(NEW))), superuser(),
                new DataSourceTransactionManager(KaslPostgres.shared()
                        .database()
                        .superuserDataSource()))
                .forEach(target -> target.rekey(100));
    }

    private void rekey() {
        providers.forEach(provider -> provider.rekeyTargets()
                .forEach(target -> target.rekey(1000)));
    }

    private long createReport() {
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113.82")
                .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":"
                        + posts.create() + ",\"reason\":\"RIGHTS_INFRINGEMENT\",\"detail\":\"권리침해-0821\",\"email\":\""
                        + EMAIL + "\",\"emailConsent\":true}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private long createLegalRequest() {
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        String body = "{\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                + "\"requester\":\"방송미디어통신심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":false,"
                + "\"notifyReason\":\"시험\",\"documentNo\":\"심의-2026-0921\",\"receivedOn\":\"" + KstTime.today(clock)
                + "\",\"targets\":[{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + posts.create()
                + "}]}";
        MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.multipart(
                "/api/admin/legal-requests/with-files")
                .file(new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE, body.getBytes(
                        StandardCharsets.UTF_8)))
                .file(new MockMultipartFile("requestDocuments", "시정요구서.pdf",
                        MediaType.APPLICATION_OCTET_STREAM_VALUE, PDF)));
        assertThat(response.getStatus()).as("요청 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
    }

    /** 권리주장자와 재개 요청자의 연락처, 후보자의 이름을 예전 키로 잠가 넣는다: 기본 키가 둘인 테이블이라 종류마다 한 행을 넣는다. */
    private static void insertOldContacts(long requestId) {
        Sealer old = ModerationRekeyTargets.sealer(new ServerKeys(OLD));
        for (String kind : List.of("CLAIMANT", "RESUME_REQUESTER", "CANDIDATE")) {
            superuser().sql("""
                    INSERT INTO kasl.legal_request_contact (request_id, kind, sealed, created_at)
                    VALUES (:id, :kind, :sealed, now())
                    """)
                    .param("id", requestId)
                    .param("kind", kind)
                    .param("sealed",
                            old.seal("kasl.legal_request_contact.sealed",
                                    "legal-request-contact:" + requestId + ":" + kind, kind
                                            + " 김시험\u001f02-0000-0921\u001f\u001f"))
                    .update();
        }
    }

    private static List<String> keyIds(String table) {
        return superuser().sql("SELECT DISTINCT substr(sealed, 4, 8) FROM kasl." + table)
                .query((result, rowNumber) -> Objects.requireNonNull(result.getString(1)))
                .list();
    }

    @Nested
    @DisplayName("ReportContacts.find 테스트")
    class FindTest {

        @Test
        @DisplayName("변경하기 전에 받은 신고인의 이메일을 다시 잠그기 전에도 뒤에도 읽는다")
        void find_contactFromBeforeRotation_opens() {
            // Given
            long id = createReport();
            sealWithOld();
            List<String> before = keyIds("report_contact");
            String openedBefore = String.valueOf(contacts.find(id)
                    .orElseThrow());

            // When
            rekey();

            // Then
            assertThat(before).containsExactly(ServerKeys.keyIdOf(OLD));
            assertThat(keyIds("report_contact")).containsExactly(ServerKeys.keyIdOf(NEW));
            assertThat(contacts.find(id)
                    .orElseThrow()
                    .value()).isNotNull();
            assertThat(openedBefore).isEqualTo(String.valueOf(contacts.find(id)
                    .orElseThrow()));
        }
    }

    @Nested
    @DisplayName("LegalRequests.contacts 테스트")
    class ContactsTest {

        @Test
        @DisplayName("변경하기 전에 적은 권리주장자와 재개 요청자의 연락처, 후보자의 이름을 다시 잠그기 전에도 뒤에도 읽는다")
        void contacts_fromBeforeRotation_open() {
            // Given
            AdminPrincipal admin = new AdminPrincipal(1, "root", "최고관리자", 1, "최고관리자", true, Set.of(), null);
            long id = createLegalRequest();
            insertOldContacts(id);
            List<LegalRequests.ContactView> before = legalRequests.contacts(id, admin);

            // When
            rekey();

            // Then
            assertThat(before).extracting(LegalRequests.ContactView::name)
                    .containsExactlyInAnyOrder("CLAIMANT 김시험", "RESUME_REQUESTER 김시험", "CANDIDATE 김시험");
            assertThat(legalRequests.contacts(id, admin)).isEqualTo(before);
            assertThat(keyIds("legal_request_contact")).containsExactly(ServerKeys.keyIdOf(NEW));
        }
    }
}
