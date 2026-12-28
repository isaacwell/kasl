package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/**
 * JSON이 아닌 요청 값(쿼리, 폼 값, multipart의 일반 필드와 파일 이름)의 U+0000은 400이다. PostgreSQL은 그 글자를 받지 않아 그대로 두면 DB 오류(500)가 난다. 실제
 * 로그인한 관리자로 부른다.
 *
 * <p>
 * 주소는 {@code URI}로 준다: 글자로 주면 MockMvc가 {@code %}를 한 번 더 인코딩해 {@code %00}이 글자 그대로의 값이 된다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class NulRequestValueTest {

    private static final String DOCUMENTS = "/api/admin/files/documents";

    private static final String IMAGES = "/api/admin/files/images";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestFiles testFiles;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    private static String statusAndCode(MockHttpServletResponse response) throws Exception {
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        return response.getStatus() + " " + (body.isEmpty()
                ? ""
                : Json.readObject(body)
                        .get("code"));
    }

    @Nested
    @DisplayName("쿼리 값 테스트")
    class QueryTest {

        @Test
        @DisplayName("DB까지 가는 검색어에 U+0000이 있으면 500이 아니라 400이다")
        void query_nulInSearchTermReachingDatabase_badRequest() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.perform(get(URI.create("/api/admin/accounts?q=a%00b")));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/public/test/ping?q=%00", "/api/public/test/ping?unused=a%00",
                "/api/public/test/ping?a%00b=1", "/api/public/test/notes?page=1%00", "/?q=%00", "/health?x=%00",
                "/static/app.js?v=%00"})
        @DisplayName("처리기가 그 값을 읽지 않아도 쿼리 문자열에 U+0000이 있는 요청은 400이다(화면·정적 파일 주소 포함)")
        void query_nulAnywhere_badRequest(String path) throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get(URI.create(path)))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("경로의 U+0000도 400이다")
        void path_nul_badRequest() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get(URI.create("/api/public/test/ping%00")))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("처리기가 읽는 매개변수의 이름에 제어 문자가 있으면 500이 아니라 400이다")
        void query_controlCharacterInNameReadByHandler_badRequest() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get(URI.create("/?a%01b=1")))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/public/test/ping?q=%2500", "/api/public/test/ping?q=100%25&r=00",
                "/api/public/test/ping?q=%EC%95%88%EB%85%95%0A"})
        @DisplayName("U+0000이 아닌 값(글자 그대로의 %00, 한글, 줄바꿈)은 그대로 받는다")
        void query_noNul_ok(String path) throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get(URI.create(path)))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("폼·multipart 값 테스트")
    class FormTest {

        @Test
        @DisplayName("multipart의 일반 필드 값에 U+0000이 있으면 400(bad-request)이다")
        void multipart_nulInField_badRequest() throws Exception {
            // Given
            AdminBrowser browser = admins.loginWith();
            MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", new byte[]{1});

            // When
            MockHttpServletResponse response = browser.perform(multipart(IMAGES).file(file)
                    .param("slot", "a\0b"));

            // Then
            assertThat(statusAndCode(response)).isEqualTo("400 bad-request");
        }

        @Test
        @DisplayName("multipart의 파일 이름에 U+0000이 있으면 400(bad-request)이고 파일을 받지 않는다")
        void multipart_nulInFileName_badRequest() throws Exception {
            // Given
            AdminBrowser browser = admins.loginWith();
            MockMultipartFile file = new MockMultipartFile("file", "안내\0문.pdf", "application/pdf", testFiles.pdf());

            // When
            MockHttpServletResponse response = browser.perform(multipart(DOCUMENTS).file(file));

            // Then
            assertThat(statusAndCode(response)).isEqualTo("400 bad-request");
        }

        @Test
        @DisplayName("U+0000이 없는 파일 이름과 필드는 그대로 받는다(대조)")
        void multipart_noNul_created() {
            // Given
            AdminBrowser browser = admins.loginWith();
            MockMultipartFile file = new MockMultipartFile("file", "안내문.pdf", "application/pdf", testFiles.pdf());

            // When
            MockHttpServletResponse response = browser.perform(multipart(DOCUMENTS).file(file));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }
    }
}
