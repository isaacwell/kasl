package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.AdminConfirmation;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.AdminOrderSummary;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.ContractDelivery;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderFilter;
import dev.isaacwell.kasl.commerce.internal.refund.FailedRefunds;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 주문 목록의 조회. */
public class OrderListQueries {

    /** 취소해야 하는데 취소하지 못한 결제: 자동 취소나 관리자의 결제 취소가 실패로 끝났고 돌려줄 금액이 남아 있다. */
    private static final String CANCEL_FAILED = """
            EXISTS (SELECT 1 FROM kasl.commerce_refund r JOIN kasl.commerce_payment p ON p.id = r.payment_id
                     WHERE r.order_id = o.id AND r.status = 'FAILED' AND\s""" + FailedRefunds.CANCEL + " AND "
            + FailedRefunds.OWED + " > 0)";

    /** 결제되었고 환급하지 않았는데 주문이 확인 전이다. */
    private static final String FOLLOWUP = """
            (o.status = 'PENDING' AND EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                               WHERE p.order_id = o.id AND p.status = 'PAID'))""";

    private static final String SEARCH = """
            AND (CAST(:pattern AS text) IS NULL OR o.order_number ILIKE :pattern ESCAPE '\\'
                 OR o.buyer_email ILIKE :pattern ESCAPE '\\' OR o.buyer_name ILIKE :pattern ESCAPE '\\')""";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public OrderListQueries(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 구매자의 주문. 같은 구매자의 새 주문으로 대체된 주문은 제외한다. 최근 것이 먼저다. */
    public PageResponse<Long> mine(long memberId, PageRequestParams page) {
        String from = """
                 FROM kasl.commerce_order o JOIN kasl.commerce_order_member m ON m.order_id = o.id
                WHERE m.member_id = :member
                  AND NOT (o.status = 'VOID' AND EXISTS (
                      SELECT 1 FROM kasl.commerce_order n JOIN kasl.commerce_order_member nm ON nm.order_id = n.id
                       WHERE n.replaces_order_id = o.id AND nm.member_id = m.member_id))""";
        long total = jdbcClient.sql("SELECT count(*)" + from)
                .param("member", memberId)
                .query(Long.class)
                .single();
        List<Long> ids = jdbcClient.sql("SELECT o.id" + from + " ORDER BY o.id DESC LIMIT :limit OFFSET :offset")
                .param("member", memberId)
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(Rows::id)
                .list();
        return PageResponse.of(ids, page, total);
    }

    /** 관리자의 목록. query는 주문 번호, 구매자의 이름이나 전자우편주소의 일부다. */
    public PageResponse<AdminOrderSummary> list(OrderFilter filter, @Nullable String query, PageRequestParams page) {
        SqlFragment where = SqlFragment.format(" WHERE %s %s", condition(filter), SqlFragment.of(SEARCH));
        SqlFragment order = filter == OrderFilter.NO_DEADLINE ? SqlFragment.of("o.id") : SqlFragment.of("o.id DESC");
        String pattern = SearchPattern.contains(query)
                .orElse(null);
        long total = jdbcClient.sql("SELECT count(*) FROM kasl.commerce_order o" + where.sql())
                .param("pattern", pattern)
                .query(Long.class)
                .single();
        List<AdminOrderSummary> items = jdbcClient.sql("SELECT o.*, " + CANCEL_FAILED + " AS cancel_failed, " + FOLLOWUP
                + """
                              AS followup,
                             (SELECT count(*) FROM kasl.commerce_order_line l WHERE l.order_id = o.id) AS items,
                             (SELECT l.name FROM kasl.commerce_order_line l WHERE l.order_id = o.id ORDER BY l.seq LIMIT 1)
                                 AS first_item,
                             EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                      WHERE p.order_id = o.id AND p.status IN ('CONFIRMING', 'UNKNOWN')) AS checking,
                             EXISTS (SELECT 1 FROM kasl.commerce_withdrawal w
                                      WHERE w.order_id = o.id AND w.status = 'REQUESTED') AS withdrawal_open,
                             (SELECT coalesce(sum(p.captured_amount), 0) FROM kasl.commerce_payment p
                               WHERE p.order_id = o.id AND p.captured_amount IS NOT NULL) AS captured,
                             (SELECT coalesce(sum(p.amount), 0) FROM kasl.commerce_payment p
                               WHERE p.order_id = o.id AND p.status = 'PAID') AS paid,
                             (SELECT coalesce(sum(p.refunded_amount), 0) FROM kasl.commerce_payment p
                               WHERE p.order_id = o.id) AS refunded
                        FROM kasl.commerce_order o"""
                + where.sql() + " ORDER BY " + order.sql()
                + " LIMIT :limit OFFSET :offset")
                .param("pattern", pattern)
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(OrderListQueries::summary)
                .list();
        return PageResponse.of(items, page, total);
    }

    /** 담당자가 처리해야 하는 주문의 수: 결제되었지만 처리가 실패했거나, 취소하지 못한 결제가 있거나, 결제 전 사이트의 확인이 끝나지 못한 주문. */
    public ReviewCounts reviewCounts() {
        return jdbcClient.sql("""
                SELECT count(*) FILTER (WHERE o.status = 'PENDING' AND o.followup_failed_at IS NOT NULL) AS followup,
                       count(*) FILTER (WHERE o.status = 'PENDING' AND o.guard_failed_at IS NOT NULL) AS guard_failed,
                       count(*) FILTER (WHERE\s""" + CANCEL_FAILED + """
                ) AS cancel_failed
                  FROM kasl.commerce_order o""")
                .query((result, rowNumber) -> new ReviewCounts(result.getInt("followup"), result.getInt(
                        "cancel_failed"), result.getInt("guard_failed")))
                .single();
    }

    /**
     * 처리해야 하는 주문의 수.
     *
     * @param followup
     *            주문의 처리가 실패함
     * @param cancelFailed
     *            취소하지 못한 결제가 있음
     * @param guardFailed
     *            결제 전 사이트의 확인이 끝나지 못함
     */
    public record ReviewCounts(int followup, int cancelFailed, int guardFailed) {
    }

    /** 구매자가 확인한 항목의 기록. */
    public List<AdminConfirmation> confirmations(long orderId) {
        return jdbcClient.sql("""
                SELECT c.*, l.seq AS line_seq FROM kasl.commerce_order_confirmation c
                  LEFT JOIN kasl.commerce_order_line l ON l.id = c.line_id
                 WHERE c.order_id = :order ORDER BY c.id
                """)
                .param("order", orderId)
                .query((result, rowNumber) -> new AdminConfirmation(result.getString("item"), Rows.optionalInt(result,
                        "line_seq"), result.getString("message_key"), result.getString("text_hash"),
                        result.getString(
                                "locale"),
                        Rows.instant(result, "confirmed_at")))
                .list();
    }

    /** 계약 문서의 발송 상황. 최신 문서가 처음이고, 판매자의 정보를 추가해 다시 작성했으면 이전 문서가 그다음이다. */
    public List<ContractDelivery> contracts(long orderId) {
        return jdbcClient.sql("""
                SELECT locale, created_at, sent_at, delivery_failed_at, seller_address_included
                  FROM kasl.commerce_contract_document WHERE order_id = :order ORDER BY id DESC
                """)
                .param("order", orderId)
                .query((result,
                        rowNumber) -> new ContractDelivery(result.getString("locale"),
                                Rows.instant(result, "created_at"), Rows
                                        .optionalInstant(result, "sent_at"),
                                Rows.optionalInstant(result, "delivery_failed_at"),
                                result
                                        .getBoolean("seller_address_included")))
                .list();
    }

    private static SqlFragment condition(OrderFilter filter) {
        return switch (filter) {
            case ALL -> SqlFragment.of("TRUE");
            case PENDING -> SqlFragment.of("(o.status = 'PENDING' AND NOT " + FOLLOWUP + ")");
            case TO_SUPPLY -> SqlFragment.of("""
                    o.status = 'CONFIRMED' AND EXISTS (SELECT 1 FROM kasl.commerce_order_line l
                        WHERE l.order_id = o.id AND l.quantity > l.withdrawn_quantity)""");
            case FOLLOWUP -> SqlFragment.of(FOLLOWUP);
            case CANCEL_FAILED -> SqlFragment.of(CANCEL_FAILED);
            case NO_DEADLINE ->
                SqlFragment.of("(o.status = 'PENDING' AND o.payable_until IS NULL AND NOT " + FOLLOWUP + ")");
        };
    }

    private static AdminOrderSummary summary(ResultSet result, int rowNumber) throws SQLException {
        return new AdminOrderSummary(result.getLong("id"), result.getString("order_number"), OrderStatus.valueOf(result
                .getString("status")), result.getString("first_item"), result.getInt("items"), result.getLong(
                        "total_amount"),
                Math.max(result.getLong("paid"), result.getLong("captured")), result.getLong(
                        "refunded"),
                DataSubjectCandidate.maskEmail(result.getString("buyer_email")), Rows
                        .instant(result, "placed_at"),
                Rows.optionalInstant(result, "payable_until"),
                Rows.optionalInstant(result, "confirmed_at"), result.getBoolean("checking"), result.getBoolean(
                        "followup"),
                result.getBoolean("cancel_failed"), result.getBoolean("withdrawal_open"), Rows
                        .optionalLong(result, "subscription_id"),
                Rows.optionalInt(result, "cycle_no"));
    }
}
