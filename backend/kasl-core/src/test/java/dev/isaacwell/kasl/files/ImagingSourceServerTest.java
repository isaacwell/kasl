package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.internal.ImagingSourceServer;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * imaging 원본 전용 포트: 일회용 주소의 원본만 내주고 그 밖에는 답하지 않는다.
 */
class ImagingSourceServerTest {

    private static final byte[] CONTENT = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};

    private final MutableClock clock = new MutableClock();

    private final ImagingSourceServer server = new ImagingSourceServer("127.0.0.1", 0, null, Duration.ofSeconds(30),
            clock);

    private final HttpClient client = HttpClient.newHttpClient();

    @TempDir
    private Path temp;

    @AfterEach
    void close() {
        client.close();
        server.close();
    }

    private Path createOriginal() throws IOException {
        return Files.write(temp.resolve("original.bin"), CONTENT);
    }

    /** imaging이 받은 주소를 테스트 JVM에서 부를 수 있는 주소로 바꾼다. */
    private URI local(String offered) {
        return URI.create(offered.replace("host.containers.internal", "127.0.0.1"));
    }

    private HttpResponse<byte[]> send(String method, URI uri) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build(), BodyHandlers.ofByteArray());
    }

    @Nested
    @DisplayName("offer 테스트")
    class OfferTest {

        @Test
        @DisplayName("내놓은 주소로 원본을 받을 수 있다")
        void offer_firstGet_returnsOriginal() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.JPEG);

            // When
            HttpResponse<byte[]> response = send("GET", local(url));

            // Then
            assertThat(response.body()).isEqualTo(CONTENT);
        }

        @Test
        @DisplayName("응답의 내용 형식은 원본의 형식이다")
        void offer_firstGet_hasContentType() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.PNG);

            // When
            HttpResponse<byte[]> response = send("GET", local(url));

            // Then
            assertThat(response.headers()
                    .firstValue("Content-Type")).contains("image/png");
        }

        @Test
        @DisplayName("같은 주소로 두 번째에는 받을 수 없다(한 번 쓰면 버린다)")
        void offer_secondGet_returnsNotFound() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.JPEG);
            send("GET", local(url));

            // When
            HttpResponse<byte[]> second = send("GET", local(url));

            // Then
            assertThat(second.statusCode()).isEqualTo(404);
        }

        @Test
        @DisplayName("수명이 지난 주소로는 받을 수 없다")
        void offer_expired_returnsNotFound() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.JPEG);
            clock.advance(Duration.ofSeconds(31));

            // When
            HttpResponse<byte[]> response = send("GET", local(url));

            // Then
            assertThat(response.statusCode()).isEqualTo(404);
        }

        @Test
        @DisplayName("주소마다 토큰이 다르다")
        void offer_twice_returnsDifferentUrls() throws Exception {
            // Given
            Path original = createOriginal();

            // When
            String first = server.offer(original, ImageFormat.JPEG);
            String second = server.offer(original, ImageFormat.JPEG);

            // Then
            assertThat(first).isNotEqualTo(second);
        }

        @Test
        @DisplayName("주소는 /src/ 아래이고 토큰은 추측할 수 없는 길이다")
        void offer_url_hasPrefixAndLongToken() throws Exception {
            // Given
            Path original = createOriginal();

            // When
            String url = server.offer(original, ImageFormat.JPEG);

            // Then
            assertThat(URI.create(url)
                    .getPath()).matches("/src/[A-Za-z0-9_-]{43}");
        }
    }

    @Nested
    @DisplayName("요청 처리 테스트")
    class HandleTest {

        @Test
        @DisplayName("원본 주소가 아닌 경로에는 답하지 않는다")
        void handle_otherPaths_returnNotFound() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.JPEG);
            URI base = local(url).resolve("/");

            // When
            List<Integer> statuses = List.of(send("GET", base).statusCode(),
                    send("GET", base.resolve("/api/admin/auth/me"))
                            .statusCode(),
                    send("GET", base.resolve("/health")).statusCode(),
                    send("GET", base.resolve("/src/")).statusCode(),
                    send("GET", base.resolve("/src/../etc/passwd")).statusCode());

            // Then
            assertThat(statuses).containsOnly(404);
        }

        @Test
        @DisplayName("GET이 아닌 요청에는 원본을 내주지 않는다")
        void handle_post_returnsNotFound() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.JPEG);

            // When
            HttpResponse<byte[]> response = send("POST", local(url));

            // Then
            assertThat(response.statusCode()).isEqualTo(404);
        }

        @Test
        @DisplayName("쿼리가 붙은 요청에는 원본을 내주지 않는다")
        void handle_withQuery_returnsNotFound() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.JPEG);

            // When
            HttpResponse<byte[]> response = send("GET", URI.create(local(url) + "?x=1"));

            // Then
            assertThat(response.statusCode()).isEqualTo(404);
        }

        @Test
        @DisplayName("틀린 토큰으로 요청해도 내놓은 주소는 그대로 쓸 수 있다")
        void handle_wrongToken_keepsOffer() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.JPEG);
            send("GET", local(url + "x"));

            // When
            HttpResponse<byte[]> response = send("GET", local(url));

            // Then
            assertThat(response.statusCode()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("revoke 테스트")
    class RevokeTest {

        @Test
        @DisplayName("거둔 주소로는 받을 수 없다")
        void revoke_offered_returnsNotFound() throws Exception {
            // Given
            String url = server.offer(createOriginal(), ImageFormat.JPEG);
            server.revoke(url);

            // When
            HttpResponse<byte[]> response = send("GET", local(url));

            // Then
            assertThat(response.statusCode()).isEqualTo(404);
        }
    }
}
