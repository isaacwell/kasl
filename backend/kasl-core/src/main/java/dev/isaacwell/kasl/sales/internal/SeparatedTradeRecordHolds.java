package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.sales.StoredTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecords;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 분리 보관한 거래 기록에 법적 보류를 거는 종류: 분쟁이 이어지거나 영장을 받은 기록을 기간이 지나도 지키게 한다. */
public final class SeparatedTradeRecordHolds {

    private SeparatedTradeRecordHolds() {
    }

    /** 이름, 전자우편주소, 전화번호, 거래 번호로 찾는 종류. 이름을 받지 않은 기록은 연락처로, 연락처도 없으면 거래 번호로 알아본다. */
    public static RetentionHoldType type(JdbcClient jdbcClient, TradeRecordRepository repository) {
        return RetentionHoldType.of(TradeRecords.HOLD_TYPE, "kasl.retention.type." + TradeRecords.HOLD_TYPE,
                HoldTargetReauth.REQUIRED,
                RetentionHoldTargetSearch.sql(jdbcClient,
                        """
                                SELECT id, COALESCE(NULLIF(name, ''), email, phone, reference) AS label, completed_at AS date,
                                       CASE WHEN COALESCE(NULLIF(name, ''), email, phone) IS NOT NULL THEN reference END AS detail
                                  FROM kasl_retained.trade_record
                                 WHERE name ILIKE :pattern ESCAPE '\\' OR email ILIKE :pattern ESCAPE '\\'
                                    OR phone ILIKE :pattern ESCAPE '\\' OR reference ILIKE :pattern ESCAPE '\\'
                                    OR id = :id
                                """),
                new Snapshots(repository));
    }

    private record Snapshots(TradeRecordRepository repository) implements HoldSnapshotSource {

        @Override
        public Optional<HoldSnapshot> snapshot(long targetId) {
            return repository.find(targetId)
                    .map(record -> HoldSnapshot.of(fields(record), null, record.completedAt()));
        }

        @Override
        public MemberAuthored memberAuthored() {
            return MemberAuthored.none("탈퇴한 구매자의 기록이다. 회원과 이어지는 값이 없다");
        }

        private static List<RetainedField> fields(StoredTradeRecord record) {
            List<RetainedField> fields = new ArrayList<>();
            add(fields, "reference", record.reference());
            add(fields, "name", record.name());
            add(fields, "email", record.email());
            add(fields, "phone", record.phone());
            add(fields, "address", record.address());
            fields.addAll(record.fields());
            return fields;
        }

        private static void add(List<RetainedField> fields, String name, @Nullable String value) {
            if (value != null) {
                fields.add(new RetainedField("kasl.sales.record.field." + name, value));
            }
        }
    }
}
