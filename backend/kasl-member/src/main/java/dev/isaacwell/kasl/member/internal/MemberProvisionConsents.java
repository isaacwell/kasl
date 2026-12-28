package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.ProvisionConsentCheck;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원의 제공 동의 기록 (개인정보 보호법 제17조 ① 1호). 제공받는 자 목록에서 만든 동의 항목({@code provision-<id>})의 기록을 코어의 대장과 본인 열람에 내놓는다. 동의 항목은
 * {@link MemberConsents}가 목록에서 만들어 가입·내 정보에 보인다. 둘을 함께 붙여 동의 없이 주는 일이 없게 한다.
 */
public class MemberProvisionConsents implements ProvisionConsentCheck {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public MemberProvisionConsents(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Set<Long> agreedOn(String item, String version, Collection<Long> ids, LocalDate day) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        // 그날 끝(한국 시간)에 그 버전에 동의한 상태였던 회원. 버전이 오른 뒤의 날에는 이전 버전에만 한 동의를 세지 않는다
        Timestamp end = Timestamp.from(KstTime.startOfDay(day.plusDays(1)));
        return new HashSet<>(jdbcClient.sql("""
                SELECT DISTINCT member_id FROM kasl.member_consent
                 WHERE item = :item AND version = :version AND member_id IN (:ids)
                   AND agreed_at < :end AND (withdrawn_at IS NULL OR withdrawn_at >= :end)
                """)
                .param("item", item)
                .param("version", version)
                .param("ids", List.copyOf(ids))
                .param("end", end)
                .query(Long.class)
                .list());
    }

    @Override
    public List<ConsentPeriod> periods(long id, String item) {
        return jdbcClient.sql("""
                SELECT version, agreed_at, withdrawn_at FROM kasl.member_consent
                 WHERE member_id = :memberId AND item = :item ORDER BY agreed_at, id
                """)
                .param("memberId", id)
                .param("item", item)
                .query((result, row) -> {
                    Timestamp withdrawn = result.getTimestamp(3);
                    return new ConsentPeriod(result.getString(1), result.getTimestamp(2)
                            .toInstant(), withdrawn == null ? null : withdrawn.toInstant());
                })
                .list();
    }
}
