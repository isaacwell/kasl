package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileVault.VaultedFile;
import dev.isaacwell.kasl.files.Owner;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 암호화 보관 기록({@code kasl.file_vault})의 SQL.
 */
public class FileVaultRepository {

    private static final String COLUMNS = """
            id, file_public_id, original_name, content_type, size_bytes, sha256, owner_type, owner_id,
            vault_name, wrapped_key, vaulted_at, destroyed_at, destroy_result
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public FileVaultRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 보관 기록과 암호문 이름, 감싼 키.
     *
     * @param file
     *            보관 기록
     * @param vaultName
     *            암호화 보관 폴더 안의 암호문 이름
     * @param wrappedKey
     *            감싼 데이터 키. 파기했으면 {@code null}
     */
    public record VaultRow(VaultedFile file, String vaultName, @Nullable String wrappedKey) {
    }

    /**
     * 새 보관 기록.
     *
     * @param fileId
     *            파일 행의 id. 공개 파일에서 온 것이 아니면 {@code null}
     * @param publicId
     *            파일의 공개 id
     * @param name
     *            원래 이름
     * @param contentType
     *            형식
     * @param size
     *            크기
     * @param sha256
     *            원본의 SHA-256
     * @param owner
     *            서류의 주인
     * @param reason
     *            보관의 까닭
     * @param vaultName
     *            암호문 이름
     * @param wrapped
     *            감싼 데이터 키
     * @param at
     *            보관한 시각
     * @return 보관 기록의 id
     */
    public long insert(@Nullable Long fileId, String publicId, String name, String contentType, long size,
            String sha256,
            Owner owner, String reason, String vaultName, String wrapped, Instant at) {
        return jdbcClient.sql("""
                INSERT INTO kasl.file_vault (file_id, file_public_id, original_name, content_type, size_bytes,
                                             sha256, owner_type, owner_id, reason, vault_name,
                                             wrapped_key, vaulted_at)
                VALUES (:fileId, :publicId, :name, :contentType, :size, :sha256, :ownerType, :ownerId, :reason,
                        :vaultName, :wrapped, :now)
                RETURNING id
                """)
                .param("fileId", fileId, Types.BIGINT)
                .param("publicId", publicId)
                .param("name", name)
                .param("contentType", contentType)
                .param("size", size)
                .param("sha256", sha256)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .param("reason", reason)
                .param("vaultName", vaultName)
                .param("wrapped", wrapped)
                .param("now", Timestamp.from(at))
                .query((result, rowNumber) -> result.getLong(1))
                .single();
    }

    /**
     * 그곳의 아직 파기하지 않은 보관 기록을 잠근다.
     */
    public List<VaultRow> lockLive(Owner owner) {
        return jdbcClient.sql("SELECT " + COLUMNS + """
                  FROM kasl.file_vault
                 WHERE owner_type = :ownerType AND owner_id = :ownerId AND destroyed_at IS NULL
                 ORDER BY id
                   FOR UPDATE
                """)
                .param("ownerType", owner.type())
                .param("ownerId", owner.id())
                .query(FileVaultRepository::map)
                .list();
    }

    /**
     * 아직 파기하지 않은 보관 기록 하나를 잠근다.
     */
    public Optional<VaultRow> lockLive(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS
                + " FROM kasl.file_vault WHERE id = :id AND destroyed_at IS NULL FOR UPDATE")
                .param("id", id)
                .query(FileVaultRepository::map)
                .optional();
    }

    /**
     * 보관 기록 하나.
     */
    public Optional<VaultRow> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.file_vault WHERE id = :id")
                .param("id", id)
                .query(FileVaultRepository::map)
                .optional();
    }

    /**
     * 관리자가 받은 서류의 보관 기록 하나(사유 {@code LEGAL_REQUEST}, 공개 id {@code doc-…}).
     */
    public Optional<VaultRow> findDocument(String publicId) {
        return jdbcClient.sql("SELECT " + COLUMNS
                + " FROM kasl.file_vault WHERE file_public_id = :publicId AND reason = 'LEGAL_REQUEST'")
                .param("publicId", publicId)
                .query(FileVaultRepository::map)
                .optional();
    }

    /**
     * 감싼 키를 지우고 파기 결과를 적는다.
     */
    public void markDestroyed(long id, String result, Instant at) {
        jdbcClient.sql("""
                UPDATE kasl.file_vault
                   SET wrapped_key = NULL, destroyed_at = :now, destroy_result = :result
                 WHERE id = :id
                """)
                .param("now", Timestamp.from(at))
                .param("result", result)
                .param("id", id)
                .update();
    }

    private static VaultRow map(ResultSet result, int rowNumber) throws SQLException {
        Timestamp destroyed = result.getTimestamp("destroyed_at");
        Owner owner = Owner.of(String.valueOf(result.getString("owner_type")), result.getLong("owner_id"));
        VaultedFile file = new VaultedFile(result.getLong("id"), String.valueOf(result.getString("file_public_id")),
                String.valueOf(result.getString("original_name")), String.valueOf(result.getString("content_type")),
                result.getLong("size_bytes"), String.valueOf(result.getString("sha256")), owner,
                result.getTimestamp("vaulted_at")
                        .toInstant(),
                destroyed == null ? null : destroyed.toInstant(), result.getString("destroy_result"));
        return new VaultRow(file, String.valueOf(result.getString("vault_name")), result.getString("wrapped_key"));
    }
}
