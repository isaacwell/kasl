package dev.isaacwell.kasl.files.internal;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.isaacwell.kasl.files.ImageFormat;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * imaging이 가져갈 원본을 <b>그것만</b> 내주는 작은 HTTP 서버 ({@code docs/environment/roles/imaging.md}).
 *
 * <p>
 * imgproxy는 요청 본문으로 원본을 받지 못하고 주소에서 가져간다. imaging 컨테이너는 내부 네트워크에서 앱의 모든 포트에 닿을 수 있으므로, 원본을 내주는 주소를 본 앱의 웹 서버(API, 세션,
 * 필터)와 섞지 않고 전용 포트로 나눈다. 이 서버는 Tomcat과 별개인 JDK 내장 서버이고 아는 경로가 하나뿐이다.
 *
 * <ul>
 * <li>{@code GET /src/<토큰>}만 답한다. 그 밖의 경로, 메소드, 쿼리가 붙은 요청은 모두 404다.
 * <li>토큰은 암호학적 난수 32바이트이고 <b>한 번 쓰면 버린다</b>. 쓰지 않아도 수명이 지나면 버린다(imgproxy 로그에 주소가 남는다).
 * <li>토큰과 주소를 로그에 남기지 않는다.
 * </ul>
 *
 * <p>
 * 처음 쓸 때 포트를 연다({@link #start}). 웹 앱은 시작할 때 미리 열어 포트 충돌을 일찍 드러내고, 서버 명령은 imaging을 쓰는 명령에서만 열린다.
 */
public final class ImagingSourceServer implements AutoCloseable {

    /** 원본 주소의 경로 앞부분. imgproxy의 허용 출처는 {@code <앱 주소>/src/}로 둔다. */
    public static final String PATH_PREFIX = "/src/";

    private static final Logger log = LoggerFactory.getLogger(ImagingSourceServer.class);

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final AtomicInteger THREADS = new AtomicInteger();

    private final @Nullable String bindAddress;

    private final int configuredPort;

    private final @Nullable String configuredBaseUrl;

    private final Duration tokenLifetime;

    private final Clock clock;

    private final Map<String, Offer> offers = new ConcurrentHashMap<>();

    private @Nullable HttpServer server;

    private @Nullable ExecutorService executor;

    private record Offer(Path file, ImageFormat format, Instant expiresAt) {
    }

    /**
     * @param bindAddress
     *            포트를 묶을 주소. {@code null}이면 모든 주소
     * @param port
     *            포트. 0이면 빈 포트를 고른다
     * @param baseUrl
     *            imaging이 이 서버에 닿는 주소(끝의 빗금 없음). {@code null}이면 {@code http://host.containers.internal:<포트>}
     * @param tokenLifetime
     *            일회용 주소의 수명
     * @param clock
     *            현재 시각의 출처
     */
    public ImagingSourceServer(@Nullable String bindAddress, int port, @Nullable String baseUrl,
            Duration tokenLifetime, Clock clock) {
        this.bindAddress = bindAddress;
        this.configuredPort = port;
        this.configuredBaseUrl = baseUrl;
        this.tokenLifetime = tokenLifetime;
        this.clock = clock;
    }

    /**
     * 포트를 연다. 이미 열려 있으면 아무 일도 하지 않는다.
     *
     * @throws IllegalStateException
     *             포트를 열 수 없을 때(이미 쓰는 포트)
     */
    public synchronized void start() {
        if (server != null) {
            return;
        }
        try {
            InetSocketAddress address = bindAddress == null || bindAddress.isBlank()
                    ? new InetSocketAddress(configuredPort)
                    : new InetSocketAddress(InetAddress.getByName(bindAddress), configuredPort);
            HttpServer created = HttpServer.create(address, 0);
            ExecutorService threads = Executors.newFixedThreadPool(2, task -> {
                Thread thread = new Thread(task, "kasl-imaging-source-" + THREADS.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            });
            created.createContext("/", this::handle);
            created.setExecutor(threads);
            created.start();
            server = created;
            executor = threads;
            log.info("imaging 원본 전용 포트를 열었습니다: {}", created.getAddress()
                    .getPort());
        } catch (IOException e) {
            throw new IllegalStateException(
                    "imaging 원본 전용 포트(kasl.imaging.source-port=" + configuredPort + ")를 열 수 없습니다", e);
        }
    }

    /**
     * 열린 포트. 열기 전에는 설정한 값이다.
     */
    public synchronized int port() {
        HttpServer current = server;
        return current == null
                ? configuredPort
                : current.getAddress()
                        .getPort();
    }

    /**
     * 파일을 일회용 주소로 내놓는다. imaging이 한 번 가져가면 주소는 사라진다. 다 쓴 뒤에는 {@link #revoke}로 지운다(가져가지 않은 경우).
     *
     * @return imaging에 넘길 주소. 로그에 남기지 않는다
     */
    public String offer(Path file, ImageFormat format) {
        start();
        Instant now = clock.instant();
        offers.values()
                .removeIf(offer -> now.isAfter(offer.expiresAt()));
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(random);
        offers.put(token, new Offer(file, format, now.plus(tokenLifetime)));
        return baseUrl() + PATH_PREFIX + token;
    }

    /**
     * 내놓은 주소를 거둔다. 이미 쓰였으면 아무 일도 하지 않는다.
     */
    public void revoke(String url) {
        int index = url.lastIndexOf('/');
        offers.remove(url.substring(index + 1));
    }

    /**
     * 아직 쓰이지 않은 주소의 수. 테스트가 쓴다.
     */
    public int pending() {
        return offers.size();
    }

    private String baseUrl() {
        if (configuredBaseUrl != null) {
            return configuredBaseUrl;
        }
        return "http://host.containers.internal:" + port();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            Offer offer = null;
            String path = exchange.getRequestURI()
                    .getRawPath();
            if ("GET".equals(exchange.getRequestMethod()) && path != null && path.startsWith(PATH_PREFIX)
                    && exchange.getRequestURI()
                            .getRawQuery() == null) {
                // 꺼내는 순간 지운다: 같은 주소로 두 번 받을 수 없다.
                offer = offers.remove(path.substring(PATH_PREFIX.length()));
            }
            if (offer == null || clock.instant()
                    .isAfter(offer.expiresAt()) || !Files.isRegularFile(offer.file())) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            exchange.getResponseHeaders()
                    .set("Content-Type", offer.format()
                            .contentType());
            exchange.getResponseHeaders()
                    .set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(200, Files.size(offer.file()));
            try (OutputStream body = exchange.getResponseBody()) {
                Files.copy(offer.file(), body);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("imaging에 원본을 내주지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        } finally {
            exchange.close();
        }
    }

    /**
     * 포트를 닫고 남은 주소를 버린다.
     */
    @Override
    public synchronized void close() {
        offers.clear();
        HttpServer current = server;
        if (current != null) {
            current.stop(0);
            server = null;
        }
        ExecutorService threads = executor;
        if (threads != null) {
            threads.shutdownNow();
            executor = null;
        }
    }
}
