package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.CheckoutStarter;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 결제 테스트의 도우미. 구매자의 화면을 거치지 않고 결제 시도를 만들고, 결제창을 오가는 요청은 실제 주소로 보낸다. */
@TestConfiguration(proxyBeanMethods = false)
class PaymentTestSupport {

    private static final long WAIT_SECONDS = 20;

    @Bean
    static TrackedPaymentTasks.Tracker paymentTasksTracker() {
        return new TrackedPaymentTasks.Tracker();
    }

    @Bean
    FakePaymentProvider fakePaymentProvider() {
        return new FakePaymentProvider();
    }

    @Bean
    RefundRecorder refundRecorder() {
        return new RefundRecorder();
    }

    @Bean
    SharedState sharedState(MutableClock clock, CapturedMails mails, TestOrderHandler handler, TestOrderGuard guard) {
        return new SharedState(clock, mails, handler, guard);
    }

    @Bean
    Payments testPayments(Orders orders, OrderStore store, List<CheckoutStarter> starters,
            PlatformTransactionManager transactionManager, AdminTestClient admins, FakePaymentProvider provider,
            RefundRecorder refunded, SharedState shared) {
        return new Payments(orders, store, starters, new TransactionTemplate(transactionManager), admins, provider,
                refunded, shared);
    }

    /** 테스트마다 비우는 상태. */
    record SharedState(MutableClock clock, CapturedMails mails, TestOrderHandler handler, TestOrderGuard guard) {
    }

    /** 확인된 주문의 환급을 전달받는 사이트의 처리. 지정한 횟수만큼 실패한다. */
    static final class RefundRecorder implements OrderTransactionHandler {

        private final List<Long> amounts = new CopyOnWriteArrayList<>();

        private final AtomicInteger failures = new AtomicInteger();

        @Override
        public void refunded(RefundView refund) {
            if (failures.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
                throw new IllegalStateException("사이트의 처리 실패");
            }
            amounts.add(refund.amountWon());
        }

        void failNext(int times) {
            failures.set(times);
        }

        List<Long> amounts() {
            return List.copyOf(amounts);
        }
    }

    /** 열린 결제 시도. */
    record Opened(OrderView order, long id, String reference, String base) {
    }

    record Payments(Orders orders, OrderStore store, List<CheckoutStarter> starters, TransactionTemplate transaction,
            AdminTestClient admins, FakePaymentProvider provider, RefundRecorder refunded, SharedState shared) {

        void reset() {
            CommerceFixtures.cleanUp(shared.clock(), shared.mails(), shared.handler(), shared.guard());
            provider.reset();
            refunded.amounts.clear();
            refunded.failNext(0);
        }

        OrderView place(long amountWon) {
            return orders.place(CommerceFixtures.service(CommerceFixtures.member("m" + System.nanoTime()), amountWon)
                    .build());
        }

        Opened open(OrderView order) {
            Supplier<String> launch = transaction.execute(status -> {
                StoredOrder locked = store.lock(order.id());
                return starters.stream()
                        .filter(starter -> starter.supports(locked))
                        .findFirst()
                        .orElseThrow()
                        .open(locked, Locale.KOREAN);
            });
            String path = Objects.requireNonNull(launch)
                    .get();
            return CommerceFixtures.superuser()
                    .sql("SELECT id, attempt_ref FROM kasl.commerce_payment WHERE order_id = :id ORDER BY id DESC LIMIT 1")
                    .param("id", order.id())
                    .query((result, rowNumber) -> new Opened(order, result.getLong("id"), result.getString(
                            "attempt_ref"), path.substring(0, path.lastIndexOf('/'))))
                    .single();
        }

        Opened open(long amountWon) {
            return open(place(amountWon));
        }

        /** 결제된 주문. */
        Opened paid(long amountWon) {
            Opened opened = open(amountWon);
            comeBack(opened);
            return opened;
        }

        MockHttpServletResponse launch(Opened opened) {
            return admins.newBrowser()
                    .get(opened.base() + "/launch");
        }

        /** 결제창에서 돌아온다. */
        MockHttpServletResponse comeBack(Opened opened, String... parameters) {
            return send(opened, "return", parameters);
        }

        MockHttpServletResponse send(Opened opened, String step, String... parameters) {
            MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(opened.base() + "/" + step)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .param("paymentId", "P-" + opened.reference());
            for (int i = 0; i < parameters.length; i += 2) {
                String value = parameters[i + 1];
                request.with(changed(parameters[i], value));
            }
            return admins.newBrowser()
                    .performWithoutCsrf(request);
        }

        private static RequestPostProcessor changed(String name, String value) {
            return request -> {
                request.setParameter(name, value);
                return request;
            };
        }

        /** 결제와 주문의 상태. */
        String state(Opened opened) {
            return CommerceFixtures.superuser()
                    .sql("SELECT p.status || '/' || o.status FROM kasl.commerce_payment p JOIN kasl.commerce_order o"
                            + " ON o.id = p.order_id WHERE p.id = :id")
                    .param("id", opened.id())
                    .query(String.class)
                    .single();
        }

        /** 환급의 상태와 출처, 금액. 만든 순서다. */
        List<String> refunds(Opened opened) {
            return CommerceFixtures.superuser()
                    .sql("SELECT status || ' ' || origin || ' ' || amount FROM kasl.commerce_refund WHERE payment_id = :id"
                            + " ORDER BY id")
                    .param("id", opened.id())
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();
        }

        /** 환급이 이 상태가 되고, 이어서 실행되는 일(주문에 반영, 이메일)까지 끝나기를 기다린다. */
        void awaitRefunds(Opened opened, String... expected) {
            await(() -> refunds(opened).equals(List.of(expected)) && applied(opened) && TrackedPaymentTasks.idle(),
                    () -> String.valueOf(refunds(
                            opened)));
        }

        private static boolean applied(Opened opened) {
            return CommerceFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.commerce_refund WHERE payment_id = :id AND status = 'SUCCEEDED'"
                            + " AND applied_at IS NULL")
                    .param("id", opened.id())
                    .query(Long.class)
                    .single() == 0;
        }
    }

    /** 이 모듈의 오류 문구로 거부했다. */
    static void assertCode(Object thrown, String name) {
        assertThat(thrown).isInstanceOfSatisfying(ConflictException.class, conflict -> assertThat(conflict.messageKey())
                .isEqualTo("kasl.commerce.error." + name));
    }

    /** 요청 처리 밖에서 실행되는 일을 기다린다. */
    static void await(BooleanSupplier done, Supplier<String> actual) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!done.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("기다린 결과가 나오지 않았습니다: " + actual.get());
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }
    }
}
