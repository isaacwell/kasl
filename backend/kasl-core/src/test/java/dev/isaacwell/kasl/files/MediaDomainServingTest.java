package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.FileSystemUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * media 도메인을 따로 둔 구성: 그 호스트로 온 요청에서만 파일을 내주고, 그 호스트에서는 본 사이트의 것이 나가지 않는다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.media.base-url=https://media.example.org", "kasl.media.browser-max-age=5m"})
class MediaDomainServingTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 1);

    private static final String MEDIA_HOST = "media.example.org";

    private static final String SITE_HOST = "www.example.org";

    /** 점검 표시 파일. 서버에서는 {@code maint on/off}가 만들고 지우지만 여기서는 테스트가 만들고 지운다. */
    private static final Path MARKER = createMarkerPath();

    private static Path createMarkerPath() {
        try {
            return Files.createTempDirectory("kasl-media-maint")
                    .resolve("on");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void maintenanceMarker(DynamicPropertyRegistry registry) {
        registry.add("kasl.maintenance.marker", MARKER::toString);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MediaUrls mediaUrls;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private MutableClock clock;

    /** 클래스가 만든 임시 폴더를 지운다(클래스 단위 설정 값이라 @TempDir로 둘 수 없다). */
    @AfterAll
    static void deleteTempDir() throws IOException {
        FileSystemUtils.deleteRecursively(MARKER.getParent());
    }

    @BeforeEach
    void cleanUp() throws IOException {
        Files.deleteIfExists(MARKER);
        FileTestSupport.cleanUp();
        clock.reset();
    }

    /** 그 호스트로 온 요청을 보낸다. 주소의 호스트가 요청의 호스트가 된다. */
    private MockHttpServletResponse fetch(String host, String pathAndQuery) throws Exception {
        return mockMvc.perform(get(URI.create("https://" + host + pathAndQuery)))
                .andReturn()
                .getResponse();
    }

    @Nested
    @DisplayName("media 호스트 테스트")
    class MediaHostTest {

        @Test
        @DisplayName("설정으로 줄인 브라우저 보관 시간을 내보내고, 공유 캐시의 시간은 그대로다")
        void get_shorterBrowserMaxAge_setsOnlyBrowserCache() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");

            // When
            MockHttpServletResponse response = fetch(MEDIA_HOST, "/" + file.storageKey());

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("public, max-age=300, s-maxage=31536000");
        }

        @Test
        @DisplayName("내보내는 주소는 media 도메인과 저장 경로로 만든다")
        void url_publicFile_usesMediaDomain() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");

            // When
            String url = mediaUrls.url(file.storageKey());

            // Then
            assertThat(url).isEqualTo("https://media.example.org/" + file.storageKey());
        }

        @Test
        @DisplayName("media 호스트로 온 요청에 공개 파일을 내준다")
        void get_publicFileOnMediaHost_returnsContent() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");

            // When
            MockHttpServletResponse response = fetch(MEDIA_HOST, "/" + file.storageKey());

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("본 사이트 출처만 CORS로 허용한다")
        void get_publicFileOnMediaHost_allowsSiteOrigin() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");

            // When
            MockHttpServletResponse response = fetch(MEDIA_HOST, "/" + file.storageKey());

            // Then
            assertThat(response.getHeader("Access-Control-Allow-Origin")).isEqualTo("https://www.example.org");
        }

        @Test
        @DisplayName("media 호스트로는 본 사이트의 API가 나가지 않는다")
        void get_apiPathOnMediaHost_returnsNotFound() throws Exception {
            // Given
            String path = "/api/public/test/ping";

            // When
            MockHttpServletResponse response = fetch(MEDIA_HOST, path);

            // Then
            assertThat(
                    List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader("Cache-Control"))))
                    .containsExactly("404", "private, no-store");
        }

        @Test
        @DisplayName("media 호스트의 응답에는 본 사이트용 CSP가 아니라 media용 CSP가 붙는다")
        void get_anyPathOnMediaHost_usesMediaPolicy() throws Exception {
            // Given
            String path = "/api/public/test/ping";

            // When
            MockHttpServletResponse response = fetch(MEDIA_HOST, path);

            // Then
            assertThat(response.getHeader("Content-Security-Policy")).isEqualTo("default-src 'none'; sandbox");
        }
    }

    @Nested
    @DisplayName("본 사이트 호스트 테스트")
    class SiteHostTest {

        @Test
        @DisplayName("media 도메인을 두면 본 사이트 호스트의 /uploads/ 주소로는 파일이 나가지 않는다")
        void get_uploadsPathOnSiteHost_doesNotServeFile() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");

            // When
            MockHttpServletResponse response = fetch(SITE_HOST, "/uploads/" + file.storageKey());

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("본 사이트의 CSP img-src에 media 도메인이 들어간다")
        void get_siteApi_allowsMediaDomainInImgSrc() throws Exception {
            // Given
            String path = "/api/public/test/ping";

            // When
            MockHttpServletResponse response = fetch(SITE_HOST, path);

            // Then
            assertThat(response.getHeader("Content-Security-Policy"))
                    .contains("img-src 'self' https://media.example.org;");
        }
    }

    @Nested
    @DisplayName("점검 중 media 호스트 테스트")
    class DuringMaintenanceTest {

        @Test
        @DisplayName("점검 중에도 media 호스트의 공개 파일을 내준다: 앞단이 media 도메인을 넘기므로 확인 화면의 이미지가 열려야 한다")
        void get_publicFileOnMediaHostDuringMaintenance_returnsContent() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, "attachment");
            Files.writeString(MARKER, "round-1\n");

            // When
            MockHttpServletResponse response = fetch(MEDIA_HOST, "/" + file.storageKey());

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader(
                    "X-Kasl-State")))).containsExactly("200", "null");
        }

        @Test
        @DisplayName("점검 중 본 사이트 호스트의 요청은 확인 쿠키가 없으면 점검 안내다")
        void get_siteApiDuringMaintenance_returnsMaintenance() throws Exception {
            // Given
            Files.writeString(MARKER, "round-1\n");

            // When
            MockHttpServletResponse response = fetch(SITE_HOST, "/api/public/test/ping");

            // Then
            assertThat(response.getStatus()).isEqualTo(503);
        }
    }
}
