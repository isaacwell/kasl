package dev.isaacwell.kasl.commerce.mock.internal.recurring;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.Buyer;
import dev.isaacwell.kasl.commerce.CancellationChoice;
import dev.isaacwell.kasl.commerce.CancellationRequest;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.OrderLine;
import dev.isaacwell.kasl.commerce.OrderRequest;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.Orders;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.Subscriptions;
import dev.isaacwell.kasl.commerce.internal.CheckoutStarter;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.subscription.SubscriptionJobs;
import dev.isaacwell.kasl.commerce.mock.testapp.MockTestApplication;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentJobs;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 등록 창의 선택지마다 정기 결제가 도달하는 상태. 등록 창과 복귀는 실제 주소로 요청하고 회차의 결제는 주기 작업으로 실행한다. */
@KaslIntegrationTest(classes = MockTestApplication.class, properties = "kasl.legal.sales.recurring=period-end-or-refund")
class MockEnrollmentWindowTest {

    private static final long PRICE = 9_900;

    private static final long WAIT_SECONDS = 20;

    @Autowired
    private AdminTestClient browsers;

    @Autowired
    private Orders orders;

    @Autowired
    private OrderStore orderStore;

    @Autowired
    private Subscriptions subscriptions;

    @Autowired
    private SubscriptionJobs jobs;

    @Autowired
    private PaymentJobs paymentJobs;

    @Autowired
    private List<CheckoutStarter> starters;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private OrderView place() {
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
                .line(OrderLine.builder(SalesKind.SERVICE, "이용권 <1개월>", PRICE, 1)
                        .build())
                .recurring(RecurringTerms.builder(CycleUnit.MONTH, 1, PRICE)
                        .build())
                .build());
    }

    /** 등록 창을 연다. 등록 창의 경로를 돌려준다. */
    private String open(OrderView order) {
        Supplier<String> launch = new TransactionTemplate(transactionManager).execute(status -> {
            StoredOrder locked = orderStore.lock(order.id());
            return starters.stream()
                    .filter(starter -> starter.supports(locked))
                    .findFirst()
                    .orElseThrow()
                    .open(locked, Locale.KOREAN);
        });
        return local(browsers.newBrowser()
                .get(Objects.requireNonNull(launch)
                        .get()));
    }

    private static String local(MockHttpServletResponse response) {
        assertThat(response.getStatus()).isEqualTo(303);
        URI location = URI.create(Objects.requireNonNull(response.getHeader("Location")));
        return location.getRawPath() + (location.getRawQuery() == null ? "" : "?" + location.getRawQuery());
    }

    private String choose(String window, RecurringScenario scenario) {
        return local(browsers.newBrowser()
                .performWithoutCsrf(MockMvcRequestBuilders.post(window)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("scenario", scenario.code())));
    }

    private void comeBack(String back) {
        browsers.newBrowser()
                .performWithoutCsrf(MockMvcRequestBuilders.get(URI.create(back)));
    }

    private OrderView enroll(RecurringScenario scenario) {
        OrderView order = place();
        comeBack(choose(open(order), scenario));
        return order;
    }

    private void moveTo(String date) {
        clock.set(LocalDate.parse(date)
                .atTime(12, 0)
                .atZone(KstTime.ZONE)
                .toInstant());
    }

    private void charge(String date) {
        moveTo(LocalDate.parse(date)
                .minusDays(7)
                .toString());
        jobs.runNotices();
        moveTo(date);
        jobs.runCharges();
    }

    /** 결제대행 업체의 조회로 확인할 시간이 지난 뒤의 주기 작업. */
    private void followUp(Duration elapsed) {
        clock.advance(elapsed);
        paymentJobs.runPayments();
        jobs.runFollowup();
    }

    private static String state() {
        return superuser().sql("""
                SELECT coalesce((SELECT status || ' ' || current_cycle_no FROM kasl.commerce_subscription), '-')
                """)
                .query(String.class)
                .single();
    }

    private static long paidAtProvider() {
        return superuser().sql("SELECT count(*) FROM kasl.commerce_mock_payment WHERE status = 'PAID'")
                .query(Long.class)
                .single();
    }

    private static String lastPayment() {
        return superuser().sql("SELECT status FROM kasl.commerce_payment ORDER BY id DESC LIMIT 1")
                .query(String.class)
                .single();
    }

    private static String enrollment() {
        return superuser().sql("SELECT string_agg(status, ',') FROM kasl.commerce_mock_enrollment")
                .query(String.class)
                .single();
    }

    @ParameterizedTest
    @CsvSource({"ENROLL, ACTIVE 1, 1", "DECLINED, -, 0", "BUYER_CANCELLED, -, 0"})
    @DisplayName("등록 창에서 선택한 대로 등록하면 첫 회차를 결제하고, 거절되거나 취소하면 결제하지 않는다")
    void choose_enrollment_startsOnlyWhenEnrolled(RecurringScenario scenario, String expected, long paid) {
        // When
        enroll(scenario);

        // Then
        assertThat(state()).isEqualTo(expected);
        assertThat(paidAtProvider()).isEqualTo(paid);
    }

    @Test
    @DisplayName("다음 회차가 한 번 실패하는 선택지는 첫 회차를 결제하고, 2회차는 다음 날의 재시도로 결제된다")
    void choose_declineOnce_isPaidByRetry() {
        // Given
        enroll(RecurringScenario.DECLINE_ONCE);

        // When
        charge("2026-02-01");
        String failed = state();
        moveTo("2026-02-02");
        jobs.runCharges();

        // Then
        assertThat(failed).isEqualTo("PAYMENT_FAILED 1");
        assertThat(state()).isEqualTo("ACTIVE 2");
        assertThat(paidAtProvider()).isEqualTo(2);
    }

    @Test
    @DisplayName("다음 회차부터 계속 실패하는 선택지는 세 번 다시 시도한 뒤 종료되고 식별값이 폐기된다")
    void choose_declineAlways_endsAfterRetries() {
        // Given
        enroll(RecurringScenario.DECLINE_ALWAYS);

        // When
        charge("2026-02-01");
        for (String date : List.of("2026-02-02", "2026-02-03", "2026-02-04")) {
            moveTo(date);
            jobs.runCharges();
        }
        followUp(Duration.ofMinutes(5));

        // Then
        assertThat(state()).isEqualTo("ENDED 1");
        assertThat(paidAtProvider()).isEqualTo(1);
        awaitRevoked();
    }

    @ParameterizedTest
    @CsvSource({"CHARGE_LOST_PAID, ACTIVE 2, 2", "CHARGE_LOST_UNPAID, PAYMENT_FAILED 1, 1"})
    @DisplayName("다음 회차의 응답이 유실되는 선택지는 조회로 결과를 확인하고, 확인하기 전에 다시 결제하지 않는다")
    void choose_chargeLost_isSettledByInquiry(RecurringScenario scenario, String expected, long paid) {
        // Given
        enroll(scenario);

        // When
        charge("2026-02-01");
        String unknown = lastPayment();
        jobs.runCharges();
        followUp(Duration.ofMinutes(5));
        followUp(Duration.ofHours(1));

        // Then
        assertThat(unknown).isEqualTo("UNKNOWN");
        assertThat(state()).isEqualTo(expected);
        assertThat(paidAtProvider()).isEqualTo(paid);
    }

    @Test
    @DisplayName("폐기가 한 번 실패하는 선택지는 해지한 뒤의 주기 작업이 다시 폐기한다")
    void choose_revokeFails_isRevokedByJob() {
        // Given
        OrderView order = enroll(RecurringScenario.REVOKE_FAILS);
        long id = subscriptions.findByFirstOrder(order.id())
                .orElseThrow()
                .id();

        // When
        subscriptions.cancel(id, CancellationRequest.byBuyer(CancellationChoice.IMMEDIATE_REFUND));

        // Then
        assertThat(state()).isEqualTo("ENDED 1");
        awaitRevoked();
    }

    /** 폐기는 커밋한 뒤 요청 처리 밖에서 실행되고, 실패하면 주기 작업이 다시 폐기한다. */
    private void awaitRevoked() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!"REVOKED".equals(enrollment())) {
            assertThat(System.nanoTime()).as("등록의 상태 %s", enrollment())
                    .isLessThan(deadline);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
            clock.advance(Duration.ofHours(1));
            jobs.runFollowup();
        }
    }

    @Test
    @DisplayName("등록 창은 실제 결제가 아님과 상품, 회차의 금액, 주기를 표시하고 카드 번호를 받지 않으며, 처리한 등록은 다시 선택할 수 없다")
    void open_window_showsTermsWithoutCardInput() {
        // Given
        String window = open(place());

        // When
        MockHttpServletResponse page = browsers.newBrowser()
                .get(window);
        String html = new String(page.getContentAsByteArray(), StandardCharsets.UTF_8);
        choose(window, RecurringScenario.ENROLL);
        String again = choose(window, RecurringScenario.DECLINED);
        String finished = new String(browsers.newBrowser()
                .get(window)
                .getContentAsByteArray(), StandardCharsets.UTF_8);

        // Then
        assertThat(html).contains("실제 결제가 아닙니다", "이용권 &lt;1개월&gt;", "9,900원", "1개월마다")
                .doesNotContain("type=\"text\"", "<script", "KASL", "kasl.commerce-mock");
        assertThat(page.getHeader("Content-Security-Policy")).contains("default-src 'none'")
                .doesNotContain("script-src");
        assertThat(again).contains(MockRecurringProvider.ENROLL_KEY);
        assertThat(finished).contains("이미 처리한 등록입니다")
                .doesNotContain("<form");
    }
}
