package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.member.MemberPurgeInspector.Reference;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원 파기 검사의 조회 (카탈로그와 회원을 참조하는 테이블). 판정은 {@code MemberPurgeInspector}가 한다.
 */
public class MemberPurgeInspectionRepository {

    private static final String REFERENCES_SQL = """
            SELECT n.nspname AS schema_name, c.relname AS table_name, a.attname AS column_name
              FROM pg_catalog.pg_constraint k
              JOIN pg_catalog.pg_class c ON c.oid = k.conrelid
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
              JOIN pg_catalog.pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = k.conkey[1]
             WHERE k.contype = 'f'
               AND k.confrelid = 'kasl.member'::regclass
               AND cardinality(k.conkey) = 1
             ORDER BY 1, 2, 3
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            카탈로그와 모든 테이블을 읽을 수 있는 연결
     */
    public MemberPurgeInspectionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** {@code kasl.member}를 한 열짜리 외래 키로 참조하는 열. */
    public List<Reference> references() {
        return jdbcClient.sql(REFERENCES_SQL)
                .query((result, rowNumber) -> new Reference(String.valueOf(result.getString(1)),
                        String.valueOf(result.getString(2)), String.valueOf(result.getString(3))))
                .list();
    }

    /** 그 id의 회원 행 수. */
    public long countMembers(long memberId) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.member WHERE id = :id")
                .param("id", memberId)
                .query(Long.class)
                .single();
    }

    /** 그 열이 그 회원을 가리키는 행 수. 이름은 카탈로그에서 읽은 값이고 식별자로 따옴표를 붙인다. */
    public long countReferencing(Reference reference, long memberId) {
        String sql = """
                SELECT count(*)
                  FROM %s.%s
                 WHERE %s = :id
                """.formatted(SqlFragment.quoteIdentifier(reference.schema()),
                SqlFragment.quoteIdentifier(reference.table()), SqlFragment.quoteIdentifier(reference.column()));
        return jdbcClient.sql(sql)
                .param("id", memberId)
                .query(Long.class)
                .single();
    }

    /** 발송 대기에 그 주소가 평문으로 남은 행 수(PENDING 제외). */
    public long countOutboxAddresses(String email) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.mail_outbox
                 WHERE lower(recipient) = lower(:email) AND status <> 'PENDING'
                """)
                .param("email", email)
                .query(Long.class)
                .single();
    }

}
