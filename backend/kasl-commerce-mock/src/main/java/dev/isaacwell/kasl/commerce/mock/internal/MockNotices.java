package dev.isaacwell.kasl.commerce.mock.internal;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Supplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 결제 통지를 실제 HTTP 요청으로 이 사이트에 보낸다. 실패해도 다시 보내지 않는다: 사이트가 조회로 결제를 확인하는 것을 볼 수 있다. */
public class MockNotices implements AutoCloseable {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static final Logger log = LoggerFactory.getLogger(MockNotices.class);

    private final byte[] secret;

    private final Clock clock;

    private final Supplier<@Nullable String> localPort;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    /**
     * @param secret
     *            서명에 사용하는 비밀 값
     * @param clock
     *            시계
     * @param localPort
     *            이 앱이 요청을 받는 포트. 웹 서버를 실행하지 않았으면 null
     */
    public MockNotices(String secret, Clock clock, Supplier<@Nullable String> localPort) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.clock = clock;
        this.localPort = localPort;
    }

    /**
     * 기다린 뒤 보낸다.
     *
     * @param payment
     *            결제
     * @param delay
     *            기다리는 시간
     */
    public void send(MockPayment payment, Duration delay) {
        Thread.ofVirtual()
                .name("commerce-mock-notice")
                .start(() -> {
                    try {
                        Thread.sleep(delay);
                        sendAndWait(payment);
                    } catch (InterruptedException e) {
                        Thread.currentThread()
                                .interrupt();
                    }
                });
    }

    /**
     * 보내고 사이트의 응답을 기다린다. 사이트 주소의 설정을 사용하지 않고 이 PC의 이 앱에만 보낸다. 설정한 주소가 다른 서버의 주소이면(테스트의 예시 주소, 아직 연결하지 않은 도메인) 통지가 외부로
     * 나가기 때문이다.
     */
    void sendAndWait(MockPayment payment) {
        String port = localPort.get();
        if (port == null) {
            log.info("웹 서버를 실행하지 않아 모의 결제의 통지를 보내지 않습니다. 사이트가 조회로 결제를 확인합니다");
            return;
        }
        String body = "{\"attemptRef\":\"" + payment.attemptRef() + "\"}";
        String time = String.valueOf(clock.instant()
                .getEpochSecond());
        String event = UUID.randomUUID()
                .toString();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + MockNoticeController.PATH))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .header(MockNoticeVerifier.TIME, time)
                .header(MockNoticeVerifier.EVENT, event)
                .header(MockNoticeVerifier.SIGNATURE, sign(time + "." + event + "." + body))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            int status = client.send(request, HttpResponse.BodyHandlers.discarding())
                    .statusCode();
            log.info("모의 결제의 통지를 보냈습니다: 응답 {}", status);
        } catch (IOException e) {
            log.warn("모의 결제의 통지를 보내지 못했습니다. 사이트가 조회로 결제를 확인합니다: {}", e.getClass()
                    .getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
        }
    }

    private String sign(String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of()
                    .formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("통지에 서명하지 못했습니다", e);
        }
    }

    @Override
    public void close() {
        client.shutdownNow();
    }
}
