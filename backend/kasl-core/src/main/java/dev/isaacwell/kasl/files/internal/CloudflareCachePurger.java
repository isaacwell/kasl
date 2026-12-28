package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.files.CachePurger;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cloudflare의 캐시 퍼지 API를 부른다.
 *
 * <p>
 * {@code POST /zones/{zone}/purge_cache}에 주소 목록({@code files})이나 전체 퍼지({@code purge_everything})를 보낸다. 한 번에 보낼 수 있는 주소
 * 수가 요금제마다 달라 설정한 크기로 나눠 보낸다. API 토큰은 캐시 퍼지 권한만 가진 것을 쓴다. 접속과 응답에 시간 제한을 둔다. 오류 문장에는 상태 코드만 넣고 응답 본문과 토큰은 넣지 않는다.
 */
public final class CloudflareCachePurger implements CachePurger {

    private final RestClient client;

    private final String path;

    private final int batchSize;

    /**
     * @param apiBaseUrl
     *            API 주소({@code https://api.cloudflare.com/client/v4})
     * @param zoneId
     *            zone id
     * @param apiToken
     *            API 토큰
     * @param batchSize
     *            한 번에 보내는 주소 수
     * @param timeout
     *            접속과 응답의 시간 제한
     */
    public CloudflareCachePurger(URI apiBaseUrl, String zoneId, String apiToken, int batchSize, Duration timeout) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
        requestFactory.setReadTimeout(timeout);
        String base = apiBaseUrl.toString();
        this.client = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(base.endsWith("/") ? base.substring(0, base.length() - 1) : base)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiToken)
                .build();
        this.path = "/zones/" + zoneId + "/purge_cache";
        this.batchSize = batchSize;
    }

    @Override
    public void purge(List<String> urls) {
        for (int from = 0; from < urls.size(); from += batchSize) {
            List<String> batch = urls.subList(from, Math.min(from + batchSize, urls.size()));
            post(Map.of("files", batch));
        }
    }

    @Override
    public void purgeAll() {
        post(Map.of("purge_everything", true));
    }

    private void post(Map<String, Object> body) {
        String response;
        try {
            response = client.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Json.write(body))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            // 예외 메시지에 응답 본문이 섞일 수 있어 종류만 남긴다.
            throw new CachePurgeException("Cloudflare 캐시 퍼지 실패: " + e.getClass()
                    .getSimpleName());
        }
        if (!succeeded(response)) {
            throw new CachePurgeException("Cloudflare 캐시 퍼지 실패: 응답의 success가 true가 아닙니다");
        }
    }

    /** Cloudflare는 200으로 답하면서 본문의 {@code success}로 실패를 알리기도 한다. */
    private static boolean succeeded(@Nullable String response) {
        if (response == null || response.isBlank()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(Json.readObject(response)
                    .get("success"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
