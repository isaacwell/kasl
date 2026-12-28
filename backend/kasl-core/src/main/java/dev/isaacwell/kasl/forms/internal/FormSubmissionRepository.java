package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.core.internal.Json;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 제출 기록 테이블({@code kasl.form_submission})과 답변 링크의 토큰({@code kasl.form_reply_token})의 접근. 항목 값이 jsonb라 JPA 대신 SQL로 다룬다.
 */
public class FormSubmissionRepository {

    private static final String COLUMNS = """
            id, form_key, field_values::text AS field_values, locale, status,
            consented_at, consent_text, policy_version, handled_by, handled_at, purge_at, created_at, version,
            (SELECT display_name FROM kasl.admin_user WHERE admin_user.id = form_submission.handled_by)
            AS handled_by_name, member_id, reply_body, replied_by, replied_at, reply_updated_by, reply_updated_at,
            (SELECT display_name FROM kasl.admin_user WHERE admin_user.id = form_submission.replied_by)
            AS replied_by_name,
            (SELECT display_name FROM kasl.admin_user WHERE admin_user.id = form_submission.reply_updated_by)
            AS reply_updated_by_name, list_title_hidden
            """;

    /** 회원의 "내 문의" 목록에 싣는 최대 수. */
    private static final int MEMBER_LIST_LIMIT = 200;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public FormSubmissionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 제출 기록 한 행. */
    public record Row(long id, String formKey, Map<String, Object> values, String locale, FormSubmissionStatus status,
            @Nullable Instant consentedAt, @Nullable String consentText, @Nullable String policyVersion,
            @Nullable Long handledBy, @Nullable String handledByName, @Nullable Instant handledAt, Instant purgeAt,
            Instant createdAt, long version, @Nullable Long memberId, @Nullable Reply reply,
            boolean listTitleHidden) {

        /** 문의한 사람에게 보이는 답변 시각: 고쳤으면 고친 시각. 답변이 없으면 {@code null}. */
        public @Nullable Instant replyShownAt() {
            Reply current = reply;
            if (current == null) {
                return null;
            }
            Instant updated = current.updatedAt();
            return updated == null ? current.repliedAt() : updated;
        }
    }

    /** 답변. */
    public record Reply(String body, long repliedBy, @Nullable String repliedByName, Instant repliedAt,
            @Nullable Long updatedBy, @Nullable String updatedByName, @Nullable Instant updatedAt) {
    }

    /** 링크 토큰으로 찾은 제출과 그 토큰의 기한. */
    public record TokenMatch(Row row, Instant expiresAt) {
    }

    /** 파기한 행. */
    public record Purged(long id, String formKey) {
    }

    /**
     * 제출을 넣는다.
     *
     * @param idempotencyKey
     *            화면이 양식마다 만든 중복 제출 막기 값. 같은 폼에 같은 값의 행이 이미 있으면 넣지 않는다. 없으면 {@code null}
     * @return 넣은 행의 id. 같은 값의 행이 이미 있어 넣지 않았으면 빈 값
     */
    public Optional<Long> insert(String formKey, Map<String, Object> values, String locale,
            @Nullable Instant consentedAt, @Nullable String consentText, @Nullable String policyVersion,
            Instant purgeAt, Instant now, @Nullable Long memberId, @Nullable UUID idempotencyKey) {
        return jdbcClient.sql("""
                INSERT INTO kasl.form_submission (form_key, field_values, locale, status, consented_at, consent_text,
                        policy_version, purge_at, created_at, version, member_id, idempotency_key)
                VALUES (:formKey, CAST(:values AS jsonb), :locale, 'RECEIVED', :consentedAt, :consentText,
                        :policyVersion, :purgeAt, :now, 0, :memberId, :idempotencyKey)
                ON CONFLICT (form_key, idempotency_key) WHERE idempotency_key IS NOT NULL DO NOTHING
                RETURNING id
                """)
                .param("formKey", formKey)
                .param("values", Json.write(values))
                .param("locale", locale)
                .param("consentedAt", consentedAt == null ? null : Timestamp.from(consentedAt))
                .param("consentText", consentText)
                .param("policyVersion", policyVersion)
                .param("purgeAt", Timestamp.from(purgeAt))
                .param("now", Timestamp.from(now))
                .param("memberId", memberId)
                .param("idempotencyKey", idempotencyKey, Types.OTHER)
                .query(Long.class)
                .optional();
    }

    /**
     * 같은 폼에 같은 중복 제출 막기 값으로 받은 제출의 받은 시각. 없으면(파기됐거나 처음 보는 값) 빈 값.
     */
    public Optional<Instant> receivedAt(String formKey, UUID idempotencyKey) {
        return jdbcClient.sql("""
                SELECT created_at FROM kasl.form_submission
                 WHERE form_key = :formKey AND idempotency_key = :idempotencyKey
                """)
                .param("formKey", formKey)
                .param("idempotencyKey", idempotencyKey, Types.OTHER)
                .query((result, rowNumber) -> result.getTimestamp(1)
                        .toInstant())
                .optional();
    }

    public Optional<Row> find(String formKey, long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.form_submission WHERE form_key = :formKey AND id = :id")
                .param("formKey", formKey)
                .param("id", id)
                .query(FormSubmissionRepository::map)
                .optional();
    }

    public List<Row> list(String formKey, @Nullable FormSubmissionStatus status, long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.form_submission
                 WHERE form_key = :formKey %s
                 ORDER BY id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS, status == null ? "" : "AND status = :status"))
                .param("formKey", formKey)
                .param("status", status == null ? "" : status.name())
                .param("limit", limit)
                .param("offset", offset)
                .query(FormSubmissionRepository::map)
                .list();
    }

    public long count(String formKey, @Nullable FormSubmissionStatus status) {
        return jdbcClient
                .sql("SELECT count(*) FROM kasl.form_submission WHERE form_key = :formKey %s"
                        .formatted(status == null ? "" : "AND status = :status"))
                .param("formKey", formKey)
                .param("status", status == null ? "" : status.name())
                .query(Long.class)
                .single();
    }

    public long countSince(List<String> formKeys, Instant since) {
        if (formKeys.isEmpty()) {
            return 0;
        }
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.form_submission WHERE form_key IN (:formKeys)
                   AND created_at >= :since
                """)
                .param("formKeys", formKeys)
                .param("since", Timestamp.from(since))
                .query(Long.class)
                .single();
    }

    public Map<FormSubmissionStatus, Long> countByStatus(String formKey) {
        Map<FormSubmissionStatus, Long> counts = new EnumMap<>(FormSubmissionStatus.class);
        jdbcClient.sql("SELECT status, count(*) FROM kasl.form_submission WHERE form_key = :formKey GROUP BY status")
                .param("formKey", formKey)
                .query((result, rowNumber) -> counts.put(FormSubmissionStatus.valueOf(result.getString(1)),
                        result.getLong(2)))
                .list();
        return counts;
    }

    /** 상태를 바꾼다. 버전이 다르면 0을 돌려준다(동시 수정). */
    public int updateStatus(long id, long version, FormSubmissionStatus status, long handledBy, Instant now,
            Instant purgeAt) {
        return jdbcClient.sql("""
                UPDATE kasl.form_submission
                   SET status = :status, handled_by = :handledBy, handled_at = :now, purge_at = :purgeAt,
                       version = version + 1
                 WHERE id = :id AND version = :version
                """)
                .param("status", status.name())
                .param("handledBy", handledBy)
                .param("now", Timestamp.from(now))
                .param("purgeAt", Timestamp.from(purgeAt))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 목록에서 제목을 가리거나 다시 보인다. 버전은 올리지 않는다(같은 값을 다시 넣어도 결과가 같다). 이미 그 값이면 0을 돌려준다.
     */
    public int updateListTitleHidden(long id, boolean hidden) {
        return jdbcClient.sql("""
                UPDATE kasl.form_submission
                   SET list_title_hidden = :hidden
                 WHERE id = :id AND list_title_hidden <> :hidden
                """)
                .param("hidden", hidden)
                .param("id", id)
                .update();
    }

    /**
     * 답변을 쓴다. 처음이면 상태를 "답변 완료"로 바꾸고 처리자를 함께 적는다. 고칠 때는 고친 사람과 시각만 바꾼다. 버전이 다르면 0을 돌려준다(동시 수정).
     */
    public int saveReply(long id, long version, String body, long adminId, Instant now, boolean first) {
        String sql = first ? """
                UPDATE kasl.form_submission
                   SET reply_body = :body, replied_by = :adminId, replied_at = :now, status = 'ANSWERED',
                       handled_by = :adminId, handled_at = :now, version = version + 1
                 WHERE id = :id AND version = :version AND reply_body IS NULL
                """ : """
                UPDATE kasl.form_submission
                   SET reply_body = :body, reply_updated_by = :adminId, reply_updated_at = :now,
                       version = version + 1
                 WHERE id = :id AND version = :version AND reply_body IS NOT NULL
                """;
        return jdbcClient.sql(sql)
                .param("body", body)
                .param("adminId", adminId)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 회원이 낸 문의(그 폼들의 것만, 최근 것부터). */
    public List<Row> listByMember(long memberId, Collection<String> formKeys) {
        if (formKeys.isEmpty()) {
            return List.of();
        }
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM kasl.form_submission
                         WHERE member_id = :memberId AND form_key IN (:formKeys)
                         ORDER BY id DESC
                         LIMIT :limit
                        """.formatted(COLUMNS))
                .param("memberId", memberId)
                .param("formKeys", List.copyOf(formKeys))
                .param("limit", MEMBER_LIST_LIMIT)
                .query(FormSubmissionRepository::map)
                .list();
    }

    /** 회원이 낸 문의 하나. 다른 사람의 것이면 비어 있다. */
    public Optional<Row> findByMember(long memberId, long id) {
        return jdbcClient
                .sql("SELECT " + COLUMNS + " FROM kasl.form_submission WHERE member_id = :memberId AND id = :id")
                .param("memberId", memberId)
                .param("id", id)
                .query(FormSubmissionRepository::map)
                .optional();
    }

    /**
     * 비회원이 낸 답변 있는 문의 가운데 이메일 항목의 값이 이 주소인 것(최근 것부터, 많아야 {@code limit}개). 주소는 소문자로 맞춰 비교한다.
     */
    public List<Row> findAnsweredByEmail(String formKey, String field, String email, int limit) {
        return jdbcClient.sql("SELECT " + COLUMNS + """
                 FROM kasl.form_submission
                WHERE form_key = :formKey AND member_id IS NULL AND reply_body IS NOT NULL
                  AND lower(field_values ->> :field) = :email
                ORDER BY id DESC LIMIT :limit
                """)
                .param("formKey", formKey)
                .param("field", field)
                .param("email", email)
                .param("limit", limit)
                .query(FormSubmissionRepository::map)
                .list();
    }

    /**
     * 유출 통지의 대상: 그 폼에 기간 안에 낸 제출의 id, 그 이메일 항목의 값(비었으면 {@code null}), 언어. 상태를 주면 그 상태만. 기간의 끝은 넣지 않는다. 많아야
     * {@code limit}개(넘는지 알 수 있게 하나 더 읽는다).
     */
    public List<Contact> contacts(String formKey, @Nullable String field, Instant from, Instant until,
            @Nullable Collection<FormSubmissionStatus> statuses, int limit) {
        boolean anyStatus = statuses == null || statuses.isEmpty();
        List<String> statusNames = statuses == null || statuses.isEmpty()
                ? List.of("")
                : statuses.stream()
                        .map(Enum::name)
                        .toList();
        return jdbcClient.sql("""
                SELECT id,
                       CASE WHEN CAST(:field AS text) IS NULL THEN NULL
                            ELSE nullif(field_values ->> CAST(:field AS text), '') END,
                       locale
                  FROM kasl.form_submission
                 WHERE form_key = :formKey AND created_at >= :from AND created_at < :until %s
                 ORDER BY id
                 LIMIT :limit
                """.formatted(anyStatus ? "" : "AND status IN (:statuses)"))
                .param("field", field, Types.VARCHAR)
                .param("formKey", formKey)
                .param("from", Timestamp.from(from))
                .param("until", Timestamp.from(until))
                .param("statuses", statusNames)
                .param("limit", limit + 1)
                .query((result, rowNumber) -> new Contact(result.getLong(1), result.getString(2), result.getString(3)))
                .list();
    }

    /**
     * 유출 통지의 대상 제출 하나.
     *
     * @param id
     *            제출 id
     * @param email
     *            이메일 항목의 값(정규화된 주소). 비었으면 {@code null}
     * @param locale
     *            제출할 때의 언어
     */
    public record Contact(long id, @Nullable String email, String locale) {

        @Override
        public String toString() {
            return "Contact[id=" + id + "]";
        }
    }

    /** 그 회원이 기간 안에 낸 제출의 id(자동 삭제 보류의 회원 보류). 기간의 끝은 넣지 않는다. */
    public List<Long> idsByMember(long memberId, @Nullable Instant from, @Nullable Instant until) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.form_submission WHERE member_id = :memberId
                   AND (CAST(:from AS timestamptz) IS NULL OR created_at >= :from)
                   AND (CAST(:until AS timestamptz) IS NULL OR created_at < :until)
                """)
                .param("memberId", memberId)
                .param("from", from == null ? null : Timestamp.from(from))
                .param("until", until == null ? null : Timestamp.from(until))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 회원과의 연결을 끊는다(회원 파기). */
    public int detachMember(long memberId) {
        return jdbcClient.sql("UPDATE kasl.form_submission SET member_id = NULL WHERE member_id = :memberId")
                .param("memberId", memberId)
                .update();
    }

    /** 제출의 링크 토큰을 새로 둔다. 앞의 토큰은 지운다(살아 있는 링크는 하나). */
    public void replaceToken(long submissionId, byte[] tokenHash, Instant expiresAt, Instant now) {
        jdbcClient.sql("DELETE FROM kasl.form_reply_token WHERE submission_id = :submissionId")
                .param("submissionId", submissionId)
                .update();
        jdbcClient.sql("""
                INSERT INTO kasl.form_reply_token (submission_id, token_hash, expires_at, created_at)
                VALUES (:submissionId, :tokenHash, :expiresAt, :now)
                """)
                .param("submissionId", submissionId)
                .param("tokenHash", tokenHash)
                .param("expiresAt", Timestamp.from(expiresAt))
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 토큰을 지운다(보내지 못한 링크). */
    public int deleteToken(byte[] tokenHash) {
        return jdbcClient.sql("DELETE FROM kasl.form_reply_token WHERE token_hash = :tokenHash")
                .param("tokenHash", tokenHash)
                .update();
    }

    /** 기한이 남은 토큰으로 제출을 찾는다. */
    public Optional<TokenMatch> findByToken(byte[] tokenHash, Instant now) {
        return jdbcClient.sql("SELECT " + COLUMNS + """
                , (SELECT token_hash FROM kasl.form_reply_token WHERE token_hash = :tokenHash) AS token_hash,
                  (SELECT expires_at FROM kasl.form_reply_token WHERE token_hash = :tokenHash) AS token_expires_at
                 FROM kasl.form_submission
                WHERE id = (SELECT submission_id FROM kasl.form_reply_token
                             WHERE token_hash = :tokenHash AND expires_at > :now)
                """)
                .param("tokenHash", tokenHash)
                .param("now", Timestamp.from(now))
                .query((result, rowNumber) -> {
                    byte[] stored = result.getBytes("token_hash");
                    // 해시로 찾았지만, 비밀 값의 비교는 상수 시간 비교로 한 번 더 한다.
                    boolean same = stored != null && MessageDigest.isEqual(stored, tokenHash);
                    return Optional.ofNullable(same
                            ? new TokenMatch(map(result, rowNumber),
                                    result.getTimestamp("token_expires_at")
                                            .toInstant())
                            : null);
                })
                .optional()
                .flatMap(match -> match);
    }

    /** 기한이 지난 토큰을 지운다. */
    public int deleteExpiredTokens(Instant now) {
        return jdbcClient.sql("DELETE FROM kasl.form_reply_token WHERE expires_at <= :now")
                .param("now", Timestamp.from(now))
                .update();
    }

    public int delete(long id) {
        return jdbcClient.sql("DELETE FROM kasl.form_submission WHERE id = :id")
                .param("id", id)
                .update();
    }

    /**
     * 파기 예정 시각이 된 행을 지우고 무엇을 지웠는지 돌려준다. 링크 토큰은 외래 키로 함께 지워진다. 근거가 "기타"인 자동 삭제 보류가 걸린 제출({@code held})은 지우지 않는다: 보류가 끝나면
     * 다음 실행이 지운다.
     */
    public List<Purged> deleteDue(Instant now, Collection<Long> held) {
        // 빈 목록은 IN ()이 되어 문장이 깨지므로 없는 id 하나를 넣는다
        List<Long> excluded = held.isEmpty() ? List.of(-1L) : List.copyOf(held);
        return jdbcClient
                .sql("""
                        DELETE FROM kasl.form_submission WHERE purge_at <= :now AND id NOT IN (:held)
                        RETURNING id, form_key
                        """)
                .param("held", excluded)
                .param("now", Timestamp.from(now))
                .query((result, rowNumber) -> new Purged(result.getLong(1), String.valueOf(result.getString(2))))
                .list();
    }

    /**
     * 파기가 다가온 처리하지 않은 제출(접수, 처리 중)의 수와 가장 이른 파기 예정 시각. 파기 예정 시각까지 {@code before}보다 적게 남았고, 보유 기간의 절반이 지난 것만 센다 (보유 기간이
     * 짧은 폼을 접수하자마자 세지 않는다).
     */
    public UnprocessedDue unprocessedDue(Instant now, Duration before) {
        return jdbcClient.sql("""
                SELECT count(*), min(purge_at) FROM kasl.form_submission
                 WHERE status IN ('RECEIVED', 'IN_PROGRESS') AND purge_at > :now
                   AND purge_at - LEAST(CAST(:before AS interval), (purge_at - created_at) / 2) <= :now
                """)
                .param("now", Timestamp.from(now))
                .param("before", before.toString())
                .query((result, rowNumber) -> {
                    Timestamp earliest = result.getTimestamp(2);
                    return new UnprocessedDue(result.getInt(1), earliest == null ? null : earliest.toInstant());
                })
                .single();
    }

    /**
     * {@link #unprocessedDue}와 같은 조건을 폼마다 센다. 폼 이름순.
     */
    public List<FormDue> unprocessedDueByForm(Instant now, Duration before) {
        return jdbcClient.sql("""
                SELECT form_key, count(*), min(purge_at) FROM kasl.form_submission
                 WHERE status IN ('RECEIVED', 'IN_PROGRESS') AND purge_at > :now
                   AND purge_at - LEAST(CAST(:before AS interval), (purge_at - created_at) / 2) <= :now
                 GROUP BY form_key ORDER BY form_key
                """)
                .param("now", Timestamp.from(now))
                .param("before", before.toString())
                .query((result, rowNumber) -> new FormDue(String.valueOf(result.getString(1)), result.getInt(2),
                        result.getTimestamp(3)
                                .toInstant()))
                .list();
    }

    /**
     * 한 폼의 파기가 다가온 처리하지 않은 제출.
     *
     * @param formKey
     *            폼의 이름
     * @param count
     *            제출 수
     * @param earliestPurgeAt
     *            가장 이른 파기 예정 시각
     */
    public record FormDue(String formKey, int count, Instant earliestPurgeAt) {
    }

    /**
     * 파기가 다가온 처리하지 않은 제출의 요약.
     *
     * @param count
     *            제출 수
     * @param earliestPurgeAt
     *            가장 이른 파기 예정 시각. 없으면 {@code null}
     */
    public record UnprocessedDue(int count, @Nullable Instant earliestPurgeAt) {
    }

    private static Row map(ResultSet result, int rowNumber) throws SQLException {
        Long handledBy = nullableLong(result, "handled_by");
        Long memberId = nullableLong(result, "member_id");
        String replyBody = result.getString("reply_body");
        Long repliedBy = nullableLong(result, "replied_by");
        Instant repliedAt = instant(result.getTimestamp("replied_at"));
        Reply reply = replyBody == null || repliedBy == null || repliedAt == null
                ? null
                : new Reply(replyBody, repliedBy, result.getString("replied_by_name"), repliedAt,
                        nullableLong(result, "reply_updated_by"), result.getString("reply_updated_by_name"),
                        instant(result.getTimestamp("reply_updated_at")));
        return new Row(result.getLong("id"), String.valueOf(result.getString("form_key")),
                Json.readObject(String.valueOf(result.getString("field_values"))),
                String.valueOf(result.getString("locale")),
                FormSubmissionStatus.valueOf(result.getString("status")), instant(result.getTimestamp("consented_at")),
                result.getString("consent_text"), result.getString("policy_version"), handledBy,
                result.getString("handled_by_name"), instant(result.getTimestamp("handled_at")),
                result.getTimestamp("purge_at")
                        .toInstant(),
                result.getTimestamp("created_at")
                        .toInstant(),
                result.getLong("version"), memberId, reply, result.getBoolean("list_title_hidden"));
    }

    private static @Nullable Long nullableLong(ResultSet result, String column) throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }

    private static @Nullable Instant instant(@Nullable Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
