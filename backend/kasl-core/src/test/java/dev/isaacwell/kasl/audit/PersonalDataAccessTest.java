package dev.isaacwell.kasl.audit;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.PersonalDataAccessRecordTest;
import dev.isaacwell.kasl.testapp.TestAdminFeatures.PersonalDataApi;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * 개인정보 열람 자동 기록과 내려받기 사유. 누락 검사({@link PersonalDataAccessRecordTest})를 테스트용 앱에 돌리는 것도 겸한다: 사이트가 상속해 쓰는 방식 그대로다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PersonalDataAccessTest extends PersonalDataAccessRecordTest {

    private static final String VIEW = "test-member:VIEW";

    private static final String EXPORT = "test-member:EXPORT";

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

    private static List<@Nullable String> records(String expression) {
        return TestArticles.db()
                .sql("SELECT " + expression + " FROM kasl_audit.audit_log WHERE action LIKE 'personal-data.%'"
                        + " ORDER BY id")
                .query(String.class)
                .list();
    }

    @Nested
    @DisplayName("beforeBodyWrite 테스트")
    class BeforeBodyWriteTest {

        @Test
        @DisplayName("목록 조회는 화면에 나온 정보주체 참조 전부와 함께 한 행으로 남는다")
        void beforeBodyWrite_list_recordsAllSubjectRefs() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW);

            // When
            browser.get(PersonalDataApi.PEOPLE);

            // Then
            assertThat(records("action || '|' || target_type || '|' || subject_ref"))
                    .containsExactly("personal-data.list|test-member|test-person:1,test-person:2");
        }

        @Test
        @DisplayName("열람 기록의 행위자는 조회한 관리자다")
        void beforeBodyWrite_list_recordsActor() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW);

            // When
            browser.get(PersonalDataApi.PEOPLE);

            // Then
            assertThat(records("actor_type || '|' || actor_id")).containsExactly("ADMIN|" + browser.admin()
                    .id());
        }

        @Test
        @DisplayName("상세 열람은 그 정보주체의 참조와 함께 남는다")
        void beforeBodyWrite_detail_recordsSubjectRef() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW);

            // When
            browser.get(PersonalDataApi.PEOPLE + "/7");

            // Then
            assertThat(records("action || '|' || subject_ref")).containsExactly("personal-data.view|test-person:7");
        }

        @Test
        @DisplayName("쪽을 넘길 때마다 한 행씩 남는다")
        void beforeBodyWrite_twoPages_recordsTwoRows() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW);

            // When
            browser.get(PersonalDataApi.PEOPLE + "?page=1");
            browser.get(PersonalDataApi.PEOPLE + "?page=2");

            // Then
            assertThat(records("detail->>'page'")).containsExactly("1", "2");
        }

        @Test
        @DisplayName("없는 대상을 열면(404) 열람 기록이 남지 않는다")
        void beforeBodyWrite_notFound_recordsNothing() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW);

            // When
            browser.get(PersonalDataApi.PEOPLE + "/999");

            // Then
            assertThat(records("action")).isEmpty();
        }

        @Test
        @DisplayName("권한이 없어 거부된 조회(403)는 열람 기록이 남지 않는다")
        void beforeBodyWrite_forbidden_recordsNothing() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            browser.get(PersonalDataApi.PEOPLE);

            // Then
            assertThat(records("action")).isEmpty();
        }

        @Test
        @DisplayName("개인정보가 없다고 표시한 조회(@NotPersonalData)는 기록하지 않는다")
        void beforeBodyWrite_notPersonalData_recordsNothing() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW);

            // When
            browser.get(PersonalDataApi.PEOPLE + "/count");

            // Then
            assertThat(records("action")).isEmpty();
        }

        @Test
        @DisplayName("개인정보 처리 메뉴가 아닌 메뉴의 조회는 기록하지 않는다")
        void beforeBodyWrite_ordinaryMenu_recordsNothing() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            browser.get("/api/admin/test/items");

            // Then
            assertThat(records("action")).isEmpty();
        }
    }

    @Nested
    @DisplayName("preHandle 테스트")
    class PreHandleTest {

        @Test
        @DisplayName("사유 없는 개인정보 내려받기는 400이고 필드는 reason이다")
        void preHandle_exportWithoutReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW, EXPORT);

            // When
            MockHttpServletResponse response = browser.get(PersonalDataApi.PEOPLE + "/export");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString())).containsExactly("400", "reason");
        }

        @Test
        @DisplayName("사유가 빈칸뿐이면 거부한다")
        void preHandle_exportWithBlankReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW, EXPORT);

            // When
            MockHttpServletResponse response = browser
                    .perform(MockMvcRequestBuilders.get(PersonalDataApi.PEOPLE + "/export")
                            .param("reason", "  "));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("사유가 500자를 넘으면 거부한다")
        void preHandle_exportWithTooLongReason_isRejected() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW, EXPORT);

            // When
            MockHttpServletResponse response = browser
                    .get(PersonalDataApi.PEOPLE + "/export?reason=" + "a".repeat(501));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("사유 없이 거부된 내려받기는 내려받기 기록으로 남지 않는다")
        void preHandle_exportWithoutReason_recordsNothing() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW, EXPORT);

            // When
            browser.get(PersonalDataApi.PEOPLE + "/export");

            // Then
            assertThat(records("action")).isEmpty();
        }

        @Test
        @DisplayName("내려받기 권한이 없으면 사유를 묻기 전에 403이다")
        void preHandle_exportWithoutPermission_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW);

            // When
            MockHttpServletResponse response = browser.get(PersonalDataApi.PEOPLE + "/export");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("사유가 있는 내려받기는 사유와 파일에 담긴 정보주체가 감사 로그에 남는다")
        void preHandle_exportWithReason_recordsReasonAndSubjects() {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW, EXPORT);

            // When
            browser.get(PersonalDataApi.PEOPLE + "/export?reason=연락망 점검");

            // Then
            assertThat(records("action || '|' || subject_ref || '|' || (detail->>'reason')"))
                    .containsExactly("personal-data.export|test-person:1|연락망 점검");
        }

        @Test
        @DisplayName("내려받기 응답은 첨부 파일로 나가고 캐시되지 않는다")
        void preHandle_exportWithReason_returnsAttachment() throws UnsupportedEncodingException {
            // Given
            AdminBrowser browser = admins.loginWith(VIEW, EXPORT);

            // When
            MockHttpServletResponse response = browser.get(PersonalDataApi.PEOPLE + "/export?reason=연락망 점검");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()),
                    String.valueOf(response.getHeader("Content-Disposition")),
                    String.valueOf(response.getContentType()), String.valueOf(response.getHeader("Cache-Control")),
                    response.getContentAsString(StandardCharsets.UTF_8)))
                    .containsExactly("200", "attachment; filename=\"people.csv\"; filename*=UTF-8''people.csv",
                            "text/csv",
                            "private, no-store", "id,name\n1,가상 인물 1\n");
        }
    }
}
