package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import dev.isaacwell.kasl.files.ImageProcessingException.Reason;
import dev.isaacwell.kasl.files.ImageProcessor.Rendered;
import dev.isaacwell.kasl.files.ImageProcessor.Source;
import dev.isaacwell.kasl.files.internal.ImagingGate;
import dev.isaacwell.kasl.files.internal.ImagingSourceServer;
import dev.isaacwell.kasl.files.internal.ImgproxyImageProcessor;
import dev.isaacwell.kasl.test.TestImages;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * imgproxy 호출의 응답 처리, 시간 제한, 한 번에 한 건. imgproxy 자리에 정해 둔 응답을 돌려주는 작은 HTTP 서버를 둔다(외부 서비스 경계의 대역). 실제 imgproxy와의 동작은
 * {@link ImgproxyContainerTest}가 본다.
 */
class ImgproxyImageProcessorTest {

    private final List<String> requestedPaths = new CopyOnWriteArrayList<>();

    private final AtomicInteger inFlight = new AtomicInteger();

    private final AtomicInteger maxInFlight = new AtomicInteger();

    private final ImagingSourceServer sources = new ImagingSourceServer("127.0.0.1", 0, null, Duration.ofSeconds(30),
            Clock.systemUTC());

    private final ExecutorService stubThreads = Executors.newCachedThreadPool();

    private HttpServer stub = createUnstartedStub();

    private ImgproxyImageProcessor processor = createProcessor(Duration.ofSeconds(10));

    @TempDir
    private Path temp;

    @AfterEach
    void close() {
        processor.close();
        stub.stop(0);
        stubThreads.shutdownNow();
    }

    private static HttpServer createUnstartedStub() {
        try {
            return HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private ImgproxyImageProcessor createProcessor(Duration timeout) {
        return new ImgproxyImageProcessor(URI.create("http://127.0.0.1:" + stub.getAddress()
                .getPort()), sources, new ImagingGate(null, Duration.ofSeconds(10)), timeout);
    }

    /** imgproxy 자리의 서버가 모든 요청에 그 처리기로 답하게 한다. */
    private void startStub(HttpHandler handler) {
        stub.createContext("/", exchange -> {
            requestedPaths.add(exchange.getRequestURI()
                    .getRawPath());
            int now = inFlight.incrementAndGet();
            maxInFlight.accumulateAndGet(now, Math::max);
            try {
                handler.handle(exchange);
            } finally {
                inFlight.decrementAndGet();
                exchange.close();
            }
        });
        stub.setExecutor(stubThreads);
        stub.start();
    }

    private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            exchange.getResponseBody()
                    .write(body);
        }
    }

    private Source createSource() throws IOException {
        Path file = Files.write(Files.createTempFile(temp, "source", ".jpg"), TestImages.jpeg(64, 48));
        return new Source(file, ImageFormat.JPEG, 64, 48);
    }

    private Path createTarget() throws IOException {
        return Files.createTempFile(temp, "target", ".bin");
    }

    private Reason renderFailure(ImageTransform transform) throws IOException {
        Source source = createSource();
        Path target = createTarget();
        try {
            processor.render(source, transform, target);
        } catch (ImageProcessingException e) {
            return e.reason();
        }
        throw new AssertionError("이미지 처리가 실패하지 않았습니다. 실패해야 합니다");
    }

    @Nested
    @DisplayName("render 테스트")
    class RenderTest {

        @Test
        @DisplayName("200과 요청한 형식의 이미지가 오면 결과의 크기를 머리에서 읽어 돌려준다")
        void render_okWithJpeg_returnsHeaderSize() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 200, TestImages.jpeg(480, 360)));

            // When
            Rendered rendered = processor.render(createSource(), ImageTransform.fit(480, 0, ImageFormat.JPEG),
                    createTarget());

            // Then
            assertThat(rendered).isEqualTo(new Rendered(480, 360));
        }

        @Test
        @DisplayName("주소에 변환, 일회용 원본 주소, 출력 형식을 적는다")
        void render_fit_requestsExpectedUrl() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 200, TestImages.jpeg(480, 360)));

            // When
            processor.render(createSource(), ImageTransform.fit(480, 0, ImageFormat.JPEG), createTarget());

            // Then
            assertThat(requestedPaths).singleElement()
                    .asString()
                    .matches("/_/rs:fit:480:0:0/q:82/sm:1/plain/http://host\\.containers\\.internal:" + sources.port()
                            + "/src/[A-Za-z0-9_-]{43}@jpg");
        }

        @Test
        @DisplayName("og 변환은 기준점과 흰 바탕을 주소에 적는다")
        void render_og_requestsFillDownWithFocalPoint() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 200, TestImages.jpeg(1200, 630)));

            // When
            processor.render(createSource(), ImageTransform.og(0.8, 0.25), createTarget());

            // Then
            assertThat(requestedPaths).singleElement()
                    .asString()
                    .startsWith("/_/rs:fill-down:1200:630:0/g:fp:0.800:0.250/bg:255:255:255/q:82/sm:1/plain/");
        }

        @Test
        @DisplayName("422(처리할 수 없는 이미지)는 거부로 끝낸다")
        void render_unprocessable_isRejected() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 422, new byte[0]));

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.REJECTED);
        }

        @Test
        @DisplayName("429(바쁨)는 바쁨으로 끝낸다")
        void render_tooManyRequests_isBusy() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 429, new byte[0]));

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.BUSY);
        }

        @Test
        @DisplayName("504(시간 초과)는 실패로 끝낸다")
        void render_gatewayTimeout_isFailed() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 504, new byte[0]));

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.FAILED);
        }

        @Test
        @DisplayName("응답 없이 연결이 끊기면(메모리 초과로 컨테이너가 죽음) 실패로 끝낸다")
        void render_connectionDropped_isFailed() throws IOException {
            // Given
            startStub(exchange -> {
                // 아무것도 보내지 않고 닫는다.
            });

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.FAILED);
        }

        @Test
        @DisplayName("실패한 원본을 자동으로 다시 보내지 않는다")
        void render_connectionDropped_isNotRetried() throws IOException {
            // Given
            startStub(exchange -> {
                // 아무것도 보내지 않고 닫는다.
            });

            // When
            renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(requestedPaths).hasSize(1);
        }

        @Test
        @DisplayName("실패해도 일회용 원본 주소를 남겨 두지 않는다")
        void render_failed_revokesSourceUrl() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 500, new byte[0]));

            // When
            renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(sources.pending()).isZero();
        }

        @Test
        @DisplayName("imaging에 접속할 수 없으면 쓸 수 없음으로 끝낸다")
        void render_connectionRefused_isUnavailable() throws IOException {
            // Given
            // 열었다 닫은 포트는 함께 도는 다른 프로세스가 가져가 접속이 될 수 있다. bind만 하고 listen하지 않은 소켓으로 잡아 두면 늘 거부된다.
            try (Socket refusing = new Socket()) {
                refusing.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
                processor.close();
                processor = new ImgproxyImageProcessor(URI.create("http://127.0.0.1:" + refusing.getLocalPort()),
                        sources,
                        new ImagingGate(null, Duration.ofSeconds(10)), Duration.ofSeconds(5));

                // When
                Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

                // Then
                assertThat(reason).isEqualTo(Reason.UNAVAILABLE);
            }
        }

        @Test
        @DisplayName("시간 제한 안에 답이 없으면 기다리지 않고 실패로 끝낸다")
        void render_noAnswerWithinTimeout_isFailed() throws IOException {
            // Given
            startStub(exchange -> {
                try {
                    Thread.sleep(5_000);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                }
            });
            processor.close();
            processor = createProcessor(Duration.ofMillis(300));

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.FAILED);
        }

        @Test
        @DisplayName("200이어도 결과가 이미지가 아니면 버린다")
        void render_okWithNonImage_isFailed() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 200, "<html>not an image</html>".getBytes(StandardCharsets.UTF_8)));

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.FAILED);
        }

        @Test
        @DisplayName("결과의 형식이 요청과 다르면 버린다")
        void render_okWithOtherFormat_isFailed() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 200, TestImages.png(480, 360)));

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.FAILED);
        }

        @Test
        @DisplayName("결과가 요청한 상자보다 크면 버린다")
        void render_okWithLargerImage_isFailed() throws IOException {
            // Given
            startStub(exchange -> respond(exchange, 200, TestImages.jpeg(960, 720)));

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.FAILED);
        }

        @Test
        @DisplayName("리다이렉트 응답은 따라가지 않고 실패로 끝낸다")
        void render_redirect_isNotFollowed() throws IOException {
            // Given
            startStub(exchange -> {
                exchange.getResponseHeaders()
                        .set("Location", "http://127.0.0.1:1/elsewhere");
                respond(exchange, 302, new byte[0]);
            });

            // When
            Reason reason = renderFailure(ImageTransform.fit(480, 0, ImageFormat.JPEG));

            // Then
            assertThat(reason).isEqualTo(Reason.FAILED);
        }

        @Test
        @DisplayName("동시에 두 건을 불러도 imaging에는 한 번에 한 건만 간다")
        void render_twoAtOnce_areSerialized() throws Exception {
            // Given
            startStub(exchange -> {
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                }
                respond(exchange, 200, TestImages.jpeg(480, 360));
            });
            Source first = createSource();
            Source second = createSource();
            Path firstTarget = createTarget();
            Path secondTarget = createTarget();
            ExecutorService callers = Executors.newFixedThreadPool(2);

            // When
            try {
                Future<Rendered> one = callers.submit(
                        () -> processor.render(first, ImageTransform.fit(480, 0, ImageFormat.JPEG), firstTarget));
                Future<Rendered> two = callers.submit(
                        () -> processor.render(second, ImageTransform.fit(480, 0, ImageFormat.JPEG), secondTarget));
                one.get(10, TimeUnit.SECONDS);
                two.get(10, TimeUnit.SECONDS);
            } finally {
                callers.shutdownNow();
            }

            // Then
            assertThat(List.of(requestedPaths.size(), maxInFlight.get())).containsExactly(2, 1);
        }
    }

    @Nested
    @DisplayName("ImagingGate.run 테스트")
    class GateRunTest {

        @Test
        @DisplayName("앞의 처리가 한도 안에 끝나지 않으면 바쁨으로 끝낸다")
        void run_previousStillRunning_isBusy() throws Exception {
            // Given
            ImagingGate gate = new ImagingGate(null, Duration.ofMillis(100));
            ExecutorService holder = Executors.newSingleThreadExecutor();
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            Future<Boolean> holding = holder.submit(() -> gate.run(() -> {
                entered.countDown();
                try {
                    return release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                    return false;
                }
            }));
            entered.await(10, TimeUnit.SECONDS);

            // When & Then
            try {
                assertThatThrownBy(() -> gate.run(() -> "second"))
                        .isInstanceOfSatisfying(ImageProcessingException.class,
                                e -> assertThat(e.reason()).isEqualTo(Reason.BUSY));
            } finally {
                release.countDown();
                holding.get(10, TimeUnit.SECONDS);
                holder.shutdownNow();
            }
        }

        @Test
        @DisplayName("작업이 예외로 끝나도 다음 차례가 들어갈 수 있다")
        void run_afterFailure_letsNextIn() {
            // Given
            ImagingGate gate = new ImagingGate(null, Duration.ofMillis(100));
            try {
                gate.run(() -> {
                    throw new IllegalStateException("실패");
                });
            } catch (IllegalStateException e) {
                // 기대한 실패
            }

            // When
            String result = gate.run(() -> "next");

            // Then
            assertThat(result).isEqualTo("next");
        }
    }
}
