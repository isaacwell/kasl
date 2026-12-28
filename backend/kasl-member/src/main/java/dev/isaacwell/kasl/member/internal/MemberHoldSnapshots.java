package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetentionConsentItem;
import dev.isaacwell.kasl.retention.RetentionHold;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원의 보류 시점 사본. 영장·법원 명령이나 법령상 보존 의무의 회원 보류를 등록하는 순간 이메일, 닉네임, 가입 시각과, 회원 행(비밀번호 해시 제외)과 회원을 외래 키로 가리키는 회원 모듈의
 * 표({@code kasl.member_*})의 그 회원 행을 뜬다. 그 뒤의 닉네임·이메일 변경과 탈퇴는 평소대로 처리되고 사본은 보류가 끝날 때까지 그대로다.
 *
 * <p>
 * 넣지 않는 표: 세션, 토큰, 로그인 유지, 메일 확인 코드, 로그인 수단(패스키): 로그인하는 데만 쓰는 값이라 보존할 개인정보가 아니다. 다른 기능의 표(글, 댓글, 신고, 폼 제출)는 그 기능의 종류가
 * {@link MemberAuthored#by}로 함께 뜬다.
 *
 * <p>
 * 동의로 받은 선택 항목의 동의 기록({@code member_consent})은 그 보류에 "영장·요청서에 포함됨"으로 표시한 묶음(민감정보 {@code sensitive-*}, 그 밖의 선택 항목)만 넣는다:
 * 영장과 보전요청은 사건과 관계가 있는 부분에 한정된다(형사소송법 제215조의2 ① "…부분에 한정하여").
 */
public final class MemberHoldSnapshots implements HoldSnapshotSource {

    /** 넣지 않는 회원 모듈의 표: 로그인하는 데만 쓰는 값(세션, 토큰, 로그인 유지, 메일 확인 코드, 로그인 수단). */
    static final Set<String> EXCLUDED_TABLES = Set.of("member_session", "member_token", "member_keep_login",
            "member_email_code", "member_credential", "member_passkey_handle");

    private static final String REFERENCES_SQL = """
            SELECT c.relname AS table_name, a.attname AS column_name
              FROM pg_catalog.pg_constraint k
              JOIN pg_catalog.pg_class c ON c.oid = k.conrelid
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
              JOIN pg_catalog.pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = k.conkey[1]
             WHERE k.contype = 'f'
               AND k.confrelid = 'kasl.member'::regclass
               AND cardinality(k.conkey) = 1
               AND n.nspname = 'kasl'
               AND c.relname LIKE 'member\\_%'
             ORDER BY 1, 2
            """;

    private static final String CONSENT_TABLE = "member_consent";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public MemberHoldSnapshots(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 보류 없이 묻는 사본: 동의 기록은 넣지 않는다(표시한 묶음이 없다).
     */
    @Override
    public Optional<HoldSnapshot> snapshot(long targetId) {
        return snapshot(targetId, Set.of());
    }

    @Override
    public Optional<HoldSnapshot> snapshot(long targetId, RetentionHold hold) {
        return snapshot(targetId, hold.legal()
                .consentItems());
    }

    @Override
    public MemberAuthored memberAuthored() {
        return MemberAuthored.none("회원 자신을 가리키는 종류다. 회원이 쓴 것은 각 기능의 종류가 함께 뜬다");
    }

    private Optional<HoldSnapshot> snapshot(long memberId, Set<RetentionConsentItem> included) {
        StringBuilder record = new StringBuilder("jsonb_build_object('member', to_jsonb(m) - 'password_hash'");
        for (String[] reference : references()) {
            // 이름은 카탈로그에서 읽은 값이고 식별자로 따옴표를 붙인다.
            record.append(", ")
                    .append(literal(reference[0] + "." + reference[1]))
                    .append(", (SELECT coalesce(jsonb_agg(to_jsonb(t)), '[]'::jsonb) FROM kasl.")
                    .append(SqlFragment.quoteIdentifier(reference[0]))
                    .append(" t WHERE t.")
                    .append(SqlFragment.quoteIdentifier(reference[1]))
                    .append(" = m.id");
            if (CONSENT_TABLE.equals(reference[0])) {
                // 표시한 묶음의 동의 기록만 넣는다
                record.append(" AND ((t.item LIKE '")
                        .append(MemberExtensions.SENSITIVE_CONSENT_PREFIX)
                        .append("%' AND :sensitive) OR (t.item NOT LIKE '")
                        .append(MemberExtensions.SENSITIVE_CONSENT_PREFIX)
                        .append("%' AND :optional))");
            }
            record.append(")");
        }
        record.append(")");
        return jdbcClient.sql("""
                SELECT m.email, m.nickname, m.created_at, jsonb_pretty(%s) AS record
                  FROM kasl.member m
                 WHERE m.id = :id
                """.formatted(record))
                .param("id", memberId)
                .param("sensitive", included.contains(RetentionConsentItem.SENSITIVE))
                .param("optional", included.contains(RetentionConsentItem.OPTIONAL))
                .query((result, rowNumber) -> HoldSnapshot.of(List.of(new RetainedField("kasl.member.retained.email",
                        result.getString("email")),
                        new RetainedField("kasl.member.retained.nickname", result.getString("nickname")),
                        new RetainedField("kasl.member.retained.joined-at", result.getTimestamp("created_at")
                                .toInstant()
                                .toString()),
                        new RetainedField("kasl.member.retained.snapshot", result.getString("record"))), memberId,
                        null))
                .optional();
    }

    private List<String[]> references() {
        return jdbcClient.sql(REFERENCES_SQL)
                .query((result, rowNumber) -> new String[]{String.valueOf(result.getString(1)),
                        String.valueOf(result.getString(2))})
                .list()
                .stream()
                .filter(reference -> !EXCLUDED_TABLES.contains(reference[0]))
                .toList();
    }

    private static String literal(String text) {
        return "'" + text.replace("'", "''") + "'";
    }
}
