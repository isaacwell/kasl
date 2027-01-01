package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.sales.SeparatedTradeRecord;
import dev.isaacwell.kasl.sales.StoredTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 분리 보관한 거래 기록의 표({@code kasl_retained.trade_record}). 고치는 메소드가 없다. */
public class TradeRecordRepository {

    private static final int DELETE_BATCH = 1000;

    /**
     * 받지 않은 이름을 저장하는 값. 열이 NOT NULL이고, 그 제약을 없애면 NULL을 모르는 이전 버전의 앱이 배포 중이나 되돌린 뒤에 그 행을 읽는다. 읽을 때는 {@code null}로 돌려준다.
     */
    private static final String NO_NAME = "";

    private static final String COLUMNS = """
            SELECT id, source_key, source_id, kinds, reference, completed_at, expires_on, separated_at,
                   NULLIF(name, '') AS name, email,
                   phone, address, fields::text AS fields
              FROM kasl_retained.trade_record
            """;

    private static final String MATCHES = """
             WHERE name ILIKE :pattern ESCAPE '\\' OR email ILIKE :pattern ESCAPE '\\'
                OR phone ILIKE :pattern ESCAPE '\\' OR reference ILIKE :pattern ESCAPE '\\'
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public TradeRecordRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 분리한 기록을 둔다. 같은 기록을 두 번 넘기면 예외가 난다. */
    public void insert(String sourceKey, SeparatedTradeRecord record, LocalDate expiresOn, Instant now) {
        List<Map<String, String>> fields = new ArrayList<>();
        for (RetainedField field : record.fields()) {
            Map<String, String> value = new LinkedHashMap<>();
            value.put("labelKey", field.labelKey());
            value.put("value", field.value());
            fields.add(value);
        }
        String kinds = record.kinds()
                .stream()
                .sorted()
                .map(Enum::name)
                .collect(Collectors.joining(","));
        jdbcClient.sql("""
                INSERT INTO kasl_retained.trade_record (source_key, source_id, kinds, reference, completed_at,
                                                        expires_on, separated_at, name, email, phone, address, fields)
                VALUES (:sourceKey, :sourceId, :kinds, :reference, :completedAt, :expiresOn, :now, :name, :email,
                        :phone, :address, CAST(:fields AS jsonb))
                """)
                .param("sourceKey", sourceKey)
                .param("sourceId", record.sourceId())
                .param("kinds", kinds)
                .param("reference", record.reference())
                .param("completedAt", Timestamp.from(record.completedAt()))
                .param("expiresOn", Date.valueOf(expiresOn))
                .param("now", Timestamp.from(now))
                .param("name", Objects.requireNonNullElse(record.name(), NO_NAME))
                .param("email", record.email(), Types.VARCHAR)
                .param("phone", record.phone(), Types.VARCHAR)
                .param("address", record.address(), Types.VARCHAR)
                .param("fields", Json.write(fields))
                .update();
    }

    /** 이름, 전자우편주소, 전화번호, 거래 번호에 그 말이 든 기록. 늦게 분리한 것부터. */
    public List<StoredTradeRecord> search(String query, long offset, int limit) {
        return jdbcClient.sql(COLUMNS + MATCHES + " ORDER BY id DESC OFFSET :offset LIMIT :limit")
                .param("pattern", RetentionHoldTargetSearch.containing(query))
                .param("offset", offset)
                .param("limit", limit)
                .query(TradeRecordRepository::read)
                .list();
    }

    /** {@link #search}가 찾는 모든 기록의 수. */
    public long count(String query) {
        return jdbcClient.sql("SELECT count(*) FROM kasl_retained.trade_record" + MATCHES)
                .param("pattern", RetentionHoldTargetSearch.containing(query))
                .query((result, rowNumber) -> result.getLong(1))
                .single();
    }

    /** 모든 기록의 수. */
    public long total() {
        return jdbcClient.sql("SELECT count(*) FROM kasl_retained.trade_record")
                .query(Long.class)
                .single();
    }

    /** 기록 하나. */
    public Optional<StoredTradeRecord> find(long id) {
        return jdbcClient.sql(COLUMNS + " WHERE id = :id")
                .param("id", id)
                .query(TradeRecordRepository::read)
                .optional();
    }

    /** 넘긴 쪽과 거래 번호가 같은 기록. */
    public List<StoredTradeRecord> findByReference(String sourceKey, String reference) {
        return jdbcClient.sql(COLUMNS + " WHERE source_key = :source AND reference = :reference ORDER BY id")
                .param("source", sourceKey)
                .param("reference", reference)
                .query(TradeRecordRepository::read)
                .list();
    }

    /**
     * 거래 번호가 같은 다른 기록. 먼저 끝난 것부터. 분리한 뒤의 청약철회나 불만은 별도 기록이고 넘긴 쪽도 다를 수 있어 거래 번호만 비교한다.
     *
     * @param limit
     *            가장 많은 수
     */
    public List<StoredTradeRecord> findRelated(StoredTradeRecord record, int limit) {
        return jdbcClient.sql(COLUMNS
                + " WHERE reference = :reference AND id <> :id ORDER BY completed_at, id LIMIT :limit")
                .param("reference", record.reference())
                .param("id", record.id())
                .param("limit", limit)
                .query(TradeRecordRepository::read)
                .list();
    }

    /** 파기하는 날이 된 기록과, 그 기록과 같은 거래의 다른 기록. */
    public List<Candidate> expiredAndRelated(LocalDate today) {
        return jdbcClient.sql("""
                SELECT t.id, t.source_key, t.source_id, t.reference, t.expires_on <= :today AS expired
                  FROM kasl_retained.trade_record t
                 WHERE (t.source_key, t.reference) IN (SELECT e.source_key, e.reference
                                                         FROM kasl_retained.trade_record e
                                                        WHERE e.expires_on <= :today)
                """)
                .param("today", Date.valueOf(today))
                .query((result, rowNumber) -> new Candidate(result.getLong("id"), result.getString("source_key"),
                        result.getLong("source_id"), result.getString("reference"), result.getBoolean("expired")))
                .list();
    }

    /** 지우고 지운 수를 돌려준다. */
    public int delete(List<Long> ids) {
        int deleted = 0;
        for (int from = 0; from < ids.size(); from += DELETE_BATCH) {
            deleted += jdbcClient.sql("DELETE FROM kasl_retained.trade_record WHERE id IN (:ids)")
                    .param("ids", ids.subList(from, Math.min(ids.size(), from + DELETE_BATCH)))
                    .update();
        }
        return deleted;
    }

    private static StoredTradeRecord read(ResultSet result, int rowNumber) throws SQLException {
        List<RetainedField> fields = new ArrayList<>();
        if (Json.read(result.getString("fields")) instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> map && map.get("labelKey") instanceof String label
                        && map.get("value") instanceof String value) {
                    fields.add(new RetainedField(label, value));
                }
            }
        }
        return new StoredTradeRecord(result.getLong("id"), result.getString("source_key"), result.getLong("source_id"),
                Arrays.stream(result.getString("kinds")
                        .split(","))
                        .map(TradeRecordKind::valueOf)
                        .collect(Collectors.toSet()),
                result.getString("reference"), result.getTimestamp("completed_at")
                        .toInstant(),
                result.getDate("expires_on")
                        .toLocalDate(),
                result.getTimestamp("separated_at")
                        .toInstant(),
                result.getString("name"), result.getString("email"), result.getString("phone"),
                result.getString("address"), fields);
    }

    /**
     * 파기할지 판단하는 기록.
     *
     * @param id
     *            번호
     * @param sourceKey
     *            넘긴 쪽의 이름
     * @param sourceId
     *            원래 표의 번호
     * @param reference
     *            거래 번호
     * @param expired
     *            파기하는 날이 되었는지
     */
    public record Candidate(long id, String sourceKey, long sourceId, String reference, boolean expired) {
    }
}
