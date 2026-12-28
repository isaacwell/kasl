package dev.isaacwell.kasl.member.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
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
        return jdbcClient.sql("SELECT COALESCE(sum(size_bytes), 0) FROM kasl.member_upload WHERE member_id = :memberId")
                .param("memberId", memberId)
                .query(Long.class)
                .single();
    }

    /** 올린 파일 하나를 적는다. */
    public void insert(long memberId, String filePublicId, long sizeBytes, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.member_upload (member_id, file_public_id, size_bytes, created_at)
                VALUES (:memberId, :fileId, :sizeBytes, :now)
                """)
                .param("memberId", memberId)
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
