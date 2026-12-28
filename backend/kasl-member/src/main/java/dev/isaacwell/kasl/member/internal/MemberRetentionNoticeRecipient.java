package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.retention.RetentionNoticeRecipient;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 자동 삭제 보류의 본인 통지가 회원을 찾는 곳. 회원이 남아 있으면 그 이메일과 언어를, 보류를 건 뒤에 탈퇴했으면 보류 시점 사본에 남은 이메일과 그때의 언어를 쓴다. 사본은 영장·법원 명령, 법령상 보존
 * 의무의 보류에만 있으므로, 그 밖의 보류가 걸린 회원이 탈퇴하면 알릴 곳이 없다(보관한 정보도 없다).
 */
public class MemberRetentionNoticeRecipient implements RetentionNoticeRecipient {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public MemberRetentionNoticeRecipient(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public String type() {
        return MemberFeature.MEMBER_TYPE;
    }

    @Override
    public Optional<Recipient> recipient(long targetId) {
        Optional<Recipient> active = jdbcClient.sql("SELECT email, locale FROM kasl.member WHERE id = :id")
                .param("id", targetId)
                .query((result, rowNumber) -> new Recipient(String.valueOf(result.getString("email")), String.valueOf(
                        result.getString("locale"))))
                .optional();
        if (active.isPresent()) {
            return active;
        }
        // 회원 사본의 칸: 이메일(kasl.member.retained.email)과 회원 행을 담은 기록(kasl.member.retained.snapshot)의 언어. 가장 최근에 뜬 것
        return jdbcClient
                .sql("""
                        SELECT (SELECT f ->> 'value' FROM jsonb_array_elements(s.fields) f
                                 WHERE f ->> 'labelKey' = 'kasl.member.retained.email') AS email,
                               coalesce((SELECT (f ->> 'value')::jsonb -> 'member' ->> 'locale' FROM jsonb_array_elements(s.fields) f
                                          WHERE f ->> 'labelKey' = 'kasl.member.retained.snapshot'), '') AS locale
                          FROM kasl_retained.hold_snapshot s
                         WHERE s.target_type = :type AND s.target_id = :id
                         ORDER BY s.captured_at DESC, s.id DESC
                         LIMIT 1
                        """)
                .param("type", MemberFeature.MEMBER_TYPE)
                .param("id", targetId)
                .query((result, rowNumber) -> new Recipient(String.valueOf(result.getString("email")), String.valueOf(
                        result.getString("locale"))))
                .optional()
                .filter(recipient -> !"null".equals(recipient.email()));
    }
}
