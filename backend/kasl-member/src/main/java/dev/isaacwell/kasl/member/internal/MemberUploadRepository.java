package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.files.FileKind;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원 업로드 저장소 ({@code kasl.member_upload}). 한도와 횟수 제한은 {@code MemberUploads}가 한다.
 */
public class MemberUploadRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public MemberUploadRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 회원 행을 잠근다: 같은 회원의 올리기를 하나씩 처리하게 한다. 트랜잭션 안에서 부른다. */
    public void lockMember(long memberId) {
        jdbcClient.sql("SELECT id FROM kasl.member WHERE id = :id FOR UPDATE")
                .param("id", memberId)
                .query(Long.class)
                .optional();
    }

    /** 회원이 쓴 용량(바이트). */
    public long usedBytes(long memberId) {
        return jdbcClient.sql("""
                SELECT COALESCE(sum(size_bytes), 0) FROM kasl.member_upload
                 WHERE member_id = :memberId AND account IS NULL
                """)
                .param("memberId", memberId)
                .query(Long.class)
                .single();
    }

    /** 단체 같은 범위가 사용한 용량(바이트). 올린 회원이 탈퇴한 파일도 포함한다. */
    public long usedBytes(String account) {
        return jdbcClient.sql("SELECT COALESCE(sum(size_bytes), 0) FROM kasl.member_upload WHERE account = :account")
                .param("account", account)
                .query(Long.class)
                .single();
    }

    /** 범위를 잠근다: 여러 회원이 같은 범위에 동시에 올려 한도를 넘기지 못하게 한다. 트랜잭션이 끝나면 풀린다. */
    public void lockAccount(String account) {
        jdbcClient.sql("SELECT pg_advisory_xact_lock(hashtextextended('kasl.member-upload:' || :account, 0))")
                .param("account", account)
                .query((result, rowNumber) -> account)
                .list();
    }

    /**
     * 올린 파일 하나를 기록한다.
     *
     * @param account
     *            집계하는 범위. 회원 본인이면 {@code null}
     */
    public void insert(long memberId, @Nullable String account, FileKind kind, String filePublicId, long sizeBytes,
            Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.member_upload (member_id, account, kind, file_public_id, size_bytes, created_at)
                VALUES (:memberId, :account, :kind, :fileId, :sizeBytes, :now)
                """)
                .param("memberId", memberId)
                .param("account", account)
                .param("kind", kind.name())
                .param("fileId", filePublicId)
                .param("sizeBytes", sizeBytes)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 그 파일 가운데 이 회원이 올린 것의 공개 id. */
    public List<String> ownedFileIds(long memberId, Collection<String> filePublicIds) {
        return jdbcClient
                .sql("SELECT file_public_id FROM kasl.member_upload WHERE member_id = :memberId AND file_public_id IN (:ids)")
                .param("memberId", memberId)
                .param("ids", filePublicIds)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }
}
