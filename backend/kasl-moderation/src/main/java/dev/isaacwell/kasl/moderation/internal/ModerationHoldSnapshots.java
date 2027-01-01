package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.security.Sealer;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 신고 모듈의 보류 시점 사본: 신고 기록과 기관 요청 기록.
 *
 * <p>
 * 지금 저장된 그대로를 뜬다(처리가 끝난 신고, 막아 둔 요청도). 사람이 바로 알아볼 칸(신고 사유·내용·위치, 풀어 낸 연락처)을 앞에 두고, 행과 딸린 표 전체를 JSON 한
 * 칸({@link #RECORD})에 담는다. 연락처는 운영 테이블의 키로 풀어 비밀 칸({@link RetainedField#secret})으로 넘긴다: 운영 테이블의 암호문은 연락처의 보관 기간이 지나면
 * 지워지므로, 코어가 사본의 파일과 같은 방식(사본마다의 데이터 키)으로 다시 암호화해 두고 최고관리자가 열거나 내보낼 때만 푼다. 보류가 끝나면 감싼 키와 함께 지워진다. 일회용 값(정식 신고를 받는 토큰의
 * 해시)과 암호문 자체는 넣지 않는다. 기관 요청이 받은 서류(요청서 사본 등)는 암호화한 보관본을 새 키로 다시 암호화해 함께 뜬다.
 */
public final class ModerationHoldSnapshots {

    /** 행 전체(JSON)를 담는 칸의 이름. */
    static final String RECORD = "kasl.retention.field.record";

    /** 신고 사유 칸. */
    static final String REASON = "kasl.report.snapshot.reason";

    /** 신고 내용 칸. */
    static final String DETAIL = "kasl.report.snapshot.detail";

    /** 신고된 위치(주소) 칸. */
    static final String LOCATION = "kasl.report.snapshot.location";

    /** 풀어 낸 연락처 칸(사본에는 다시 암호화해 둔다). */
    static final String CONTACT = "kasl.report.snapshot.contact";

    /** 연락처 암호문 안의 칸 구분자(신고·요청 모두). */
    private static final String SEPARATOR = "\u001f";

    private ModerationHoldSnapshots() {
    }

    /**
     * 신고 하나. 회원이 접수한 신고는 회원 보류가 함께 뜬다.
     *
     * @param sealer
     *            신고인 연락처를 푸는 쪽({@link ReportContacts}와 같은 키 용도)
     */
    public static HoldSnapshotSource reports(JdbcClient jdbcClient, Sealer sealer) {
        return new HoldSnapshotSource() {

            @Override
            public Optional<HoldSnapshot> snapshot(long targetId) {
                return jdbcClient.sql("""
                        SELECT r.reason, array_to_string(r.illegal_kinds, ', ') AS kinds, r.detail, r.location,
                               r.reporter_member_id, r.created_at, c.kind AS contact_kind, c.sealed,
                               jsonb_build_object(
                                 'report', to_jsonb(r) - 'formal_token_hash' - 'formal_token_expires_at'
                                           - 'objection_token_hash' - 'objection_token_expires_at',
                                 'objection', to_jsonb(o),
                                 'contact', to_jsonb(c) - 'sealed'
                               )::text AS record
                          FROM kasl.report r
                          LEFT JOIN kasl.report_contact c ON c.report_id = r.id
                          LEFT JOIN kasl.report_objection o ON o.report_id = r.id
                         WHERE r.id = :id
                        """)
                        .param("id", targetId)
                        .query((result, rowNumber) -> {
                            List<RetainedField> fields = new ArrayList<>();
                            String kinds = result.getString("kinds");
                            String reason = result.getString("reason");
                            fields.add(new RetainedField(REASON, kinds == null
                                    ? reason
                                    : reason + " (" + kinds
                                            + ")"));
                            addIfPresent(fields, DETAIL, result.getString("detail"));
                            addIfPresent(fields, LOCATION, result.getString("location"));
                            String sealed = result.getString("sealed");
                            if (sealed != null) {
                                addSecretIfPresent(fields, CONTACT,
                                        open(sealer, ReportContacts.context(targetId), result
                                                .getString("contact_kind"), sealed));
                            }
                            fields.add(new RetainedField(RECORD, result.getString("record")));
                            long member = result.getLong("reporter_member_id");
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
                          FROM kasl.report
                         WHERE reporter_member_id = :member
                           AND (CAST(:from AS timestamptz) IS NULL OR created_at >= :from)
                           AND created_at < :until
                         ORDER BY id
                        """)
                        .param("member", memberId)
                        .param("from", from == null ? null : Timestamp.from(from), Types.TIMESTAMP)
                        .param("until", Timestamp.from(until))
                        .query((result, rowNumber) -> result.getLong(1))
                        .list());
            }
        };
    }

    /**
     * 기관 요청 하나. 관리자가 적는 기록이다.
     *
     * @param sealer
     *            요청자 연락처를 푸는 쪽({@link LegalRequests}와 같은 키 용도)
     */
    public static HoldSnapshotSource legalRequests(JdbcClient jdbcClient, Sealer sealer) {
        return new HoldSnapshotSource() {

            @Override
            public Optional<HoldSnapshot> snapshot(long targetId) {
                Optional<String> record = jdbcClient.sql("""
                        SELECT jsonb_build_object(
                                 'request', to_jsonb(q),
                                 'targets', (SELECT coalesce(jsonb_agg(to_jsonb(t) ORDER BY t.id), '[]'::jsonb)
                                               FROM kasl.legal_request_target t WHERE t.request_id = q.id),
                                 'events', (SELECT coalesce(jsonb_agg(to_jsonb(e) ORDER BY e.id), '[]'::jsonb)
                                              FROM kasl.legal_request_event e WHERE e.request_id = q.id),
                                 'contacts', (SELECT coalesce(jsonb_agg(to_jsonb(c) - 'sealed'), '[]'::jsonb)
                                                FROM kasl.legal_request_contact c WHERE c.request_id = q.id),
                                 'files', (SELECT coalesce(jsonb_agg(to_jsonb(f) ORDER BY f.id), '[]'::jsonb)
                                             FROM kasl.legal_request_file f WHERE f.request_id = q.id)
                               )::text AS record
                          FROM kasl.legal_request q
                         WHERE q.id = :id
                        """)
                        .param("id", targetId)
                        .query((result, rowNumber) -> String.valueOf(result.getString("record")))
                        .optional();
                if (record.isEmpty()) {
                    return Optional.empty();
                }
                List<RetainedField> fields = new ArrayList<>();
                jdbcClient
                        .sql("SELECT kind, sealed FROM kasl.legal_request_contact WHERE request_id = :id ORDER BY kind")
                        .param("id", targetId)
                        .query((result, rowNumber) -> {
                            String kind = String.valueOf(result.getString("kind"));
                            return open(sealer, LegalRequests.contactContext(targetId, LegalRequests.ContactKind
                                    .valueOf(kind)), kind, String.valueOf(result.getString("sealed")));
                        })
                        .list()
                        .forEach(contact -> addSecretIfPresent(fields, CONTACT, contact));
                fields.add(new RetainedField(RECORD, record.get()));
                // 받은 서류: 파기하지 않은 암호화한 보관본만(공개 id doc-…, FileVault.preserve가 새 키로 복사한다)
                List<HoldSnapshot.FileRef> documents = jdbcClient.sql("""
                        SELECT v.file_public_id
                          FROM kasl.legal_request_file f
                          JOIN kasl.file_vault v ON v.id = f.vault_id
                         WHERE f.request_id = :id AND v.destroyed_at IS NULL
                         ORDER BY f.id
                        """)
                        .param("id", targetId)
                        .query((result, rowNumber) -> new HoldSnapshot.FileRef(String.valueOf(result.getString(1))))
                        .list();
                return Optional.of(new HoldSnapshot(fields, documents, null, null));
            }

            @Override
            public MemberAuthored memberAuthored() {
                return MemberAuthored.none("관리자가 적는 기관 요청의 처리 기록이다. 회원이 쓰지 않는다");
            }
        };
    }

    /** 연락처를 풀어 "종류: 칸 / 칸" 형식으로 만든다. 풀지 못하면(그 값을 잠근 예전 마스터 키가 설정에 없다) {@code null}. */
    private static @Nullable String open(Sealer sealer, String context, @Nullable String kind, String sealed) {
        return sealer.open(context, sealed)
                .map(plain -> kind + ": " + String.join(" / ", Arrays.stream(plain.split(SEPARATOR, -1))
                        .filter(part -> !part.isEmpty())
                        .toList()))
                .orElse(null);
    }

    private static void addSecretIfPresent(List<RetainedField> fields, String labelKey, @Nullable String value) {
        if (value != null && !value.isBlank()) {
            fields.add(RetainedField.secret(labelKey, value));
        }
    }

    private static void addIfPresent(List<RetainedField> fields, String labelKey, @Nullable String value) {
        if (value != null && !value.isBlank()) {
            fields.add(new RetainedField(labelKey, value));
        }
    }
}
