package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 주문·결제 모듈 테스트의 도우미. 값은 모두 지어낸 것이다(예시 도메인).
 */
final class CommerceFixtures {

    static final String ORDERS = "/api/member/commerce/orders";

    static final String ADMIN_ORDERS = "/api/admin/commerce/orders";

    private static final String MEMBER_PASSWORD = "quiet river 9 lamps";

    private static final long LIMIT_SECONDS = 30;

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private CommerceFixtures() {
    }

    static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** DB와 테스트용 사이트의 상태를 비운다. */
    static void cleanUp(MutableClock clock, CapturedMails mails, TestOrderHandler handler, TestOrderGuard guard) {
        TrackedPaymentTasks.awaitIdle();
        clock.reset();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        handler.reset();
        guard.reset();
    }

    /** 로그인하지 않는 회원. 화면을 거치지 않는 테스트의 구매자다. */
    static long member(String name) {
        return superuser().sql("""
                INSERT INTO kasl.member (email, nickname, nickname_key, locale, status, email_verified_at,
                                         status_changed_at, terms_version, terms_agreed_at, created_at, updated_at)
                VALUES (:email, :name, :name, 'ko', 'ACTIVE', now(), now(), 1, now(), now(), now()) RETURNING id
                """)
                .param("email", email(name))
                .param("name", name)
                .query(Long.class)
                .single();
    }

    static String email(String name) {
        String local = "commerce-" + name + "-0199";
        LogLeakMarkers.register(local, MEMBER_PASSWORD);
        return local + "@example.org";
    }

    static long memberId(String name) {
        return superuser().sql("SELECT id FROM kasl.member WHERE email = :email")
                .param("email", email(name))
                .query(Long.class)
                .single();
    }

    /** 가입과 로그인을 마친 회원의 브라우저. */
    static AdminBrowser login(AdminTestClient admins, CapturedMails mails, String name) {
        admins.enforceRequiredDocuments();
        AdminBrowser browser = admins.newBrowser();
        String email = json(email(name));
        assertThat(browser.postJson("/api/member/auth/signup/code", "{\"email\":" + email + "}")
                .getStatus()).isEqualTo(204);
        String code = mails.codeOf(mails.lastTo(email(name)));
        assertThat(browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":" + json(code) + "}")
                .getStatus()).isEqualTo(200);
        assertThat(browser.postJson("/api/member/auth/signup", "{\"password\":" + json(MEMBER_PASSWORD)
                + ",\"nickname\":" + json(name) + ",\"ageOver14\":true,\"termsVersion\":1}")
                .getStatus()).isEqualTo(200);
        assertThat(browser.postJson("/api/member/auth/login", "{\"email\":" + email + ",\"password\":" + json(
                MEMBER_PASSWORD) + "}")
                .getStatus()).isEqualTo(200);
        return browser;
    }

    static String json(@Nullable Object value) {
        return JSON.writeValueAsString(value);
    }

    /** 이용권 하나를 주문하는 요청. */
    static OrderRequest.Builder service(long memberId, long priceWon) {
        return OrderRequest.builder(Buyer.member(memberId, "buyer@example.com"))
                .line(OrderLine.builder(SalesKind.SERVICE, "이용권", priceWon, 1)
                        .build());
    }

    /** 이름을 새긴 물건을 배송하는 주문의 요청: 청약철회의 제한을 따로 확인해야 한다. */
    static OrderRequest.Builder engraved(long memberId) {
        return OrderRequest.builder(Buyer.member(memberId, "buyer@example.com")
                .withName("김구매")
                .withPhone("010-0000-0000"))
                .line(OrderLine.builder(SalesKind.GOODS, "이름을 새긴 컵", 12_000, 2)
                        .option("파란색")
                        .siteItemReference("cup-1")
                        .supplyTerms("주문을 확인한 날부터 3일 안에 발송합니다.")
                        .info("test.commerce.info", "도자기")
                        .withdrawal(WithdrawalTerms.madeToOrder("test.commerce.limit", "test.commerce.harm"))
                        .withdrawalDays(10)
                        .build())
                .charge(OrderCharge.shipping(3_000))
                .charge(OrderCharge.discount("test.commerce.discount", 1_000))
                .recipient(Recipient.of("이수령", "010-0000-0001", "예시시 예시로 1"));
    }

    /** 주문 확인 화면을 연다. */
    static JsonNode confirmation(AdminBrowser browser, String orderNumber) {
        MockHttpServletResponse response = browser.get(ORDERS + "/" + orderNumber + "/confirmation");
        assertThat(response.getStatus()).as("주문 확인 화면의 상태 코드")
                .isEqualTo(200);
        return browser.json(response);
    }

    /** 화면이 표시한 문구를 모두 확인했다고 보내는 본문. */
    static String confirmed(JsonNode page) {
        return page.get("notices")
                .valueStream()
                .map(notice -> "{\"item\":" + notice.get("item") + ",\"lineSeq\":" + notice.get("lineSeq")
                        + ",\"textHash\":" + notice.get("textHash") + "}")
                .collect(Collectors.joining(",", "{\"confirmed\":[", "]}"));
    }

    /** 구매자가 주문 확인 화면을 열고 모두 확인한 뒤 버튼을 누른다. */
    static MockHttpServletResponse confirm(AdminBrowser browser, String orderNumber) {
        return browser.postJson(ORDERS + "/" + orderNumber + "/confirm", confirmed(confirmation(browser,
                orderNumber)));
    }

    /** 응답의 상태 코드와 오류 코드. */
    static String result(AdminBrowser browser, MockHttpServletResponse response) {
        return response.getStatus() < 400
                ? String.valueOf(response.getStatus())
                : response.getStatus() + " " + browser.json(response)
                        .path("code")
                        .asString();
    }

    /** 결제된 주문으로 만든다: 결제의 사실만 있고 주문은 확인 전이다. 결제의 번호를 돌려준다. */
    static long pay(OrderView order) {
        return attempt(order, "PAID");
    }

    /** 그 상태의 결제 시도를 추가하고 번호를 돌려준다. */
    static long attempt(OrderView order, String status) {
        return superuser()
                .sql("""
                        INSERT INTO kasl.commerce_payment (order_id, origin, provider, attempt_ref, status, amount, created_at, settles_by)
                        VALUES (:order, 'CHECKOUT', 'test', :ref, :status, :amount, now(), now()) RETURNING id
                        """)
                .param("order", order.id())
                .param("ref", UUID.randomUUID()
                        .toString())
                .param("status", status)
                .param("amount", order.totalWon())
                .query(Long.class)
                .single();
    }

    /** 그 상태의 환급을 추가하고 번호를 돌려준다. */
    static long refund(long paymentId, String status, long amountWon) {
        return superuser()
                .sql("""
                        INSERT INTO kasl.commerce_refund (payment_id, order_id, reason_kind, amount, status, request_key, origin, actor,
                            requested_at, completed_at)
                        SELECT p.id, p.order_id, 'AGREEMENT', :amount, :status, gen_random_uuid()::text, 'module', 'test', now(),
                               CASE WHEN :status = 'SUCCEEDED' THEN now() END
                          FROM kasl.commerce_payment p WHERE p.id = :payment RETURNING id
                        """)
                .param("payment", paymentId)
                .param("status", status)
                .param("amount", amountWon)
                .query(Long.class)
                .single();
    }

    static long count(String table, long orderId) {
        // nosemgrep: kasl-sql-string-concat -- 테스트가 정한 테이블 이름이다
        return superuser().sql("SELECT count(*) FROM kasl." + table + " WHERE order_id = :order")
                .param("order", orderId)
                .query(Long.class)
                .single();
    }

    /** 발송함에서 기다리는 메일을 영구 실패로 끝낸다. */
    static void failMails() {
        superuser()
                .sql("UPDATE kasl.mail_outbox SET status = 'FAILED' WHERE status = 'PENDING'")
                .update();
    }

    /** 감사 로그의 작업 가운데 이 모듈의 것(쌓인 순서). */
    static List<String> audits() {
        return superuser().sql("SELECT action FROM kasl_audit.audit_log WHERE action LIKE 'commerce%' ORDER BY id")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /**
     * 첫 작업을 커밋하지 않은 채 나머지를 각각 다른 스레드의 트랜잭션에서 시작하고, 모두 잠금을 기다리기 시작하면 첫 작업을 커밋한다.
     *
     * @return 나머지 작업의 결과. 예외로 끝난 작업은 그 예외다
     */
    static List<Object> race(TransactionTemplate transaction, Runnable first, List<Callable<?>> others) {
        ExecutorService executor = Executors.newFixedThreadPool(others.size());
        try {
            List<Future<Object>> running = new ArrayList<>();
            transaction.executeWithoutResult(status -> {
                first.run();
                others.forEach(other -> running.add(executor.submit(() -> outcome(other))));
                awaitLocks(running);
            });
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : running) {
                outcomes.add(future.get(LIMIT_SECONDS, TimeUnit.SECONDS));
            }
            return outcomes;
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new AssertionError("작업을 기다리는 중에 중단되었습니다", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new AssertionError("동시에 시작한 작업이 끝나지 않았습니다", e);
        } finally {
            executor.shutdownNow();
        }
    }

    private static Object outcome(Callable<?> work) {
        try {
            return Objects.requireNonNull(work.call(), "작업의 결과");
        } catch (Exception e) {
            return e;
        }
    }

    private static void awaitLocks(List<Future<Object>> running) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMIT_SECONDS);
        while (superuser().sql("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()"
                + " AND wait_event_type = 'Lock'")
                .query(Long.class)
                .single() < running.size()) {
            assertThat(running).as("잠금을 기다리지 않고 끝난 작업")
                    .noneMatch(Future::isDone);
            assertThat(System.nanoTime()).as("잠금을 기다리는 시간")
                    .isLessThan(deadline);
        }
    }
}
