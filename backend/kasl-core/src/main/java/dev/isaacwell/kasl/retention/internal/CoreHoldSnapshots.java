package dev.isaacwell.kasl.retention.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 코어 영역이 내주는 보류 시점 사본: 콘텐츠 종류, 폼 제출, 개인정보 처리자의 기록 셋(정보주체 요구, 유출 사고, 제공 대장).
 *
 * <p>
 * 지금 저장된 그대로를 뜬다(휴지통의 글, 공개하지 않은 글도). 행 전체를 JSON으로 한 칸({@link #RECORD})에 담아 사이트 고유의 열과 딸린 표까지 빠짐없이 남기고, 사람이 바로 알아볼
 * 칸(제목, 답 등)을 앞에 따로 둔다.
 */
public final class CoreHoldSnapshots {

    /** 행 전체(JSON)를 담는 칸의 이름. */
    public static final String RECORD = "kasl.retention.field.record";

    /** 제목 칸의 이름. */
    public static final String TITLE = "kasl.retention.field.title";

    /** 폼의 이름 칸. */
    public static final String FORM = "kasl.retention.field.form";

    /** 폼 제출의 답 칸. */
    public static final String ANSWERS = "kasl.retention.field.answers";

    /** 폼 제출에 단 답변 칸. */
    public static final String REPLY = "kasl.retention.field.reply";

    private static final String ADMIN_RECORD = "관리자가 적는 개인정보 처리 기록입니다. 회원이 쓰지 않습니다";

    private CoreHoldSnapshots() {
    }

    /**
     * 콘텐츠 종류의 사본: 제목과 행 전체(사이트 고유의 열 포함), 그 글에 연결된 파일. 관리자가 쓴 글이라 회원 보류가 함께 뜨지 않는다.
     *
     * @param files
     *            파일 서비스. 없으면 파일을 뜨지 않는다(파일을 쓰지 않는 구성)
     */
    public static HoldSnapshotSource content(JdbcClient jdbcClient, ContentType<?> type,
            Supplier<@Nullable StoredFiles> files) {
        return new HoldSnapshotSource() {

            @Override
            public Optional<HoldSnapshot> snapshot(long targetId) {
                SqlFragment sql = SqlFragment.format("""
                        SELECT t.%s::text AS title, to_jsonb(t)::text AS record
                          FROM %s t
                         WHERE t.id = :id
                        """, SqlFragment.identifier(type.titleColumn()), SqlFragment.identifier(type.table()));
                return jdbcClient.sql(sql.sql())
                        .param("id", targetId)
                        .query((result, rowNumber) -> {
                            List<RetainedField> fields = new ArrayList<>();
                            String title = result.getString("title");
                            if (title != null) {
                                fields.add(new RetainedField(TITLE, title));
                            }
                            fields.add(new RetainedField(RECORD, result.getString("record")));
                            return fields;
                        })
                        .optional()
                        .map(fields -> {
                            StoredFiles found = files.get();
                            List<HoldSnapshot.FileRef> refs = found == null
                                    ? List.of()
                                    : HoldSnapshot.FileRef.allOf(found.links(Owner.of(type.type(), targetId)));
                            return new HoldSnapshot(fields, refs, null, null);
                        });
            }

            @Override
            public MemberAuthored memberAuthored() {
                return MemberAuthored.none("관리자가 쓰는 글이다. 회원이 쓰지 않는다");
            }
        };
    }

    /** 폼 제출의 사본: 폼, 답, 답변과 행 전체. 낸 회원이 있으면 회원 보류가 함께 뜬다. */
    public static HoldSnapshotSource formSubmissions(JdbcClient jdbcClient) {
        return new HoldSnapshotSource() {

            @Override
            public Optional<HoldSnapshot> snapshot(long targetId) {
                return jdbcClient.sql("""
                        SELECT s.form_key, s.field_values::text AS answers, s.reply_body, s.member_id, s.created_at,
                               to_jsonb(s)::text AS record
                          FROM kasl.form_submission s
                         WHERE s.id = :id
                        """)
                        .param("id", targetId)
                        .query((result, rowNumber) -> {
                            List<RetainedField> fields = new ArrayList<>();
                            fields.add(new RetainedField(FORM, result.getString("form_key")));
                            fields.add(new RetainedField(ANSWERS, result.getString("answers")));
                            String reply = result.getString("reply_body");
                            if (reply != null) {
                                fields.add(new RetainedField(REPLY, reply));
                            }
                            fields.add(new RetainedField(RECORD, result.getString("record")));
                            long member = result.getLong("member_id");
                            Long memberId = result.wasNull() ? null : member;
                            return HoldSnapshot.of(fields, memberId, result.getTimestamp("created_at")
                                    .toInstant());
                        })
                        .optional();
            }

            @Override
            public MemberAuthored memberAuthored() {
                return MemberAuthored.by((memberId, from, until) -> jdbcClient.sql("""
                        SELECT id
                          FROM kasl.form_submission
                         WHERE member_id = :member
                           AND (CAST(:from AS timestamptz) IS NULL OR created_at >= :from)
                           AND created_at < :until
                         ORDER BY id
                        """)
                        .param("member", memberId)
                        .param("from", timestamp(from), Types.TIMESTAMP)
                        .param("until", Timestamp.from(until))
                        .query((result, rowNumber) -> result.getLong(1))
                        .list());
            }
        };
    }

    /** 정보주체 요구의 사본: 요구 행과 딸린 표 전부. */
    public static HoldSnapshotSource privacyRequests(JdbcClient jdbcClient) {
        return record(jdbcClient,
                """
                        SELECT jsonb_build_object(
                                 'request', to_jsonb(r),
                                 'withdrawn', (SELECT to_jsonb(w) FROM kasl.privacy_request_withdrawn w WHERE w.request_id = r.id),
                                 'contents', (SELECT coalesce(jsonb_agg(to_jsonb(c) ORDER BY c.id), '[]'::jsonb)
                                                FROM kasl.privacy_request_content c WHERE c.request_id = r.id),
                                 'subjects', (SELECT coalesce(jsonb_agg(to_jsonb(s)), '[]'::jsonb)
                                                FROM kasl.privacy_request_subject s WHERE s.request_id = r.id),
                                 'unlisted_checks', (SELECT coalesce(jsonb_agg(to_jsonb(u)), '[]'::jsonb)
                                                       FROM kasl.privacy_request_unlisted_check u WHERE u.request_id = r.id),
                                 'recipient_checks', (SELECT coalesce(jsonb_agg(to_jsonb(k)), '[]'::jsonb)
                                                        FROM kasl.privacy_request_recipient_check k WHERE k.request_id = r.id)
                               )::text AS record,
                               r.requester_name AS title
                          FROM kasl.privacy_request r
                         WHERE r.id = :id
                        """);
    }

    /** 유출 사고의 사본: 사고 행과 통지, 통지문, 통지를 받은 폼 제출. */
    public static HoldSnapshotSource privacyIncidents(JdbcClient jdbcClient) {
        return record(jdbcClient, """
                SELECT jsonb_build_object(
                         'incident', to_jsonb(i),
                         'notices', (SELECT coalesce(jsonb_agg(to_jsonb(n) || jsonb_build_object('mail_batch',
                                              (SELECT to_jsonb(b) FROM kasl.mail_batch b WHERE b.id = n.mail_batch_id))
                                              ORDER BY n.id), '[]'::jsonb)
                                       FROM kasl.privacy_incident_notice n WHERE n.incident_id = i.id),
                         'notice_draft', (SELECT to_jsonb(d) FROM kasl.privacy_incident_notice_draft d
                                           WHERE d.incident_id = i.id),
                         'form_recipients', (SELECT coalesce(jsonb_agg(to_jsonb(f) ORDER BY f.id), '[]'::jsonb)
                                               FROM kasl.privacy_incident_form_recipient f
                                               JOIN kasl.privacy_incident_notice n ON n.id = f.notice_id
                                              WHERE n.incident_id = i.id)
                       )::text AS record,
                       i.title AS title
                  FROM kasl.privacy_incident i
                 WHERE i.id = :id
                """);
    }

    /** 제공 대장의 사본: 대장 행과 범위, 정보주체. */
    public static HoldSnapshotSource privacyProvisions(JdbcClient jdbcClient) {
        return record(jdbcClient, """
                SELECT jsonb_build_object(
                         'provision', to_jsonb(p),
                         'scopes', (SELECT coalesce(jsonb_agg(to_jsonb(s) ORDER BY s.id), '[]'::jsonb)
                                      FROM kasl.privacy_provision_scope s WHERE s.provision_id = p.id),
                         'subjects', (SELECT coalesce(jsonb_agg(to_jsonb(j)), '[]'::jsonb)
                                        FROM kasl.privacy_provision_subject j
                                        JOIN kasl.privacy_provision_scope s ON s.id = j.scope_id
                                       WHERE s.provision_id = p.id)
                       )::text AS record,
                       p.recipient_org AS title
                  FROM kasl.privacy_provision p
                 WHERE p.id = :id
                """);
    }

    /** 관리자가 적는 기록 하나: 제목 칸과 행 전체. */
    private static HoldSnapshotSource record(JdbcClient jdbcClient, @CompileTimeConstant String sql) {
        return new HoldSnapshotSource() {

            @Override
            public Optional<HoldSnapshot> snapshot(long targetId) {
                return jdbcClient.sql(sql)
                        .param("id", targetId)
                        .query((result, rowNumber) -> {
                            List<RetainedField> fields = new ArrayList<>();
                            String title = result.getString("title");
                            if (title != null) {
                                fields.add(new RetainedField(TITLE, title));
                            }
                            fields.add(new RetainedField(RECORD, result.getString("record")));
                            return HoldSnapshot.of(fields, null, null);
                        })
                        .optional();
            }

            @Override
            public MemberAuthored memberAuthored() {
                return MemberAuthored.none(ADMIN_RECORD);
            }
        };
    }

    private static @Nullable Timestamp timestamp(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
