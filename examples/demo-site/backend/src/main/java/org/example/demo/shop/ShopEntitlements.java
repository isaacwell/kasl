package org.example.demo.shop;

import dev.isaacwell.kasl.commerce.OrderLineView;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.Orders;
import dev.isaacwell.kasl.commerce.SupplyReport;
import dev.isaacwell.kasl.commerce.Withdrawals;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberPrincipal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.example.demo.shop.ShopDtos.ShopContent;
import org.example.demo.shop.ShopDtos.ShopEntitlementItem;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 디지털 콘텐츠와 이용권의 이용 권한. 부여와 회수는 {@link ShopOrderHandler}가 주문의 상태가 변경되는 트랜잭션에서 호출한다. */
@Service
@Profile(ShopFeature.SELLING)
public class ShopEntitlements {

    /** 이용 권한을 저장하는 테이블. */
    static final String TABLE = "site.shop_entitlement";

    private final JdbcClient jdbcClient;

    private final Orders orders;

    private final Withdrawals withdrawals;

    private final ShopTexts texts;

    private final Clock clock;

    ShopEntitlements(JdbcClient jdbcClient, Orders orders, Withdrawals withdrawals, ShopTexts texts, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.orders = orders;
        this.withdrawals = withdrawals;
        this.texts = texts;
        this.clock = clock;
    }

    /** 주문한 상품 가운데 이용 권한이 있는 것을 부여한다. 같은 주문으로 다시 호출해도 하나만 부여한다. */
    void grant(OrderView order) {
        long memberId = order.memberId()
                .orElseThrow(() -> new IllegalStateException("이용 권한을 부여할 회원이 없는 주문입니다: " + order.orderNumber()));
        for (OrderLineView line : order.lines()) {
            ShopProduct product = line.siteItemReference()
                    .flatMap(ShopProduct::find)
                    .filter(ShopProduct::grantsEntitlement)
                    .orElse(null);
            if (product == null) {
                continue;
            }
            jdbcClient
                    .sql("""
                            INSERT INTO site.shop_entitlement (member_id, product, order_id, line_seq, subscription_id, granted_at)
                            VALUES (:member, :product, :order, :line, :subscription, :now)
                            ON CONFLICT (order_id, line_seq) DO NOTHING
                            """)
                    .param("member", memberId)
                    .param("product", product.name())
                    .param("order", order.id())
                    .param("line", line.seq())
                    .param("subscription", order.subscriptionId()
                            .orElse(null))
                    .param("now", Timestamp.from(clock.instant()))
                    .update();
        }
    }

    /** 해소된 주문의 이용 권한을 회수한다. */
    void revokeOrder(long orderId) {
        jdbcClient.sql(
                "UPDATE site.shop_entitlement SET revoked_at = :now WHERE order_id = :order AND revoked_at IS NULL")
                .param("now", Timestamp.from(clock.instant()))
                .param("order", orderId)
                .update();
    }

    /** 청약철회를 수락한 상품의 이용 권한을 회수한다. 이용 권한이 없는 상품이면 변경하지 않는다. */
    void revokeLine(long orderId, int line) {
        jdbcClient.sql("""
                UPDATE site.shop_entitlement SET revoked_at = :now
                 WHERE order_id = :order AND line_seq = :line AND revoked_at IS NULL
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("order", orderId)
                .param("line", line)
                .update();
    }

    /** 종료된 정기 결제의 이용 권한을 회수한다. */
    void revokeSubscription(long subscriptionId) {
        jdbcClient.sql("""
                UPDATE site.shop_entitlement SET revoked_at = :now
                 WHERE subscription_id = :subscription AND revoked_at IS NULL
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("subscription", subscriptionId)
                .update();
    }

    /** 회원이 지금 이용할 수 있는 것(최근에 받은 것부터). 정기 결제는 회차마다 부여하므로 마지막 회차의 것만 표시한다. */
    @Transactional(readOnly = true)
    public List<ShopEntitlementItem> mine(MemberPrincipal member, Locale locale) {
        return jdbcClient.sql("""
                SELECT * FROM site.shop_entitlement e WHERE member_id = :member AND revoked_at IS NULL
                   AND NOT EXISTS (SELECT 1 FROM site.shop_entitlement later
                                    WHERE later.member_id = e.member_id AND later.subscription_id = e.subscription_id
                                      AND later.revoked_at IS NULL AND later.id > e.id)
                 ORDER BY granted_at DESC, id DESC LIMIT 100
                """)
                .param("member", member.id())
                .query((result, rowNumber) -> row(result))
                .list()
                .stream()
                .map(row -> {
                    String noticeKey = row.product()
                            .withdrawal()
                            .noticeKey();
                    return new ShopEntitlementItem(row.id(), texts.name(row.product(), locale), row.grantedAt(), row
                            .openedAt(), noticeKey == null ? null : texts.text(noticeKey, locale));
                })
                .toList();
    }

    /**
     * 내용을 열람한다. 처음 열람한 때를 공급한 때로 기록하므로, 열람을 시작하면 청약철회가 제한되는 상품은 이때부터 제한된다.
     *
     * @throws NotFoundException
     *             그 회원의 이용 권한이 아니거나 회수했을 때
     * @throws ConflictException
     *             이 상품의 청약철회 신청을 처리하는 중일 때
     */
    @Transactional
    public ShopContent open(MemberPrincipal member, long id, Locale locale) {
        Row row = jdbcClient.sql("""
                SELECT * FROM site.shop_entitlement WHERE id = :id AND member_id = :member AND revoked_at IS NULL
                   FOR UPDATE
                """)
                .param("id", id)
                .param("member", member.id())
                .query((result, rowNumber) -> row(result))
                .optional()
                .orElseThrow(NotFoundException::new);
        if (withdrawalOpen(row)) {
            // 열람하면 되돌릴 수 없어, 이 상품의 신청을 처리하는 동안에는 제공하지 않는다. 같은 주문의 다른 상품만 신청했으면 제공한다
            throw new ConflictException("site.shop.error.withdrawal-open");
        }
        if (row.openedAt() == null) {
            Instant now = clock.instant();
            jdbcClient.sql("UPDATE site.shop_entitlement SET opened_at = :now WHERE id = :id")
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();
            SupplyReport report = row.product()
                    .cycle() == null
                            ? SupplyReport.completed(row.orderId(), now)
                            // 이용권은 결제한 기간이 끝나야 제공이 끝난다
                            : SupplyReport.started(row.orderId(), now);
            orders.reportSupply(report.line(row.line()));
        }
        return new ShopContent(texts.name(row.product(), locale), texts.text(row.product()
                .messageKey("content"), locale));
    }

    private boolean withdrawalOpen(Row row) {
        return withdrawals.findOpen(row.orderId())
                .stream()
                .flatMap(withdrawal -> withdrawal.items()
                        .stream())
                .anyMatch(item -> item.line()
                        .seq() == row.line());
    }

    private static Row row(ResultSet result) throws SQLException {
        Timestamp opened = result.getTimestamp("opened_at");
        return new Row(result.getLong("id"), ShopProduct.valueOf(result.getString("product")), result.getLong(
                "order_id"), result.getInt("line_seq"),
                result.getTimestamp("granted_at")
                        .toInstant(),
                opened == null ? null : opened.toInstant());
    }

    /** 저장된 행. */
    private record Row(long id, ShopProduct product, long orderId, int line, Instant grantedAt,
            @Nullable Instant openedAt) {
    }
}
