package dev.isaacwell.kasl.repotools.checkpins;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/** 고정 버전 점검이 레지스트리와 배포 목록에 보내는 HTTP 요청. 테스트는 가짜를 넣는다. */
@FunctionalInterface
public interface Http {

    /**
     * 응답.
     *
     * @param status
     *            상태 코드
     * @param headers
     *            헤더(이름은 소문자, 같은 이름이 여럿이면 첫 값)
     * @param body
     *            본문
     */
    record Response(int status, Map<String, String> headers, String body) {

        /** 헤더의 값(이름의 대소문자는 가리지 않는다). 없으면 null. */
        public @Nullable String header(String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }
    }

    /** 바깥에 닿지 못함(연결 실패, 시간 초과, 뜻밖의 응답). 확인하지 못한 것으로 적는다. */
    final class Unreachable extends RuntimeException {

        private static final long serialVersionUID = 1L;

        /** 이유와 함께 만든다. */
        public Unreachable(String message) {
            super(message);
        }
    }

    /**
     * GET 요청을 보낸다. 리다이렉트(3xx)는 따라간다.
     *
     * @param url
     *            주소
     * @param headers
     *            보낼 헤더
     * @throws Unreachable
     *             닿지 못함
     */
    Response get(String url, Map<String, String> headers);

    /**
     * JDK의 HTTP 클라이언트로 요청한다. 리다이렉트는 JDK에 맡기지 않고 직접 따라간다: 레지스트리는 blob 요청을 다른 호스트의 저장소로 넘기는데, 그때 인증 헤더를 함께 보내지 않기 위해서다.
     */
    static Http system() {
        return system("kasl-check-pins");
    }

    /** {@link #system()}과 같되 User-Agent를 정한다. 일반 이름만 쓰고 연락처나 저장소 주소를 넣지 않는다. */
    static Http system(String userAgent) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return (url, headers) -> {
            String target = url;
            Map<String, String> sent = headers;
            for (int hop = 0; hop < 6; hop++) {
                HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(target))
                        .timeout(Duration.ofSeconds(60))
                        .header("User-Agent", userAgent)
                        .GET();
                sent.forEach(request::header);
                HttpResponse<String> response;
                try {
                    response = client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                } catch (IOException e) {
                    throw new Unreachable(host(target) + "에 닿지 못했습니다: " + e);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                    throw new Unreachable(host(target) + "에 묻다가 멈췄습니다");
                }
                int status = response.statusCode();
                String location = response.headers()
                        .firstValue("location")
                        .orElse(null);
                if (status >= 300 && status < 400 && location != null) {
                    String next = Redirects.next(target, location);
                    if (!Objects.equals(host(next), host(target))) {
                        sent = Map.of();
                    }
                    target = next;
                    continue;
                }
                Map<String, String> received = new HashMap<>();
                response.headers()
                        .map()
                        .forEach((name, values) -> {
                            if (!values.isEmpty()) {
                                received.put(name.toLowerCase(Locale.ROOT), values.get(0));
                            }
                        });
                return new Response(status, Map.copyOf(received), response.body());
            }
            throw new Unreachable(host(url) + ": 넘겨주기가 너무 많습니다");
        };
    }

    private static String host(String url) {
        String host = URI.create(url)
                .getHost();
        return host == null ? "알 수 없는 호스트" : host;
    }
}
