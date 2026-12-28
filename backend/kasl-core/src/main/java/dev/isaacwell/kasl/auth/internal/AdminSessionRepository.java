package dev.isaacwell.kasl.auth.internal;

import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 관리자 세션 행을 지우고 센다 ({@code kasl.spring_session}). 사용자 이름과 표시 속성의 이름은 {@code AdminSessions}가 정한다.
 */
public class AdminSessionRepository {

    private static final String SESSION_TABLE = "kasl.spring_session";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public AdminSessionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 사용자 이름이 같은 세션과, 그 속성이 있는 세션을 지운다.
     *
     * @return 지운 세션 수
     */
    public int deleteByPrincipalOrAttribute(String principal, String attribute) {
        return jdbcClient.sql("""
                DELETE FROM kasl.spring_session s
                 WHERE s.principal_name = :principal
                    OR EXISTS (SELECT FROM kasl.spring_session_attributes a
                                WHERE a.session_primary_id = s.primary_id
                                  AND a.attribute_name = :recovery)
                """)
                .param("principal", principal)
                .param("recovery", attribute)
                .update();
    }

    /**
     * 사용자 이름이 같은 세션 가운데 그 세션만 남기고 지운다.
     *
     * @return 지운 세션 수
     */
    public int deleteByPrincipalExcept(String principal, String currentSessionId) {
        return jdbcClient
                .sql("DELETE FROM " + SESSION_TABLE + " WHERE principal_name = :principal AND session_id <> :current")
                .param("principal", principal)
                .param("current", currentSessionId)
                .update();
    }

    /**
     * 사용자 이름이 같고 그 속성이 있는 세션을 지운다.
     *
     * @return 지운 세션 수
     */
    public int deleteByPrincipalAndAttribute(String principal, String attribute) {
        return jdbcClient.sql("""
                DELETE FROM kasl.spring_session s
                 WHERE s.principal_name = :principal
                   AND EXISTS (SELECT FROM kasl.spring_session_attributes a
                                WHERE a.session_primary_id = s.primary_id
                                  AND a.attribute_name = :attribute)
                """)
                .param("principal", principal)
                .param("attribute", attribute)
                .update();
    }

    /**
     * 그 역할을 가진 모든 관리자 계정의 세션을 지운다. 사용자 이름은 {@code admin:<계정 id>}다.
     *
     * @return 지운 세션 수
     */
    public int deleteByRole(long roleId) {
        return jdbcClient.sql("""
                DELETE FROM kasl.spring_session s
                 WHERE s.principal_name IN (SELECT 'admin:' || u.id
                                              FROM kasl.admin_user u
                                             WHERE u.admin_role_id = :roleId)
                """)
                .param("roleId", roleId)
                .update();
    }

    /** 사용자 이름이 같은 세션 수. */
    public int countByPrincipal(String principal) {
        return jdbcClient.sql("SELECT count(*) FROM " + SESSION_TABLE + " WHERE principal_name = :principal")
                .param("principal", principal)
                .query(Integer.class)
                .single();
    }
}
