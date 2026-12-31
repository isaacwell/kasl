package dev.isaacwell.kasl.inbound;

import org.slf4j.LoggerFactory;
import org.junit.jupiter.api.AfterEach;
import dev.isaacwell.kasl.inbound.internal.InboundCallFilter;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ch.qos.logback.classic.Level;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.core.TestNote;
import dev.isaacwell.kasl.core.TestNoteRepository;
import dev.isaacwell.kasl.inbound.internal.InboundEventRepository;
import dev.isaacwell.kasl.inbound.internal.InboundFailureAlerts;
import dev.isaacwell.kasl.inbound.internal.InboundScheduledJobs;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import com.zaxxer.hikari.HikariDataSource;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;
import org.example.site.SiteInboundCalls;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 외부 서버가 호출하는 주소({@link InboundCall}): 확인하지 못한 요청의 거부, 중복 처리 방지, 확인을 건너뛰려는 시도.
 */
@KaslIntegrationTest(classes = TestApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "kasl.inbound.callers.partner.secret=" + InboundCallApiTest.SECRET,
        "kasl.inbound.callers.partner.previous-secret=" + InboundCallApiTest.PREVIOUS,
        "kasl.inbound.callers.notice.secret=" + InboundCallApiTest.ISSUED,
        "kasl.inbound.callers.module.secret=" + InboundCallApiTest.MODULE_SECRET,
        "kasl.ops-alert.recipients=ops-0201@example.com"})
@Import({SiteInboundCalls.class, ModuleInboundCall.class, ModuleInboundCall.SiteModuleVerifier.class,
        ModuleInboundCall.MockVerifier.class})
@ExtendWith(OutputCaptureExtension.class)
class InboundCallApiTest {

    static final String SECRET = "test-current-secret-for-the-partner-server";

    static final String PREVIOUS = "test-previous-secret-for-the-partner-server";

    static final String MODULE_SECRET = "test-secret-for-the-module-of-the-site";

    static final String ISSUED = "test-issued-16ch";

    private static final String BODY = "{\"memo\":\"본문표시\"}";

    private static final String ADDRESS = "198.51.100.10";

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestNoteRepository notes;

    @Autowired
    private SiteInboundCalls.DeliveryVerifier vendor;

    @Autowired
    private ModuleInboundCall module;

    @Autowired
    private InboundEventRepository events;

    @Autowired
    private InboundFailureAlerts alerts;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        notes.deleteAll();
        vendor.reset();
        mails.clear();
        clock.reset();
    }

    private static String sign(String secret, String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of()
                    .formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private MockHttpServletRequestBuilder signed(String path, String secret, String event, String body, Duration age) {
        String time = String.valueOf(clock.instant()
                .minus(age)
                .getEpochSecond());
        return post(path).contentType(MediaType.APPLICATION_JSON)
                .header("X-Time", time)
                .header("X-Event", event)
                .header("X-Signature", sign(secret, time + "." + event + "." + body))
                .content(body);
    }

    private MockHttpServletRequestBuilder visit(String event, String body) {
        return signed(SiteInboundCalls.VISITS, SECRET, event, body, Duration.ZERO);
    }

    private static MockHttpServletRequestBuilder delivery(String body) {
        return post(SiteInboundCalls.DELIVERIES).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .content(body);
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request, String address) {
        try {
            return mockMvc.perform(request.with(built -> {
                built.setRemoteAddr(address);
                return built;
            }))
                    .andReturn()
                    .getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private int status(MockHttpServletRequestBuilder request) {
        return perform(request, ADDRESS).getStatus();
    }

    private List<String> titles() {
        return notes.findAll()
                .stream()
                .map(TestNote::getTitle)
                .toList();
    }

    @Nested
    @DisplayName("서명 확인 테스트")
    class SignatureTest {

        @Test
        @DisplayName("정상 요청은 200이고 쿠키를 만들지 않는다")
        void receive_valid_isHandled() {
            // Given & When
            MockHttpServletResponse response = perform(visit("e-1", BODY), ADDRESS);

            // Then
            assertThat(List.of(response.getStatus(), titles(), response.getHeaders("Set-Cookie"), response.getHeaders(
                    "Cache-Control"))).containsExactly(200, List.of("본문표시"), List.of(), List.of("no-store"));
        }

        @Test
        @DisplayName("이전 비밀 값으로 서명한 요청도 처리한다")
        void receive_previousSecret_isHandled() {
            // Given & When
            int status = status(signed(SiteInboundCalls.VISITS, PREVIOUS, "e-1", BODY, Duration.ZERO));

            // Then
            assertThat(status).isEqualTo(200);
        }

        @Test
        @DisplayName("서명 누락, 다른 비밀 값, 변조한 본문과 번호, 두 번 보낸 헤더는 401이고 처리하지 않는다")
        void receive_unverified_isRejected() {
            // Given
            List<MockHttpServletRequestBuilder> requests = List.of(
                    post(SiteInboundCalls.VISITS).contentType(MediaType.APPLICATION_JSON)
                            .content(BODY),
                    signed(SiteInboundCalls.VISITS, "wrong-secret-wrong-secret-wrong-secret", "e-1", BODY,
                            Duration.ZERO),
                    visit("e-1", BODY).content(BODY.replace("표시", "변조")),
                    visit("e-1", BODY).header("X-Event", "e-2"),
                    visit("e-1", BODY).header("X-Signature", "00"),
                    visit(" ", BODY));

            // When
            List<Integer> statuses = requests.stream()
                    .map(InboundCallApiTest.this::status)
                    .toList();

            // Then
            assertThat(statuses).hasSize(6)
                    .containsOnly(401);
            assertThat(titles()).isEmpty();
        }

        @Test
        @DisplayName("서명 시각이 5분을 벗어나면 401이고, 안쪽이면 처리한다")
        void receive_signedAt_isCompared() {
            // Given & When
            List<Integer> statuses = List.of(
                    status(signed(SiteInboundCalls.VISITS, SECRET, "e-1", BODY, Duration.ofSeconds(301))),
                    status(signed(SiteInboundCalls.VISITS, SECRET, "e-2", BODY, Duration.ofSeconds(-302))),
                    status(signed(SiteInboundCalls.VISITS, SECRET, "e-3", BODY, Duration.ofSeconds(290))));

            // Then
            assertThat(statuses).containsExactly(401, 401, 200);
        }

        @Test
        @DisplayName("한 IP의 실패가 1분에 30번이면 정상 요청도 429이고, 다른 IP의 요청은 처리한다")
        void receive_manyFailures_blocksOnlyThatIp() {
            // Given
            for (int i = 0; i < SecurityBaseline.INBOUND_FAILURES_PER_MINUTE; i++) {
                status(post(SiteInboundCalls.VISITS).content(BODY));
            }

            // When
            int blocked = status(visit("e-1", BODY));
            int other = perform(visit("e-1", BODY), "198.51.100.11").getStatus();

            // Then
            assertThat(List.of(blocked, other)).containsExactly(429, 200);
        }

        @Test
        @DisplayName("확인한 요청이 호출자의 한도를 넘으면 429이고 처리하지 않는다")
        void receive_overLimit_isTooMany() {
            // Given
            for (int i = 0; i < 20; i++) {
                status(visit("e-" + i, BODY));
            }

            // When
            MockHttpServletResponse response = perform(visit("e-20", BODY), ADDRESS);

            // Then
            assertThat(List.of(response.getStatus(), titles().size())).containsExactly(429, 20);
            assertThat(response.getHeader("Retry-After")).isNotNull();
        }

        @Test
        @DisplayName("업체가 발급한 값을 헤더로 확인하고, 업체가 요구한 본문으로 답한다")
        void receive_issuedSecret_answersWithDeclaredBody() throws Exception {
            // Given
            MockHttpServletRequestBuilder request = post(SiteInboundCalls.NOTICES).header("X-Key", ISSUED)
                    .content("a=1");

            // When
            MockHttpServletResponse first = perform(request, ADDRESS);
            MockHttpServletResponse again = perform(request, ADDRESS);

            // Then
            assertThat(List.of(first.getContentAsString(), String.valueOf(first.getContentType()), again
                    .getContentAsString(), titles().size())).containsExactly("{\"result\":\"OK\"}", "application/json",
                            "{\"result\":\"OK\"}", 1);
        }
    }

    @Nested
    @DisplayName("요청의 형식 테스트")
    class FormTest {

        @Test
        @DisplayName("쿼리는 400, 큰 본문은 413, 압축과 multipart는 415이고 처리하지 않는다")
        void receive_unacceptable_isRefused() {
            // Given
            String large = "{\"memo\":\"" + "a".repeat(1100) + "\"}";
            List<MockHttpServletRequestBuilder> requests = List.of(
                    visit("e-1", BODY).queryParam("key", "1"),
                    visit("e-1", large),
                    visit("e-1", BODY).header("Content-Encoding", "gzip"),
                    visit("e-1", BODY).contentType("multipart/form-data; boundary=x"));

            // When
            List<Integer> statuses = requests.stream()
                    .map(InboundCallApiTest.this::status)
                    .toList();

            // Then
            assertThat(statuses).containsExactly(400, 413, 415, 415);
            assertThat(titles()).isEmpty();
        }

        @Test
        @DisplayName("길이를 밝히지 않은 요청은 411이다")
        void receive_withoutLength_isRefused() throws IOException {
            // Given
            String request = "POST " + SiteInboundCalls.VISITS + " HTTP/1.1\r\nHost: localhost\r\n"
                    + "Transfer-Encoding: chunked\r\nConnection: close\r\n\r\n2\r\n{}\r\n0\r\n\r\n";

            // When
            String answer;
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
                socket.getOutputStream()
                        .write(request.getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream()
                        .flush();
                answer = new String(socket.getInputStream()
                        .readAllBytes(), StandardCharsets.UTF_8);
            }

            // Then
            assertThat(answer).startsWith("HTTP/1.1 411");
        }

        @Test
        @DisplayName("GET과 선언하지 않은 주소는 404다")
        void receive_undeclared_isNotFound() {
            // Given & When
            List<Integer> statuses = List.of(status(get(SiteInboundCalls.VISITS)),
                    status(post("/api/inbound/unknown").content(BODY)),
                    status(post(SiteInboundCalls.VISITS + "/").content(BODY)));

            // Then
            assertThat(statuses).containsExactly(404, 404, 404);
        }
    }

    @Nested
    @DisplayName("중복 처리 테스트")
    class DuplicateTest {

        @Test
        @DisplayName("다시 보낸 이벤트는 200이지만 처리하지 않고, 번호가 같은데 내용이 다르면 409다")
        void receive_again_isNotHandled() {
            // Given
            status(visit("e-1", BODY));

            // When
            List<Integer> statuses = List.of(status(visit("e-1", BODY)), status(visit("e-1", "{\"memo\":\"다름\"}")));

            // Then
            assertThat(statuses).containsExactly(200, 409);
            assertThat(titles()).containsExactly("본문표시");
        }

        @Test
        @DisplayName("동시에 온 같은 이벤트는 한 번만 처리한다")
        void receive_concurrently_isHandledOnce() throws Exception {
            // Given
            List<Callable<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                calls.add(() -> status(visit("e-1", BODY)));
            }

            // When
            List<Integer> statuses = invokeAll(calls);

            // Then
            assertThat(statuses).containsOnly(200);
            assertThat(titles()).hasSize(1);
        }

        @Test
        @DisplayName("처리가 실패하면 500이고 저장한 것과 이벤트의 기록이 함께 취소되어, 다시 보내면 처리한다")
        void receive_failed_isRolledBack() {
            // Given
            int failed = status(visit("e-1", "{\"memo\":\"실패\",\"how\":\"fail\"}"));
            List<String> afterFailure = titles();

            // When
            int retried = status(visit("e-1", BODY));

            // Then
            assertThat(List.of(failed, afterFailure, retried, titles())).containsExactly(500, List.of(), 200, List.of(
                    "본문표시"));
        }

        @Test
        @DisplayName("보관 기간이 지난 이벤트 번호만 삭제한다")
        void purgeExpired_old_isDeleted() {
            // Given
            status(visit("e-1", BODY));
            clock.advance(Duration.ofDays(30));
            status(visit("e-2", BODY));
            clock.advance(Duration.ofMinutes(1));

            // When
            new InboundScheduledJobs(events, alerts, Duration.ofDays(30), clock).purgeExpired();

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT event_id FROM kasl.inbound_event")
                    .query(String.class)
                    .list()).containsExactly("e-2");
        }
    }

    @Nested
    @DisplayName("확인을 거치지 않는 경로 테스트")
    class BypassTest {

        @Test
        @DisplayName("다른 처리기가 넘긴 요청과 직접 호출은 처리하지 않는다")
        void receive_withoutVerification_isDenied() throws IOException, InterruptedException {
            // Given
            HttpClient client = HttpClient.newHttpClient();
            List<Integer> statuses = new ArrayList<>();

            // When
            for (String path : List.of(SiteInboundCalls.RELAY, SiteInboundCalls.DIRECT)) {
                statuses.add(client.send(HttpRequest.newBuilder(URI.create("http://localhost:"
                        + port + path))
                        .build(), HttpResponse.BodyHandlers.discarding())
                        .statusCode());
            }

            // Then
            assertThat(statuses).allMatch(status -> status >= 400);
            assertThat(titles()).isEmpty();
        }

        @Test
        @DisplayName("쿠키를 보내도 세션을 읽거나 만들지 않는다")
        void receive_withCookie_ignoresSession() {
            // Given
            MockHttpServletResponse issued = perform(get("/api/public/csrf-token"), ADDRESS);

            // When
            MockHttpServletResponse response = perform(visit("e-1", BODY).cookie(issued.getCookies()), ADDRESS);
            MockHttpServletResponse forged = perform(post(SiteInboundCalls.VISITS).cookie(new Cookie("KASL-SESSION",
                    "x"))
                    .content(BODY), ADDRESS);

            // Then
            assertThat(List.of(response.getStatus(), response.getHeaders("Set-Cookie"), forged.getStatus()))
                    .containsExactly(200, List.of(), 401);
        }

        @Test
        @DisplayName("처리 메소드에서 회원 전용 테이블을 읽을 수 없다")
        void receive_membersOnlyTable_isRefused() {
            // Given & When
            int status = status(visit("e-1", "{\"memo\":\"회원\",\"how\":\"members\"}"));

            // Then
            assertThat(List.of(status, titles())).containsExactly(404, List.of());
        }

        @Test
        @DisplayName("비밀 값을 설정하지 않은 개발 환경에서는 모듈의 개발용 비밀 값으로 확인하고, 본문 뒤에 헤더 값을 붙인 서명 여러 개를 비교한다")
        void receive_moduleDevelopmentSecret_isHandled() {
            // Given
            String time = String.valueOf(clock.instant()
                    .getEpochSecond());
            String signature = "v1:" + sign(ModuleInboundCall.DEVELOPMENT_SECRET, BODY + ":" + time);

            // When
            List<Integer> statuses = Stream.of("v1:00," + signature, "v1:00")
                    .map(sent -> status(post(ModuleInboundCall.DEVELOPMENT_PATH).header("X-Sent-At", time)
                            .header("X-Signatures", sent)
                            .content(BODY)))
                    .toList();

            // Then
            assertThat(statuses).containsExactly(200, 401);
        }

        @Test
        @DisplayName("모듈이 선언한 주소도 사이트의 검증 구현으로 확인하고, 비밀 값이 없으면 503이다")
        void receive_module_followsSameRules() {
            // Given
            int before = module.received();

            // When
            List<Integer> statuses = List.of(
                    status(signed(ModuleInboundCall.PATH, MODULE_SECRET, "e-1", BODY, Duration.ZERO)),
                    status(signed(ModuleInboundCall.PATH, SECRET, "e-2", BODY, Duration.ZERO)),
                    status(signed(ModuleInboundCall.UNSET_PATH, SECRET, "e-3", BODY, Duration.ZERO)));

            // Then
            assertThat(statuses).containsExactly(200, 401, 503);
            assertThat(module.received() - before).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("업체의 조회 API로 확인하는 방식 테스트")
    class LookupTest {

        @Test
        @DisplayName("받은 본문이 아니라 조회한 내용으로 처리하고, 조회는 트랜잭션 밖에서 한다")
        void receive_known_usesConfirmedContent() {
            // Given
            vendor.register("d-1", "배송 완료");

            // When
            int status = status(delivery("id=d-1&memo=forged"));

            // Then
            assertThat(List.of(status, titles(), vendor.lookedUpInTransaction())).containsExactly(200, List.of("배송 완료"),
                    false);
        }

        @Test
        @DisplayName("본문이 다르게 다시 와도 조회한 내용이 같으면 처리하지 않고, 상태가 달라지면 처리한다")
        void receive_again_comparesConfirmedContent() {
            // Given
            vendor.register("d-1", "출발");
            status(delivery("id=d-1"));
            status(delivery("id=d-1&other=1"));
            List<String> before = titles();

            // When
            vendor.register("d-1", "도착");
            status(delivery("id=d-1"));

            // Then
            assertThat(List.of(before, titles())).containsExactly(List.of("출발"), List.of("출발", "도착"));
        }

        @Test
        @DisplayName("한 IP에서 위조한 번호를 되풀이하면 더 조회하지 않는다")
        void receive_manyForged_stopsLookups() {
            // Given & When
            int last = 0;
            for (int i = 0; i < 40; i++) {
                last = status(delivery("id=forged-" + i));
            }

            // Then
            assertThat(List.of(last, vendor.lookups())).containsExactly(429,
                    SecurityBaseline.INBOUND_FAILURES_PER_MINUTE);
        }

        @Test
        @DisplayName("IP를 바꿔 가며 위조해도 호출자의 한도까지만 조회한다")
        void receive_forgedFromManyIps_isLimitedByCaller() {
            // Given & When
            for (int i = 0; i < 60; i++) {
                perform(delivery("id=forged-" + i), "203.0.113." + (i + 1));
            }

            // Then
            assertThat(vendor.lookups()).isEqualTo(50);
        }

        @Test
        @DisplayName("이미 처리한 번호를 되풀이해도 더 조회하지 않는다")
        void receive_manyDuplicates_stopsLookups() {
            // Given
            vendor.register("d-1", "출발");

            // When
            for (int i = 0; i < 40; i++) {
                status(delivery("id=d-1"));
            }

            // Then
            assertThat(vendor.lookups()).isEqualTo(SecurityBaseline.INBOUND_FAILURES_PER_MINUTE + 1);
        }

        @Test
        @DisplayName("업체가 응답하지 않는 동안 동시에 조회하는 수는 8개까지다")
        void receive_slowVendor_isBounded() throws Exception {
            // Given
            CountDownLatch gate = new CountDownLatch(1);
            vendor.holdUntil(gate);
            int allowed = SecurityBaseline.INBOUND_CONCURRENT_LOOKUPS;

            // When
            List<Integer> held = new ArrayList<>();
            int extra;
            int connections;
            try (ExecutorService executor = Executors.newFixedThreadPool(allowed)) {
                List<Future<Integer>> waiting = new ArrayList<>();
                try {
                    for (int i = 0; i < allowed; i++) {
                        int number = i;
                        waiting.add(executor.submit(() -> status(delivery("id=slow-" + number))));
                    }
                    long deadline = System.nanoTime() + Duration.ofSeconds(20)
                            .toNanos();
                    while (vendor.lookups() < allowed && System.nanoTime() < deadline) {
                        Thread.onSpinWait();
                    }
                    connections = dataSource.unwrap(HikariDataSource.class)
                            .getHikariPoolMXBean()
                            .getActiveConnections();
                    extra = status(delivery("id=slow-extra"));
                } finally {
                    gate.countDown();
                }
                for (Future<Integer> result : waiting) {
                    held.add(result.get());
                }
            }

            // Then
            assertThat(held).containsOnly(401);
            assertThat(List.of(extra, vendor.lookups(), connections)).as("넘은 요청의 응답, 조회한 수, 조회하는 동안 사용 중인 DB 연결")
                    .containsExactly(429, allowed, 0);
        }

        @Test
        @DisplayName("조회가 제한 시간 안에 끝나지 않으면 503이고, 중단한 조회의 자리를 돌려받는다")
        void receive_hangingVendor_timesOut() {
            // Given
            vendor.register("d-1", "출발");
            vendor.holdUntil(new CountDownLatch(1));
            long started = System.nanoTime();
            int hanging = status(delivery("id=d-1"));
            Duration waited = Duration.ofNanos(System.nanoTime() - started);
            vendor.reset();
            vendor.register("d-1", "출발");

            // When
            List<Integer> later = Stream.generate(() -> status(delivery("id=d-1")))
                    .limit(SecurityBaseline.INBOUND_CONCURRENT_LOOKUPS)
                    .toList();

            // Then
            assertThat(hanging).isEqualTo(503);
            assertThat(waited).isBetween(Duration.ofSeconds(SecurityBaseline.INBOUND_LOOKUP_TIMEOUT_SECONDS - 1),
                    Duration.ofSeconds(SecurityBaseline.INBOUND_LOOKUP_TIMEOUT_SECONDS + 10));
            assertThat(later).containsOnly(200);
        }

        @Test
        @DisplayName("조회하지 못하면 503이고, 다시 보내면 처리한다")
        void receive_broken_isUnavailable(CapturedOutput output) {
            // Given
            vendor.register("d-1", "출발");
            vendor.setBroken(true);
            int broken = status(delivery("id=d-1&memo=조회본문표시"));
            vendor.setBroken(false);

            // When
            int retried = status(delivery("id=d-1"));

            // Then
            assertThat(List.of(broken, retried, titles())).containsExactly(503, 200, List.of("출발"));
            assertThat(output.getAll()).doesNotContain("조회본문표시");
        }
    }

    @Nested
    @DisplayName("기록과 알림 테스트")
    class LogTest {

        private final Logger filterLogger = (Logger) LoggerFactory.getLogger(InboundCallFilter.class);

        private final Logger rootLogger = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        private final ListAppender<ILoggingEvent> events = new ListAppender<>();

        /** 명령 모드의 테스트가 같은 JVM에서 먼저 실행되면 콘솔에는 WARN 이상만 나온다. 그래서 처리 기록은 콘솔이 아니라 로그 이벤트로 확인한다. */
        @BeforeEach
        void captureEvents() {
            filterLogger.setLevel(Level.INFO);
            events.start();
            rootLogger.addAppender(events);
        }

        @AfterEach
        void restoreLoggers() {
            rootLogger.detachAppender(events);
            filterLogger.setLevel(null);
        }

        private String messages() {
            return List.copyOf(events.list)
                    .stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .collect(Collectors.joining("\n"));
        }

        @Test
        @DisplayName("처리, 거부, 실패의 로그와 응답에 본문과 비밀 값이 없다")
        void receive_anyResult_leaksNothing(CapturedOutput output) throws Exception {
            // Given
            List<MockHttpServletRequestBuilder> requests = List.of(visit("e-1", BODY),
                    visit("e-2", "{\"memo\":\"본문표시\",\"how\":\"fail\"}"),
                    visit("e-3", "{\"memo\":{\"본문표시\":1}}"),
                    visit("e-4", "본문표시"),
                    visit("e-5", BODY).header("X-Signature", "본문표시"));

            // When
            List<Integer> statuses = new ArrayList<>();
            StringBuilder answers = new StringBuilder();
            for (MockHttpServletRequestBuilder request : requests) {
                MockHttpServletResponse response = perform(request, ADDRESS);
                statuses.add(response.getStatus());
                answers.append(response.getContentAsString());
            }

            // Then
            assertThat(statuses).startsWith(200, 500)
                    .endsWith(401);
            assertThat(output.getAll() + messages() + answers).doesNotContain("본문표시", SECRET, PREVIOUS, ISSUED)
                    .contains("호출자 partner, 이벤트 e-1");
        }

        @Test
        @DisplayName("하루에 다섯 번 실패하고 처리한 이벤트가 없으면 운영 담당자에게 한 번 알린다")
        void alert_onlyFailures_isSentOnce() {
            // Given
            for (int i = 0; i < 5; i++) {
                status(post(SiteInboundCalls.VISITS).content(BODY));
            }

            // When
            List<Boolean> alerted = List.of(alerts.alert(), alerts.alert());
            outbox.deliverPending();

            // Then
            assertThat(alerted).containsExactly(true, false);
            assertThat(mails.all()).extracting(MailMessage::text)
                    .singleElement()
                    .asString()
                    .contains("partner (5)");
        }

        @Test
        @DisplayName("처리한 이벤트가 있으면 실패가 많아도 알리지 않는다")
        void alert_withProcessedEvent_isNotSent() {
            // Given
            status(visit("e-1", BODY));
            for (int i = 0; i < 6; i++) {
                status(post(SiteInboundCalls.VISITS).content(BODY));
            }

            // When
            boolean alerted = alerts.alert();

            // Then
            assertThat(alerted).isFalse();
        }
    }

    private static List<Integer> invokeAll(List<Callable<Integer>> calls) throws Exception {
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(calls.size())) {
            for (Future<Integer> result : executor.invokeAll(calls)) {
                statuses.add(result.get());
            }
        }
        return statuses;
    }
}
