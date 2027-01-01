package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.Buyer;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.OrderCharge;
import dev.isaacwell.kasl.commerce.OrderChargeKind;
import dev.isaacwell.kasl.commerce.OrderLine;
import dev.isaacwell.kasl.commerce.OrderLineInfo;
import dev.isaacwell.kasl.commerce.OrderRequest;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.OrderSubject;
import dev.isaacwell.kasl.commerce.Recipient;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.ReturnCost;
import dev.isaacwell.kasl.commerce.TrialMethod;
import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.commerce.WithdrawalLimit;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.legal.SalesKind;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * 주문의 저장과 조회. 상태를 변경하는 메소드는 주문 행을 잠근 트랜잭션({@link #lock})에서 호출한다.
 *
 * <p>
 * 잠금의 순서는 주문 → 결제 → 환급이다.
 */
public class OrderStore {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final String SELECT = """
            SELECT o.*, r.cycle_unit, r.cycle_count, r.regular_amount, r.intro_cycles, r.intro_no_consent,
                   (SELECT n.id FROM kasl.commerce_order n WHERE n.replaces_order_id = o.id) AS replaced_by,
                   coalesce(p.paid, 0) AS paid, coalesce(p.refunded, 0) AS refunded
              FROM kasl.commerce_order o
              LEFT JOIN kasl.commerce_order_recurring r ON r.order_id = o.id
              LEFT JOIN LATERAL (SELECT sum(amount)::bigint AS paid, sum(refunded_amount)::bigint AS refunded
                                   FROM kasl.commerce_payment WHERE order_id = o.id AND status = 'PAID') p ON true
            """;

    private final JdbcClient jdbcClient;

    private final Supplier<@Nullable OrderMembers> members;

    private final Supplier<@Nullable OrderTerms> terms;

    /**
     * @param jdbcClient
     *            DB
     * @param members
     *            회원 연결. 회원 모듈이 없으면 {@code null}을 돌려준다
     * @param terms
     *            지금 시행 중인 이용약관. 없으면 {@code null}을 돌려준다
     */
    public OrderStore(JdbcClient jdbcClient, Supplier<@Nullable OrderMembers> members,
            Supplier<@Nullable OrderTerms> terms) {
        this.jdbcClient = jdbcClient;
        this.members = members;
        this.terms = terms;
    }

    /**
     * 주문을 저장한다.
     *
     * @param request
     *            주문의 내용
     * @param orderNumber
     *            주문 번호
     * @param subject
     *            대상
     * @param replacesId
     *            대체하는 이전 주문
     * @param locale
     *            구매자의 언어
     * @param placedBy
     *            만든 사람
     * @param now
     *            지금
     * @return 저장한 주문의 번호. 주문 번호가 이미 있으면 비어 있다(다른 번호로 다시 호출한다)
     */
    public OptionalLong insert(OrderRequest request, String orderNumber, @Nullable OrderSubject subject,
            @Nullable Long replacesId, Locale locale, String placedBy, Instant now) {
        Buyer buyer = request.buyer();
        Recipient recipient = request.recipient();
        ReturnCost cost = request.returnCost();
        OrderTerms current = terms.get();
        Optional<Long> inserted = jdbcClient
                .sql("""
                        INSERT INTO kasl.commerce_order (order_number, status, total_amount, buyer_name, buyer_email, buyer_phone,
                            recipient_name, recipient_phone, recipient_address, locale, subject_type, subject_ref,
                            replaces_order_id, site_reference, payable_until, placed_at, placed_by, return_cost_kind,
                            return_cost_amount, return_cost_method, terms_version, terms_effective_from)
                        VALUES (:number, 'PENDING', :total, :buyerName, :buyerEmail, :buyerPhone, :recipientName, :recipientPhone,
                            :recipientAddress, :locale, :subjectType, :subjectRef, :replaces, :siteReference, :payableUntil,
                            :now, :placedBy, :costKind, :costAmount, :costMethod, :termsVersion, :termsFrom)
                        ON CONFLICT (order_number) DO NOTHING RETURNING id
                        """)
                .param("number", orderNumber)
                .param("total", request.totalWon())
                .param("buyerName", buyer.name())
                .param("buyerEmail", buyer.email())
                .param("buyerPhone", buyer.phone())
                .param("recipientName", recipient == null ? null : recipient.name())
                .param("recipientPhone", recipient == null ? null : recipient.phone())
                .param("recipientAddress", recipient == null ? null : recipient.address())
                .param("locale", locale.toLanguageTag())
                .param("subjectType", subject == null ? null : subject.type())
                .param("subjectRef", subject == null ? null : subject.reference())
                .param("replaces", replacesId)
                .param("siteReference", request.siteReference())
                .param("payableUntil", Rows.timestamp(request.payableUntil()))
                .param("now", Rows.timestamp(now))
                .param("placedBy", placedBy)
                .param("costKind", cost == null
                        ? null
                        : cost.kind()
                                .name())
                .param("costAmount", cost == null ? null : cost.amountWon())
                .param("costMethod", cost == null ? null : cost.method())
                .param("termsVersion", current == null ? null : current.version())
                .param("termsFrom", Rows.timestamp(current == null ? null : current.effectiveFrom()))
                .query(Long.class)
                .optional();
        if (inserted.isEmpty()) {
            return OptionalLong.empty();
        }
        long orderId = inserted.get();
        insertDetails(orderId, request);
        OrderMembers links = members.get();
        if (links == null) {
            throw new IllegalStateException("회원의 주문을 저장하려면 회원 모듈(kasl-member)이 있어야 합니다");
        }
        links.link(orderId, buyer.memberId());
        return OptionalLong.of(orderId);
    }

    private void insertDetails(long orderId, OrderRequest request) {
        int seq = 1;
        for (OrderLine line : request.lines()) {
            insertLine(orderId, seq++, line);
        }
        seq = 1;
        for (OrderCharge charge : request.charges()) {
            jdbcClient.sql("""
                    INSERT INTO kasl.commerce_order_charge (order_id, seq, kind, label_key, amount)
                    VALUES (:order, :seq, :kind, :label, :amount)
                    """)
                    .param("order", orderId)
                    .param("seq", seq++)
                    .param("kind", charge.kind()
                            .name())
                    .param("label", charge.labelKey())
                    .param("amount", charge.amountWon())
                    .update();
        }
        RecurringTerms recurring = request.recurring();
        if (recurring != null) {
            jdbcClient.sql("""
                    INSERT INTO kasl.commerce_order_recurring (order_id, cycle_unit, cycle_count, regular_amount,
                        intro_cycles, intro_no_consent)
                    VALUES (:order, :unit, :count, :amount, :introCycles, :introEnd)
                    """)
                    .param("order", orderId)
                    .param("unit", recurring.cycleUnit()
                            .name())
                    .param("count", recurring.cycleCount())
                    .param("amount", recurring.regularPriceWon())
                    .param("introCycles", recurring.introCycles())
                    .param("introEnd", recurring.introEndAction()
                            .name())
                    .update();
        }
    }

    private void insertLine(long orderId, int seq, OrderLine line) {
        WithdrawalTerms terms = line.withdrawal();
        TrialMethod trial = terms.trial();
        WithdrawalLimit limit = terms.limit();
        jdbcClient
                .sql("""
                        INSERT INTO kasl.commerce_order_line (order_id, seq, sales_kind, name, option_text, quantity, unit_amount,
                            site_item_reference, supply_terms, info, withdrawal_rule, withdrawal_limit, withdrawal_notice_key,
                            withdrawal_harm_key, trial_method, withdrawal_days)
                        VALUES (:order, :seq, :kind, :name, :option, :quantity, :unitAmount, :itemReference, :supplyTerms,
                            CAST(:info AS jsonb), :rule, :limit, :noticeKey, :harmKey, :trial, :days)
                        """)
                .param("order", orderId)
                .param("seq", seq)
                .param("kind", line.kind()
                        .name())
                .param("name", line.name())
                .param("option", line.option())
                .param("quantity", line.quantity())
                .param("unitAmount", line.unitPriceWon())
                .param("itemReference", line.siteItemReference())
                .param("supplyTerms", line.supplyTerms())
                .param("info", infoJson(line.info()))
                .param("rule", terms.rule()
                        .name())
                .param("limit", limit == null ? null : limit.name())
                .param("noticeKey", terms.noticeKey())
                .param("harmKey", terms.harmReasonKey())
                .param("trial", trial == null ? null : trial.name())
                .param("days", line.withdrawalDays())
                .update();
    }

    /** 번호로 조회한다. */
    public Optional<StoredOrder> find(long orderId) {
        return load(jdbcClient.sql(SELECT + " WHERE o.id = :id")
                .param("id", orderId)
                .query(OrderStore::header)
                .list()).stream()
                .findFirst();
    }

    /** 번호로 조회한다. 없으면 404다. */
    public StoredOrder require(long orderId) {
        return find(orderId).orElseThrow(NotFoundException::new);
    }

    /** 주문 번호로 조회한다. */
    public Optional<StoredOrder> findByNumber(String orderNumber) {
        return load(jdbcClient.sql(SELECT + " WHERE o.order_number = :number")
                .param("number", orderNumber)
                .query(OrderStore::header)
                .list()).stream()
                .findFirst();
    }

    /** 구매자가 자기 주문을 조회한다. 없는 주문과 다른 회원의 주문은 같은 404다. */
    public StoredOrder requireOwn(String orderNumber, long memberId) {
        return findByNumber(orderNumber).filter(order -> Objects.equals(order.memberIdOrNull(), memberId))
                .orElseThrow(NotFoundException::new);
    }

    /**
     * 이 주문을 대체한 새 주문의 번호. 구매자가 같을 때만 있다: 다른 회원의 주문으로 대체되었으면 이전 구매자에게 새 주문을 알리지 않는다.
     */
    public @Nullable String replacementNumber(StoredOrder order) {
        Long replacedBy = order.replacedByOrNull();
        Long memberId = order.memberIdOrNull();
        if (replacedBy == null || memberId == null) {
            return null;
        }
        return find(replacedBy).filter(replacement -> memberId.equals(replacement.memberIdOrNull()))
                .map(StoredOrder::orderNumber)
                .orElse(null);
    }

    /** 대상의 유효한 주문. */
    public Optional<StoredOrder> findActive(OrderSubject subject) {
        return load(jdbcClient.sql(SELECT
                + " WHERE o.subject_type = :type AND o.subject_ref = :reference AND o.subject_active")
                .param("type", subject.type())
                .param("reference", subject.reference())
                .query(OrderStore::header)
                .list()).stream()
                .findFirst();
    }

    /** 대상의 모든 주문. 만든 순서다. */
    public List<StoredOrder> history(OrderSubject subject) {
        return load(
                jdbcClient.sql(SELECT + " WHERE o.subject_type = :type AND o.subject_ref = :reference ORDER BY o.id")
                        .param("type", subject.type())
                        .param("reference", subject.reference())
                        .query(OrderStore::header)
                        .list());
    }

    /** 여러 주문을 지정한 순서대로 조회한다. */
    public List<StoredOrder> findAll(List<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return List.of();
        }
        Map<Long, StoredOrder> found = load(jdbcClient.sql(SELECT + " WHERE o.id IN (:ids)")
                .param("ids", orderIds)
                .query(OrderStore::header)
                .list()).stream()
                .collect(Collectors.toMap(StoredOrder::id, order -> order));
        return orderIds.stream()
                .map(found::get)
                .filter(Objects::nonNull)
                .toList();
    }

    /** 주문 행을 잠그고 조회한다. 트랜잭션이 끝날 때까지 다른 요청이 이 주문을 변경하지 못한다. 없으면 404다. */
    public StoredOrder lock(long orderId) {
        if (jdbcClient.sql("SELECT id FROM kasl.commerce_order WHERE id = :id FOR UPDATE")
                .param("id", orderId)
                .query(Rows::id)
                .list()
                .isEmpty()) {
            throw new NotFoundException();
        }
        return require(orderId);
    }

    /** 주문의 결제 시도의 상태. 잠그지 않는다. */
    public List<AttemptStatus> attempts(long orderId) {
        return jdbcClient.sql("SELECT status FROM kasl.commerce_payment WHERE order_id = :order ORDER BY id")
                .param("order", orderId)
                .query((result, rowNumber) -> AttemptStatus.valueOf(result.getString(1)))
                .list();
    }

    /** 주문의 결제 시도를 모두 잠그고 상태를 조회한다. 주문 행을 먼저 잠근다. */
    public List<AttemptStatus> lockAttempts(long orderId) {
        return jdbcClient.sql("SELECT status FROM kasl.commerce_payment WHERE order_id = :order ORDER BY id FOR UPDATE")
                .param("order", orderId)
                .query((result, rowNumber) -> AttemptStatus.valueOf(result.getString(1)))
                .list();
    }

    /**
     * 환급을 시작하지 않은, 결제된 시도가 있는지. 환급을 요청했거나 환급이 끝난 결제로는 주문을 확인하지 않는다. 복원을 감지하기 전에 만든 결제와 다시 적용한 직접 환급이 있는 결제는 일부만 환급했으면
     * 확인한다: 복원 전에 확인하고 일부를 환급한 주문이다.
     */
    public boolean hasSettledPayment(long orderId) {
        return jdbcClient
                .sql("""
                        SELECT EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                        WHERE p.order_id = :order AND p.status = 'PAID' AND p.refund_pending_amount = 0
                                          AND (p.refunded_amount = 0 OR (
                                              p.refunded_amount < coalesce(p.captured_amount, p.amount) AND (
                                                  EXISTS (SELECT 1 FROM kasl.commerce_restore_state s
                                                           WHERE p.created_at < s.detected_at)
                                                  OR EXISTS (SELECT 1 FROM kasl.commerce_refund r
                                                              WHERE r.payment_id = p.id AND r.actor = 'replay')))))
                        """)
                .param("order", orderId)
                .query(Boolean.class)
                .single();
    }

    /**
     * 결제창으로 이동한 시도를 만료시킨다. 그 창에서 뒤늦게 결제되었는지는 결제의 주기 작업이 업체에 조회한다.
     */
    public void expireReadyAttempts(long orderId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment SET status = 'EXPIRED', next_check_at = :now
                 WHERE order_id = :order AND status = 'READY'
                """)
                .param("order", orderId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 확인한 주문으로 변경한다. */
    public void markConfirmed(long orderId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_order
                   SET status = 'CONFIRMED', confirmed_at = :now, followup_failures = 0, followup_failed_at = NULL,
                       followup_error = NULL, guard_failed_at = NULL, guard_error = NULL
                 WHERE id = :id
                """)
                .param("id", orderId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 무효로 변경하고 구매자와 받는 사람의 정보를 비운다. 계약이 성립하지 않아 보관할 이유가 없다. */
    public void markVoid(long orderId, VoidCause cause, String reason, String voidedBy, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_order
                   SET status = 'VOID', void_cause = :cause, void_reason = :reason, voided_by = :by, voided_at = :now,
                       buyer_name = NULL, buyer_email = NULL, buyer_phone = NULL, recipient_name = NULL,
                       recipient_phone = NULL, recipient_address = NULL, followup_failures = 0,
                       followup_failed_at = NULL, followup_error = NULL, guard_failed_at = NULL, guard_error = NULL
                 WHERE id = :id
                """)
                .param("id", orderId)
                .param("cause", cause.name())
                .param("reason", reason)
                .param("by", voidedBy)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 공급이 끝난 주문으로 변경한다. */
    public void markCompleted(long orderId, Instant completedAt) {
        jdbcClient.sql("UPDATE kasl.commerce_order SET status = 'COMPLETED', completed_at = :at WHERE id = :id")
                .param("id", orderId)
                .param("at", Rows.timestamp(completedAt))
                .update();
    }

    /** 계약이 해소된 주문으로 변경한다(모든 상품의 청약철회와 환급이 끝남, 전액 환급). */
    public void markCancelled(long orderId, Instant now) {
        jdbcClient.sql("UPDATE kasl.commerce_order SET status = 'CANCELLED', completed_at = :now WHERE id = :id")
                .param("id", orderId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 공급의 시작과 끝을 기록한다. */
    public void markSupply(long lineId, @Nullable Instant startedAt, @Nullable Instant suppliedAt) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_order_line SET supply_started_at = :started, supplied_at = :supplied WHERE id = :id
                """)
                .param("id", lineId)
                .param("started", Rows.timestamp(startedAt))
                .param("supplied", Rows.timestamp(suppliedAt))
                .update();
    }

    /** 청약철회를 수락한 수량을 더한다. 주문한 수량을 넘으면 DB가 거부한다. */
    public void addWithdrawn(long lineId, int quantity) {
        jdbcClient.sql(
                "UPDATE kasl.commerce_order_line SET withdrawn_quantity = withdrawn_quantity + :added WHERE id = :id")
                .param("id", lineId)
                .param("added", quantity)
                .update();
    }

    /** 확인한 결제를 주문에 반영하는 처리나 기한 경과의 처리가 실패했음을 기록한다. */
    public void recordFollowupFailure(long orderId, String error, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_order
                   SET followup_failures = followup_failures + 1, followup_failed_at = :now, followup_error = :error
                 WHERE id = :id AND status = 'PENDING'
                """)
                .param("id", orderId)
                .param("error", error)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /**
     * 결제 전 사이트의 확인이 끝나지 못했음을 기록한다. 같은 주문은 하루에 한 번만 기록한다.
     *
     * @param before
     *            이 시각 뒤에 기록한 주문은 다시 기록하지 않는다
     * @return 기록했는지
     */
    public boolean recordGuardFailure(long orderId, String error, Instant now, Instant before) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_order SET guard_failed_at = :now, guard_error = :error
                 WHERE id = :id AND status = 'PENDING' AND (guard_failed_at IS NULL OR guard_failed_at <= :before)
                """)
                .param("id", orderId)
                .param("error", error)
                .param("now", Rows.timestamp(now))
                .param("before", Rows.timestamp(before))
                .update() > 0;
    }

    /** 사이트의 확인이 끝났으면 앞서 실패한 기록을 삭제한다. 남겨 두면 해결된 주문을 관리자에게 계속 알린다. */
    public void clearGuardFailure(long orderId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_order SET guard_failed_at = NULL, guard_error = NULL
                 WHERE id = :id AND guard_failed_at IS NOT NULL
                """)
                .param("id", orderId)
                .update();
    }

    /**
     * 구매자가 확인한 항목을 기록하고, 확인한 이용약관을 주문에 적용한다. 주문을 만든 뒤 구매자가 확인하기 전에 약관이 변경될 수 있고, 지금 시행 중인 버전을 다시 조회하면 확인을 처리하는 중에 변경된,
     * 구매자가 보지 않은 약관이 적용될 수 있다.
     */
    public void recordConfirmations(long orderId, List<OrderNotices.Notice> notices, Instant now) {
        if (notices.isEmpty()) {
            return;
        }
        notices.forEach(notice -> insertConfirmation(orderId, notice, now));
        OrderTerms confirmed = notices.stream()
                .map(OrderNotices.Notice::terms)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        jdbcClient.sql("""
                UPDATE kasl.commerce_order SET terms_version = :version, terms_effective_from = :from WHERE id = :order
                """)
                .param("order", orderId)
                .param("version", confirmed == null ? null : confirmed.version())
                .param("from", Rows.timestamp(confirmed == null ? null : confirmed.effectiveFrom()))
                .update();
    }

    private void insertConfirmation(long orderId, OrderNotices.Notice notice, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.commerce_order_confirmation (order_id, item, line_id, message_key, text_hash, locale,
                    confirmed_at)
                VALUES (:order, :item, :line, :key, :hash, :locale, :now)
                """)
                .param("order", orderId)
                .param("item", notice.item())
                .param("line", notice.lineId())
                .param("key", notice.messageKey())
                .param("hash", notice.textHash())
                .param("locale", notice.locale()
                        .toLanguageTag())
                .param("now", Rows.timestamp(now))
                .update();
    }

    /**
     * 결제되었지만 확인하지 않은 주문. 실패한 주문은 실패할 때마다 간격을 두 배로 늘려 다시 처리한다(최대 6시간).
     */
    public List<Long> findPaidPending(Instant now, int limit) {
        return jdbcClient
                .sql("""
                        SELECT o.id FROM kasl.commerce_order o
                         WHERE o.status = 'PENDING'
                           AND EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                        WHERE p.order_id = o.id AND p.status = 'PAID'
                                          AND p.refund_pending_amount = 0
                                          AND (p.refunded_amount = 0 OR (
                                              p.refunded_amount < coalesce(p.captured_amount, p.amount) AND (
                                                  EXISTS (SELECT 1 FROM kasl.commerce_restore_state s
                                                           WHERE p.created_at < s.detected_at)
                                                  OR EXISTS (SELECT 1 FROM kasl.commerce_refund r
                                                              WHERE r.payment_id = p.id AND r.actor = 'replay')))))
                           AND (o.followup_failed_at IS NULL OR o.followup_failed_at
                                + least(interval '6 hours', interval '1 minute' * power(2, least(o.followup_failures, 10))) <= :now)
                         ORDER BY o.id LIMIT :limit
                        """)
                .param("now", Rows.timestamp(now))
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /** 결제 기한이 지난 주문. 결과를 확인하는 중이거나 결제된 주문은 제외한다. */
    public List<Long> findPayableExpired(Instant now, int limit) {
        return jdbcClient
                .sql("""
                        SELECT o.id FROM kasl.commerce_order o
                         WHERE o.status = 'PENDING' AND o.payable_until IS NOT NULL AND o.payable_until <= :now
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                            WHERE p.order_id = o.id AND p.status IN ('CONFIRMING', 'UNKNOWN', 'PAID'))
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_payment p JOIN kasl.commerce_restore_state s
                                                ON p.created_at < s.detected_at
                                            WHERE p.order_id = o.id AND p.status = 'READY' AND p.closed_at IS NULL
                                              AND p.next_check_at IS NOT NULL)
                           AND (o.followup_failed_at IS NULL OR o.followup_failed_at
                                + least(interval '6 hours', interval '1 minute' * power(2, least(o.followup_failures, 10))) <= :now)
                         ORDER BY o.id LIMIT :limit
                        """)
                .param("now", Rows.timestamp(now))
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    private List<StoredOrder> load(List<Header> headers) {
        if (headers.isEmpty()) {
            return List.of();
        }
        List<Long> ids = headers.stream()
                .map(Header::id)
                .toList();
        Map<Long, List<StoredOrder.Line>> lines = jdbcClient
                .sql("SELECT * FROM kasl.commerce_order_line WHERE order_id IN (:ids) ORDER BY order_id, seq")
                .param("ids", ids)
                .query((result, rowNumber) -> Map.entry(result.getLong("order_id"), line(result)))
                .list()
                .stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors
                        .toList())));
        Map<Long, List<StoredOrder.Charge>> charges = jdbcClient
                .sql("SELECT * FROM kasl.commerce_order_charge WHERE order_id IN (:ids) ORDER BY order_id, seq")
                .param("ids", ids)
                .query((result, rowNumber) -> Map.entry(result.getLong("order_id"), new StoredOrder.Charge(
                        OrderChargeKind.valueOf(result.getString("kind")), result.getString("label_key"), result
                                .getLong("amount"))))
                .list()
                .stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors
                        .toList())));
        OrderMembers links = members.get();
        Map<Long, Long> memberIds = links == null ? Map.of() : links.membersOf(ids);
        return headers.stream()
                .map(header -> header.toOrder(lines.getOrDefault(header.id(), List.of()), charges.getOrDefault(header
                        .id(), List.of()), memberIds.get(header.id())))
                .toList();
    }

    /** 주문 행의 값. 상품과 비용을 더해 {@link StoredOrder}가 된다. */
    private record Header(long id, String orderNumber, OrderStatus status, long totalWon, long paidWon,
            long refundedWon, StoredOrder.Person person, Locale locale, @Nullable OrderSubject subject,
            @Nullable Long replaces, @Nullable Long replacedBy, @Nullable VoidCause voidCause,
            @Nullable String voidReason, @Nullable String voidedBy, @Nullable Instant voidedAt,
            @Nullable String siteReference, @Nullable Instant payableUntil, @Nullable RecurringTerms recurring,
            @Nullable Long subscriptionId, @Nullable Integer cycleNo, Instant placedAt, String placedBy,
            @Nullable Instant confirmedAt, @Nullable Instant completedAt, boolean withdrawn,
            @Nullable ReturnCost returnCost, @Nullable OrderTerms terms,
            StoredOrder.Followup followup) {

        StoredOrder toOrder(List<StoredOrder.Line> lines, List<StoredOrder.Charge> charges, @Nullable Long memberId) {
            return new StoredOrder(id, orderNumber, status, totalWon, paidWon, refundedWon, List.copyOf(lines), List
                    .copyOf(charges), person, locale, subject, replaces, replacedBy, voidCause, voidReason, voidedBy,
                    voidedAt, siteReference, payableUntil, recurring, subscriptionId, cycleNo, placedAt, placedBy,
                    confirmedAt, completedAt, memberId, withdrawn, returnCost, terms, followup);
        }

        @Override
        public String toString() {
            return "Header[" + orderNumber + "]";
        }
    }

    private static @Nullable OrderTerms termsOfUse(ResultSet result) throws SQLException {
        Instant effectiveFrom = Rows.optionalInstant(result, "terms_effective_from");
        return effectiveFrom == null ? null : new OrderTerms(result.getInt("terms_version"), effectiveFrom);
    }

    private static Header header(ResultSet result, int rowNumber) throws SQLException {
        String subjectType = result.getString("subject_type");
        return new Header(result.getLong("id"), result.getString("order_number"), OrderStatus.valueOf(result.getString(
                "status")), result.getLong("total_amount"), result.getLong("paid"), result.getLong("refunded"),
                new StoredOrder.Person(result.getString("buyer_name"), result.getString("buyer_email"), result
                        .getString("buyer_phone"), result.getString("recipient_name"),
                        result.getString(
                                "recipient_phone"),
                        result.getString("recipient_address")),
                Locale.forLanguageTag(result
                        .getString("locale")),
                subjectType == null
                        ? null
                        : OrderSubject.of(subjectType, result.getString("subject_ref")),
                Rows
                        .optionalLong(result, "replaces_order_id"),
                Rows.optionalLong(
                        result, "replaced_by"),
                Rows.optionalEnum(result,
                        "void_cause", VoidCause.class),
                result
                        .getString("void_reason"),
                result
                        .getString("voided_by"),
                Rows
                        .optionalInstant(result,
                                "voided_at"),
                result.getString("site_reference"), Rows.optionalInstant(result, "payable_until"), recurring(result),
                Rows.optionalLong(result, "subscription_id"), Rows.optionalInt(result, "cycle_no"), Rows.instant(result,
                        "placed_at"),
                result.getString("placed_by"), Rows.optionalInstant(result, "confirmed_at"), Rows
                        .optionalInstant(result, "completed_at"),
                result.getBoolean("withdrawn"), returnCost(result), termsOfUse(result),
                new StoredOrder.Followup(result.getInt("followup_failures"), Rows.optionalInstant(result,
                        "followup_failed_at"), result.getString("followup_error"),
                        Rows.optionalInstant(result,
                                "guard_failed_at"),
                        result.getString("guard_error")));
    }

    private static @Nullable ReturnCost returnCost(ResultSet result) throws SQLException {
        ReturnCost.Kind kind = Rows.optionalEnum(result, "return_cost_kind", ReturnCost.Kind.class);
        return kind == null ? null : switch (kind) {
            case BUYER_AMOUNT -> ReturnCost.buyerPays(result.getLong("return_cost_amount"));
            case BUYER_METHOD -> ReturnCost.buyerPaysBy(result.getString("return_cost_method"));
            case SELLER -> ReturnCost.sellerPays();
        };
    }

    private static @Nullable RecurringTerms recurring(ResultSet result) throws SQLException {
        String unit = result.getString("cycle_unit");
        if (unit == null) {
            return null;
        }
        RecurringTerms.Builder builder = RecurringTerms.builder(CycleUnit.valueOf(unit), result.getInt("cycle_count"),
                result.getLong("regular_amount"))
                .whenIntroEndsWithoutConsent(NoConsentAction.valueOf(result.getString("intro_no_consent")));
        int introCycles = result.getInt("intro_cycles");
        return introCycles == 0
                ? builder.build()
                : builder.introCycles(introCycles)
                        .build();
    }

    private static StoredOrder.Line line(ResultSet result) throws SQLException {
        return new StoredOrder.Line(result.getLong("id"), result.getInt("seq"), SalesKind.valueOf(result.getString(
                "sales_kind")), result.getString("name"), result.getString("option_text"), result.getLong(
                        "unit_amount"),
                result.getInt("quantity"), result.getString("site_item_reference"), result
                        .getString("supply_terms"),
                info(result.getString("info")), terms(result), result
                        .getInt("withdrawal_days"),
                Rows.optionalInstant(result, "supply_started_at"),
                Rows.optionalInstant(result, "supplied_at"), result.getInt("withdrawn_quantity"));
    }

    private static WithdrawalTerms terms(ResultSet result) throws SQLException {
        String notice = String.valueOf(result.getString("withdrawal_notice_key"));
        return switch (WithdrawalTerms.Rule.valueOf(result.getString("withdrawal_rule"))) {
            case UNRESTRICTED -> WithdrawalTerms.unrestricted();
            case MADE_TO_ORDER -> WithdrawalTerms.madeToOrder(notice, result.getString("withdrawal_harm_key"));
            case SERVICE_ONCE_STARTED -> WithdrawalTerms.serviceOnceStarted(notice);
            case DIGITAL_ONCE_STARTED -> WithdrawalTerms.digitalOnceStarted(notice, TrialMethod.valueOf(result
                    .getString("trial_method")));
            case CONDITIONAL -> WithdrawalTerms.conditional(WithdrawalLimit.valueOf(result.getString(
                    "withdrawal_limit")), notice);
        };
    }

    private static String infoJson(List<OrderLineInfo> info) {
        ArrayNode array = JSON.createArrayNode();
        info.forEach(item -> array.addObject()
                .put("labelKey", item.labelKey())
                .put("value", item.value()));
        return array.toString();
    }

    /** 상품 정보는 주문할 때의 검사를 거친 값이라 같은 빌더로 다시 만든다. */
    private static List<OrderLineInfo> info(String json) {
        List<OrderLineInfo> info = new ArrayList<>();
        OrderLine.Builder builder = OrderLine.builder(SalesKind.SERVICE, "-", 0, 1);
        for (JsonNode item : JSON.readTree(json)) {
            builder.info(item.get("labelKey")
                    .asString(),
                    item.get("value")
                            .asString());
        }
        info.addAll(builder.build()
                .info());
        return List.copyOf(info);
    }
}
