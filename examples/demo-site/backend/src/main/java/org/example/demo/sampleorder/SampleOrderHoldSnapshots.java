package org.example.demo.sampleorder;

import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 주문에 법적 보류를 등록하는 순간의 사본. */
final class SampleOrderHoldSnapshots implements HoldSnapshotSource {

    /** 법적 보류를 등록할 주문의 검색. */
    static final String SEARCH_SQL = """
            SELECT id, order_number AS label, ordered_at AS date, buyer_name AS detail
              FROM site.sample_order
             WHERE order_number ILIKE :pattern ESCAPE '\\' OR buyer_name ILIKE :pattern ESCAPE '\\' OR id = :id
            """;

    private final JdbcClient jdbcClient;

    SampleOrderHoldSnapshots(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<HoldSnapshot> snapshot(long targetId) {
        return jdbcClient.sql("SELECT to_jsonb(o)::text FROM site.sample_order o WHERE id = :id")
                .param("id", targetId)
                .query(String.class)
                .optional()
                .map(order -> HoldSnapshot.of(List.of(new RetainedField(SampleOrderFeature.NAME_KEY, order)), null,
                        null));
    }

    @Override
    public MemberAuthored memberAuthored() {
        return MemberAuthored.by((memberId, from, until) -> jdbcClient
                .sql("SELECT id FROM site.sample_order WHERE member_id = :member")
                .param("member", memberId)
                .query((result, rowNumber) -> result.getLong(1))
                .list());
    }
}
