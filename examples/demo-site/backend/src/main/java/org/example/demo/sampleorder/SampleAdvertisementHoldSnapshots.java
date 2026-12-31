package org.example.demo.sampleorder;

import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 표시·광고 기록에 법적 보류를 등록하는 순간의 사본. */
final class SampleAdvertisementHoldSnapshots implements HoldSnapshotSource {

    /** 법적 보류를 등록할 표시·광고의 검색. */
    static final String SEARCH_SQL = """
            SELECT id, title AS label, started_at AS date
              FROM site.sample_advertisement
             WHERE title ILIKE :pattern ESCAPE '\\' OR content ILIKE :pattern ESCAPE '\\' OR id = :id
            """;

    private final JdbcClient jdbcClient;

    SampleAdvertisementHoldSnapshots(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<HoldSnapshot> snapshot(long targetId) {
        return jdbcClient.sql("SELECT title, content FROM site.sample_advertisement WHERE id = :id")
                .param("id", targetId)
                .query((result, rowNumber) -> HoldSnapshot.of(List.of(
                        new RetainedField("site.sample-advertisement.title", result.getString("title")),
                        new RetainedField("site.sample-advertisement.content", result.getString("content"))), null,
                        null))
                .optional();
    }

    @Override
    public MemberAuthored memberAuthored() {
        return MemberAuthored.none("사이트가 한 표시·광고의 기록이다. 회원이 작성하지 않는다");
    }
}
