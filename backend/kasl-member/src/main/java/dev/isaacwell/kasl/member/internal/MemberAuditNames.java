package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditNameSource;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.member.MemberFeature;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 감사 로그 화면이 회원 번호를 지금 닉네임으로 보이고, 닉네임·이메일로 회원을 찾게 한다. 감사 기록은 회원의 이름을 남기지 않으므로 최고관리자가 감사 로그를 볼 때만 지금 값을 읽는다. 탈퇴해 지운 회원은
 * 이름이 없다.
 */
public class MemberAuditNames implements AuditNameSource {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public MemberAuditNames(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public String type() {
        return MemberFeature.MEMBER_TYPE;
    }

    @Override
    public Map<Long, String> names(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new LinkedHashMap<>();
        jdbcClient.sql("SELECT id, nickname FROM kasl.member WHERE id IN (:ids)")
                .param("ids", List.copyOf(ids))
                .query((result, rowNumber) -> names.put(result.getLong("id"), result.getString("nickname")))
                .list();
        return names;
    }

    @Override
    public List<Long> search(String text, int limit) {
        Optional<String> pattern = SearchPattern.contains(text);
        if (pattern.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("""
                SELECT id FROM kasl.member
                 WHERE nickname ILIKE :pattern ESCAPE '\\' OR email ILIKE :pattern ESCAPE '\\'
                 ORDER BY id LIMIT :limit
                """)
                .param("pattern", pattern.get())
                .param("limit", limit)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }
}
