package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.commerce.mock.testapp.MockTestApplication;
import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.isaacwell.kasl.commerce.Buyer;
import dev.isaacwell.kasl.commerce.OrderLine;
import dev.isaacwell.kasl.commerce.OrderRequest;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.Orders;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.RefundRequest;
import dev.isaacwell.kasl.commerce.Refunds;
import dev.isaacwell.kasl.commerce.internal.CheckoutStarter;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentExecution;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 모의 결제창의 선택지마다 결제와 주문이 끝나는 상태. 통지는 실제 HTTP 요청으로 보내고, 테스트의 서버가 받아 앱에 전달한다. */
@KaslIntegrationTest(classes = MockTestApplication.class)
class MockWindowTest {

    private static final long AMOUNT = 12_000;

    private static final long WAIT_SECONDS = 20;

    private static final HttpServer SITE = server();

    @Autowired
    private AdminTestClient browsers;

    @Autowired
    private Orders orders;

    @Autowired
    private OrderStore orderStore;

    @Autowired
    private Refunds refunds;

    @Autowired
    private List<CheckoutStarter> starters;

    @Autowired
    private PaymentExecution execution;

    @Autowired
    private RefundRunner refundRunner;

    @Autowired
    private OrderCompletion completion;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    private final List<Integer> notices = new CopyOnWriteArrayList<>();

    private static HttpServer server() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void localPort(DynamicPropertyRegistry registry) {
        registry.add("local.server.port", () -> SITE.getAddress()
                .getPort());
    }

    @AfterAll
    static void stopServer() {
        SITE.stop(0);
    }

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        SITE.createContext("/", this::forward);
    }

    @AfterEach
    void removeForwarding() {
        SITE.removeContext("/");
    }

    /** 받은 통지를 앱의 주소에 그대로 전달한다. */
    private void forward(HttpExchange exchange) throws IOException {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(exchange.getRequestURI()
                .getPath())
                .contentType(MediaType.APPLICATION_JSON)
                .content(exchange.getRequestBody()
                        .readAllBytes());
        exchange.getRequestHeaders()
                .forEach((name, values) -> {
                    if (name.regionMatches(true, 0, "X-Mock-", 0, 7)) {
                        request.header(name, values.getFirst());
                    }
                });
        int status = browsers.newBrowser()
                .performWithoutCsrf(request)
                .getStatus();
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
        notices.add(status);
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private OrderView place() {
        LogLeakMarkers.register("mock-buyer", MockNoticeVerifier.DEVELOPMENT_SECRET);
        long member = superuser()
                .sql("""
                        INSERT INTO kasl.member (email, nickname, nickname_key, locale, status, email_verified_at,
                                                 status_changed_at, terms_version, terms_agreed_at, created_at, updated_at)
                        VALUES ('mock-buyer@example.org', 'buyer', 'buyer', 'ko', 'ACTIVE', now(), now(), 1, now(), now(), now())
                        RETURNING id
                        """)
                .query(Long.class)
                .single();
        return orders.place(OrderRequest.builder(Buyer.member(member, "mock-buyer@example.org"))
                .line(OrderLine.builder(SalesKind.SERVICE, "이용권 <1개월>", AMOUNT, 1)
                        .build())
                .build());
    }

    private String open(OrderView order) {
        Supplier<String> launch = new TransactionTemplate(transactionManager).execute(status -> {
            StoredOrder locked = orderStore.lock(order.id());
            return starters.stream()
                    .filter(starter -> starter.supports(locked))
                    .findFirst()
                    .orElseThrow()
                    .open(locked, Locale.KOREAN);
        });
        MockHttpServletResponse window = browsers.newBrowser()
                .get(Objects.requireNonNull(launch)
                        .get());
        assertThat(window.getStatus()).isEqualTo(303);
        return local(window);
    }

    /** 이동할 주소의 경로와 쿼리. */
    private static String local(MockHttpServletResponse response) {
        URI location = URI.create(Objects.requireNonNull(response.getHeader("Location")));
        return location.getRawPath() + (location.getRawQuery() == null ? "" : "?" + location.getRawQuery());
    }

    private MockHttpServletResponse choose(String window, MockScenario scenario, NextRefund nextRefund) {
        return browsers.newBrowser()
                .performWithoutCsrf(MockMvcRequestBuilders.post(window)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("scenario", scenario.code())
                        .param("installments", "3")
                        .param("delay", "0")
                        .param("nextRefund", nextRefund.name()));
    }

    /** 결제창을 열고 결과를 선택한 뒤 돌아온다. 돌아온 뒤 이동하는 경로를 돌려준다. */
    private String pay(OrderView order, MockScenario scenario, NextRefund nextRefund) {
        String back = local(choose(open(order), scenario, nextRefund));
        return local(browsers.newBrowser()
                .performWithoutCsrf(MockMvcRequestBuilders.get(URI.create(back))));
    }

    private static String state(OrderView order) {
        return superuser().sql("""
                SELECT p.status || '/' || o.status FROM kasl.commerce_payment p
                  JOIN kasl.commerce_order o ON o.id = p.order_id WHERE o.id = :id
                """)
                .param("id", order.id())
                .query(String.class)
                .single();
    }

    private static String refundStates(OrderView order) {
        return superuser().sql("""
                SELECT coalesce(string_agg(status || ' ' || origin || ' ' || amount, ', ' ORDER BY id), '-')
                  FROM kasl.commerce_refund WHERE order_id = :id
                """)
                .param("id", order.id())
                .query(String.class)
                .single();
    }

    private static void await(Supplier<Object> actual, Object expected) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!expected.equals(actual.get())) {
            assertThat(System.nanoTime()).as("기다리는 값 %s, 지금 값 %s", expected, actual.get())
                    .isLessThan(deadline);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }
    }

    @ParameterizedTest
    @EnumSource(names = {"APPROVE", "CAPTURED_FIRST", "NOTICE_DELAYED", "NOTICE_DUPLICATED", "NOTICE_FIRST"})
    @DisplayName("승인하는 선택지는 통지의 시기와 횟수와 관계없이 결제와 주문을 한 번 확인한다")
    void choose_approved_confirmsOrder(MockScenario scenario) {
        // Given
        OrderView order = place();

        // When
        String result = pay(order, scenario, NextRefund.NORMAL);

        // Then
        assertThat(result).endsWith(order.orderNumber() + "/result");
        assertThat(state(order)).isEqualTo("PAID/CONFIRMED");
        // 통지는 구매자의 요청과 별도로 보내므로 구매자가 돌아온 뒤에 도착할 수 있다
        await(() -> notices, Collections.nCopies(scenario == MockScenario.NOTICE_DUPLICATED ? 3 : 1, 200));
        assertThat(refundStates(order)).isEqualTo("-");
        assertThat(superuser().sql("SELECT method_kind || ' ' || installment_months FROM kasl.commerce_payment")
                .query(String.class)
                .single()).isEqualTo("CARD 3");
    }

    @Test
    @DisplayName("통지가 먼저 도착하는 선택지는 구매자가 돌아가기 전에 결제를 확인한다")
    void choose_noticeFirst_confirmsBeforeReturn() {
        // Given
        OrderView order = place();

        // When
        choose(open(order), MockScenario.NOTICE_FIRST, NextRefund.NORMAL);

        // Then
        await(() -> state(order), "PAID/CONFIRMED");
        assertThat(notices).containsExactly(200);
    }

    @ParameterizedTest
    @EnumSource(names = {"DECLINED_BALANCE", "DECLINED_LIMIT", "DECLINED_ISSUER"})
    @DisplayName("거절하는 선택지는 이유를 저장하고 주문을 결제 전으로 유지한다")
    void choose_declined_keepsOrderPending(MockScenario scenario) {
        // Given
        OrderView order = place();

        // When
        pay(order, scenario, NextRefund.NORMAL);

        // Then
        assertThat(state(order)).isEqualTo("FAILED/PENDING");
        assertThat(superuser().sql("SELECT failure_text FROM kasl.commerce_payment")
                .query(String.class)
                .single()).isNotBlank();
        assertThat(notices).isEmpty();
    }

    @Test
    @DisplayName("구매자가 취소하면 주문 확인 화면으로 돌아가고, 같은 결제창에서 다시 결제할 수 있다")
    void choose_buyerCancelled_returnsToConfirmation() {
        // Given
        OrderView order = place();

        // When
        String result = pay(order, MockScenario.BUYER_CANCELLED, NextRefund.NORMAL);

        // Then
        assertThat(result).endsWith(order.orderNumber() + "/confirm?window=closed");
        assertThat(state(order)).isEqualTo("READY/PENDING");
    }

    @Test
    @DisplayName("응답의 유실과 돌아가지 않는 선택지는 통지 없이 조회로 결제를 확인한다")
    void choose_lostOrNotReturned_isConfirmedByInquiry() {
        // Given
        OrderView lost = place();
        pay(lost, MockScenario.RESPONSE_LOST, NextRefund.NORMAL);
        String unknown = state(lost);
        superuser().sql("UPDATE kasl.member SET email = 'other@example.org', nickname = 'o', nickname_key = 'o'")
                .update();
        OrderView left = place();
        MockHttpServletResponse page = choose(open(left), MockScenario.NOT_RETURNED, NextRefund.NORMAL);
        String ready = state(left);

        // When
        clock.advance(Duration.ofMinutes(4));
        execution.runDue();

        // Then
        assertThat(List.of(unknown, ready)).containsExactly("UNKNOWN/PENDING", "READY/PENDING");
        assertThat(page.getStatus()).isEqualTo(200);
        assertThat(List.of(state(lost), state(left))).containsOnly("PAID/CONFIRMED");
        assertThat(notices).isEmpty();
    }

    @Test
    @DisplayName("승인된 금액이 다른 선택지는 승인된 금액을 자동으로 취소한다")
    void choose_amountMismatch_isCancelled() {
        // Given
        OrderView order = place();

        // When
        pay(order, MockScenario.AMOUNT_MISMATCH, NextRefund.NORMAL);

        // Then
        await(() -> refundStates(order), "SUCCEEDED auto-cancel 13000");
        assertThat(state(order)).isEqualTo("FAILED/PENDING");
    }

    @Test
    @DisplayName("사이트의 처리가 실패하는 선택지는 결제된 채로 남고, 다시 처리하면 주문을 확인한다")
    void choose_siteFailure_isConfirmedByRetry() {
        // Given
        OrderView order = place();

        // When
        pay(order, MockScenario.SITE_FAILURE, NextRefund.NORMAL);
        String failed = state(order);
        OrderCompletion.Result retried = completion.completePaid(order.id());

        // Then
        assertThat(failed).isEqualTo("PAID/PENDING");
        assertThat(retried).isEqualTo(OrderCompletion.Result.CONFIRMED);
        assertThat(state(order)).isEqualTo("PAID/CONFIRMED");
        assertThat(notices).isEmpty();
    }

    @Test
    @DisplayName("다음 환급을 거절하거나 응답을 잃게 선택하면 한 번만 그렇게 답하고, 환급은 한 번만 처리한다")
    void choose_nextRefund_appliesOnce() {
        // Given
        OrderView order = place();
        pay(order, MockScenario.APPROVE, NextRefund.LOST);
        RefundRequest request = RefundRequest.forOrder(order.id())
                .amountWon(5_000)
                .reason(RefundReason.AGREEMENT, "합의")
                .build();

        // When
        refunds.refund(request);
        await(() -> refundStates(order), "UNKNOWN module 5000");
        clock.advance(Duration.ofMinutes(5));
        refundRunner.runDue();
        await(() -> refundStates(order), "SUCCEEDED module 5000");

        // Then
        assertThat(superuser().sql("SELECT jsonb_array_length(refunds) FROM kasl.commerce_mock_payment")
                .query(Integer.class)
                .single()).isEqualTo(1);
    }

    @Test
    @DisplayName("결제창은 실제 결제가 아님을 표시하고 카드 번호를 받지 않으며, 처리한 결제는 다시 선택할 수 없다")
    void open_window_statesMockAndHasNoCardInput() {
        // Given
        String window = open(place());

        // When
        MockHttpServletResponse page = browsers.newBrowser()
                .get(window);
        String html = new String(page.getContentAsByteArray(), StandardCharsets.UTF_8);
        choose(window, MockScenario.APPROVE, NextRefund.NORMAL);
        String finished = new String(browsers.newBrowser()
                .get(window)
                .getContentAsByteArray(), StandardCharsets.UTF_8);

        // Then
        assertThat(html).contains("실제 결제가 아닙니다", "이용권 &lt;1개월&gt;", "12,000원")
                .contains("<link rel=\"icon\" href=\"/favicon.svg\"")
                .doesNotContain("type=\"text\"", "<script", "KASL");
        assertThat(page.getHeader("Content-Security-Policy")).contains("default-src 'none'", "img-src 'self'")
                .doesNotContain("script-src");
        assertThat(finished).contains("이미 처리한 결제입니다")
                .doesNotContain("<form");
        assertThat(browsers.newBrowser()
                .get("/api/public/commerce-mock/window/unknown")
                .getStatus()).isEqualTo(404);
    }
}
