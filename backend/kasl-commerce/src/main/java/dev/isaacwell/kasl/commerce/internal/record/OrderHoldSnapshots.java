package dev.isaacwell.kasl.commerce.internal.record;

import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalStore;
import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import java.util.Optional;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 주문의 법적 보류: 대상의 검색과 보류할 때 복사하는 내용. */
public final class OrderHoldSnapshots implements HoldSnapshotSource {

    private final JdbcClient jdbcClient;

    private final OrderStore orders;

    private final WithdrawalStore withdrawals;

    private final OrderRecordFields fields;

    private OrderHoldSnapshots(JdbcClient jdbcClient, OrderStore orders, WithdrawalStore withdrawals,
            MessageSource messages) {
        this.jdbcClient = jdbcClient;
        this.orders = orders;
        this.withdrawals = withdrawals;
        this.fields = new OrderRecordFields(jdbcClient, messages);
    }

    /**
     * 주문의 보류 종류.
     *
     * @param jdbcClient
     *            DB
     * @param orders
     *            주문
     * @param withdrawals
     *            청약철회
     * @param messages
     *            문구
     */
    public static RetentionHoldType type(JdbcClient jdbcClient, OrderStore orders, WithdrawalStore withdrawals,
            MessageSource messages) {
        return RetentionHoldType.of(CommerceAuditAction.ORDER, "kasl.type." + CommerceAuditAction.ORDER,
                HoldTargetReauth.REQUIRED, RetentionHoldTargetSearch.sql(jdbcClient, """
                        SELECT id, order_number AS label, coalesce(buyer_name, buyer_email) AS author,
                               CAST(placed_at AT TIME ZONE 'Asia/Seoul' AS date) AS date
                          FROM kasl.commerce_order
                         WHERE order_number ILIKE :pattern ESCAPE '\\' OR buyer_name ILIKE :pattern ESCAPE '\\'
                            OR buyer_email ILIKE :pattern ESCAPE '\\' OR id = :id
                        """), new OrderHoldSnapshots(jdbcClient, orders, withdrawals, messages));
    }

    @Override
    public Optional<HoldSnapshot> snapshot(long targetId) {
        return orders.find(targetId)
                .map(order -> HoldSnapshot.of(fields.of(order, withdrawals.load(order)), order.memberIdOrNull(), order
                        .placedAt()));
    }

    @Override
    public MemberAuthored memberAuthored() {
        return MemberAuthored.by((memberId, from, until) -> jdbcClient.sql("""
                SELECT o.id FROM kasl.commerce_order o JOIN kasl.commerce_order_member m ON m.order_id = o.id
                 WHERE m.member_id = :member AND o.placed_at <= :until
                   AND o.placed_at >= coalesce(CAST(:since AS timestamptz), o.placed_at)
                """)
                .param("member", memberId)
                .param("since", Rows.timestamp(from))
                .param("until", Rows.timestamp(until))
                .query(Rows::id)
                .list());
    }
}
