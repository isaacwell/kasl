package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.CheckoutStarter;
import dev.isaacwell.kasl.commerce.internal.OrderJobs;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.SubscriptionOperations;
import dev.isaacwell.kasl.commerce.internal.subscription.SubscriptionJobs;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentJobs;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * 정기 결제 테스트의 도우미. 등록 창을 오가는 요청은 실제 주소로 보내고, 날짜는 테스트의 시계로 옮긴 뒤 주기 작업을 직접 실행한다. 테스트의 첫 날짜는 2026년 1월 1일이라 월간 정기 결제의 2회차는
 * 2월 1일이다.
 */
final class RecurringSupport {

    private static final Pattern ISO_DATE = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b");

    static final long PRICE = 9_900;

    private static final int NOON = 12;

    private final ApplicationContext context;

    final PaymentTestSupport.Payments payments;

    final FakePaymentProvider provider;

    final Subscriptions subscriptions;

    final SubscriptionOperations operations;

    final SubscriptionJobs jobs;

    final MutableClock clock;

    RecurringSupport(ApplicationContext context) {
        this.context = context;
        this.payments = context.getBean(PaymentTestSupport.Payments.class);
        this.provider = context.getBean(FakePaymentProvider.class);
        this.subscriptions = context.getBean(Subscriptions.class);
        this.operations = context.getBean(SubscriptionOperations.class);
        this.jobs = context.getBean(SubscriptionJobs.class);
        this.clock = context.getBean(MutableClock.class);
        payments.reset();
    }

    static RecurringTerms.Builder monthly() {
        return RecurringTerms.builder(CycleUnit.MONTH, 1, PRICE);
    }

    OrderView place(long memberId, long firstWon, RecurringTerms terms) {
        return context.getBean(Orders.class)
                .place(CommerceFixtures.service(memberId, firstWon)
                        .recurring(terms)
                        .build());
    }

    OrderView place(RecurringTerms terms) {
        return place(CommerceFixtures.member("m" + System.nanoTime()), PRICE, terms);
    }

    /** 구매자가 주문을 확인하고 받은 등록 창의 주소. 마지막 단계의 이름을 제외한 앞부분이다. */
    String open(OrderView order) {
        Supplier<String> launch = payments.transaction()
                .execute(status -> {
                    StoredOrder locked = payments.store()
                            .lock(order.id());
                    return payments.starters()
                            .stream()
                            .filter(starter -> starter.supports(locked))
                            .findFirst()
                            .map(CheckoutStarter.class::cast)
                            .orElseThrow()
                            .open(locked, Locale.KOREAN);
                });
        return base(Objects.requireNonNull(launch)
                .get());
    }

    static String base(String launchPath) {
        return launchPath.substring(0, launchPath.lastIndexOf('/'));
    }

    MockHttpServletResponse launch(String base) {
        return context.getBean(AdminTestClient.class)
                .newBrowser()
                .get(base + "/launch");
    }

    /** 등록 창에서 돌아온다. */
    MockHttpServletResponse comeBack(String base, String... parameters) {
        return send(base, "return", parameters);
    }

    MockHttpServletResponse send(String base, String step, String... parameters) {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(base + "/" + step)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED);
        for (int i = 0; i < parameters.length; i += 2) {
            request.param(parameters[i], parameters[i + 1]);
        }
        return context.getBean(AdminTestClient.class)
                .newBrowser()
                .performWithoutCsrf(request);
    }

    /** 등록하고 첫 회차를 결제해 시작한 정기 결제. */
    long subscribe(OrderView order) {
        String base = open(order);
        launch(base);
        comeBack(base);
        return subscriptions.findByFirstOrder(order.id())
                .orElseThrow()
                .id();
    }

    long subscribe() {
        return subscribe(place(monthly().build()));
    }

    long memberOf(long subscriptionId) {
        return view(subscriptionId).memberId()
                .orElseThrow();
    }

    SubscriptionView view(long subscriptionId) {
        return subscriptions.find(subscriptionId)
                .orElseThrow();
    }

    /** 그날 낮 12시(대한민국 시간)로 옮긴다. */
    void moveTo(String date) {
        clock.set(LocalDate.parse(date)
                .atTime(NOON, 0)
                .atZone(KstTime.ZONE)
                .toInstant());
    }

    /** 그날의 결제를 7일 전에 알린다. */
    void notifyBefore(String date) {
        moveTo(LocalDate.parse(date)
                .minusDays(7)
                .toString());
        jobs.runNotices();
        if (unsentConsentRequests() > 0) {
            // 구매자가 응답할 시간은 동의 요청을 발송한 날부터 계산한다
            bean(MailOutbox.class).deliverPending();
            jobs.runNotices();
        }
    }

    private static long unsentConsentRequests() {
        return CommerceFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.commerce_subscription_notice WHERE kind = 'CONSENT_REQUEST'"
                        + " AND sent_at IS NULL")
                .query(Long.class)
                .single();
    }

    /** 금액 변경마다 적용할 회차, 변경 전과 후의 금액, 응답. 적용할 순서다. */
    static String consents(long subscriptionId) {
        return CommerceFixtures.superuser()
                .sql("SELECT string_agg(applies_cycle_no || ' ' || old_amount || '>' || new_amount || ' ' || status, ', '"
                        + " ORDER BY applies_cycle_no) FROM kasl.commerce_price_change_consent WHERE subscription_id = :id")
                .param("id", subscriptionId)
                .query(String.class)
                .single();
    }

    void announce(long subscriptionId, long priceWon, String effectiveOn, NoConsentAction action) {
        subscriptions.announcePriceChange(PriceChange.forSubscriptions(List.of(subscriptionId), priceWon, LocalDate
                .parse(effectiveOn), action, "제공 비용 상승"));
    }

    /** 구매자의 동의 화면에 표시하는 응답 기한. */
    @Nullable
    LocalDate respondBy(long subscriptionId) {
        return operations.priceChange(memberOf(subscriptionId), subscriptionId, Locale.KOREAN)
                .respondBy();
    }

    void agree(long subscriptionId) {
        long member = memberOf(subscriptionId);
        operations.consent(member, subscriptionId, operations.priceChange(member, subscriptionId, Locale.KOREAN)
                .textHash(), Locale.KOREAN);
    }

    void decline(long subscriptionId) {
        long member = memberOf(subscriptionId);
        operations.decline(member, subscriptionId, operations.priceChange(member, subscriptionId, Locale.KOREAN)
                .textHash(), Locale.KOREAN);
    }

    void awaitState(long subscriptionId, String prefix) {
        PaymentTestSupport.await(() -> state(subscriptionId).startsWith(prefix), () -> state(subscriptionId));
    }
    /** 7일 전에 알리고 그날로 옮겨 회차의 결제 작업을 실행한다. */
    void chargeOn(String date) {
        notifyBefore(date);
        runChargesOn(date);
    }

    void runChargesOn(String date) {
        moveTo(date);
        jobs.runCharges();
    }

    /** 업체의 조회, 확인하지 못한 주문, 정기 결제의 후속 처리를 주기 작업의 순서대로 실행한다. */
    void runFollowups() {
        context.getBean(PaymentJobs.class)
                .runPayments();
        context.getBean(OrderJobs.class)
                .runFollowup();
        jobs.runFollowup();
        context.getBean(PaymentJobs.class)
                .runRefunds();
    }

    /** 상태, 지금 회차, 결제한 기간의 종료일, 다음 결제일이나 다시 시도할 날. */
    String state(long subscriptionId) {
        return CommerceFixtures.superuser()
                .sql("SELECT concat_ws(' ', status, end_reason, current_cycle_no, current_period_end, 'next=' || next_charge_on,"
                        + " 'retry=' || next_retry_on || '#' || charge_failures)"
                        + " FROM kasl.commerce_subscription WHERE id = :id")
                .param("id", subscriptionId)
                .query(String.class)
                .single();
    }

    /** 회차마다 주문의 상태, 금액, 결제 시도의 상태. */
    List<String> cycles(long subscriptionId) {
        return CommerceFixtures.superuser()
                .sql("""
                        SELECT concat_ws(' ', o.cycle_no, o.status, o.total_amount,
                                         (SELECT string_agg(p.status, ',' ORDER BY p.id) FROM kasl.commerce_payment p WHERE p.order_id = o.id))
                          FROM kasl.commerce_order o WHERE o.subscription_id = :id ORDER BY o.cycle_no
                        """)
                .param("id", subscriptionId)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 환급의 이유, 금액, 상태. 요청한 순서다. */
    List<String> refunds(long subscriptionId) {
        return CommerceFixtures.superuser()
                .sql("""
                        SELECT concat_ws(' ', o.cycle_no, r.reason_kind, r.amount, r.status)
                          FROM kasl.commerce_refund r JOIN kasl.commerce_order o ON o.id = r.order_id
                         WHERE o.subscription_id = :id ORDER BY r.id
                        """)
                .param("id", subscriptionId)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    void awaitRefunds(long subscriptionId, String... expected) {
        PaymentTestSupport.await(() -> refunds(subscriptionId).equals(List.of(expected)) && TrackedPaymentTasks.idle(),
                () -> refunds(subscriptionId)
                        .toString());
    }

    /** 등록의 상태. 폐기를 요청했으면 "!"를 붙인다. 만든 순서다. */
    List<String> credentials(long firstOrderId) {
        return CommerceFixtures.superuser()
                .sql("""
                        SELECT status || CASE WHEN status = 'ACTIVE' AND revoke_requested_at IS NOT NULL THEN '!' ELSE '' END
                          FROM kasl.commerce_payment_credential WHERE owner_order_id = :id ORDER BY id
                        """)
                .param("id", firstOrderId)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    void awaitCredentials(long firstOrderId, String... expected) {
        PaymentTestSupport.await(() -> credentials(firstOrderId).equals(List.of(expected)), () -> credentials(
                firstOrderId).toString());
    }

    /** 통지의 종류, 회차, 순번. 만든 순서다. */
    List<String> notices(long subscriptionId) {
        return CommerceFixtures.superuser()
                .sql("SELECT kind || ' ' || cycle_no || ' ' || attempt_no FROM kasl.commerce_subscription_notice"
                        + " WHERE subscription_id = :id ORDER BY id")
                .param("id", subscriptionId)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 발송함의 메일을 보내고, 이번에 보낸 메일을 돌려준다. */
    List<MailMessage> deliver() {
        CapturedMails mails = context.getBean(CapturedMails.class);
        mails.clear();
        context.getBean(MailOutbox.class)
                .deliverPending();
        assertThat(mails.all()).as("이메일의 날짜가 화면의 표기와 다릅니다")
                .noneMatch(mail -> ISO_DATE.matcher(mail.text())
                        .find());
        return mails.all();
    }

    List<String> deliveredSubjects() {
        return deliver().stream()
                .map(RecurringSupport::subject)
                .toList();
    }

    /** 발송함이 앞에 붙인 사이트 이름을 제외한 제목. */
    static String subject(MailMessage mail) {
        return mail.subject()
                .replaceFirst("^\\[www\\.example\\.org] ", "");
    }

    <T> T bean(Class<T> type) {
        return context.getBean(type);
    }
}
