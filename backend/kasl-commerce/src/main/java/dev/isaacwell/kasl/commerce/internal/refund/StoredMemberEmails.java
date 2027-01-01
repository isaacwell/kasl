package dev.isaacwell.kasl.commerce.internal.refund;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 회원 모듈의 표에서 조회하는 회원의 주소. 이 표는 회원 모듈이 있을 때만 있으므로 빈도 그때만 등록한다. */
public class StoredMemberEmails implements BuyerCancelMails.MemberEmails {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public StoredMemberEmails(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public @Nullable String emailOf(long memberId) {
        return jdbcClient.sql("SELECT email FROM kasl.member WHERE id = :id AND status = 'ACTIVE'")
                .param("id", memberId)
                .query(String.class)
                .optional()
                .orElse(null);
    }
}
