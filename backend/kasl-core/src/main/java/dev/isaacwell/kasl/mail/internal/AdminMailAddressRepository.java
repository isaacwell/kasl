package dev.isaacwell.kasl.mail.internal;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 테스트 발송을 받을 관리자 본인의 주소. 확인을 마친 주소만 준다.
 */
public class AdminMailAddressRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public AdminMailAddressRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 그 관리자의 확인된 주소. 등록하지 않았거나 확인하지 않았으면 비어 있다. */
    public Optional<String> verified(long adminId) {
        return jdbcClient.sql("""
                SELECT email FROM kasl.admin_user
                 WHERE id = :id AND email IS NOT NULL AND email_verified_at IS NOT NULL
                """)
                .param("id", adminId)
                .query(String.class)
                .optional();
    }
}
