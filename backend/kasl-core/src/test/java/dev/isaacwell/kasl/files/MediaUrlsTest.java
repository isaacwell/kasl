package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.MediaUrls.MediaRequest;
import dev.isaacwell.kasl.files.MediaUrls.SignedUrl;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class MediaUrlsTest {

    private static final String KEY = "2026/11/0b6d3c2e-8f1a-4c57-9e0d-2a4b6c8d0e1f/file.pdf";

    private static final String OTHER_KEY = "2026/11/7c1e5a90-3b2d-4f68-8a17-5d9c0e2b4a63/file.pdf";

    private static final byte[] SIGNING_KEY = "test-media-signing-key-0123456789abcdef"
            .getBytes(StandardCharsets.UTF_8);

    private static MediaUrls createWithDomain(MutableClock clock) {
        return new MediaUrls("https://media.example.org", "media.example.org", SIGNING_KEY, clock);
    }

    private static MediaUrls createLocal(MutableClock clock) {
        return new MediaUrls(null, null, SIGNING_KEY, clock);
    }

    private static String param(String url, String name) {
        String query = url.substring(url.indexOf('?') + 1);
        for (String pair : query.split("&", -1)) {
            if (pair.startsWith(name + "=")) {
                return pair.substring(name.length() + 1);
            }
        }
        throw new IllegalStateException("쿼리에 이 이름의 값이 없습니다: " + name);
    }

    @Nested
    @DisplayName("url 테스트")
    class UrlTest {

        @Test
        @DisplayName("media 도메인이 설정돼 있으면 저장 경로 앞에 그 주소를 붙인다")
        void url_mediaDomainConfigured_prefixesBaseUrl() {
            // Given
            MediaUrls urls = createWithDomain(new MutableClock());

            // When
            String url = urls.url(KEY);

            // Then
            assertThat(url).isEqualTo("https://media.example.org/" + KEY);
        }

        @Test
        @DisplayName("media 도메인이 없는 개발 환경에서는 /uploads/ 아래의 경로를 만든다")
        void url_noMediaDomain_usesLocalPrefix() {
            // Given
            MediaUrls urls = createLocal(new MutableClock());

            // When
            String url = urls.url(KEY);

            // Then
            assertThat(url).isEqualTo("/uploads/" + KEY);
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("방금 만든 서명 주소의 서명은 통한다")
        void verify_freshSignature_returnsTrue() {
            // Given
            MediaUrls urls = createWithDomain(new MutableClock());
            SignedUrl signed = urls.signedUrl(KEY);

            // When
            boolean valid = urls.verify(KEY, param(signed.url(), "exp"), param(signed.url(), "sig"));

            // Then
            assertThat(valid).isTrue();
        }

        @Test
        @DisplayName("10분이 지나면 서명이 맞아도 통하지 않는다")
        void verify_afterTenMinutes_returnsFalse() {
            // Given
            MutableClock clock = new MutableClock();
            MediaUrls urls = createWithDomain(clock);
            SignedUrl signed = urls.signedUrl(KEY);
            clock.advance(Duration.ofMinutes(10)
                    .plusSeconds(1));

            // When
            boolean valid = urls.verify(KEY, param(signed.url(), "exp"), param(signed.url(), "sig"));

            // Then
            assertThat(valid).isFalse();
        }

        @Test
        @DisplayName("만료 시각을 늘려 적으면 서명이 맞지 않는다")
        void verify_extendedExpiry_returnsFalse() {
            // Given
            MediaUrls urls = createWithDomain(new MutableClock());
            SignedUrl signed = urls.signedUrl(KEY);
            String later = Long.toString(Long.parseLong(param(signed.url(), "exp")) + 3600);

            // When
            boolean valid = urls.verify(KEY, later, param(signed.url(), "sig"));

            // Then
            assertThat(valid).isFalse();
        }

        @Test
        @DisplayName("다른 파일의 서명으로는 통하지 않는다")
        void verify_signatureOfOtherFile_returnsFalse() {
            // Given
            MediaUrls urls = createWithDomain(new MutableClock());
            SignedUrl signed = urls.signedUrl(OTHER_KEY);

            // When
            boolean valid = urls.verify(KEY, param(signed.url(), "exp"), param(signed.url(), "sig"));

            // Then
            assertThat(valid).isFalse();
        }

        @Test
        @DisplayName("다른 키로 만든 서명은 통하지 않는다")
        void verify_signatureFromOtherKey_returnsFalse() {
            // Given
            MutableClock clock = new MutableClock();
            MediaUrls urls = createWithDomain(clock);
            MediaUrls forged = new MediaUrls("https://media.example.org", "media.example.org",
                    "another-key-another-key-another-key".getBytes(StandardCharsets.UTF_8), clock);
            SignedUrl signed = forged.signedUrl(KEY);

            // When
            boolean valid = urls.verify(KEY, param(signed.url(), "exp"), param(signed.url(), "sig"));

            // Then
            assertThat(valid).isFalse();
        }

        @Test
        @DisplayName("서명이나 만료 시각이 빠지면 통하지 않는다")
        void verify_missingSignature_returnsFalse() {
            // Given
            MediaUrls urls = createWithDomain(new MutableClock());
            SignedUrl signed = urls.signedUrl(KEY);

            // When
            boolean valid = urls.verify(KEY, param(signed.url(), "exp"), null);

            // Then
            assertThat(valid).isFalse();
        }
    }

    @Nested
    @DisplayName("match 테스트")
    class MatchTest {

        @Test
        @DisplayName("media 도메인으로 온 요청은 경로 전체를 저장 경로로 읽는다")
        void match_mediaHost_readsPathAsStorageKey() {
            // Given
            MediaUrls urls = createWithDomain(new MutableClock());

            // When
            Optional<MediaRequest> matched = urls.match("MEDIA.example.org", 443, "/" + KEY);

            // Then
            assertThat(matched).contains(new MediaRequest(KEY));
        }

        @Test
        @DisplayName("media 도메인이 설정돼 있으면 본 사이트 호스트의 /uploads/ 요청은 media 요청이 아니다")
        void match_siteHostWithMediaDomain_returnsEmpty() {
            // Given
            MediaUrls urls = createWithDomain(new MutableClock());

            // When
            Optional<MediaRequest> matched = urls.match("www.example.org", 443, "/uploads/" + KEY);

            // Then
            assertThat(matched).isEmpty();
        }

        @Test
        @DisplayName("media 도메인으로 온 요청은 저장 경로 모양이 아니어도 media 요청이다(본 사이트로 넘기지 않는다)")
        void match_mediaHostWithOtherPath_returnsRequestWithoutKey() {
            // Given
            MediaUrls urls = createWithDomain(new MutableClock());

            // When
            Optional<MediaRequest> matched = urls.match("media.example.org", 443, "/api/admin/auth/me");

            // Then
            assertThat(matched).contains(new MediaRequest(null));
        }

        @Test
        @DisplayName("media 도메인이 없으면 /uploads/ 아래의 요청만 media 요청이다")
        void match_localPrefix_readsRestAsStorageKey() {
            // Given
            MediaUrls urls = createLocal(new MutableClock());

            // When
            Optional<MediaRequest> matched = urls.match("localhost", 8080, "/uploads/" + KEY);

            // Then
            assertThat(matched).contains(new MediaRequest(KEY));
        }
    }
}
