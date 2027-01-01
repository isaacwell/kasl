package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.WithdrawalAcceptance;
import dev.isaacwell.kasl.commerce.WithdrawalChannel;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.WithdrawalRejection;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.WithdrawalRequest;
import dev.isaacwell.kasl.commerce.WithdrawalStatus;
import dev.isaacwell.kasl.commerce.internal.OrderNotices;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionRecords;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.MyRefundCorrection;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalFilter;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 청약철회의 조회와 저장. */
public class WithdrawalStore {

    /** 아직 전달하지 못한 신청이나 신청 취소. */
    private static final String UNDELIVERED = """
            (w.request_notified_at IS NULL OR (w.status = 'CANCELLED_BY_BUYER' AND w.cancel_notified_at IS NULL))""";

    private final JdbcClient jdbcClient;

    private final OrderStore orders;

    /**
     * @param jdbcClient
     *            DB
     * @param orders
     *            주문
     */
    public WithdrawalStore(JdbcClient jdbcClient, OrderStore orders) {
        this.jdbcClient = jdbcClient;
        this.orders = orders;
    }

    /**
     * 주문의 결제 금액.
     *
     * @param paidWon
     *            결제한 금액
     * @param refundedWon
     *            환급한 금액
     * @param pendingWon
     *            요청하고 있는 환급의 금액
     */
    public record Paid(long paidWon, long refundedWon, long pendingWon) {

        /** 더 환급할 수 있는 금액. */
        public long remainingWon() {
            return paidWon - refundedWon - pendingWon;
        }
    }

    /**
     * 처리가 끝나지 않은 청약철회의 수.
     *
     * @param requested
     *            수락하거나 거절하지 않았는지
     * @param dueOn
     *            환급 기한. 물건을 돌려받지 않아 기한이 시작하지 않았으면 {@code null}
     */
    public record OpenCount(boolean requested, @Nullable LocalDate dueOn, int count) {
    }

    long insert(WithdrawalRequest request, Map<StoredOrder.Line, Integer> items, LocalDate declaredOn,
            @Nullable LocalDate dueOn, String registeredBy, Instant now) {
        long id = jdbcClient.sql("""
                INSERT INTO kasl.commerce_withdrawal (order_id, ground, detail, channel, registered_by, declared_on,
                    known_on, received_at, status, refund_due_on, contact_name, contact_email)
                VALUES (:order, :ground, :detail, :channel, :by, :declared, :known, :now, 'REQUESTED', :due, :name,
                    :email)
                RETURNING id
                """)
                .param("order", request.orderId())
                .param("ground", request.ground()
                        .name())
                .param("detail", request.detail())
                .param("channel", request.channel()
                        .name())
                .param("by", registeredBy)
                .param("declared", declaredOn)
                .param("known", request.ground() == WithdrawalGround.NOT_AS_AGREED ? request.knownOn() : null)
                .param("now", Rows.timestamp(now))
                .param("due", dueOn)
                .param("name", request.contactName())
                .param("email", request.contactEmail())
                .query(Long.class)
                .single();
        items.forEach((line, quantity) -> jdbcClient.sql("""
                INSERT INTO kasl.commerce_withdrawal_item (withdrawal_id, line_id, quantity)
                VALUES (:id, :line, :quantity)
                """)
                .param("id", id)
                .param("line", line.lineId())
                .param("quantity", quantity)
                .update());
        return id;
    }

    /** 청약철회 하나. */
    public Optional<StoredWithdrawal> find(long id) {
        return orderOf(id).flatMap(orderId -> load(orders.require(orderId)).stream()
                .filter(withdrawal -> withdrawal.id() == id)
                .findFirst());
    }

    /** 청약철회 하나. 없으면 404다. */
    public StoredWithdrawal require(long id) {
        return find(id).orElseThrow(NotFoundException::new);
    }

    /** 주문을 잠그고 청약철회를 조회한다. 청약철회를 변경하는 모든 처리는 주문을 먼저 잠그므로 순서가 정해진다. */
    StoredWithdrawal lock(long id) {
        orders.lock(orderOf(id).orElseThrow(NotFoundException::new));
        return require(id);
    }

    private Optional<Long> orderOf(long id) {
        return jdbcClient.sql("SELECT order_id FROM kasl.commerce_withdrawal WHERE id = :id")
                .param("id", id)
                .query(Rows::id)
                .optional();
    }

    /** 주문의 청약철회. 최근 것이 먼저다. */
    public List<StoredWithdrawal> load(StoredOrder order) {
        Map<Long, List<StoredWithdrawal.Item>> items = items(order);
        return jdbcClient.sql("SELECT * FROM kasl.commerce_withdrawal WHERE order_id = :order ORDER BY id DESC")
                .param("order", order.id())
                .query((result, rowNumber) -> withdrawal(result, order, items))
                .list();
    }

    private Map<Long, List<StoredWithdrawal.Item>> items(StoredOrder order) {
        Map<Long, StoredOrder.Line> lines = order.lines()
                .stream()
                .collect(Collectors.toMap(StoredOrder.Line::lineId, line -> line));
        return jdbcClient.sql("""
                SELECT i.* FROM kasl.commerce_withdrawal_item i
                  JOIN kasl.commerce_order_line l ON l.id = i.line_id
                 WHERE l.order_id = :order ORDER BY i.withdrawal_id, l.seq
                """)
                .param("order", order.id())
                .query((result, rowNumber) -> Map.entry(result.getLong("withdrawal_id"), item(result, Objects
                        .requireNonNull(lines.get(result.getLong("line_id"))))))
                .list()
                .stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors
                        .toList())));
    }

    private static StoredWithdrawal.Item item(ResultSet result, StoredOrder.Line line) throws SQLException {
        return new StoredWithdrawal.Item(line, result.getInt("quantity"), Rows.optionalInt(result,
                "accepted_quantity"), Rows.optionalEnum(result, "reject_basis", WithdrawalRejectionBasis.class),
                result.getString("reject_reason"), Rows.optionalEnum(result, "reject_ordinary_basis",
                        WithdrawalRejectionBasis.class),
                result.getString("reject_ordinary_reason"));
    }

    /** 관리자의 목록. 처리하지 않은 신청은 환급 기한이 가까운 것이 먼저고, 그 밖에는 최근 것이 먼저다. */
    PageResponse<StoredWithdrawal> list(WithdrawalFilter filter, @Nullable String query, PageRequestParams page) {
        String condition = switch (filter) {
            case ALL -> "true";
            case REQUESTED -> "w.status = 'REQUESTED'";
            case REFUNDING -> "w.status = 'ACCEPTED' AND w.closed_at IS NULL";
            case DELIVERY_FAILED -> "w.followup_failed_at IS NOT NULL AND " + UNDELIVERED;
        };
        String from = " FROM kasl.commerce_withdrawal w JOIN kasl.commerce_order o ON o.id = w.order_id WHERE "
                + condition
                + " AND (CAST(:pattern AS text) IS NULL OR o.order_number ILIKE :pattern ESCAPE '\\')";
        String pattern = SearchPattern.contains(query)
                .orElse(null);
        long total = jdbcClient.sql("SELECT count(*)" + from)
                .param("pattern", pattern)
                .query(Long.class)
                .single();
        String order = filter == WithdrawalFilter.REQUESTED || filter == WithdrawalFilter.REFUNDING
                ? " ORDER BY w.refund_due_on NULLS LAST, w.id"
                : " ORDER BY w.id DESC";
        List<Long> ids = jdbcClient.sql("SELECT w.id" + from + order + " LIMIT :limit OFFSET :offset")
                .param("pattern", pattern)
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(Rows::id)
                .list();
        return PageResponse.of(ids.stream()
                .map(this::require)
                .toList(), page, total);
    }

    /** 결제한 금액과 환급한 금액. */
    Paid paid(long orderId) {
        return jdbcClient.sql("""
                SELECT coalesce(sum(amount), 0)::bigint AS paid, coalesce(sum(refunded_amount), 0)::bigint AS refunded,
                       coalesce(sum(refund_pending_amount), 0)::bigint AS pending
                  FROM kasl.commerce_payment WHERE order_id = :order AND status = 'PAID'
                """)
                .param("order", orderId)
                .query((result, rowNumber) -> new Paid(result.getLong("paid"), result.getLong("refunded"), result
                        .getLong("pending")))
                .single();
    }

    /**
     * 구매자가 받은 계약 내용을 적은 문서. 주소가 없는 문서를 보낸 뒤 주소를 추가해 다시 작성했으면 주소가 있는 문서다. 기간은 그 문서를 받은 때부터 계산한다(전자상거래법 제17조 제1항 제2호).
     */
    WithdrawalPeriods.Document document(long orderId) {
        return jdbcClient.sql("""
                SELECT sent_at, seller_address_included FROM kasl.commerce_contract_document
                 WHERE order_id = :order ORDER BY id DESC LIMIT 1
                """)
                .param("order", orderId)
                .query((result, rowNumber) -> new WithdrawalPeriods.Document(Rows.optionalInstant(result, "sent_at"),
                        result.getBoolean("seller_address_included")))
                .optional()
                .orElse(WithdrawalPeriods.Document.NONE);
    }

    /** 청약철회를 할 수 없다는 데 구매자가 동의한 주문 제작 상품. */
    Set<Long> agreedLines(long orderId) {
        return new HashSet<>(jdbcClient.sql("""
                SELECT line_id FROM kasl.commerce_order_confirmation
                 WHERE order_id = :order AND item = :item AND line_id IS NOT NULL
                """)
                .param("order", orderId)
                .param("item", OrderNotices.MADE_TO_ORDER)
                .query(Rows::id)
                .list());
    }

    /**
     * 상품 하나를 처리한 결과.
     *
     * @param accepted
     *            수락한 수량
     * @param rejection
     *            나머지를 거절한 근거와 이유. 모두 수락했으면 {@code null}
     * @param ordinary
     *            일반 청약철회도 할 수 없는 근거. AS_AGREED로 거절했을 때만 있다
     */
    record Outcome(StoredWithdrawal.Item item, int accepted, @Nullable WithdrawalRejection rejection,
            WithdrawalRules.@Nullable Ordinary ordinary) {
    }

    void accept(long id, List<Outcome> outcomes, WithdrawalAcceptance acceptance, WithdrawalGround acceptedGround,
            boolean shortfall, @Nullable LocalDate dueOn, String decidedBy, Instant now) {
        RefundShortfallBasis basis = shortfall ? acceptance.shortfallBasis() : null;
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal
                   SET status = 'ACCEPTED', accepted_refund_amount = :amount, accepted_ground = :ground,
                       accepted_ground_reason = :groundReason, shortfall_basis = :basis, shortfall_reason = :reason,
                       refund_due_on = :due, decided_by = :by, decided_at = :now
                 WHERE id = :id
                """)
                .param("id", id)
                .param("amount", acceptance.refundWon())
                .param("ground", acceptedGround.name())
                .param("groundReason", acceptance.asChangeOfMindReason())
                .param("basis", basis == null ? null : basis.name())
                .param("reason", shortfall ? acceptance.shortfallReason() : null)
                .param("due", dueOn)
                .param("by", decidedBy)
                .param("now", Rows.timestamp(now))
                .update();
        decide(id, outcomes);
        for (Outcome outcome : outcomes) {
            if (outcome.accepted() > 0) {
                orders.addWithdrawn(outcome.item()
                        .line()
                        .lineId(), outcome.accepted());
            }
        }
    }

    void reject(long id, List<Outcome> outcomes, String decidedBy, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal SET status = 'REJECTED', decided_by = :by, decided_at = :now
                 WHERE id = :id
                """)
                .param("id", id)
                .param("by", decidedBy)
                .param("now", Rows.timestamp(now))
                .update();
        decide(id, outcomes);
    }

    private void decide(long id, List<Outcome> outcomes) {
        for (Outcome outcome : outcomes) {
            WithdrawalRejection rejection = outcome.rejection();
            WithdrawalRules.Ordinary ordinary = outcome.ordinary();
            jdbcClient.sql("""
                    UPDATE kasl.commerce_withdrawal_item
                       SET accepted_quantity = :accepted, reject_basis = :basis, reject_reason = :reason,
                           reject_ordinary_basis = :ordinaryBasis, reject_ordinary_reason = :ordinaryReason
                     WHERE withdrawal_id = :id AND line_id = :line
                    """)
                    .param("id", id)
                    .param("line", outcome.item()
                            .line()
                            .lineId())
                    .param("accepted", outcome.accepted())
                    .param("basis", rejection == null
                            ? null
                            : rejection.basis()
                                    .name())
                    .param("reason", rejection == null ? null : rejection.reason())
                    .param("ordinaryBasis", ordinary == null
                            ? null
                            : ordinary.basis()
                                    .name())
                    .param("ordinaryReason", ordinary == null ? null : ordinary.reason())
                    .update();
        }
    }

    /**
     * 청약철회가 진행된 만큼 주문의 상태를 변경한다: 모든 상품의 모든 수량이 철회되고 환급이 끝났으면 계약이 해소되었고, 철회하지 않은 상품의 공급이 모두 끝났으면 주문이 끝났다. 주문을 잠그고 호출한다.
     */
    void settleOrder(long orderId, Instant now) {
        StoredOrder order = orders.require(orderId);
        if (order.status() != OrderStatus.CONFIRMED && order.status() != OrderStatus.COMPLETED) {
            return;
        }
        if (order.fullyWithdrawn()) {
            if (load(order).stream()
                    .noneMatch(StoredWithdrawal::refunding)) {
                orders.markCancelled(orderId, now);
            }
        } else if (order.status() == OrderStatus.CONFIRMED) {
            order.supplyFinishedAt()
                    .ifPresent(last -> orders.markCompleted(orderId, last));
        }
    }

    void cancel(long id, String cancelledBy, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal
                   SET status = 'CANCELLED_BY_BUYER', decided_by = :by, decided_at = :now, followup_failures = 0
                 WHERE id = :id
                """)
                .param("id", id)
                .param("by", cancelledBy)
                .param("now", Rows.timestamp(now))
                .update();
    }

    void returned(long id, LocalDate returnedOn, @Nullable LocalDate dueOn) {
        jdbcClient
                .sql("UPDATE kasl.commerce_withdrawal SET returned_on = :returned, refund_due_on = :due WHERE id = :id")
                .param("id", id)
                .param("returned", returnedOn)
                .param("due", dueOn)
                .update();
    }

    /** 이 청약철회의 끝나지 않은 환급에 다시 계산한 기한과 지연배상금을 기록한다. 끝난 환급은 그때 지급한 내용이므로 변경하지 않는다. */
    void rescheduleRefunds(long id, RefundDeadlines.Due due, LocalDate today) {
        record Unfinished(long id, long amountWon, RefundDue due) {
        }

        List<Unfinished> refunds = jdbcClient.sql("""
                SELECT id, amount, goods_amount FROM kasl.commerce_refund
                 WHERE withdrawal_id = :id AND status <> 'SUCCEEDED' AND corrected_at IS NULL
                 ORDER BY id FOR UPDATE
                """)
                .param("id", id)
                .query((result, rowNumber) -> new Unfinished(result.getLong("id"), result.getLong("amount"),
                        new RefundDue(due.dueOn(), result.getLong("goods_amount"), due.goodsDueOn())))
                .list();
        for (Unfinished refund : refunds) {
            jdbcClient.sql("""
                    UPDATE kasl.commerce_refund SET due_on = :due, goods_due_on = :goodsDue, delay_interest = :interest
                     WHERE id = :id
                    """)
                    .param("id", refund.id())
                    .param("due", refund.due()
                            .dueOn())
                    .param("goodsDue", refund.due()
                            .goodsDueOn())
                    .param("interest", refund.due()
                            .interest(refund.amountWon(), today))
                    .update();
        }
    }

    /**
     * 실패한 환급의 금액을 정정했으므로 수락한 환급액을 정정한 총액으로 변경한다.
     *
     * @param basis
     *            새로 기록할 공제의 근거. 변경하지 않으면 {@code null}
     */
    void correct(long id, long totalWon, @Nullable RefundShortfallBasis basis, String reason) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal
                   SET accepted_refund_amount = :amount, shortfall_basis = coalesce(:basis, shortfall_basis),
                       shortfall_reason = CASE WHEN CAST(:basis AS text) IS NULL THEN shortfall_reason ELSE :reason END
                 WHERE id = :id
                """)
                .param("id", id)
                .param("amount", totalWon)
                .param("basis", basis == null ? null : basis.name())
                .param("reason", reason)
                .update();
    }

    void close(long id, Instant at) {
        jdbcClient.sql("UPDATE kasl.commerce_withdrawal SET closed_at = :at WHERE id = :id AND closed_at IS NULL")
                .param("id", id)
                .param("at", Rows.timestamp(at))
                .update();
    }

    void markRequestNotified(long id, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal
                   SET request_notified_at = :now, followup_failures = 0, followup_failed_at = NULL,
                       followup_error = NULL
                 WHERE id = :id
                """)
                .param("id", id)
                .param("now", Rows.timestamp(now))
                .update();
    }

    void markCancelNotified(long id, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal
                   SET cancel_notified_at = :now, followup_failures = 0, followup_failed_at = NULL,
                       followup_error = NULL
                 WHERE id = :id
                """)
                .param("id", id)
                .param("now", Rows.timestamp(now))
                .update();
    }

    void recordDeliveryFailure(long id, String error, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal w
                   SET followup_failures = followup_failures + 1, followup_failed_at = :now, followup_error = :error
                 WHERE id = :id AND\s""" + UNDELIVERED)
                .param("id", id)
                .param("error", error)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 다시 전달할 것. 실패할 때마다 간격을 두 배로 늘린다(6시간까지). 전달하기 전에 서버가 종료된 것은 접수하고 1분이 지나면 전달한다. */
    List<Long> findUndelivered(Instant now, int limit) {
        return jdbcClient.sql("""
                SELECT w.id FROM kasl.commerce_withdrawal w
                 WHERE\s""" + UNDELIVERED + """

                   AND coalesce(w.followup_failed_at
                           + least(interval '6 hours', interval '1 minute' * power(2, least(w.followup_failures, 10))),
                           greatest(w.received_at, w.decided_at) + interval '1 minute') <= :now
                 ORDER BY w.id LIMIT :limit
                """)
                .param("now", Rows.timestamp(now))
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /** 전달하지 못한 청약철회의 수. */
    int countDeliveryFailed() {
        return jdbcClient
                .sql("SELECT count(*) FROM kasl.commerce_withdrawal w WHERE w.followup_failed_at IS NOT NULL AND "
                        + UNDELIVERED)
                .query(Integer.class)
                .single();
    }

    /** 처리가 끝나지 않은 청약철회를 환급 기한마다 센다. */
    List<OpenCount> countOpen() {
        return jdbcClient.sql("""
                SELECT status = 'REQUESTED' AS requested, refund_due_on, count(*) AS count
                  FROM kasl.commerce_withdrawal
                 WHERE status = 'REQUESTED' OR (status = 'ACCEPTED' AND closed_at IS NULL)
                 GROUP BY 1, 2
                """)
                .query((result, rowNumber) -> new OpenCount(result.getBoolean("requested"), Rows.optionalDate(result,
                        "refund_due_on"), result.getInt("count")))
                .list();
    }

    /** 확인하고 그날까지 공급의 완료를 기록하지 않은 주문의 수. 모든 상품을 철회한 주문은 공급할 것이 없다. */
    int countUnsupplied(Instant confirmedBefore) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.commerce_order o WHERE status = 'CONFIRMED' AND confirmed_at < :before
                   AND EXISTS (SELECT 1 FROM kasl.commerce_order_line l
                                WHERE l.order_id = o.id AND l.quantity > l.withdrawn_quantity)
                """)
                .param("before", Rows.timestamp(confirmedBefore))
                .query(Integer.class)
                .single();
    }

    /** 이 청약철회로 끝난 환급의 합계. 실패한 환급을 대신한 환급은 청약철회의 번호를 이어받는다. 같은 주문의 다른 환급은 포함하지 않는다. */
    long refundedSince(StoredWithdrawal withdrawal) {
        return jdbcClient.sql("""
                SELECT coalesce(sum(amount), 0)::bigint FROM kasl.commerce_refund
                 WHERE withdrawal_id = :id AND status = 'SUCCEEDED'
                """)
                .param("id", withdrawal.id())
                .query(Long.class)
                .single();
    }

    /** 환급한 금액이 환급하기로 한 금액 이상인 청약철회를 끝내고 주문의 상태를 변경한다. 주문을 잠그고 호출한다. */
    void closeRefunded(StoredOrder order, Instant now) {
        for (StoredWithdrawal withdrawal : load(order)) {
            if (withdrawal.refunding() && refundedSince(withdrawal) >= withdrawal.acceptedRefundWon()
                    .orElse(0L)) {
                close(withdrawal.id(), now);
            }
        }
        settleOrder(order.id(), now);
    }

    /**
     * 구매자에게 알릴 환급의 금액. 업체의 관리 화면에서 한 환급 한 건을 여러 행으로 나누어 기록했으면 나누기 전의 합계다.
     *
     * @param delayInterestWon
     *            확정된 지연배상금. 없으면 0
     * @param divided
     *            여러 행으로 나누어 기록했는지
     * @param notified
     *            같은 환급의 다른 행을 반영하면서 이미 알렸는지
     */
    record RefundNotice(long amountWon, long delayInterestWon, boolean divided, boolean notified) {
    }

    /** 끝난 환급을 구매자에게 알릴 내용. 주문을 잠그고 호출한다. */
    RefundNotice notice(long refundId) {
        return jdbcClient.sql("""
                SELECT sum(s.amount)::bigint AS amount, coalesce(sum(s.delay_interest), 0)::bigint AS interest,
                       count(*) > 1 AS divided, bool_or(s.id <> r.id AND s.applied_at IS NOT NULL) AS notified
                  FROM kasl.commerce_refund r
                  JOIN kasl.commerce_refund s ON s.payment_id = r.payment_id
                       AND coalesce(s.provider_first_id, s.id) = coalesce(r.provider_first_id, r.id)
                 WHERE r.id = :id
                """)
                .param("id", refundId)
                .query((result, rowNumber) -> new RefundNotice(result.getLong("amount"), result.getLong("interest"),
                        result.getBoolean("divided"), result.getBoolean("notified")))
                .single();
    }

    /** 이 청약철회의 환급 금액을 정정한 기록. */
    List<MyRefundCorrection> corrections(StoredWithdrawal withdrawal) {
        return RefundCorrectionRecords.find(jdbcClient, withdrawal.order()
                .id(), withdrawal.id());
    }

    private static StoredWithdrawal withdrawal(ResultSet result, StoredOrder order,
            Map<Long, List<StoredWithdrawal.Item>> items) throws SQLException {
        return new StoredWithdrawal(result.getLong("id"), order, WithdrawalGround.valueOf(result.getString("ground")),
                result.getString("detail"), WithdrawalChannel.valueOf(result.getString("channel")), result.getString(
                        "registered_by"),
                result.getObject("declared_on", LocalDate.class), Rows.optionalDate(result, "known_on"), Rows.instant(
                        result, "received_at"),
                WithdrawalStatus.valueOf(result.getString("status")), List.copyOf(items.getOrDefault(result.getLong(
                        "id"), List.of())),
                Rows.optionalDate(
                        result, "returned_on"),
                Rows.optionalDate(result, "refund_due_on"), new StoredWithdrawal.Decision(Rows.optionalLong(result,
                        "accepted_refund_amount"), Rows.optionalEnum(result, "accepted_ground", WithdrawalGround.class),
                        result.getString("accepted_ground_reason"), Rows.optionalEnum(result, "shortfall_basis",
                                RefundShortfallBasis.class),
                        result.getString("shortfall_reason"), result.getString("decided_by"),
                        Rows.optionalInstant(result,
                                "decided_at")),
                Rows.optionalInstant(result, "closed_at"), new StoredWithdrawal.Contact(result.getString(
                        "contact_name"), result.getString("contact_email")),
                new StoredWithdrawal.Delivery(Rows
                        .optionalInstant(result, "request_notified_at"),
                        Rows.optionalInstant(result,
                                "cancel_notified_at"),
                        result.getInt("followup_failures"), Rows.optionalInstant(
                                result, "followup_failed_at"),
                        result.getString("followup_error")));
    }
}
