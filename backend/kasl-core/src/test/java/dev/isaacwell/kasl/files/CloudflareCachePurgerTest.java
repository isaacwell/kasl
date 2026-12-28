package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import dev.isaacwell.kasl.files.CachePurger.CachePurgeException;
import dev.isaacwell.kasl.files.internal.CloudflareCachePurger;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Cloudflare 캐시 퍼지 호출. Cloudflare 대신 이 PC의 임시 포트에 띄운 가짜 API 서버로 요청을 받아 본다(외부 서비스 경계).
 */
class CloudflareCachePurgerTest {

    private static final String TOKEN = "cf-token-7f3k2q";

    private final List<String> requests = Collections.synchronizedList(new ArrayList<>());

    private @Nullable HttpServer server;

    /** 받은 요청을 "경로 | Authorization | 본문"으로 적어 두고 정해 둔 응답을 돌려주는 가짜 API 서버. */
    private CloudflareCachePurger createPurger(int status, String responseBody, int batchSize) throws IOException {
        HttpServer created = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server = created;
        created.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody()
                    .readAllBytes(), StandardCharsets.UTF_8);
            requests.add(exchange.getRequestURI()
                    .getPath() + " | "
                    + exchange.getRequestHeaders()
                            .getFirst("Authorization")
                    + " | " + body);
            byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody()
                    .write(response);
            exchange.close();
        });
        created.start();
        URI api = URI.create("http://127.0.0.1:" + created.getAddress()
                .getPort() + "/client/v4");
        return new CloudflareCachePurger(api, "zone123", TOKEN, batchSize, Duration.ofSeconds(5));
    }

    @AfterEach
    void stopServer() {
        HttpServer running = server;
        if (running != null) {
            running.stop(0);
        }
    }

    @Nested
    @DisplayName("purge 테스트")
    class PurgeTest {

        @Test
        @DisplayName("zone의 purge_cache에 토큰과 함께 주소 목록을 보낸다")
        void purge_urls_postsFilesWithBearerToken() throws IOException {
            // Given
            CloudflareCachePurger purger = createPurger(200, "{\"success\":true}", 30);

            // When
            purger.purge(List.of("https://media.example.org/a", "https://media.example.org/b"));

            // Then
            assertThat(requests).containsExactly("/client/v4/zones/zone123/purge_cache | Bearer " + TOKEN
                    + " | {\"files\":[\"https://media.example.org/a\",\"https://media.example.org/b\"]}");
        }

        @Test
        @DisplayName("한 번에 보낼 수 있는 수를 넘으면 나눠 보낸다")
        void purge_moreThanBatchSize_splitsIntoBatches() throws IOException {
            // Given
            CloudflareCachePurger purger = createPurger(200, "{\"success\":true}", 2);
            List<String> urls = List.of("https://m/1", "https://m/2", "https://m/3", "https://m/4", "https://m/5");

            // When
            purger.purge(urls);

            // Then
            assertThat(requests).hasSize(3);
        }

        @Test
        @DisplayName("API가 오류로 답하면 실패를 알려 다시 시도하게 한다")
        void purge_serverError_throws() throws IOException {
            // Given
            CloudflareCachePurger purger = createPurger(500, "{\"success\":false}", 30);

            // When & Then
            assertThatThrownBy(() -> purger.purge(List.of("https://media.example.org/a")))
                    .isInstanceOf(CachePurgeException.class);
        }

        @Test
        @DisplayName("200으로 답해도 본문의 success가 true가 아니면 실패다")
        void purge_successFalse_throws() throws IOException {
            // Given
            CloudflareCachePurger purger = createPurger(200, "{\"success\":false,\"errors\":[]}", 30);

            // When & Then
            assertThatThrownBy(() -> purger.purge(List.of("https://media.example.org/a")))
                    .isInstanceOf(CachePurgeException.class);
        }

        @Test
        @DisplayName("실패의 설명에 토큰을 넣지 않는다")
        void purge_failure_doesNotLeakToken() throws IOException {
            // Given
            CloudflareCachePurger purger = createPurger(403, "{\"success\":false,\"token\":\"" + TOKEN + "\"}", 30);

            // When & Then
            assertThatThrownBy(() -> purger.purge(List.of("https://media.example.org/a")))
                    .hasMessageNotContaining(TOKEN);
        }
    }

    @Nested
    @DisplayName("purgeAll 테스트")
    class PurgeAllTest {

        @Test
        @DisplayName("전체 퍼지는 purge_everything을 보낸다")
        void purgeAll_postsPurgeEverything() throws IOException {
            // Given
            CloudflareCachePurger purger = createPurger(200, "{\"success\":true}", 30);

            // When
            purger.purgeAll();

            // Then
            assertThat(requests).containsExactly(
                    "/client/v4/zones/zone123/purge_cache | Bearer " + TOKEN + " | {\"purge_everything\":true}");
        }
    }
}
