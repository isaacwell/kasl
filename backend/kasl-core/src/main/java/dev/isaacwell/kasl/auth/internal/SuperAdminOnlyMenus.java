package dev.isaacwell.kasl.auth.internal;

import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * "최고관리자만 씀"으로 표시한 메뉴의 저장소 ({@code kasl.admin_menu_super_admin_only}). 부른 쪽의 트랜잭션 안에서 쓴다. 표시는 메뉴 키 하나에 한 행이고, 감사 기록은 부른
 * 쪽({@code AdminRoles})이 남긴다.
 */
public class SuperAdminOnlyMenus {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public SuperAdminOnlyMenus(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 표시한 메뉴의 키(키 순). 코드에서 없어진 메뉴의 키도 들어 있을 수 있다.
     */
    public Set<String> keys() {
        return new LinkedHashSet<>(
                jdbcClient.sql("SELECT menu_key FROM kasl.admin_menu_super_admin_only ORDER BY menu_key")
                        .query(String.class)
                        .list());
    }

    /**
     * 표시한다.
     *
     * @return 새로 표시했으면 {@code true}, 이미 표시돼 있었으면 {@code false}
     */
    public boolean mark(String menuKey) {
        // 표시한 시각은 판정에 쓰지 않는다. 누가 언제 표시했는지는 감사 로그에 남는다
        return jdbcClient.sql("""
                INSERT INTO kasl.admin_menu_super_admin_only (menu_key, marked_at) VALUES (:key, now())
                ON CONFLICT (menu_key) DO NOTHING
                """)
                .param("key", menuKey)
                .update() > 0;
    }

    /**
     * 표시를 푼다.
     *
     * @return 표시를 풀었으면 {@code true}, 표시돼 있지 않았으면 {@code false}
     */
    public boolean unmark(String menuKey) {
        return jdbcClient.sql("DELETE FROM kasl.admin_menu_super_admin_only WHERE menu_key = :key")
                .param("key", menuKey)
                .update() > 0;
    }
}
