package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 보류 시점 사본({@code kasl_retained.hold_snapshot}, {@code kasl_retained.hold_snapshot_file})의 저장소.
 */
public class HoldSnapshotRepository {

    private static final String COLUMNS = """
            s.id, s.hold_id, s.target_type, s.target_id, s.via, s.member_id, s.written_at, s.restricted, s.captured_at,
            jsonb_array_length(s.fields) AS field_count,
            (SELECT count(*) FROM kasl_retained.hold_snapshot_file f WHERE f.snapshot_id = s.id) AS file_count,
            (SELECT coalesce(sum(f.size_bytes), 0) FROM kasl_retained.hold_snapshot_file f
              WHERE f.snapshot_id = s.id) AS file_bytes
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public HoldSnapshotRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 사본 하나를 적는다. 같은 보류에 같은 대상이 이미 있으면 적지 않는다(회원 보류가 같은 대상을 두 번 찾았다).
     *
     * @param fields
     *            칸. 암호화할 칸({@link RetainedField#secret()})의 값은 {@code sealed}의 암호문으로 바꿔 적는다
     * @param sealed
     *            암호화할 칸의 암호문(그 칸들의 순서)과 감싼 키. 암호화할 칸이 없으면 {@code null}
     * @return 새 사본의 id. 이미 있으면 빈 값
     */
    public Optional<Long> insert(long holdId, String targetType, long targetId, RetainedSnapshot.Via via,
            @Nullable Long memberId, @Nullable Instant writtenAt, List<RetainedField> fields,
            FileVault.@Nullable SealedTexts sealed, Instant now) {
        List<Map<String, String>> values = new ArrayList<>();
        int next = 0;
        for (RetainedField field : fields) {
            Map<String, String> value = new LinkedHashMap<>();
            value.put("labelKey", field.labelKey());
            if (field.secret()) {
                if (sealed == null) {
                    throw new IllegalArgumentException("암호화할 열의 암호문이 없습니다: " + field.labelKey());
                }
                value.put("sealed", sealed.sealed()
                        .get(next++));
            } else {
                value.put("value", field.value());
            }
            values.add(value);
        }
        return jdbcClient.sql("""
                INSERT INTO kasl_retained.hold_snapshot (hold_id, target_type, target_id, via, member_id, written_at,
                                                         fields, text_key_name, text_wrapped_key, captured_at)
                VALUES (:hold, :type, :target, :via, :member, :writtenAt, CAST(:fields AS jsonb), :keyName,
                        :wrappedKey, :now)
                ON CONFLICT (hold_id, target_type, target_id) DO NOTHING
                RETURNING id
                """)
                .param("hold", holdId)
                .param("type", targetType)
                .param("target", targetId)
                .param("via", via.name())
                .param("member", memberId, Types.BIGINT)
                .param("writtenAt", writtenAt == null ? null : Timestamp.from(writtenAt), Types.TIMESTAMP)
                .param("fields", Json.write(values))
                .param("keyName", sealed == null ? null : sealed.keyName(), Types.VARCHAR)
                .param("wrappedKey", sealed == null ? null : sealed.wrappedKey(), Types.VARCHAR)
                .param("now", Timestamp.from(now))
                .query((result, rowNumber) -> result.getLong(1))
                .optional();
    }

    /** 사본에 복사한 파일 하나를 적는다. */
    public void insertFile(long snapshotId, FileVault.Preserved file) {
        jdbcClient.sql("""
                INSERT INTO kasl_retained.hold_snapshot_file (snapshot_id, file_id, original_name, content_type,
                                                              size_bytes, sha256, vault_name, wrapped_key)
                VALUES (:snapshot, :fileId, :name, :contentType, :size, :sha256, :vault, :key)
                """)
                .param("snapshot", snapshotId)
                .param("fileId", file.fileId())
                .param("name", file.originalName())
                .param("contentType", file.contentType())
                .param("size", file.sizeBytes())
                .param("sha256", file.sha256())
                .param("vault", file.vaultName())
                .param("key", file.wrappedKey())
                .update();
    }

    /** 그 보류의 사본(내용 없이). 뜬 순서대로. */
    public List<RetainedSnapshot> ofHold(long holdId) {
        return jdbcClient.sql("SELECT " + COLUMNS + """
                  FROM kasl_retained.hold_snapshot s
                 WHERE s.hold_id = :hold
                 ORDER BY s.id
                """)
                .param("hold", holdId)
                .query(HoldSnapshotRepository::map)
                .list();
    }

    /** 사본 하나(내용 없이). */
    public Optional<RetainedSnapshot> find(long snapshotId) {
        return jdbcClient.sql("SELECT " + COLUMNS + """
                  FROM kasl_retained.hold_snapshot s
                 WHERE s.id = :id
                """)
                .param("id", snapshotId)
                .query(HoldSnapshotRepository::map)
                .optional();
    }

    /**
     * 그 대상의 사본과, 사본 파일의 내용(SHA-256)이 주어진 것과 같은 사본에 열람 제한 표시를 켠다. 이미 켠 것은 세지 않는다.
     *
     * @return 이번에 켠 사본의 수
     */
    public int restrict(String targetType, long targetId, Collection<String> sha256s) {
        return jdbcClient.sql("""
                UPDATE kasl_retained.hold_snapshot s
                   SET restricted = true
                 WHERE NOT s.restricted
                   AND ((s.target_type = :type AND s.target_id = :target)
                        OR EXISTS (SELECT 1 FROM kasl_retained.hold_snapshot_file f
                                    WHERE f.snapshot_id = s.id AND f.sha256 = ANY (:sha256s)))
                """)
                .param("type", targetType)
                .param("target", targetId)
                .param("sha256s", sha256s.toArray(String[]::new))
                .update();
    }

    /** 사본의 칸(암호화한 칸은 암호문 그대로)과 감싼 키. */
    public StoredFields fields(long snapshotId) {
        return jdbcClient.sql("""
                SELECT fields::text, text_key_name, text_wrapped_key FROM kasl_retained.hold_snapshot WHERE id = :id
                """)
                .param("id", snapshotId)
                .query((result, rowNumber) -> new StoredFields(parse(result.getString(1)), result.getString(2), result
                        .getString(3)))
                .optional()
                .orElse(new StoredFields(List.of(), null, null));
    }

    private static List<StoredField> parse(@Nullable String json) {
        List<StoredField> fields = new ArrayList<>();
        if (json != null && Json.read(json) instanceof List<?> items) {
            for (Object item : items) {
                if (!(item instanceof Map<?, ?> map) || !(map.get("labelKey") instanceof String label)) {
                    continue;
                }
                if (map.get("value") instanceof String value) {
                    fields.add(new StoredField(label, value, false));
                } else if (map.get("sealed") instanceof String sealed) {
                    fields.add(new StoredField(label, sealed, true));
                }
            }
        }
        return List.copyOf(fields);
    }

    /** 사본의 파일. */
    public List<StoredFile> files(long snapshotId) {
        return jdbcClient.sql("""
                SELECT id, file_id, original_name, content_type, size_bytes, sha256, vault_name, wrapped_key
                  FROM kasl_retained.hold_snapshot_file
                 WHERE snapshot_id = :snapshot
                 ORDER BY id
                """)
                .param("snapshot", snapshotId)
                .query((result, rowNumber) -> new StoredFile(new RetainedSnapshot.File(result.getLong("id"),
                        result.getString("file_id"), result.getString("original_name"),
                        result.getString("content_type"), result.getLong("size_bytes"), result.getString("sha256")),
                        result.getString("vault_name"), result.getString("wrapped_key")))
                .list();
    }

    /** 그 보류의 사본 파일의 암호문 이름. */
    public List<String> vaultNamesOfHold(long holdId) {
        return jdbcClient.sql("""
                SELECT f.vault_name
                  FROM kasl_retained.hold_snapshot_file f
                  JOIN kasl_retained.hold_snapshot s ON s.id = f.snapshot_id
                 WHERE s.hold_id = :hold
                 ORDER BY f.id
                """)
                .param("hold", holdId)
                .query((result, rowNumber) -> result.getString(1))
                .list();
    }

    /** 그 보류의 사본 수(종류별, 이름순). */
    public Map<String, Long> countsByType(long holdId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbcClient.sql("""
                SELECT target_type, count(*) AS count
                  FROM kasl_retained.hold_snapshot
                 WHERE hold_id = :hold
                 GROUP BY target_type
                 ORDER BY target_type
                """)
                .param("hold", holdId)
                .query((result, rowNumber) -> counts.put(result.getString("target_type"), result.getLong("count")))
                .list();
        return counts;
    }

    /** 그 보류의 사본을 지운다(파일 행과 감싼 키는 함께 지워진다). */
    public int deleteOfHold(long holdId) {
        return jdbcClient.sql("DELETE FROM kasl_retained.hold_snapshot WHERE hold_id = :hold")
                .param("hold", holdId)
                .update();
    }

    /** 사본이 남아 있는 보류의 id. */
    public List<Long> holdIdsWithSnapshots() {
        return jdbcClient.sql("SELECT DISTINCT hold_id FROM kasl_retained.hold_snapshot ORDER BY hold_id")
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    private static RetainedSnapshot map(ResultSet result, int rowNumber) throws SQLException {
        long memberId = result.getLong("member_id");
        Long member = result.wasNull() ? null : memberId;
        Timestamp written = result.getTimestamp("written_at");
        return new RetainedSnapshot(result.getLong("id"), result.getLong("hold_id"), result.getString("target_type"),
                result.getLong("target_id"), RetainedSnapshot.Via.valueOf(result.getString("via")), member,
                written == null ? null : written.toInstant(), result.getInt("field_count"),
                result.getInt("file_count"), result.getLong("file_bytes"), result.getBoolean("restricted"),
                result.getTimestamp("captured_at")
                        .toInstant());
    }

    /**
     * 저장된 칸 하나.
     *
     * @param labelKey
     *            칸 이름의 메시지 키
     * @param stored
     *            값. 암호화한 칸이면 암호문
     * @param sealed
     *            암호화한 칸인지
     */
    public record StoredField(String labelKey, String stored, boolean sealed) {
    }

    /**
     * 사본의 칸과 암호화한 칸을 푸는 데 필요한 것.
     *
     * @param fields
     *            칸(적은 순서)
     * @param keyName
     *            감싼 키의 이름. 암호화한 칸이 없으면 {@code null}
     * @param wrappedKey
     *            감싼 데이터 키. 암호화한 칸이 없으면 {@code null}
     */
    public record StoredFields(List<StoredField> fields, @Nullable String keyName, @Nullable String wrappedKey) {
    }

    /**
     * 사본 파일 하나와 그 암호문을 여는 데 필요한 것.
     *
     * @param file
     *            파일 정보
     * @param vaultName
     *            암호문 이름
     * @param wrappedKey
     *            감싼 데이터 키
     */
    public record StoredFile(RetainedSnapshot.File file, String vaultName, String wrappedKey) {
    }
}
