package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * DB가 직접 보장하는 규칙: 앱의 검사가 없어도 금액과 기록을 변경하거나 삭제할 수 없고, 동의하지 않은 금액으로 정기 결제의 회차를 만들 수 없다. 앱의 계정으로 실행한다.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class OrderRulesInDatabaseTest {

    /** 변경하거나 삭제할 수 없는 행. */
    private static final String RESTRICTED = "23001";

    /** 조건에 맞지 않는 값. */
    private static final String CHECK = "23514";

    private static final String UNIQUE = "23505";

    private static final String INSERT_PAYMENT = "INSERT INTO kasl.commerce_payment (order_id, origin, provider,"
            + " attempt_ref, status, amount, created_at, settles_by)";

    @Autowired
    private Orders orders;

    @Autowired
    private OrderCompletion completion;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private TestOrderHandler handler;

    @Autowired
    private TestOrderGuard guard;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        CommerceFixtures.cleanUp(clock, mails, handler, guard);
    }

    /** 문장을 실행한 결과. 거부되면 SQL 상태 코드다. */
    private String execute(String sql) {
        try {
            // nosemgrep: kasl-sql-string-concat -- 테스트가 작성한 SQL을 그대로 실행한다
            jdbcClient.sql(sql)
                    .update();
            return "성공";
        } catch (DataAccessException e) {
            return e.getMostSpecificCause() instanceof SQLException cause ? cause.getSQLState() : e.toString();
        }
    }

    /** 마지막 결제의 환급한 금액과 요청 중인 금액. */
    private static String totals() {
        return CommerceFixtures.superuser()
                .sql("SELECT refunded_amount || '/' || refund_pending_amount FROM kasl.commerce_payment ORDER BY id DESC LIMIT 1")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    private long insert(String sql) {
        // nosemgrep: kasl-sql-string-concat -- 테스트가 작성한 SQL을 그대로 실행한다
        return jdbcClient.sql(sql + " RETURNING id")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("주문과 결제의 불변 테스트")
    class ImmutabilityTest {

        @Test
        @DisplayName("주문의 금액, 번호, 대상, 대체 관계와 상품, 비용, 확인 기록, 결제 금액은 변경할 수 없다")
        void update_fixedColumns_areRejected() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderView order = orders.place(CommerceFixtures.engraved(member)
                    .subject(OrderSubject.of("job", "job-1"))
                    .build());
            long payment = CommerceFixtures.attempt(order, "READY");
            insert("INSERT INTO kasl.commerce_order_confirmation (order_id, item, message_key, text_hash, locale, confirmed_at) VALUES ("
                    + order.id() + ", 'order-contents', 'k', 'h', 'ko', now())");

            // When & Then
            for (String change : List.of("commerce_order SET total_amount = 1", "commerce_order SET order_number = 'x'",
                    "commerce_order SET subject_ref = 'job-2'",
                    "commerce_order SET subject_type = NULL, subject_ref = NULL",
                    "commerce_order SET replaces_order_id = id", "commerce_order_line SET unit_amount = 1",
                    "commerce_order_line SET name = 'x'", "commerce_order_line SET withdrawal_days = 7",
                    "commerce_order_charge SET amount = 1", "commerce_order_confirmation SET text_hash = 'x'",
                    "commerce_payment SET amount = 1")) {
                assertThat(execute("UPDATE kasl." + change)).as(change)
                        .isEqualTo(RESTRICTED);
            }
            assertThat(execute("UPDATE kasl.commerce_payment SET status = 'PAID' WHERE id = " + payment)).isEqualTo(
                    "성공");
            assertThat(execute("UPDATE kasl.commerce_payment SET status = 'FAILED' WHERE id = " + payment)).as(
                    "결제된 사실은 되돌리지 않음")
                    .isEqualTo(CHECK);
        }

        @Test
        @DisplayName("주문과 딸린 행은 보존 기간이 지난 기록을 파기하는 트랜잭션에서만 삭제할 수 있다")
        void delete_outsidePurge_isRejected() {
            // Given
            OrderView order = orders.place(CommerceFixtures.engraved(CommerceFixtures.member("buyer"))
                    .build());
            CommerceFixtures.attempt(order, "READY");

            // When & Then
            for (String table : List.of("commerce_order", "commerce_order_line", "commerce_order_charge",
                    "commerce_payment")) {
                assertThat(execute("DELETE FROM kasl." + table)).as(table)
                        .isEqualTo(RESTRICTED);
            }
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                jdbcClient.sql("SET LOCAL kasl.commerce_purge = 'on'")
                        .update();
                assertThat(execute("DELETE FROM kasl.commerce_order")).isEqualTo("성공");
            });
            assertThat(CommerceFixtures.count("commerce_order_line", order.id())).isZero();
            assertThat(CommerceFixtures.count("commerce_payment", order.id())).isZero();
        }

        @Test
        @DisplayName("무효인 주문은 다시 유효해지지 않고, 확인된 주문은 확인 전으로 돌아가지 않는다")
        void update_statusBackward_isRejected() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderView ended = orders.place(CommerceFixtures.service(member, 0)
                    .build());
            orders.voidPending(ended.id(), "취소");
            OrderView confirmed = orders.place(CommerceFixtures.service(member, 0)
                    .build());
            completion.completeFree(confirmed.id(), List.of());

            // When & Then
            assertThat(
                    execute("UPDATE kasl.commerce_order SET status = 'PENDING', void_cause = NULL, void_reason = NULL,"
                            + " voided_at = NULL, voided_by = NULL, buyer_email = 'a@example.com' WHERE id = "
                            + ended.id()))
                    .isEqualTo(CHECK);
            assertThat(execute("UPDATE kasl.commerce_order SET status = 'PENDING', confirmed_at = NULL WHERE id = "
                    + confirmed.id())).isEqualTo(CHECK);
        }

        @Test
        @DisplayName("결제된 시도가 없는 유료 주문은 확인한 상태로 변경할 수 없고, 결제되면 변경할 수 있다")
        void update_confirmedWithoutPayment_isRejected() {
            // Given
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 1_000)
                    .build());
            CommerceFixtures.attempt(order, "FAILED");
            String confirm = "UPDATE kasl.commerce_order SET status = 'CONFIRMED', confirmed_at = now()";

            // When
            String unpaid = execute(confirm);
            CommerceFixtures.pay(order);
            String paid = execute(confirm);

            // Then
            assertThat(List.of(unpaid, paid)).containsExactly(CHECK, "성공");
        }

        @Test
        @DisplayName("확인 전인 주문만 결제된 것으로 할 수 있고, 무효인 주문에서 발견한 결제는 확인한 금액으로 기록해 전액 취소한다")
        void update_paidOnVoidOrder_isRejected() {
            // Given
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 1_000)
                    .build());
            long attempt = CommerceFixtures.attempt(order, "READY");
            orders.voidPending(order.id(), "취소");
            String values = " VALUES (" + order.id() + ", 'CHECKOUT', 'test', 'late', 'PAID', 1000, now(), now())";

            // When & Then
            assertThat(execute("UPDATE kasl.commerce_payment SET status = 'PAID'")).isEqualTo(CHECK);
            assertThat(execute(INSERT_PAYMENT + values)).isEqualTo(CHECK);
            assertThat(execute("UPDATE kasl.commerce_payment SET captured_amount = 1000")).isEqualTo("성공");
            CommerceFixtures.refund(attempt, "REQUESTED", 1_000);
            assertThat(totals()).isEqualTo("0/1000");
        }

        @Test
        @DisplayName("결제의 금액은 주문의 총금액과 같아야 하고, 결제된 시도에 다른 확인 금액이나 두 번째 시도를 둘 수 없다")
        void insert_paymentAmountDiffers_isRejected() {
            // Given
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 1_000)
                    .build());
            CommerceFixtures.pay(order);
            CommerceFixtures.attempt(order, "READY");
            String values = " VALUES (" + order.id() + ", 'CHECKOUT', 'test', 'other', 'READY', 999, now(), now())";

            // When & Then
            assertThat(execute(INSERT_PAYMENT + values)).isEqualTo(CHECK);
            assertThat(execute("UPDATE kasl.commerce_payment SET captured_amount = 999 WHERE status = 'PAID'"))
                    .isEqualTo(
                            CHECK);
            assertThat(execute("UPDATE kasl.commerce_payment SET captured_amount = 1000 WHERE status = 'PAID'"))
                    .isEqualTo("성공");
            assertThat(execute("UPDATE kasl.commerce_payment SET part_no = 2 WHERE status = 'READY'")).isEqualTo(
                    RESTRICTED);
            assertThat(execute("UPDATE kasl.commerce_payment SET status = 'CONFIRMING' WHERE status = 'READY'")).as(
                    "결제된 주문의 두 번째 확정")
                    .isEqualTo(UNIQUE);
        }

        @Test
        @DisplayName("업체의 결제 번호는 확인된 결제끼리만 겹칠 수 없다: 확인하기 전의 같은 번호는 저장을 방해하지 않는다")
        void update_sameProviderPaymentId_isRejectedOnlyWhenVerified() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderRequest request = CommerceFixtures.service(member, 1_000)
                    .build();
            long claimed = CommerceFixtures.attempt(orders.place(request), "FAILED");
            OrderView other = orders.place(request);
            long real = CommerceFixtures.attempt(other, "CONFIRMING");

            // When
            String before = execute("UPDATE kasl.commerce_payment SET provider_payment_id = 'P-1' WHERE id = "
                    + claimed);
            String verified = execute(
                    "UPDATE kasl.commerce_payment SET provider_payment_id = 'P-1', status = 'PAID' WHERE id = " + real);
            String second = execute("UPDATE kasl.commerce_payment SET captured_amount = 1000 WHERE id = " + claimed);

            // Then
            assertThat(List.of(before, verified, second)).containsExactly("성공", "성공", UNIQUE);
        }
    }

    @Nested
    @DisplayName("환급 테스트")
    class RefundTest {

        private OrderView order;

        private long payment;

        /** 1,000원을 결제한 주문. */
        @BeforeEach
        void createPaidOrder() {
            order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 1_000)
                    .build());
            payment = CommerceFixtures.pay(order);
        }

        private String refund(String status, String origin, long amount) {
            return execute(insertRefund(status, origin, amount, order.id()));
        }

        private String insertRefund(String status, String origin, long amount, long orderId) {
            return """
                    INSERT INTO kasl.commerce_refund (payment_id, order_id, reason_kind, amount, status, request_key, origin,
                        manual_method, provider_match, actor, requested_at, completed_at)
                    VALUES (%d, %d, 'AGREEMENT', %d, '%s', gen_random_uuid()::text, '%s', %s, %s, 'test', now(), %s)"""
                    .formatted(payment, orderId, amount, status, origin, origin.equals("manual") ? "'계좌이체'" : "NULL",
                            origin.equals("provider-side") ? "'UNMATCHED'" : "NULL",
                            status.equals("SUCCEEDED") ? "now()" : "NULL");
        }

        private String change(long refund, String status) {
            return execute("UPDATE kasl.commerce_refund SET status = '" + status + "', completed_at = " + (status
                    .equals("SUCCEEDED") ? "now()" : "NULL") + " WHERE id = " + refund);
        }

        @Test
        @DisplayName("환급의 상태가 변경되면 결제의 누적 환급액이 함께 변경되고, 앱은 누적액을 직접 변경할 수 없다")
        void refund_statusChanges_moveTotals() {
            // Given
            long first = CommerceFixtures.refund(payment, "REQUESTED", 300);

            // When & Then
            assertThat(totals()).as("요청")
                    .isEqualTo("0/300");
            assertThat(change(first, "UNKNOWN")).isEqualTo("성공");
            assertThat(change(first, "REQUESTED")).isEqualTo("성공");
            assertThat(totals()).as("진행 중인 상태 사이의 변경")
                    .isEqualTo("0/300");
            assertThat(change(first, "UNKNOWN")).isEqualTo("성공");
            assertThat(change(first, "SUCCEEDED")).isEqualTo("성공");
            assertThat(totals()).as("성공")
                    .isEqualTo("300/0");
            assertThat(refund("SUCCEEDED", "manual", 200)).isEqualTo("성공");
            assertThat(refund("SUCCEEDED", "provider-side", 100)).isEqualTo("성공");
            assertThat(totals()).as("수동 기록과 업체 쪽의 환급")
                    .isEqualTo("600/0");
            assertThat(execute("UPDATE kasl.commerce_payment SET refunded_amount = 0")).isEqualTo(RESTRICTED);
            assertThat(execute("UPDATE kasl.commerce_refund SET amount = 1 WHERE id = " + first)).isEqualTo(RESTRICTED);
        }

        @Test
        @DisplayName("업체의 관리 화면에서 한 환급은 어느 환급에서 제외했는지 정하기 전에만 금액을 줄여 나눌 수 있고, 누적 환급액도 함께 변경된다")
        void refund_providerSide_isSplitOnlyBeforeMatched() {
            // Given
            assertThat(refund("SUCCEEDED", "provider-side", 500)).isEqualTo("성공");
            String update = "UPDATE kasl.commerce_refund SET %s WHERE origin = 'provider-side'";

            // When
            String more = execute(update.formatted("amount = 600"));
            String less = execute(update.formatted("amount = 200"));
            String total = totals();
            String matched = execute(update.formatted("provider_match = 'SINGLE'"));

            // Then
            assertThat(List.of(more, less, total, matched)).containsExactly(RESTRICTED, "성공", "200/0", "성공");
            assertThat(execute(update.formatted("amount = 100"))).isEqualTo(RESTRICTED);
            assertThat(execute(update.formatted("provider_match = 'UNMATCHED'"))).isEqualTo(RESTRICTED);
            assertThat(execute("UPDATE kasl.commerce_refund SET provider_match = NULL")).isIn(RESTRICTED, CHECK);
        }

        @Test
        @DisplayName("실패한 환급은 다시 요청할 수만 있고, 그사이 다른 환급으로 상한이 찼으면 다시 요청할 수 없다")
        void refund_failedThenRetried_checksLimitAgain() {
            // Given
            long failed = CommerceFixtures.refund(payment, "REQUESTED", 600);
            assertThat(change(failed, "FAILED")).isEqualTo("성공");

            // When & Then
            assertThat(totals()).as("실패")
                    .isEqualTo("0/0");
            assertThat(change(failed, "SUCCEEDED")).isEqualTo(CHECK);
            assertThat(change(failed, "UNKNOWN")).isEqualTo(CHECK);
            assertThat(change(failed, "REQUESTED")).isEqualTo("성공");
            assertThat(totals()).as("다시 요청")
                    .isEqualTo("0/600");
            assertThat(change(failed, "FAILED")).isEqualTo("성공");
            assertThat(refund("SUCCEEDED", "manual", 500)).isEqualTo("성공");
            assertThat(change(failed, "REQUESTED")).as("상한을 넘는 재시도")
                    .isEqualTo(CHECK);
            assertThat(totals()).isEqualTo("500/0");
        }

        @Test
        @DisplayName("끝난 환급은 다른 상태로 변경할 수 없다")
        void refund_succeeded_isFinal() {
            // Given
            long refund = CommerceFixtures.refund(payment, "SUCCEEDED", 300);

            // When & Then
            for (String status : List.of("REQUESTED", "UNKNOWN", "FAILED")) {
                assertThat(change(refund, status)).as(status)
                        .isEqualTo(CHECK);
            }
            assertThat(totals()).isEqualTo("300/0");
        }

        @Test
        @DisplayName("두 트랜잭션이 동시에 환급을 추가해도 합계가 결제 금액을 넘으면 뒤의 환급이 거부된다")
        void refund_concurrentInserts_keepLimit() {
            // Given
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            String large = insertRefund("SUCCEEDED", "manual", 600, order.id());
            String small = insertRefund("SUCCEEDED", "provider-side", 400, order.id());

            // When
            List<Object> over = CommerceFixtures.race(transaction, () -> assertThat(execute(large)).isEqualTo("성공"),
                    List.of(() -> execute(large)));
            String afterOver = totals();
            List<Object> within = CommerceFixtures.race(transaction, () -> assertThat(execute(insertRefund("SUCCEEDED",
                    "manual", 100, order.id()))).isEqualTo("성공"), List.of(() -> execute(insertRefund("SUCCEEDED",
                            "manual", 300, order.id()))));

            // Then
            assertThat(over).containsExactly(CHECK);
            assertThat(afterOver).isEqualTo("600/0");
            assertThat(within).containsExactly("성공");
            assertThat(totals()).isEqualTo("1000/0");
            assertThat(execute(small)).isEqualTo(CHECK);
        }

        @Test
        @DisplayName("두 트랜잭션이 동시에 환급을 요청하면 하나만 진행한다")
        void refund_concurrentRequests_keepOne() {
            // Given
            String request = insertRefund("REQUESTED", "module", 100, order.id());

            // When
            List<Object> second = CommerceFixtures.race(new TransactionTemplate(transactionManager), () -> assertThat(
                    execute(request)).isEqualTo("성공"), List.of(() -> execute(request)));

            // Then
            assertThat(second).containsExactly(UNIQUE);
            assertThat(totals()).isEqualTo("0/100");
        }

        @Test
        @DisplayName("다른 주문의 결제, 결제되지 않은 시도의 환급과 끝나지 않은 업체 쪽 환급은 저장할 수 없다")
        void refund_invalidTarget_isRejected() {
            // Given
            OrderView other = orders.place(CommerceFixtures.service(CommerceFixtures.memberId("buyer"), 1_000)
                    .build());

            // When & Then
            assertThat(execute(insertRefund("REQUESTED", "module", 100, other.id()))).as("다른 주문")
                    .isEqualTo("23503");
            assertThat(refund("REQUESTED", "provider-side", 100)).isEqualTo(CHECK);
            payment = CommerceFixtures.attempt(other, "FAILED");
            assertThat(execute(insertRefund("REQUESTED", "module", 100, other.id()))).as("결제되지 않은 시도")
                    .isEqualTo(CHECK);
        }
    }

    @Nested
    @DisplayName("계약 문서와 청약철회 테스트")
    class RecordTest {

        @Test
        @DisplayName("계약 문서의 본문은 거래 기록을 분리 보관한 뒤에 비울 수만 있고 해시는 남는다")
        void document_body_isErasedOnlyAfterSeparation() {
            // Given
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 0)
                    .build());
            String insert = "INSERT INTO kasl.commerce_contract_document (order_id, body_text, body_hash, locale,"
                    + " seller_address_included, created_at) VALUES (" + order.id() + ", %s, 'h', 'ko', true, now())";
            String erase = "UPDATE kasl.commerce_contract_document SET body_text = NULL";

            // When & Then
            assertThat(execute(insert.formatted("NULL"))).isEqualTo("23502");
            assertThat(execute(insert.formatted("'본문'"))).isEqualTo("성공");
            assertThat(execute("UPDATE kasl.commerce_contract_document SET sent_at = now(), mail_id = 1")).isEqualTo(
                    "성공");
            assertThat(execute("UPDATE kasl.commerce_contract_document SET body_text = '다른 본문'")).isEqualTo(RESTRICTED);
            assertThat(execute("UPDATE kasl.commerce_contract_document SET body_hash = 'x'")).isEqualTo(RESTRICTED);
            assertThat(execute(erase)).as("분리하기 전")
                    .isEqualTo(RESTRICTED);
            assertThat(execute("UPDATE kasl.commerce_order SET separated_at = now(), buyer_email = NULL")).isEqualTo(
                    "성공");
            assertThat(execute(erase)).isEqualTo("성공");
        }

        @Test
        @DisplayName("주문에 적용되는 이용약관은 확인하기 전에만 변경할 수 있고, 버전과 시행한 때를 함께 저장한다")
        void order_terms_areFinalOnceConfirmed() {
            // Given
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 0)
                    .build());
            String terms = "UPDATE kasl.commerce_order SET terms_version = %s, terms_effective_from = %s WHERE id = "
                    + order.id();

            // When & Then
            assertThat(execute(terms.formatted("1", "NULL"))).isEqualTo("23514");
            assertThat(execute(terms.formatted("1", "now()"))).isEqualTo("성공");
            assertThat(execute("UPDATE kasl.commerce_order SET status = 'CONFIRMED', confirmed_at = now() WHERE id = "
                    + order.id())).isEqualTo("성공");
            assertThat(execute(terms.formatted("2", "now()"))).isEqualTo(RESTRICTED);
            assertThat(execute(terms.formatted("NULL", "NULL"))).isEqualTo(RESTRICTED);
        }

        @Test
        @DisplayName("주소가 없는 계약 문서와 있는 계약 문서는 주문마다 하나씩이고, 보관한 본문은 변경하거나 따로 남길 수 없다")
        void document_rewrite_isSingleAndKeepsTemplate() {
            // Given
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 0)
                    .build());
            String insert = "INSERT INTO kasl.commerce_contract_document (order_id, body_text, body_template, body_hash,"
                    + " locale, seller_address_included, created_at) VALUES (" + order.id()
                    + ", '본문', %s, 'h', 'ko', %s, now())";

            // When & Then
            assertThat(execute(insert.formatted("'자리'", "false"))).isEqualTo("성공");
            assertThat(execute(insert.formatted("'자리'", "false"))).as("주소가 없는 두 번째 문서")
                    .isEqualTo("23505");
            assertThat(execute(insert.formatted("'자리'", "true"))).as("주소가 있는 문서의 보관한 본문")
                    .isEqualTo("23514");
            assertThat(execute(insert.formatted("NULL", "true"))).isEqualTo("성공");
            assertThat(execute(insert.formatted("NULL", "true"))).as("주소가 있는 두 번째 문서")
                    .isEqualTo("23505");
            assertThat(execute("UPDATE kasl.commerce_contract_document SET body_template = '다른 자리'"
                    + " WHERE NOT seller_address_included")).isEqualTo(RESTRICTED);
            assertThat(execute("UPDATE kasl.commerce_order SET separated_at = now(), buyer_email = NULL")).isEqualTo(
                    "성공");
            assertThat(execute("UPDATE kasl.commerce_contract_document SET body_text = NULL"
                    + " WHERE NOT seller_address_included")).as("보관한 본문만 남기기")
                    .isEqualTo("23514");
        }

        @Test
        @DisplayName("청약철회는 한 번만 처리하고 청약철회를 한 날과 접수한 때는 변경할 수 없으며, 거절의 근거는 정한 값이어야 한다")
        void withdrawal_decided_isFinal() {
            // Given
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 0)
                    .build());
            insert("""
                    INSERT INTO kasl.commerce_withdrawal (order_id, ground, channel, registered_by, declared_on, received_at, status)
                    VALUES (%d, 'CHANGE_OF_MIND', 'SCREEN', 'member', '2026-01-01', now(), 'REQUESTED')"""
                    .formatted(order
                            .id()));
            assertThat(execute("INSERT INTO kasl.commerce_withdrawal_item (withdrawal_id, line_id, quantity)"
                    + " SELECT w.id, l.id, 1 FROM kasl.commerce_withdrawal w JOIN kasl.commerce_order_line l ON l.order_id = w.order_id"))
                    .isEqualTo("성공");
            String reject = "UPDATE kasl.commerce_withdrawal_item SET accepted_quantity = 0, reject_reason = '설명',"
                    + " reject_basis = '%s'";
            String decide = "UPDATE kasl.commerce_withdrawal SET status = '%s', decided_at = now()";

            // When & Then
            assertThat(execute("UPDATE kasl.commerce_withdrawal SET declared_on = '2026-01-02'")).isEqualTo(RESTRICTED);
            assertThat(execute("UPDATE kasl.commerce_withdrawal SET received_at = now() + interval '1 day'")).isEqualTo(
                    RESTRICTED);
            assertThat(execute(reject.formatted("BECAUSE"))).isEqualTo(CHECK);
            assertThat(execute(reject.formatted("AS_AGREED"))).isEqualTo(CHECK);
            assertThat(execute(reject.formatted("USED") + ", reject_ordinary_basis = 'PERIOD_PASSED'"))
                    .isEqualTo(CHECK);
            assertThat(execute(reject.formatted("AS_AGREED") + ", reject_ordinary_basis = 'AS_AGREED',"
                    + " reject_ordinary_reason = '설명'")).isEqualTo(CHECK);
            assertThat(execute(reject.formatted("AS_AGREED") + ", reject_ordinary_basis = 'USED'")).isEqualTo(CHECK);
            assertThat(execute(reject.formatted("AS_AGREED") + ", reject_ordinary_basis = 'PERIOD_PASSED'")).isEqualTo(
                    "성공");
            assertThat(execute("UPDATE kasl.commerce_withdrawal_item SET accepted_quantity = 1, reject_basis = NULL,"
                    + " reject_reason = NULL, reject_ordinary_basis = NULL")).isEqualTo(CHECK);
            assertThat(execute("UPDATE kasl.commerce_withdrawal_item SET quantity = 2")).isEqualTo(RESTRICTED);
            assertThat(execute(decide.formatted("REJECTED"))).isEqualTo("성공");
            assertThat(execute(decide.formatted("REQUESTED"))).isEqualTo(CHECK);
            assertThat(execute("UPDATE kasl.commerce_withdrawal SET request_notified_at = now()")).isEqualTo("성공");
        }

        @Test
        @DisplayName("처리하는 중인 신청과 수락한 수량의 합계는 주문한 수량을 넘을 수 없고, 거절하거나 취소한 수량은 다시 신청할 수 있다")
        void withdrawalItems_overOrderedQuantity_areRefused() {
            // Given
            OrderView order = orders.place(WithdrawalTestSupport.Shop.goods(CommerceFixtures.member("buyer"), 1_000, 3)
                    .build());
            OrderView other = orders.place(WithdrawalTestSupport.Shop.goods(CommerceFixtures.member("other"), 1_000)
                    .build());
            String withdrawal = """
                    INSERT INTO kasl.commerce_withdrawal (order_id, ground, channel, registered_by, declared_on, received_at, status)
                    VALUES (%d, 'CHANGE_OF_MIND', 'SCREEN', '%s', '2026-01-01', now(), 'REQUESTED')""";
            String item = """
                    INSERT INTO kasl.commerce_withdrawal_item (withdrawal_id, line_id, quantity)
                    SELECT w.id, l.id, %d FROM kasl.commerce_withdrawal w, kasl.commerce_order_line l
                     WHERE w.registered_by = '%s' AND l.order_id = %d""";
            insert(withdrawal.formatted(order.id(), "first"));
            insert(withdrawal.formatted(order.id(), "second"));
            insert(withdrawal.formatted(order.id(), "third"));

            // When & Then
            assertThat(execute(item.formatted(1, "first", other.id()))).as("다른 주문의 상품")
                    .isEqualTo(CHECK);
            assertThat(execute(item.formatted(2, "first", order.id()))).isEqualTo("성공");
            assertThat(execute(item.formatted(2, "second", order.id()))).as("남은 수량은 1개")
                    .isEqualTo(CHECK);
            assertThat(execute("UPDATE kasl.commerce_withdrawal SET status = 'CANCELLED_BY_BUYER' WHERE registered_by ="
                    + " 'first'")).isEqualTo("성공");
            assertThat(execute(item.formatted(2, "second", order.id()))).isEqualTo("성공");
            assertThat(execute("UPDATE kasl.commerce_order_line SET withdrawn_quantity = 1 WHERE order_id = " + order
                    .id())).isEqualTo("성공");
            assertThat(execute(item.formatted(1, "third", order.id()))).as("수락한 1개와 처리하는 중인 2개")
                    .isEqualTo(CHECK);
            assertThat(execute("UPDATE kasl.commerce_order_line SET withdrawn_quantity = 0 WHERE order_id = " + order
                    .id())).isEqualTo(RESTRICTED);
            assertThat(execute("UPDATE kasl.commerce_order_line SET withdrawn_quantity = 4 WHERE order_id = " + order
                    .id())).isEqualTo(CHECK);
        }

        @Test
        @DisplayName("코드의 거절 근거는 모두 DB의 값 목록에 있다")
        void withdrawal_everyBasis_isListed() {
            // Given
            String definition = CommerceFixtures.superuser()
                    .sql("SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'commerce_withdrawal_item_reject_basis_ck'")
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .single();

            // When & Then
            assertThat(WithdrawalRejectionBasis.values()).allSatisfy(basis -> assertThat(definition).contains("'"
                    + basis.name() + "'"));
        }
    }

    @Nested
    @DisplayName("정기 결제의 회차 테스트")
    class RecurringTest {

        private long subscription;

        /** 1회차(1,000원)를 확인한 정기 결제. */
        @BeforeEach
        void createSubscription() {
            OrderView first = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 1_000)
                    .build());
            subscription = insert(
                    """
                            INSERT INTO kasl.commerce_subscription (first_order_id, status, cycle_unit, cycle_count, amount, regular_amount,
                                intro_cycles, intro_no_consent, anchor_on, current_cycle_no, current_period_start, current_period_end,
                                next_charge_on, created_at, charge_seed)
                            VALUES (%d, 'ACTIVE', 'MONTH', 1, 1000, 1000, 0, 'END', '2026-01-01', 1, '2026-01-01', '2026-01-31', '2026-02-01', now(), repeat('s', 32))"""
                            .formatted(first.id()));
            assertThat(execute("UPDATE kasl.commerce_order SET subscription_id = " + subscription
                    + ", cycle_no = 1 WHERE id = " + first.id())).isEqualTo("성공");
        }

        private String cycle(int cycleNo, long amount) {
            return execute(
                    """
                            INSERT INTO kasl.commerce_order (order_number, status, total_amount, buyer_email, locale, subscription_id, cycle_no,
                                placed_at, placed_by)
                            VALUES ('C-%d-%d', 'PENDING', %d, 'buyer@example.com', 'ko', %d, %d, now(), 'system')"""
                            .formatted(cycleNo, amount, amount, subscription, cycleNo));
        }

        private void consent(int cycleNo, long amount, String status, String respondedAt) {
            long change = insert(
                    """
                            INSERT INTO kasl.commerce_price_change (kind, new_amount, effective_on, no_consent_action, announced_at)
                            VALUES ('ANNOUNCED', %d, '2026-02-01', 'END', now())"""
                            .formatted(amount));
            insert("""
                    INSERT INTO kasl.commerce_price_change_consent (price_change_id, subscription_id, applies_cycle_no, applies_on,
                        old_amount, new_amount, status, message_key, text_hash, locale, responded_at)
                    VALUES (%d, %d, %d, '2026-02-01', 1000, %d, '%s', 'k', 'h', 'ko', %s)"""
                    .formatted(change, subscription, cycleNo, amount, status, respondedAt));
        }

        @Test
        @DisplayName("같은 회차의 주문은 하나이고, 연결한 회차는 변경할 수 없다")
        void insert_sameCycleTwice_isRejected() {
            // Given
            String first = cycle(2, 1_000);

            // When & Then
            assertThat(first).isEqualTo("성공");
            assertThat(cycle(2, 900)).isEqualTo(UNIQUE);
            assertThat(execute("UPDATE kasl.commerce_order SET cycle_no = 3 WHERE cycle_no = 2")).isEqualTo(RESTRICTED);
        }

        @Test
        @DisplayName("구매자가 동의하지 않은 금액으로 올린 회차는 만들 수 없다. 응답 전, 거절, 다른 금액도 같다")
        void insert_raisedWithoutConsent_isRejected() {
            // Given
            consent(2, 1_500, "PENDING", "NULL");

            // When & Then
            assertThat(cycle(2, 1_500)).as("응답 전")
                    .isEqualTo(CHECK);
            respond("DECLINED", "2026-01-20T00:00:00+09:00");
            assertThat(cycle(2, 1_500)).as("거절")
                    .isEqualTo(CHECK);
            respond("CONSENTED", "2026-01-02T00:00:00+09:00");
            assertThat(cycle(2, 1_600)).as("동의한 금액보다 큼")
                    .isEqualTo(CHECK);
            assertThat(cycle(2, 1_500)).as("30일 안의 동의")
                    .isEqualTo("성공");
        }

        private void respond(String status, String at) {
            assertThat(
                    execute("UPDATE kasl.commerce_price_change_consent SET status = '" + status + "', responded_at = '"
                            + at + "'"))
                    .isEqualTo("성공");
        }

        @Test
        @DisplayName("인상한 금액으로 결제하는 날의 30일보다 앞선 동의로는 회차를 만들 수 없다")
        void insert_consentTooEarly_isRejected() {
            // Given
            consent(2, 1_500, "CONSENTED", "'2026-01-01T23:59:59+09:00'");

            // When & Then
            assertThat(cycle(2, 1_500)).isEqualTo(CHECK);
        }

        @Test
        @DisplayName("예고한 금액과 동의한 기록은 변경하거나 삭제할 수 없고, 동의한 금액보다 큰 회차는 만들 수 없다")
        void update_announcedOrConsented_isRejected() {
            // Given
            consent(2, 1_500, "PENDING", "NULL");
            respond("CONSENTED", "2026-01-20T00:00:00+09:00");

            // When & Then
            assertThat(execute("UPDATE kasl.commerce_price_change SET new_amount = 9000")).isEqualTo(RESTRICTED);
            assertThat(execute("DELETE FROM kasl.commerce_price_change")).isEqualTo(RESTRICTED);
            for (String change : List.of("new_amount = 9000", "old_amount = 1", "status = 'LAPSED'", "text_hash = 'x'",
                    "applies_on = '2026-02-10'")) {
                assertThat(execute("UPDATE kasl.commerce_price_change_consent SET " + change)).as(change)
                        .isEqualTo(RESTRICTED);
            }
            assertThat(cycle(2, 9_000)).isEqualTo(CHECK);
            assertThat(cycle(2, 1_500)).isEqualTo("성공");
        }

        @Test
        @DisplayName("정기 결제에 연결하기 전의 결제 수단은 주문마다 하나이고, 폐기하면 식별값과 표시용 이름을 모두 비운다")
        void insert_credentialBeforeSubscription_isOnePerOrder() {
            // Given
            String credential = """
                    INSERT INTO kasl.commerce_payment_credential (provider, owner_order_id, enroll_ref, status, sealed_value,
                        display_label, created_at)
                    SELECT 'test', first_order_id, gen_random_uuid()::text, 'ACTIVE', 'sealed', '카드 0000', now()
                      FROM kasl.commerce_subscription""";
            String revoke = "UPDATE kasl.commerce_payment_credential SET status = 'REVOKED', revoked_at = now(), sealed_value = NULL";

            // When & Then
            assertThat(execute(credential)).isEqualTo("성공");
            assertThat(execute(credential)).isEqualTo(UNIQUE);
            assertThat(execute(revoke)).as("표시용 이름이 남음")
                    .isEqualTo(CHECK);
            assertThat(execute(revoke + ", display_label = NULL")).isEqualTo("성공");
            assertThat(execute(credential)).isEqualTo("성공");
        }

        @Test
        @DisplayName("정기 결제마다 결제에 사용하는 결제 수단은 하나이고, 폐기를 요청하면 새 것으로 변경할 수 있다")
        void insert_secondActiveCredential_isRejected() {
            // Given
            String credential = """
                    INSERT INTO kasl.commerce_payment_credential (provider, owner_order_id, subscription_id, enroll_ref, status,
                        sealed_value, created_at, activated_at)
                    SELECT 'test', first_order_id, id, gen_random_uuid()::text, 'ACTIVE', 'sealed', now(), now()
                      FROM kasl.commerce_subscription""";
            String first = execute(credential);

            // When
            String second = execute(credential);
            execute("UPDATE kasl.commerce_payment_credential SET revoke_requested_at = now()");
            String afterRevoke = execute(credential);

            // Then
            assertThat(List.of(first, second, afterRevoke)).containsExactly("성공", UNIQUE, "성공");
        }
    }
}
