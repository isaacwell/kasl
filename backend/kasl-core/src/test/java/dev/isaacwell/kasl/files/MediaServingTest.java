package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RecordingCachePurger;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * media 응답: 공개 여부 판단, 캐시 헤더, 서명된 임시 주소, 보안 헤더.
 *
 * <p>
 * media 도메인을 비운 개발 환경의 구성({@code /uploads/})으로 돈다. media 도메인을 둔 구성은 {@code MediaDomainServingTest}가 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class MediaServingTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 1);

    private static final String ROLE = "attachment";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StoredFiles files;

    @Autowired
    private FileQuarantine quarantine;

    @Autowired
    private MediaUrls mediaUrls;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private RecordingCachePurger purger;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        purger.clear();
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request)
                .andReturn()
                .getResponse();
    }

    private MockHttpServletResponse fetch(String url) throws Exception {
        return perform(get(URI.create(url)));
    }

    @Nested
    @DisplayName("공개 파일 테스트")
    class PublicFileTest {

        @Test
        @DisplayName("공개 글에 연결된 파일은 200으로 내용을 내준다")
        void get_publicFile_returnsContent() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(List.of(response.getStatus(), response.getContentAsByteArray().length))
                    .containsExactly(200, (int) file.sizeBytes());
        }

        @Test
        @DisplayName("공개 파일은 브라우저 1일, 공유 캐시(Cloudflare) 1년으로 캐시하게 한다")
        void get_publicFile_setsBrowserAndEdgeCache() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("public, max-age=86400, s-maxage=31536000");
        }

        @Test
        @DisplayName("media 응답에는 아무것도 실행하지 못하는 CSP와 nosniff가 붙는다")
        void get_publicFile_setsMediaSecurityHeaders() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(List.of(String.valueOf(response.getHeader("Content-Security-Policy")),
                    String.valueOf(response.getHeader("X-Content-Type-Options"))))
                    .containsExactly("default-src 'none'; sandbox", "nosniff");
        }

        @Test
        @DisplayName("문서는 원래 파일명으로 다운로드를 강제한다(RFC 5987)")
        void get_publicDocument_forcesDownloadWithOriginalName() throws Exception {
            // Given
            StoredFile uploaded = testFiles.uploadDocument("2026년 안내문.pdf", testFiles.pdf(), null);
            files.setOwnerVisibility(POST, OwnerVisibility.PUBLIC);
            files.link(POST, ROLE, List.of(uploaded.id()));

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(uploaded.storageKey()));

            // Then
            assertThat(response.getHeader("Content-Disposition")).startsWith("attachment;")
                    .contains("filename*=UTF-8''2026%EB%85%84%20%EC%95%88%EB%82%B4%EB%AC%B8.pdf");
        }

        @Test
        @DisplayName("관리자가 올리지 않은 문서는 공개해도 검색 결과에 나오지 않게 하고, 관리자가 올린 문서에는 제한을 두지 않는다")
        void get_publicDocument_noindexUnlessUploadedByAdmin() throws Exception {
            // Given
            StoredFile member = testFiles.uploadDocument("회원 첨부.pdf", testFiles.pdf(), null);
            StoredFile admin = testFiles.uploadDocumentAs(1L);
            files.setOwnerVisibility(POST, OwnerVisibility.PUBLIC);
            files.link(POST, ROLE, List.of(member.id(), admin.id()));

            // When
            MockHttpServletResponse memberFile = fetch(mediaUrls.url(member.storageKey()));
            MockHttpServletResponse adminFile = fetch(mediaUrls.url(admin.storageKey()));

            // Then
            assertThat(memberFile.getHeader("X-Robots-Tag")).isEqualTo("noindex");
            assertThat(adminFile.getHeader("X-Robots-Tag")).isNull();
        }

        @Test
        @DisplayName("내용 형식은 서버가 형식 검사로 정한 값이다")
        void get_publicDocument_usesServerDecidedContentType() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(response.getContentType()).isEqualTo("application/pdf");
        }

        @Test
        @DisplayName("media 응답은 세션을 만들지 않고 쿠키를 내려보내지 않는다")
        void get_publicFile_setsNoCookie() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(response.getHeaders("Set-Cookie")).isEmpty();
        }

        @Test
        @DisplayName("HEAD 요청에는 본문 없이 헤더만 답한다")
        void head_publicFile_returnsHeadersOnly() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = perform(head(mediaUrls.url(file.storageKey())));

            // Then
            assertThat(List.of(response.getStatus(), response.getContentAsByteArray().length)).containsExactly(200, 0);
        }

        @Test
        @DisplayName("GET과 HEAD가 아닌 요청은 405다")
        void post_mediaPath_returnsMethodNotAllowed() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = perform(post(mediaUrls.url(file.storageKey())));

            // Then
            assertThat(response.getStatus()).isEqualTo(405);
        }
    }

    @Nested
    @DisplayName("캐시 변형 테스트")
    class CacheVariantTest {

        @Test
        @DisplayName("서명 없는 요청에 다른 쿼리가 붙으면 쿼리를 뗀 주소로 보내고 캐시하지 않는다(공유한 링크가 열리고, 엣지에 변형 사본을 남기지 않는다)")
        void get_publicFileWithUnknownQuery_redirectsToPlainUrlWithNoStore() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()) + "?fbclid=x");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()),
                    String.valueOf(response.getHeader("Location")),
                    String.valueOf(response.getHeader("Cache-Control"))))
                    .containsExactly("302", URI.create(mediaUrls.url(file.storageKey()))
                            .getRawPath(), "private, no-store");
            assertThat(response.getContentAsByteArray()).isEmpty();
        }

        @Test
        @DisplayName("비공개 파일은 쿼리가 붙어도 404다: 보내는 응답으로 파일이 있는지 알려 주지 않는다")
        void get_privateFileWithUnknownQuery_returnsNotFound() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()) + "?fbclid=x");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("끝에 물음표만 붙은 요청도 쿼리를 뗀 주소로 보낸다")
        void get_publicFileWithEmptyQuery_redirects() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = perform(get(mediaUrls.url(file.storageKey())).with(request -> {
                request.setQueryString("");
                return request;
            }));

            // Then
            assertThat(response.getStatus()).isEqualTo(302);
        }

        @Test
        @DisplayName("Origin 헤더가 실린 요청은 내용을 내주되 공유 캐시에 남기지 않는다")
        void get_publicFileWithOrigin_isNotCacheable() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            MockHttpServletResponse response = perform(get(URI.create(mediaUrls.url(file.storageKey())))
                    .header("Origin", "https://x.example"));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()),
                    String.valueOf(response.getHeader("Cache-Control"))))
                    .containsExactly("200", "private, no-store");
        }
    }

    @Nested
    @DisplayName("비공개 파일 테스트")
    class PrivateFileTest {

        @Test
        @DisplayName("숨긴 글에만 연결된 파일은 404다")
        void get_privateFile_returnsNotFound() throws Exception {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("비공개 파일의 404는 캐시하지 않게 한다(private, no-store)")
        void get_privateFile_setsNoStore() throws Exception {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("private, no-store");
        }

        @Test
        @DisplayName("공개 글을 숨기면 그 파일은 바로 404가 된다")
        void get_afterOwnerHidden_returnsNotFound() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("없는 파일도 비공개 파일과 똑같이 404와 no-store로 답한다")
        void get_missingFile_returnsNotFoundWithNoStore() throws Exception {
            // Given
            String url = "/uploads/2026/01/0b6d3c2e-8f1a-4c57-9e0d-2a4b6c8d0e1f/file.pdf";

            // When
            MockHttpServletResponse response = fetch(url);

            // Then
            assertThat(
                    List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader("Cache-Control"))))
                    .containsExactly("404", "private, no-store");
        }

        @Test
        @DisplayName("저장 경로 모양이 아닌 주소는 404다")
        void get_malformedPath_returnsNotFound() throws Exception {
            // Given
            String url = "/uploads/etc/passwd";

            // When
            MockHttpServletResponse response = fetch(url);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("서명된 임시 주소 테스트")
    class SignedUrlTest {

        @Test
        @DisplayName("유효한 서명이 있으면 비공개 파일도 내준다")
        void get_privateFileWithValidSignature_returnsContent() throws Exception {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            String url = mediaUrls.signedUrl(file.storageKey())
                    .url();

            // When
            MockHttpServletResponse response = fetch(url);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("서명된 주소의 응답은 캐시하지 않게 한다(private, no-store)")
        void get_signedUrl_setsNoStore() throws Exception {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            String url = mediaUrls.signedUrl(file.storageKey())
                    .url();

            // When
            MockHttpServletResponse response = fetch(url);

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("private, no-store");
        }

        @Test
        @DisplayName("공개 파일이어도 서명이 붙은 요청의 응답은 캐시하지 않게 한다")
        void get_publicFileWithSignature_setsNoStore() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            String url = mediaUrls.signedUrl(file.storageKey())
                    .url();

            // When
            MockHttpServletResponse response = fetch(url);

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("private, no-store");
        }

        @Test
        @DisplayName("10분이 지난 서명 주소는 404다")
        void get_expiredSignature_returnsNotFound() throws Exception {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            String url = mediaUrls.signedUrl(file.storageKey())
                    .url();
            clock.advance(Duration.ofMinutes(10)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = fetch(url);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("서명을 고친 주소는 404다")
        void get_tamperedSignature_returnsNotFound() throws Exception {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            String url = mediaUrls.signedUrl(file.storageKey())
                    .url();
            String tampered = url.substring(0, url.length() - 1) + (url.endsWith("A") ? "B" : "A");

            // When
            MockHttpServletResponse response = fetch(tampered);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("다른 파일의 서명을 붙인 주소는 404다")
        void get_signatureOfOtherFile_returnsNotFound() throws Exception {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            StoredFile other = testFiles.uploadAndLink(POST, "cover");
            String otherUrl = mediaUrls.signedUrl(other.storageKey())
                    .url();
            String url = mediaUrls.url(file.storageKey()) + otherUrl.substring(otherUrl.indexOf('?'));

            // When
            MockHttpServletResponse response = fetch(url);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("격리된 파일 테스트")
    class QuarantinedFileTest {

        @Test
        @DisplayName("격리된 파일은 공개 글에 연결돼 있어도 404다")
        void get_quarantinedPublicFile_returnsNotFound() throws Exception {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            quarantine.quarantine(file.id(), "Test.Signature");

            // When
            MockHttpServletResponse response = fetch(mediaUrls.url(file.storageKey()));

            // Then
            assertThat(
                    List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader("Cache-Control"))))
                    .containsExactly("404", "private, no-store");
        }

        @Test
        @DisplayName("격리된 파일은 유효한 서명이 있어도 404다")
        void get_quarantinedFileWithValidSignature_returnsNotFound() throws Exception {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            quarantine.quarantine(file.id(), "Test.Signature");
            String url = mediaUrls.signedUrl(file.storageKey())
                    .url();

            // When
            MockHttpServletResponse response = fetch(url);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
