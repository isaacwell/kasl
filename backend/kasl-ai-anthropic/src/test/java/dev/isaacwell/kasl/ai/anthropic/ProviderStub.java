package dev.isaacwell.kasl.ai.anthropic;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 공급자 API를 흉내 내는 로컬 HTTP 서버(JDK {@code HttpServer}, 빈 포트). SDK의 기본 주소를 이 서버로 바꿔, 실제 공급자를 부르지 않고 요청과 응답의 모양만 본다.
 */
final class ProviderStub implements AutoCloseable {

    /** 응답을 도중에 끊는 표시. 응답의 머리로도 나가지만 SDK는 읽지 않는다. */
    private static final String BROKEN = "x-stub-broken";

    private final HttpServer server;

    private final Deque<Reply> replies = new ArrayDeque<>();

    private final List<Received> received = new ArrayList<>();

    private final CountDownLatch closed = new CountDownLatch(1);

    private final ExecutorService executor = Executors.newCachedThreadPool();

    ProviderStub() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", this::handle);
        // 멈춘 응답을 붙잡고 있는 동안에도 다음 요청(재시도)을 받아 셀 수 있게 요청마다 스레드를 쓴다
        server.setExecutor(executor);
        server.start();
    }

    URI baseUrl() {
        return URI.create("http://127.0.0.1:" + server.getAddress()
                .getPort());
    }

    synchronized ProviderStub reply(int status, String body) {
        replies.add(new Reply(status, body, Map.of(), 0, false));
        return this;
    }

    synchronized ProviderStub reply(int status, String body, Map<String, String> headers) {
        replies.add(new Reply(status, body, headers, 0, false));
        return this;
    }

    synchronized ProviderStub slowReply(int status, String body, long delayMillis) {
        replies.add(new Reply(status, body, Map.of(), delayMillis, false));
        return this;
    }

    /**
     * 머리와 본문의 앞부분만 보내고 멈추는 응답. 이 서버를 닫을 때까지 본문이 끝나지 않는다.
     */
    synchronized ProviderStub stalledReply(int status, String bodyStart) {
        replies.add(new Reply(status, bodyStart, Map.of(), 0, true));
        return this;
    }

    /**
     * 요청을 받은 뒤 본문의 앞부분만 보내고 연결을 끊는 응답.
     */
    synchronized ProviderStub brokenReply(int status, String bodyStart) {
        replies.add(new Reply(status, bodyStart, Map.of(BROKEN, "true"), 0, false));
        return this;
    }

    synchronized List<Received> received() {
        return List.copyOf(received);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody()
                .readAllBytes(), StandardCharsets.UTF_8);
        Reply reply;
        synchronized (this) {
            received.add(new Received(exchange.getRequestMethod(), exchange.getRequestURI()
                    .getPath(),
                    exchange.getRequestHeaders()
                            .getFirst("x-api-key"),
                    exchange.getRequestHeaders()
                            .getFirst("authorization"),
                    exchange.getRequestHeaders()
                            .getFirst("anthropic-version"),
                    body, headerNames(exchange)));
            reply = replies.isEmpty() ? new Reply(500, "{}", Map.of(), 0, false) : replies.poll();
        }
        if (reply.delayMillis() > 0) {
            try {
                Thread.sleep(reply.delayMillis());
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
            }
        }
        reply.headers()
                .forEach((name, value) -> exchange.getResponseHeaders()
                        .add(name, value));
        byte[] bytes = reply.body()
                .getBytes(StandardCharsets.UTF_8);
        if (reply.stalled()) {
            stall(exchange, reply.status(), bytes);
            return;
        }
        if (reply.headers()
                .containsKey(BROKEN)) {
            // 알린 길이보다 적게 보내고 닫으면 서버가 연결을 끊는다
            exchange.sendResponseHeaders(reply.status(), bytes.length + 100L);
            exchange.getResponseBody()
                    .write(bytes);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(reply.status(), bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        }
        exchange.close();
    }

    /** 머리와 본문의 앞부분을 보낸 뒤(길이를 알리지 않는 응답) 서버를 닫을 때까지 붙잡고 있는다. */
    private void stall(HttpExchange exchange, int status, byte[] start) throws IOException {
        exchange.sendResponseHeaders(status, 0);
        OutputStream output = exchange.getResponseBody();
        output.write(start);
        output.flush();
        try {
            closed.await();
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
        }
        exchange.close();
    }

    @Override
    public void close() {
        closed.countDown();
        server.stop(0);
        executor.shutdownNow();
    }

    record Reply(int status, String body, Map<String, String> headers, long delayMillis, boolean stalled) {
    }

    private static List<String> headerNames(HttpExchange exchange) {
        List<String> names = new ArrayList<>();
        exchange.getRequestHeaders()
                .keySet()
                .forEach(name -> names.add(name.toLowerCase(Locale.ROOT)));
        return names;
    }

    record Received(String method, String path, String apiKeyHeader, String authorizationHeader, String versionHeader,
            String body, List<String> headerNames) {
    }
}
