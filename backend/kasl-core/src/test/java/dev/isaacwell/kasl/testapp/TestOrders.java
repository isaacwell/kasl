package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.autoconfigure.internal.OnSellingSiteCondition;
import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.sales.SeparatedTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecordItem;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 테스트용 사이트의 주문. 물건이나 유료 서비스의 판매를 설정한 테스트에만 거래 기록으로 등록한다. 나머지 테스트에서는 표만 있다({@link TestOrderTable}). */
@Configuration(proxyBeanMethods = false)
@Conditional(OnSellingSiteCondition.class)
public class TestOrders {

    /** 거래 기록의 이름이자 보류 종류의 이름. */
    public static final String KEY = "test-order";

    @Bean
    RetentionHoldType testOrderRetentionHoldType(JdbcClient jdbcClient) {
        return RetentionHoldType.of(KEY, "test.order.label", HoldTargetReauth.REQUIRED,
                RetentionHoldTargetSearch.sql(jdbcClient, """
                        SELECT id, order_number AS label, buyer_name AS author, CAST(NULL AS date) AS date
                          FROM site.test_order
                         WHERE buyer_name ILIKE :pattern ESCAPE '\\' OR id = :id
                        """), new HoldSnapshotSource() {

                    @Override
                    public Optional<HoldSnapshot> snapshot(long targetId) {
                        return jdbcClient.sql("SELECT to_jsonb(o)::text FROM site.test_order o WHERE id = :id")
                                .param("id", targetId)
                                .query((result, rowNumber) -> result.getString(1))
                                .optional()
                                .map(record -> HoldSnapshot.of(List.of(new RetainedField("test.order.label", record)),
                                        null, null));
                    }

                    @Override
                    public MemberAuthored memberAuthored() {
                        return MemberAuthored.by((memberId, from, until) -> jdbcClient
                                .sql("SELECT id FROM site.test_order WHERE member_id = :member")
                                .param("member", memberId)
                                .query((result, rowNumber) -> result.getLong(1))
                                .list());
                    }
                });
    }

    @Bean
    TradeRecordSource testOrderTradeRecords(JdbcClient jdbcClient, RetentionHoldType testOrderRetentionHoldType,
            Clock clock) {
        return new Source(jdbcClient, testOrderRetentionHoldType, clock);
    }

    private record Source(JdbcClient jdbcClient, RetentionHoldType holdType, Clock clock) implements TradeRecordSource {

        @Override
        public String key() {
            return KEY;
        }

        @Override
        public Set<TradeRecordKind> kinds() {
            return Set.of(TradeRecordKind.CONTRACT, TradeRecordKind.PAYMENT_AND_SUPPLY);
        }

        @Override
        public List<String> tables() {
            return List.of("site.test_order");
        }

        @Override
        public List<TradeRecordItem> items() {
            return List.of(TradeRecordItem.required("kasl.sales.record.field.name"),
                    TradeRecordItem.optional("kasl.sales.record.field.phone"));
        }

        @Override
        public List<SeparatedTradeRecord> separate(long memberId) {
            jdbcClient.sql("UPDATE site.test_order SET member_id = NULL, withdrawn = true WHERE member_id = :member")
                    .param("member", memberId)
                    .update();
            return separateCompleted();
        }

        @Override
        public List<SeparatedTradeRecord> separateCompleted() {
            List<SeparatedTradeRecord> records = jdbcClient.sql("""
                    SELECT * FROM site.test_order
                     WHERE buyer_name IS NOT NULL
                       AND ((withdrawn AND completed_at IS NOT NULL)
                            OR (member_id IS NULL AND NOT withdrawn AND completed_at < :guests))
                    """)
                    .param("guests", Timestamp.from(clock.instant()
                            .minus(Duration.ofDays(7))))
                    .query((result, rowNumber) -> SeparatedTradeRecord.builder(result.getLong("id"), kinds(), result
                            .getString("order_number"),
                            result.getTimestamp("completed_at")
                                    .toInstant())
                            .name(result.getString("buyer_name"))
                            .email(result.getString("buyer_email"))
                            .phone(result.getString("buyer_phone"))
                            .address(result.getString("buyer_address"))
                            .fields(List.of(new RetainedField("test.order.label", result.getString("product"))))
                            .build())
                    .list();
            for (SeparatedTradeRecord separated : records) {
                jdbcClient.sql("""
                        UPDATE site.test_order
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
            Instant cutoff = cutoffs.get(TradeRecordKind.CONTRACT);
            if (cutoff == null) {
                throw new IllegalStateException("계약 기록의 기준 시각이 없습니다");
            }
            List<Long> ids = jdbcClient.sql("SELECT id FROM site.test_order WHERE completed_at < :cutoff")
                    .param("cutoff", Timestamp.from(cutoff))
                    .query((result, rowNumber) -> result.getLong(1))
                    .list()
                    .stream()
                    .filter(id -> !heldIds.contains(id))
                    .toList();
            if (ids.isEmpty()) {
                return 0;
            }
            return jdbcClient.sql("DELETE FROM site.test_order WHERE id IN (:ids)")
                    .param("ids", ids)
                    .update();
        }
    }
}
