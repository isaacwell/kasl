package org.example.demo.shop;

import dev.isaacwell.kasl.commerce.OrderLine;
import dev.isaacwell.kasl.commerce.OrderRequest;
import dev.isaacwell.kasl.commerce.OrderSubject;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.Orders;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.member.MemberContact;
import dev.isaacwell.kasl.member.MemberLookup;
import dev.isaacwell.kasl.member.MemberPrincipal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.example.demo.shop.ShopDtos.ShopQuoteOrder;
import org.example.demo.shop.ShopDtos.ShopQuotePriceRequest;
import org.example.demo.shop.ShopDtos.ShopQuoteRequest;
import org.example.demo.shop.ShopDtos.ShopQuoteView;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 맞춤 견적: 회원이 작업을 요청하면 관리자가 금액을 확정해 주문을 만든다.
 *
 * <p>
 * 요청 하나를 주문의 대상({@link OrderSubject})으로 지정하므로 유효한 주문은 요청마다 하나뿐이다. 구매자가 확인하기 전에 금액을 변경하면 이전 주문을 새 주문으로 대체하고, 이전 금액과 이유는
 * 주문의 이력에 남는다.
 */
@Service
@Profile(ShopFeature.SELLING)
public class ShopQuoteService {

    /** 견적 요청을 저장하는 테이블. */
    static final String TABLE = "site.shop_quote";

    /** 주문의 대상의 종류. */
    static final String SUBJECT = "shop-quote";

    /** 확정한 금액으로 주문할 수 있는 기간. 지나면 모듈이 주문을 무효로 한다. */
    private static final Duration PAYABLE_FOR = Duration.ofDays(7);

    private final JdbcClient jdbcClient;

    private final Orders orders;

    private final MemberLookup members;

    private final ShopService shop;

    private final ShopTexts texts;

    private final Clock clock;

    ShopQuoteService(JdbcClient jdbcClient, Orders orders, MemberLookup members, ShopService shop, ShopTexts texts,
            Clock clock) {
        this.jdbcClient = jdbcClient;
        this.orders = orders;
        this.members = members;
        this.shop = shop;
        this.texts = texts;
        this.clock = clock;
    }

    /** 회원이 견적을 요청한다. */
    public void request(MemberPrincipal member, ShopQuoteRequest input) {
        shop.limit(member);
        jdbcClient.sql("""
                INSERT INTO site.shop_quote (member_id, work, quantity, requested_at)
                VALUES (:member, :work, :quantity, :now)
                """)
                .param("member", member.id())
                .param("work", input.work()
                        .name())
                .param("quantity", input.quantity())
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    /** 요청 목록(최근 것부터). */
    @Transactional(readOnly = true)
    public PageResponse<ShopQuoteView> list(PageRequestParams page, Locale locale) {
        List<Row> rows = jdbcClient.sql("""
                SELECT * FROM site.shop_quote ORDER BY requested_at DESC, id DESC LIMIT :size OFFSET :offset
                """)
                .param("size", page.size())
                .param("offset", page.offset())
                .query((result, rowNumber) -> row(result))
                .list();
        Map<Long, String> nicknames = members.nicknames(rows.stream()
                .map(Row::memberId)
                .toList());
        long total = jdbcClient.sql("SELECT count(*) FROM site.shop_quote")
                .query(Long.class)
                .single();
        return PageResponse.of(rows.stream()
                .map(row -> view(row, nicknames, locale))
                .toList(), page, total);
    }

    /**
     * 요청 하나.
     *
     * @throws NotFoundException
     *             없는 요청일 때
     */
    @Transactional(readOnly = true)
    public ShopQuoteView get(long id, Locale locale) {
        Row row = find(id, SqlFragment.empty());
        return view(row, members.nicknames(List.of(row.memberId())), locale);
    }

    /**
     * 금액을 확정한다. 구매자가 확인하지 않은 주문이 있으면 새 금액의 주문으로 대체한다.
     *
     * @throws ConflictException
     *             이미 결제하거나 확인한 주문이 있을 때, 활성 회원이 아닐 때
     */
    @Transactional
    public ShopQuoteView price(long id, ShopQuotePriceRequest input, Locale locale) {
        Row row = find(id, SqlFragment.of(" FOR UPDATE"));
        OrderRequest request = orderRequest(row, input.totalWon());
        Optional<OrderView> active = orders.findActive(subject(id));
        if (active.isEmpty()) {
            orders.place(request);
        } else if (active.get()
                .status() == OrderStatus.PENDING) {
            String reason = input.reason();
            if (reason == null || reason.isBlank()) {
                throw InvalidInputException.of("reason", "site.shop.error.reason");
            }
            orders.replace(active.get()
                    .id(), request, reason);
        } else {
            throw new ConflictException("site.shop.error.quote-confirmed");
        }
        return get(id, locale);
    }

    private OrderRequest orderRequest(Row row, long totalWon) {
        // 주문 확인 화면과 계약 내용을 적은 문서는 구매자의 언어로 작성한다
        Locale locale = members.contact(row.memberId())
                .map(MemberContact::locale)
                .orElseThrow(() -> new ConflictException("site.shop.error.member-inactive"));
        ShopProduct product = ShopProduct.CUSTOM_WORK;
        OrderLine.Builder line = OrderLine.builder(product.kind(), texts.name(product, locale), totalWon, 1)
                .option(texts.text(row.work()
                        .labelKey(), locale) + " × " + row.quantity())
                .siteItemReference(product.id())
                .supplyTerms(texts.supply(product, locale))
                .withdrawal(product.withdrawal());
        for (String fact : product.facts()) {
            line.info(ShopTexts.factLabelKey(fact), texts.factValue(product, fact, locale));
        }
        return OrderRequest.builder(shop.buyer(row.memberId()))
                .line(line.build())
                .subject(subject(row.id()))
                .payableUntil(clock.instant()
                        .plus(PAYABLE_FOR))
                .locale(locale)
                .build();
    }

    private ShopQuoteView view(Row row, Map<Long, String> nicknames, Locale locale) {
        List<ShopQuoteOrder> made = new ArrayList<>();
        for (OrderView order : orders.history(subject(row.id()))) {
            made.addFirst(new ShopQuoteOrder(order.id(), order.orderNumber(), order.totalWon(), order.status(), order
                    .placedAt(),
                    order.voidReason()
                            .orElse(null)));
        }
        return new ShopQuoteView(row.id(), row.memberId(), nicknames.get(row.memberId()), texts.text(row.work()
                .labelKey(), locale), row.quantity(), row.requestedAt(), List.copyOf(made));
    }

    private static OrderSubject subject(long id) {
        return OrderSubject.of(SUBJECT, Long.toString(id));
    }

    private Row find(long id, SqlFragment lock) {
        return jdbcClient.sql("SELECT * FROM site.shop_quote WHERE id = :id" + lock.sql())
                .param("id", id)
                .query((result, rowNumber) -> row(result))
                .optional()
                .orElseThrow(NotFoundException::new);
    }

    private static Row row(ResultSet result) throws SQLException {
        return new Row(result.getLong("id"), result.getLong("member_id"), ShopQuoteWork.valueOf(result.getString(
                "work")), result.getInt("quantity"), result.getTimestamp("requested_at")
                        .toInstant());
    }

    /** 저장된 행. */
    private record Row(long id, long memberId, ShopQuoteWork work, int quantity, Instant requestedAt) {
    }
}
