package org.example.demo.sampleorder;

import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.sales.SeparatedTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecordItem;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 표시·광고 기록을 거래 기록으로 연결하는 견본. 구매자 정보가 없으므로 개인정보 항목을 비우고, 분리해 보관할 기록도 넘기지 않는다. 계약 테스트는
 * {@code SampleAdvertisementRecordContractTest}다.
 */
final class SampleAdvertisementRecords implements TradeRecordSource {

    private final JdbcClient jdbcClient;

    private final RetentionHoldType holdType;

    SampleAdvertisementRecords(JdbcClient jdbcClient, RetentionHoldType holdType) {
        this.jdbcClient = jdbcClient;
        this.holdType = holdType;
    }

    @Override
    public String key() {
        return SampleOrderFeature.ADVERTISEMENT_TYPE;
    }

    @Override
    public Set<TradeRecordKind> kinds() {
        return Set.of(TradeRecordKind.ADVERTISEMENT);
    }

    @Override
    public List<String> tables() {
        return List.of(SampleOrderFeature.ADVERTISEMENT_TABLE);
    }

    @Override
    public List<TradeRecordItem> items() {
        return List.of();
    }

    @Override
    public RetentionHoldType holdType() {
        return holdType;
    }

    @Override
    public List<SeparatedTradeRecord> separate(long memberId) {
        return List.of();
    }

    @Override
    public List<SeparatedTradeRecord> separateCompleted() {
        return List.of();
    }

    @Override
    public int purgeCompletedBefore(Map<TradeRecordKind, Instant> cutoffs, Set<Long> heldIds) {
        Instant cutoff = cutoffs.get(TradeRecordKind.ADVERTISEMENT);
        if (cutoff == null) {
            throw new IllegalStateException("표시·광고 기록의 기준 시각이 없습니다");
        }
        List<Long> expired = jdbcClient.sql("SELECT id FROM site.sample_advertisement WHERE ended_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff))
                .query((result, rowNumber) -> result.getLong(1))
                .list()
                .stream()
                .filter(id -> !heldIds.contains(id))
                .toList();
        if (expired.isEmpty()) {
            return 0;
        }
        return jdbcClient.sql("DELETE FROM site.sample_advertisement WHERE id IN (:ids)")
                .param("ids", expired)
                .update();
    }
}
