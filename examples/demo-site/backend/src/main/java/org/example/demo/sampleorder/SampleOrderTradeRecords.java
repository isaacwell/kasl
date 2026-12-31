package org.example.demo.sampleorder;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.sales.SeparatedTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecordItem;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 주문을 거래 기록으로 연결하는 견본. 계약·청약철회의 기록과 대금결제·공급의 기록을 한 행에 담는다(둘 다 5년이다). 계약 테스트는
 * {@code SampleOrderTradeRecordContractTest}다.
 */
final class SampleOrderTradeRecords implements TradeRecordSource {

    /**
     * 가입하지 않은 사람의 주문을 끝난 뒤 분리하기까지 기다리는 기간. 청약철회를 할 수 있는 동안에는 환급에 구매자 정보가 필요하다: 받은 상품이 표시·광고나 계약과 다르면 구매자는 공급받은 날부터
     * 3개월까지 청약철회를 할 수 있다(전자상거래법 제17조제3항). 계약 테스트의 한도인 넉 달보다는 짧아야 한다.
     */
    private static final Period GUEST_WAIT = Period.ofMonths(3);

    private final JdbcClient jdbcClient;

    private final RetentionHoldType holdType;

    private final Clock clock;

    SampleOrderTradeRecords(JdbcClient jdbcClient, RetentionHoldType holdType, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.holdType = holdType;
        this.clock = clock;
    }

    @Override
    public String key() {
        return SampleOrderFeature.TYPE;
    }

    @Override
    public Set<TradeRecordKind> kinds() {
        return Set.of(TradeRecordKind.CONTRACT, TradeRecordKind.PAYMENT_AND_SUPPLY);
    }

    @Override
    public List<String> tables() {
        return List.of(SampleOrderFeature.TABLE);
    }

    @Override
    public List<TradeRecordItem> items() {
        return List.of(TradeRecordItem.required("kasl.sales.record.field.name"),
                TradeRecordItem.required("kasl.sales.record.field.email"),
                TradeRecordItem.required("kasl.sales.record.field.phone"),
                TradeRecordItem.required("kasl.sales.record.field.address"));
    }

    @Override
    public RetentionHoldType holdType() {
        return holdType;
    }

    @Override
    public List<SeparatedTradeRecord> separate(long memberId) {
        // 끝나지 않은 거래도 회원 연결은 끊는다. 구매자 정보는 공급과 환급에 필요하므로 끝날 때까지 둔다
        jdbcClient.sql("UPDATE site.sample_order SET member_id = NULL, withdrawn = true WHERE member_id = :member")
                .param("member", memberId)
                .update();
        return separateCompleted();
    }

    @Override
    public List<SeparatedTradeRecord> separateCompleted() {
        List<SeparatedTradeRecord> records = jdbcClient.sql("""
                SELECT id, order_number, product, completed_at, buyer_name, buyer_email, buyer_phone, buyer_address
                  FROM site.sample_order
                 WHERE buyer_name IS NOT NULL
                   AND ((withdrawn AND completed_at IS NOT NULL)
                        OR (member_id IS NULL AND NOT withdrawn AND completed_at < :guestsBefore))
                 ORDER BY id
                   FOR UPDATE
                """)
                .param("guestsBefore", Timestamp.from(clock.instant()
                        .atZone(KstTime.ZONE)
                        .minus(GUEST_WAIT)
                        .toInstant()))
                .query((result, rowNumber) -> SeparatedTradeRecord
                        .builder(result.getLong("id"), kinds(), result.getString(
                                "order_number"),
                                result.getTimestamp("completed_at")
                                        .toInstant())
                        .name(result.getString("buyer_name"))
                        .email(result.getString("buyer_email"))
                        .phone(result.getString("buyer_phone"))
                        .address(result.getString("buyer_address"))
                        .fields(List.of(new RetainedField("site.sample-order.product", result.getString("product"))))
                        .build())
                .list();
        // 돌려준 기록만 비운다: 비운 기록은 다음 매일 작업이 다시 돌려주지 않는다
        for (SeparatedTradeRecord separated : records) {
            jdbcClient.sql("""
                    UPDATE site.sample_order
                       SET buyer_name = NULL, buyer_email = NULL, buyer_phone = NULL, buyer_address = NULL
                     WHERE id = :id
                    """)
                    .param("id", separated.sourceId())
                    .update();
        }
        return records;
    }

    @Override
    public int purgeCompletedBefore(Map<TradeRecordKind, Instant> cutoffs, Set<Long> heldIds) {
        // 두 종류의 기간이 같아 하나만 본다. 기간이 다른 종류를 담으면 TradeRecordSource를 나눈다
        Instant cutoff = cutoffs.get(TradeRecordKind.CONTRACT);
        if (cutoff == null) {
            throw new IllegalStateException("계약 기록의 기준 시각이 없습니다");
        }
        List<Long> expired = jdbcClient.sql("SELECT id FROM site.sample_order WHERE completed_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff))
                .query((result, rowNumber) -> result.getLong(1))
                .list()
                .stream()
                .filter(id -> !heldIds.contains(id))
                .toList();
        if (expired.isEmpty()) {
            return 0;
        }
        return jdbcClient.sql("DELETE FROM site.sample_order WHERE id IN (:ids)")
                .param("ids", expired)
                .update();
    }
}
