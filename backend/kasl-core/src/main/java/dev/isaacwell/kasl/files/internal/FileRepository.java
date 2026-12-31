package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.ImageDescription;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.RequestedDescriptions;
import dev.isaacwell.kasl.files.StoredFile;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 파일 테이블({@code kasl.file}, {@code file_variant}, {@code file_link}, {@code file_owner})의 SQL.
 *
 * <p>
 * JPA 엔티티가 아니라 SQL로 쓴다. 공개 상태 계산과 연결 비교가 행 여러 개를 한 번에 다루는 집합 연산이고, 글 저장과 같은 트랜잭션(같은 DB 연결)에 그대로 들어가야 하기 때문이다. 파일을 고치는
 * 작업은 먼저 파일 행을 id 순서로 잠가({@link #lock}) 같은 파일을 다루는 다른 트랜잭션과 순서를 맞춘다.
 */
public class FileRepository {

    private static final String FILE_COLUMNS = """
            f.id, f.public_id, f.kind, f.storage_key, f.original_name, f.content_type, f.size_bytes, f.sha256,
            f.width, f.height, f.default_alt, f.visibility, f.quarantined_at, f.uploaded_by,
            f.created_at
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public FileRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * DB의 파일 행. 밖으로 나가는 값({@link StoredFile})에 DB 안에서만 쓰는 id를 붙였다.
     *
     * @param dbId
     *            {@code file.id}
     * @param file
     *            파일
     */
    public record FileRow(long dbId, StoredFile file) {
    }

    // ---- 파일 ----

    /** 파일 행을 넣고 DB id를 돌려준다. */
    public long insertFile(StoredFile file) {
        return insertFile(file, null);
    }

    /** 파일 행을 넣고 DB id를 돌려준다. 이미지는 올릴 때의 슬롯 이름을 함께 적는다. */
    public long insertFile(StoredFile file, @Nullable String slot) {
        return jdbcClient.sql("""
                INSERT INTO kasl.file (public_id, kind, storage_key, original_name, content_type, size_bytes, sha256,
                                       width, height, default_alt, visibility, uploaded_by, created_at, slot)
                VALUES (:publicId, :kind, :storageKey, :originalName, :contentType, :sizeBytes, :sha256,
                        :width, :height, :defaultAlt, 'PRIVATE', :uploadedBy, :createdAt, :slot)
                RETURNING id
                """)
                .param("slot", slot)
                .param("publicId", file.id())
                .param("kind", file.kind()
                        .name())
                .param("storageKey", file.storageKey())
                .param("originalName", file.originalName())
                .param("contentType", file.contentType())
                .param("sizeBytes", file.sizeBytes())
                .param("sha256", file.sha256())
                .param("width", file.width())
                .param("height", file.height())
                .param("defaultAlt", file.defaultAlt())
                .param("uploadedBy", file.uploadedBy())
                .param("createdAt", Timestamp.from(file.createdAt()))
                .query(Long.class)
                .single();
    }

    /** 사본 행을 넣는다. */
    public void insertVariant(long fileDbId, FileVariant variant) {
        jdbcClient.sql("""
                INSERT INTO kasl.file_variant (file_id, name, storage_key, width, height, size_bytes)
                VALUES (:fileId, :name, :storageKey, :width, :height, :sizeBytes)
                """)
                .param("fileId", fileDbId)
                .param("name", variant.name())
                .param("storageKey", variant.storageKey())
                .param("width", variant.width())
                .param("height", variant.height())
                .param("sizeBytes", variant.sizeBytes())
                .update();
    }

    /** 파일 id로 찾는다. */
    public Optional<FileRow> findByPublicId(String publicId) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + " FROM kasl.file f WHERE f.public_id = :publicId")
                .param("publicId", publicId)
                .query(FileRepository::mapFile)
                .optional();
    }

    /** 저장 경로(보관본이나 사본)로 그 파일을 찾는다. */
    public Optional<FileRow> findByStorageKey(String storageKey) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + """
                  FROM kasl.file f
                 WHERE f.storage_key = :key
                    OR f.id = (SELECT v.file_id FROM kasl.file_variant v WHERE v.storage_key = :key)
                """)
                .param("key", storageKey)
                .query(FileRepository::mapFile)
                .optional();
    }

    /** 파일 행을 id 순서로 잠그고 읽는다. 없는 id는 결과에 없다. */
    public List<FileRow> lock(Collection<String> publicIds) {
        if (publicIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM kasl.file f
                         WHERE f.public_id IN (:publicIds)
                         ORDER BY f.id FOR UPDATE
                        """.formatted(FILE_COLUMNS))
                .param("publicIds", publicIds)
                .query(FileRepository::mapFile)
                .list();
    }

    /** 그 종류의 글 가운데 하나라도 같은 자리에 이 파일을 연결하고 있는지. */
    public boolean linkedAt(long fileDbId, String ownerType, String role) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.file_link
                                WHERE file_id = :fileId AND owner_type = :ownerType AND role = :role)
                """)
                .param("fileId", fileDbId)
                .param("ownerType", ownerType)
                .param("role", role)
                .query(Boolean.class)
                .single();
    }

    /** 그 소유자에 연결된 파일 행을 id 순서로 잠그고 읽는다. */
    public List<FileRow> lockLinkedTo(Owner owner) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + """
                  FROM kasl.file f
                 WHERE f.id IN (SELECT l.file_id FROM kasl.file_link l
                                 WHERE l.owner_type = :ownerType AND l.owner_id = :ownerId)
                 ORDER BY f.id
                   FOR UPDATE
                """)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .query(FileRepository::mapFile)
                .list();
    }

    /** 파일의 사본. */
    public List<FileVariant> variants(long fileDbId) {
        return jdbcClient.sql("""
                SELECT name, storage_key, width, height, size_bytes
                  FROM kasl.file_variant WHERE file_id = :fileId ORDER BY width, name
                """)
                .param("fileId", fileDbId)
                .query((result, rowNumber) -> new FileVariant(result.getString("name"), result.getString("storage_key"),
                        result.getInt("width"), result.getInt("height"), result.getLong("size_bytes")))
                .list();
    }

    /** 여러 파일의 사본을 한 번에 읽는다(파일 id → 사본, 폭 순서). 사본이 없는 파일은 결과에 없다. */
    public Map<String, List<FileVariant>> variantsByPublicIds(Collection<String> publicIds) {
        Map<String, List<FileVariant>> result = new HashMap<>();
        if (publicIds.isEmpty()) {
            return result;
        }
        jdbcClient.sql("""
                SELECT f.public_id, v.name, v.storage_key, v.width, v.height, v.size_bytes
                  FROM kasl.file_variant v
                  JOIN kasl.file f ON f.id = v.file_id
                 WHERE f.public_id IN (:publicIds)
                 ORDER BY v.width, v.name
                """)
                .param("publicIds", publicIds)
                .query((row, rowNumber) -> {
                    result.computeIfAbsent(row.getString("public_id"), key -> new ArrayList<>())
                            .add(new FileVariant(row.getString("name"), row.getString("storage_key"),
                                    row.getInt("width"), row.getInt("height"), row.getLong("size_bytes")));
                    return rowNumber;
                })
                .list();
        return result;
    }

    /** 사본 행 하나를 지운다. */
    public void deleteVariant(long fileDbId, String name) {
        jdbcClient.sql("DELETE FROM kasl.file_variant WHERE file_id = :fileId AND name = :name")
                .param("fileId", fileDbId)
                .param("name", name)
                .update();
    }

    /** DB id로 찾는다. */
    public Optional<FileRow> findById(long fileDbId) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + " FROM kasl.file f WHERE f.id = :id")
                .param("id", fileDbId)
                .query(FileRepository::mapFile)
                .optional();
    }

    /** 이미지를 올릴 때의 슬롯 이름. 문서이거나 없는 파일이면 {@code null}이다. */
    public @Nullable String slotOf(long fileDbId) {
        return jdbcClient.sql("SELECT slot FROM kasl.file WHERE id = :id")
                .param("id", fileDbId)
                .query((result, rowNumber) -> result.getString(1))
                .optional()
                .orElse(null);
    }

    /**
     * 그 글에 연결된 이미지와 내용(sha256)이 같은 다른 이미지를 id 순서로 잠그고 읽는다. 그 글에 연결된 파일 자신과 이미 평문을 지운 격리 파일은 뺀다.
     */
    public List<FileRow> lockSameImagesAs(Owner owner) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + """
                  FROM kasl.file f
                 WHERE f.kind = 'IMAGE' AND f.quarantine_reason IS NULL
                   AND f.sha256 IN (SELECT o.sha256 FROM kasl.file o
                                      JOIN kasl.file_link l ON l.file_id = o.id
                                     WHERE l.owner_type = :ownerType AND l.owner_id = :ownerId AND o.kind = 'IMAGE')
                   AND f.id NOT IN (SELECT l.file_id FROM kasl.file_link l
                                     WHERE l.owner_type = :ownerType AND l.owner_id = :ownerId)
                 ORDER BY f.id
                   FOR UPDATE
                """)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .query(FileRepository::mapFile)
                .list();
    }

    /**
     * 그 글에 연결된 이미지와 내용(sha256)이 같은 이미지를 쓰는 다른 글(종류, id 순서). 평문을 지운 격리 파일은 뺀다.
     */
    public List<Owner> ownersOfSameImagesAs(Owner owner) {
        return jdbcClient.sql("""
                SELECT DISTINCT l.owner_type, l.owner_id
                  FROM kasl.file f
                  JOIN kasl.file_link l ON l.file_id = f.id
                 WHERE f.kind = 'IMAGE' AND f.quarantine_reason IS NULL
                   AND f.sha256 IN (SELECT o.sha256 FROM kasl.file o
                                      JOIN kasl.file_link ol ON ol.file_id = o.id
                                     WHERE ol.owner_type = :ownerType AND ol.owner_id = :ownerId AND o.kind = 'IMAGE')
                   AND NOT (l.owner_type = :ownerType AND l.owner_id = :ownerId)
                 ORDER BY l.owner_type, l.owner_id
                """)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .query((result, rowNumber) -> Owner.of(result.getString(1), result.getLong(2)))
                .list();
    }

    /** DB id로 파일 행을 잠그고 읽는다. */
    public Optional<FileRow> lockById(long fileDbId) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + " FROM kasl.file f WHERE f.id = :id FOR UPDATE")
                .param("id", fileDbId)
                .query(FileRepository::mapFile)
                .optional();
    }

    /** 그 슬롯으로 올린 이미지의 DB id를 id 순서로 {@code limit}개까지 읽는다({@code afterId} 다음부터). */
    public List<Long> imageIdsOfSlot(String slot, long afterId, int limit) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.file
                 WHERE slot = :slot AND kind = 'IMAGE' AND id > :afterId
                 ORDER BY id
                 LIMIT :limit
                """)
                .param("slot", slot)
                .param("afterId", afterId)
                .param("limit", limit)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 그 슬롯으로 올린 이미지의 수. */
    public int countImagesOfSlot(String slot) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.file WHERE slot = :slot AND kind = 'IMAGE'")
                .param("slot", slot)
                .query(Integer.class)
                .single();
    }

    /** 파일의 모든 저장 경로(보관본과 사본). */
    public List<String> storageKeys(long fileDbId) {
        return jdbcClient.sql("""
                SELECT storage_key FROM kasl.file WHERE id = :fileId
                UNION ALL
                SELECT storage_key FROM kasl.file_variant WHERE file_id = :fileId
                """)
                .param("fileId", fileDbId)
                .query((result, rowNumber) -> Objects.requireNonNull(result.getString(1)))
                .list();
    }

    /** 파일 행을 지운다. 사본 행은 함께 지워진다. 연결이 남아 있으면 외래 키 때문에 실패한다. */
    public void deleteFile(long fileDbId) {
        jdbcClient.sql("DELETE FROM kasl.file WHERE id = :fileId")
                .param("fileId", fileDbId)
                .update();
    }

    /** 연결이 없고 그 시각보다 먼저 올린 파일(임시 상태가 오래된 것)을 잠그고 읽는다. 다른 트랜잭션이 잡고 있는 행은 건너뛴다. */
    public List<FileRow> lockUnlinkedOlderThan(Instant cutoff, int limit) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + """
                  FROM kasl.file f
                 WHERE f.created_at < :cutoff
                   AND NOT EXISTS (SELECT 1 FROM kasl.file_link l WHERE l.file_id = f.id)
                 ORDER BY f.id
                 LIMIT :limit
                   FOR UPDATE SKIP LOCKED
                """)
                .param("cutoff", Timestamp.from(cutoff))
                .param("limit", limit)
                .query(FileRepository::mapFile)
                .list();
    }

    // ---- 격리 ----

    /** 격리한다: 연결과 관계없이 비공개로 고정한다. */
    public void quarantine(long fileDbId, Instant at, @Nullable String signature) {
        jdbcClient.sql("""
                UPDATE kasl.file
                   SET quarantined_at = :at, quarantine_signature = :signature, visibility = 'PRIVATE'
                 WHERE id = :fileId
                """)
                .param("at", Timestamp.from(at))
                .param("signature", signature)
                .param("fileId", fileDbId)
                .update();
    }

    /**
     * 불법촬영물등으로 확인한 신고의 글을 지울 때 같은 이미지(sha256)를 함께 격리한다: 연결과 관계없이 비공개로 고정하고 까닭을 ILLEGAL_COPY로 적는다. 사본 행은 지운다(평문 사본을 남기지
     * 않는다). 보관본과 사본의 파일은 부른 쪽이 삭제 대기열에 넣는다.
     */
    public void quarantineIllegalCopy(long fileDbId, Instant at) {
        jdbcClient
                .sql("""
                        UPDATE kasl.file
                           SET quarantined_at = COALESCE(quarantined_at, :at), quarantine_reason = 'ILLEGAL_COPY', visibility = 'PRIVATE'
                         WHERE id = :fileId
                        """)
                .param("at", Timestamp.from(at))
                .param("fileId", fileDbId)
                .update();
        jdbcClient.sql("DELETE FROM kasl.file_variant WHERE file_id = :fileId")
                .param("fileId", fileDbId)
                .update();
    }

    /**
     * 평문을 지운 격리인지: 불법촬영물등의 같은 이미지 격리(ILLEGAL_COPY). 악성코드 격리는 파일을 지우지 않는다.
     */
    public boolean permanentlyQuarantined(long fileDbId) {
        return jdbcClient.sql("SELECT quarantine_reason IS NOT NULL FROM kasl.file WHERE id = :fileId")
                .param("fileId", fileDbId)
                .query((result, rowNumber) -> result.getBoolean(1))
                .optional()
                .orElse(false);
    }

    // ---- 소유자의 공개 범위 ----

    /** 소유자의 공개 범위. 정한 적 없으면 비공개다. */
    public OwnerVisibility ownerVisibility(Owner owner) {
        return jdbcClient
                .sql("SELECT visibility FROM kasl.file_owner WHERE owner_type = :ownerType AND owner_id = :ownerId")
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .query(String.class)
                .optional()
                .map(OwnerVisibility::valueOf)
                .orElse(OwnerVisibility.PRIVATE);
    }

    /** 소유자의 공개 범위를 적고 그 소유자의 연결에 옮겨 적는다. */
    public void saveOwnerVisibility(Owner owner, OwnerVisibility visibility) {
        jdbcClient.sql("""
                INSERT INTO kasl.file_owner (owner_type, owner_id, visibility)
                VALUES (:ownerType, :ownerId, :visibility)
                ON CONFLICT (owner_type, owner_id) DO UPDATE SET visibility = EXCLUDED.visibility
                """)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("visibility", visibility.name())
                .update();
        jdbcClient.sql("""
                UPDATE kasl.file_link SET owner_visibility = :visibility
                 WHERE owner_type = :ownerType AND owner_id = :ownerId AND owner_visibility <> :visibility
                """)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("visibility", visibility.name())
                .update();
    }

    /** 소유자의 공개 범위 행을 지운다(글을 영구 삭제할 때). */
    public void deleteOwner(Owner owner) {
        jdbcClient.sql("DELETE FROM kasl.file_owner WHERE owner_type = :ownerType AND owner_id = :ownerId")
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .update();
    }

    /**
     * 파일의 공개 상태를 연결에서 다시 계산한다: 격리되지 않았고 공개 글에 하나라도 연결돼 있으면 공개.
     */
    public void recalculateVisibility(Collection<Long> fileDbIds) {
        if (fileDbIds.isEmpty()) {
            return;
        }
        jdbcClient.sql(RECALCULATE_SQL + " WHERE f.id IN (:fileIds)")
                .param("fileIds", fileDbIds)
                .update();
    }

    /** 모든 파일의 공개 상태를 다시 계산한다(복원 뒤의 마무리 작업). 바뀐 행의 수를 돌려준다. */
    public int recalculateAllVisibility() {
        return jdbcClient.sql("""
                WITH computed AS (
                    SELECT f.id,
                           CASE WHEN f.quarantined_at IS NULL AND EXISTS (
                                    SELECT 1 FROM kasl.file_link l
                                     WHERE l.file_id = f.id AND l.owner_visibility = 'PUBLIC')
                                THEN 'PUBLIC' ELSE 'PRIVATE' END AS visibility
                      FROM kasl.file f
                )
                UPDATE kasl.file f SET visibility = c.visibility
                  FROM computed c
                 WHERE c.id = f.id AND c.visibility <> f.visibility
                """)
                .update();
    }

    private static final String RECALCULATE_SQL = """
            UPDATE kasl.file f
               SET visibility = CASE WHEN f.quarantined_at IS NULL AND EXISTS (
                                        SELECT 1 FROM kasl.file_link l
                                         WHERE l.file_id = f.id AND l.owner_visibility = 'PUBLIC')
                                     THEN 'PUBLIC' ELSE 'PRIVATE' END
            """;

    /** 이 파일들 가운데 지금 공개인 것의 DB id. */
    public List<Long> publicIdsAmong(Collection<Long> fileDbIds) {
        if (fileDbIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("SELECT id FROM kasl.file WHERE id IN (:fileIds) AND visibility = 'PUBLIC'")
                .param("fileIds", fileDbIds)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    // ---- 연결 ----

    /** 소유자의 한 자리에 연결된 파일들(순서대로). */
    public List<FileLink> links(Owner owner, @Nullable String role) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + """
                     , l.owner_type, l.owner_id, l.role, l.sort_order, l.focal_x, l.focal_y, l.alt_state, l.alt_text,
                       l.long_description, l.owner_visibility
                  FROM kasl.file_link l
                  JOIN kasl.file f ON f.id = l.file_id
                 WHERE l.owner_type = :ownerType AND l.owner_id = :ownerId
                   AND (CAST(:role AS text) IS NULL OR l.role = :role)
                 ORDER BY l.role, l.sort_order, l.id
                """)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("role", role)
                .query(FileRepository::mapLink)
                .list();
    }

    /** 여러 글의 한 자리에 연결된 파일(글마다 순서대로). */
    public List<FileLink> links(Collection<Owner> owners, String role) {
        if (owners.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + """
                     , l.owner_type, l.owner_id, l.role, l.sort_order, l.focal_x, l.focal_y, l.alt_state, l.alt_text,
                       l.long_description, l.owner_visibility
                  FROM kasl.file_link l
                  JOIN kasl.file f ON f.id = l.file_id
                 WHERE (l.owner_type, l.owner_id) IN (:owners) AND l.role = :role
                 ORDER BY l.owner_type, l.owner_id, l.sort_order, l.id
                """)
                .param("owners", owners.stream()
                        .map(owner -> new Object[]{owner.type(), owner.id()})
                        .toList())
                .param("role", role)
                .query(FileRepository::mapLink)
                .list();
    }

    /** 파일을 쓰는 연결 전부. */
    public List<FileLink> linksOf(long fileDbId) {
        return jdbcClient.sql("SELECT " + FILE_COLUMNS + """
                     , l.owner_type, l.owner_id, l.role, l.sort_order, l.focal_x, l.focal_y, l.alt_state, l.alt_text,
                       l.long_description, l.owner_visibility
                  FROM kasl.file_link l
                  JOIN kasl.file f ON f.id = l.file_id
                 WHERE l.file_id = :fileId
                 ORDER BY l.owner_type, l.owner_id, l.role, l.sort_order
                """)
                .param("fileId", fileDbId)
                .query(FileRepository::mapLink)
                .list();
    }

    /** 연결 하나를 넣는다. */
    public void insertLink(long fileDbId, Owner owner, String role, int sortOrder, @Nullable AltState altState,
            @Nullable String altText, OwnerVisibility ownerVisibility, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.file_link (file_id, owner_type, owner_id, role, sort_order, alt_state, alt_text,
                                            owner_visibility, created_at)
                VALUES (:fileId, :ownerType, :ownerId, :role, :sortOrder, :altState, :altText, :visibility, :now)
                """)
                .param("fileId", fileDbId)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("role", role)
                .param("sortOrder", sortOrder)
                .param("altState", altState == null ? null : altState.name())
                .param("altText", altText)
                .param("visibility", ownerVisibility.name())
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 연결의 순서를 고친다. */
    public void updateSortOrder(long fileDbId, Owner owner, String role, int sortOrder) {
        jdbcClient.sql("""
                UPDATE kasl.file_link SET sort_order = :sortOrder
                 WHERE file_id = :fileId AND owner_type = :ownerType AND owner_id = :ownerId AND role = :role
                   AND sort_order <> :sortOrder
                """)
                .param("sortOrder", sortOrder)
                .param("fileId", fileDbId)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("role", role)
                .update();
    }

    /** 연결 하나를 지운다. */
    public void deleteLink(long fileDbId, Owner owner, String role) {
        jdbcClient.sql("""
                DELETE FROM kasl.file_link
                 WHERE file_id = :fileId AND owner_type = :ownerType AND owner_id = :ownerId AND role = :role
                """)
                .param("fileId", fileDbId)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("role", role)
                .update();
    }

    /** 소유자의 연결을 모두 지운다. */
    public void deleteLinks(Owner owner) {
        jdbcClient.sql("DELETE FROM kasl.file_link WHERE owner_type = :ownerType AND owner_id = :ownerId")
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .update();
    }

    /** 파일의 연결을 모두 지운다(다시 적용에서 파일을 지울 때). 지운 수를 돌려준다. */
    public int deleteLinksOf(long fileDbId) {
        return jdbcClient.sql("DELETE FROM kasl.file_link WHERE file_id = :fileId")
                .param("fileId", fileDbId)
                .update();
    }

    /** 연결의 설명을 고친다. 고친 행의 수를 돌려준다. */
    public int updateDescription(long fileDbId, Owner owner, String role, ImageDescription description) {
        return jdbcClient.sql("""
                UPDATE kasl.file_link
                   SET alt_state = :altState, alt_text = :altText, long_description = :longDescription
                 WHERE file_id = :fileId AND owner_type = :ownerType AND owner_id = :ownerId AND role = :role
                """)
                .param("altState", description.altState()
                        .name())
                .param("altText", description.altText())
                .param("longDescription", description.longDescription())
                .param("fileId", fileDbId)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("role", role)
                .update();
    }

    /** 연결의 기준점을 고친다. 고친 행의 수를 돌려준다. */
    public int updateFocalPoint(long fileDbId, Owner owner, String role, @Nullable BigDecimal x,
            @Nullable BigDecimal y) {
        return jdbcClient.sql("""
                UPDATE kasl.file_link SET focal_x = :x, focal_y = :y
                 WHERE file_id = :fileId AND owner_type = :ownerType AND owner_id = :ownerId AND role = :role
                """)
                .param("x", x)
                .param("y", y)
                .param("fileId", fileDbId)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("role", role)
                .update();
    }

    /** 파일의 연결 수. */
    public int linkCount(long fileDbId) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.file_link WHERE file_id = :fileId")
                .param("fileId", fileDbId)
                .query(Integer.class)
                .single();
    }

    /** 그 소유자의 이미지 연결 가운데 설명 요청 상태인 것과 아직 정하지 않은 것의 수. */
    public int[] descriptionGaps(Owner owner) {
        return jdbcClient.sql("""
                SELECT count(*) FILTER (WHERE l.alt_state = 'REQUESTED'),
                       count(*) FILTER (WHERE l.alt_state IS NULL)
                  FROM kasl.file_link l
                  JOIN kasl.file f ON f.id = l.file_id
                 WHERE l.owner_type = :ownerType AND l.owner_id = :ownerId AND f.kind = 'IMAGE'
                """)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .query((result, rowNumber) -> new int[]{result.getInt(1), result.getInt(2)})
                .single();
    }

    /** 설명 요청 상태의 이미지가 연결된 소유자들과 그 이미지의 수. */
    public List<RequestedDescriptions> requestedDescriptions() {
        return jdbcClient.sql("""
                SELECT owner_type, owner_id, count(*) FROM kasl.file_link
                 WHERE alt_state = 'REQUESTED'
                 GROUP BY owner_type, owner_id
                 ORDER BY owner_type, owner_id
                """)
                .query((result, rowNumber) -> new RequestedDescriptions(Owner.of(result.getString(1), result.getLong(
                        2)), result.getInt(3)))
                .list();
    }

    // ---- 점검 ----

    /** DB가 아는 모든 저장 경로: 파일, 사본, 그리고 아직 지우지 못한 삭제 대기. */
    public List<String> allKnownStorageKeys() {
        return jdbcClient.sql("""
                SELECT storage_key FROM kasl.file
                UNION
                SELECT storage_key FROM kasl.file_variant
                UNION
                SELECT storage_key FROM kasl.file_purge_job WHERE delete_object
                """)
                .query((result, rowNumber) -> Objects.requireNonNull(result.getString(1)))
                .list();
    }

    /** 파일과 사본의 저장 경로(있어야 하는 것). 불법촬영물등의 같은 이미지 격리로 평문을 지운 파일은 뺀다. */
    public List<String> allLiveStorageKeys() {
        return jdbcClient.sql("""
                SELECT storage_key FROM kasl.file WHERE quarantine_reason IS NULL
                UNION
                SELECT v.storage_key FROM kasl.file_variant v
                  JOIN kasl.file f ON f.id = v.file_id
                 WHERE f.quarantine_reason IS NULL
                """)
                .query((result, rowNumber) -> Objects.requireNonNull(result.getString(1)))
                .list();
    }

    private static FileRow mapFile(ResultSet result, int rowNumber) throws SQLException {
        Timestamp quarantinedAt = result.getTimestamp("quarantined_at");
        long uploadedBy = result.getLong("uploaded_by");
        Long uploader = result.wasNull() ? null : uploadedBy;
        int width = result.getInt("width");
        Integer nullableWidth = result.wasNull() ? null : width;
        int height = result.getInt("height");
        Integer nullableHeight = result.wasNull() ? null : height;
        StoredFile file = new StoredFile(result.getString("public_id"), FileKind.valueOf(result.getString("kind")),
                result.getString("storage_key"), result.getString("original_name"), result.getString("content_type"),
                result.getLong("size_bytes"), result.getString("sha256"), nullableWidth, nullableHeight,
                result.getString("default_alt"), FileVisibility.valueOf(result.getString("visibility")),
                quarantinedAt == null ? null : quarantinedAt.toInstant(), uploader, result.getTimestamp("created_at")
                        .toInstant());
        return new FileRow(result.getLong("id"), file);
    }

    private static FileLink mapLink(ResultSet result, int rowNumber) throws SQLException {
        String altState = result.getString("alt_state");
        return new FileLink(mapFile(result, rowNumber).file(),
                Owner.of(result.getString("owner_type"), result.getLong("owner_id")), result.getString("role"),
                result.getInt("sort_order"), result.getBigDecimal("focal_x"), result.getBigDecimal("focal_y"),
                altState == null ? null : AltState.valueOf(altState), result.getString("alt_text"),
                result.getString("long_description"), OwnerVisibility.valueOf(result.getString("owner_visibility")));
    }
}
