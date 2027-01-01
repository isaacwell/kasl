package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.commerce.internal.OrderMembers;
import dev.isaacwell.kasl.commerce.internal.OrderNumbers;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회차 주문. 첫 주문의 상품을 복사하고 금액과 제공 기간만 이번 회차의 값으로 저장한다. 구매자의 확인 단계가 없다: 첫 주문에서 확인한 조건의 이행이다.
 */
class CycleOrders {

    /** 상품의 금액과 회차의 금액이 다를 때 그 차이를 표시하는 비용이나 할인의 이름. */
    static final String ADJUSTMENT = "kasl.commerce.charge.recurring-adjustment";

    private static final int NUMBER_ATTEMPTS = 5;

    private final JdbcClient jdbcClient;

    private final OrderStore orders;

    private final OrderNumbers numbers;

    private final Supplier<@Nullable OrderMembers> members;

    private final MessageSource messages;

    CycleOrders(JdbcClient jdbcClient, OrderStore orders, OrderNumbers numbers,
            Supplier<@Nullable OrderMembers> members, MessageSource messages) {
        this.jdbcClient = jdbcClient;
        this.orders = orders;
        this.numbers = numbers;
        this.members = members;
        this.messages = messages;
    }

    /**
     * 회차 주문을 만든다. 정기 결제를 잠근 트랜잭션에서 호출한다. 구매자가 동의하지 않은 인상이면 DB가 거부한다.
     *
     * <p>
     * 이용약관은 회차를 결제할 때의 버전이 아니라 첫 주문의 버전을 적용한다. 첫 주문부터 마지막 회차까지는 하나의 계속되는 계약이고 구매자는 회차마다 새로 주문하지 않는다. 이용약관의 기본 문구도 "주문한
     * 뒤에 바뀐 약관은 구매자가 동의한 경우에만 그 주문에 적용합니다"라고 정한다. 회원이 변경된 약관에 다시 동의한 기록은 사이트의 이용에 대한 것이라, 이미 체결한 정기 결제의 조건을 변경하는 동의로
     * 처리하지 않는다. 금액을 변경하는 동의도 금액에만 적용된다.
     *
     * @param address
     *            구매자의 전자우편주소와 언어
     * @return 만들고 잠근 주문
     */
    StoredOrder insert(StoredSubscription subscription, int cycleNo, long amountWon, BuyerAddress address,
            Instant now) {
        StoredOrder first = orders.require(subscription.firstOrderId());
        long orderId = insertHeader(first, subscription.id(), cycleNo, amountWon, address, now);
        insertLines(orderId, first, amountWon, subscription.periods()
                .of(cycleNo), address);
        Long memberId = subscription.memberIdOrNull();
        OrderMembers links = members.get();
        if (memberId != null && links != null) {
            links.link(orderId, memberId);
        }
        return orders.lock(orderId);
    }

    private long insertHeader(StoredOrder first, long subscriptionId, int cycleNo, long amountWon,
            BuyerAddress address, Instant now) {
        for (int attempt = 0; attempt < NUMBER_ATTEMPTS; attempt++) {
            Optional<Long> inserted = jdbcClient
                    .sql("""
                            INSERT INTO kasl.commerce_order (order_number, status, total_amount, buyer_name, buyer_email,
                                buyer_phone, locale, site_reference, subscription_id, cycle_no, placed_at, placed_by,
                                terms_version, terms_effective_from)
                            SELECT :number, 'PENDING', :total, buyer_name, :email, buyer_phone, :locale, site_reference,
                                   :subscription, :cycle, :now, 'system', terms_version, terms_effective_from
                              FROM kasl.commerce_order WHERE id = :first
                            ON CONFLICT (order_number) DO NOTHING RETURNING id
                            """)
                    .param("number", numbers.order(now))
                    .param("total", amountWon)
                    .param("email", address.email())
                    .param("locale", address.locale()
                            .toLanguageTag())
                    .param("subscription", subscriptionId)
                    .param("cycle", cycleNo)
                    .param("now", Rows.timestamp(now))
                    .param("first", first.id())
                    .query(Rows::id)
                    .optional();
            if (inserted.isPresent()) {
                return inserted.get();
            }
        }
        throw new IllegalStateException("회차 주문의 번호를 만들지 못했습니다: 정기 결제 " + subscriptionId);
    }

    /**
     * 상품의 금액이 회차의 금액이 되게 저장한다. 첫 주문과 금액이 같으면 비용과 할인까지 그대로 복사하고, 상품이 하나이면 단가를 변경한다. 그 밖에는 차이를 비용이나 할인으로 표시한다.
     */
    private void insertLines(long orderId, StoredOrder first, long amountWon, CyclePeriods.Period period,
            BuyerAddress address) {
        boolean same = first.totalWon() == amountWon;
        StoredOrder.Line only = first.lines()
                .size() == 1
                        ? first.lines()
                                .getFirst()
                        : null;
        Long unitPrice = !same && only != null && amountWon % only.quantity() == 0
                ? Long.valueOf(amountWon / only.quantity())
                : null;
        jdbcClient
                .sql("""
                        INSERT INTO kasl.commerce_order_line (order_id, seq, sales_kind, name, option_text, quantity, unit_amount,
                            site_item_reference, supply_terms, info, withdrawal_rule, withdrawal_limit, withdrawal_notice_key,
                            withdrawal_harm_key, trial_method, withdrawal_days)
                        SELECT :order, seq, sales_kind, name, option_text, quantity, coalesce(CAST(:unit AS bigint), unit_amount),
                               site_item_reference, :period, info, withdrawal_rule, withdrawal_limit, withdrawal_notice_key,
                               withdrawal_harm_key, trial_method, withdrawal_days
                          FROM kasl.commerce_order_line WHERE order_id = :first
                        """)
                .param("order", orderId)
                .param("unit", unitPrice)
                .param("period", messages.getMessage("kasl.commerce.subscription.period", new Object[]{
                        KstTime.formatDate(period.start(), address.locale()),
                        KstTime.formatDate(period.end(), address.locale())},
                        address.locale()))
                .param("first", first.id())
                .update();
        if (same) {
            jdbcClient.sql("""
                    INSERT INTO kasl.commerce_order_charge (order_id, seq, kind, label_key, amount)
                    SELECT :order, seq, kind, label_key, amount FROM kasl.commerce_order_charge WHERE order_id = :first
                    """)
                    .param("order", orderId)
                    .param("first", first.id())
                    .update();
            return;
        }
        long lines = unitPrice != null
                ? amountWon
                : first.lines()
                        .stream()
                        .mapToLong(StoredOrder.Line::amountWon)
                        .sum();
        if (lines != amountWon) {
            jdbcClient.sql("""
                    INSERT INTO kasl.commerce_order_charge (order_id, seq, kind, label_key, amount)
                    VALUES (:order, 1, :kind, :label, :amount)
                    """)
                    .param("order", orderId)
                    .param("kind", lines > amountWon ? "DISCOUNT" : "EXTRA")
                    .param("label", ADJUSTMENT)
                    .param("amount", Math.abs(lines - amountWon))
                    .update();
        }
    }

    /**
     * 공급의 시작과 끝을 기간의 시작일과 종료일로 기록하고, 끝났으면 주문을 끝낸다. 사이트가 먼저 기록한 값은 변경하지 않는다. 주문을 잠근 트랜잭션에서 호출한다.
     */
    void recordSupply(StoredSubscription subscription, StoredOrder order, Instant now) {
        Integer cycleNo = order.cycleNoOrNull();
        if (cycleNo == null) {
            return;
        }
        CyclePeriods.Period period = subscription.periods()
                .of(cycleNo);
        LocalDate today = KstTime.toDate(now);
        Instant endedAt = subscription.endedAtOrNull();
        boolean over = endedAt != null || period.end()
                .isBefore(today);
        if (!over && period.start()
                .isAfter(today)) {
            return;
        }
        Instant confirmedAt = order.confirmedAtOrNull();
        Instant start = KstTime.startOfDay(period.start());
        if (cycleNo == 1 && confirmedAt != null && confirmedAt.isAfter(start)) {
            start = confirmedAt;
        }
        Instant end = KstTime.startOfDay(period.end()
                .plusDays(1));
        if (endedAt != null && endedAt.isBefore(end)) {
            end = endedAt;
        }
        Instant completed = start;
        for (StoredOrder.Line line : order.lines()) {
            Instant started = line.supplyStartedAtOrNull() == null ? start : line.supplyStartedAtOrNull();
            Instant supplied = line.suppliedAtOrNull();
            if (over && supplied == null) {
                supplied = end.isBefore(started) ? started : end;
            }
            orders.markSupply(line.lineId(), started, supplied);
            if (supplied != null && supplied.isAfter(completed)) {
                completed = supplied;
            }
        }
        if (over) {
            orders.markCompleted(order.id(), completed);
        }
    }
}
