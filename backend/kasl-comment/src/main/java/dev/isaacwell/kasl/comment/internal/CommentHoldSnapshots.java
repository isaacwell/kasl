package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.security.Sealer;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 댓글의 보류 시점 사본: 지금 저장된 댓글 행 그대로(본문, 비회원 닉네임, IP 해시, 상태, 쓴 시각)와 달린 원글의 흔적(종류·id·공개 주소·영구 삭제된 시각. 원글의 본문·제목은 넣지 않는다).
 * 비회원의 통지용 이메일은 풀어서 비밀 칸({@link RetainedField#secret})으로 넘긴다: 운영 테이블의 암호문은 마스터 키를 변경할 때 다시 잠그지만 사본에 적힌 글은 옮길 수 없어, 코어가
 * 사본의 파일과 같은 방식(사본마다의 데이터 키)으로 암호화해 두고 마스터 키를 변경하면 그 키만 다시 감싼다. 비회원 비밀번호의 해시는 넣지 않는다(본인 확인에 쓰는 인증 정보). 신고 처리 중이라 잠가 둔
 * 내용도 저장돼 있으므로 뜬다. 회원 모듈이 함께 있으면 쓴 회원도 적고, 회원 보류가 그 회원이 보류 기간에 쓴 댓글을 함께 뜬다. 사본을 뜬 뒤의 본인 수정·삭제·탈퇴는 사본에 영향이 없다.
 */
public final class CommentHoldSnapshots implements HoldSnapshotSource {

    private static final String BODY = "kasl.comment.retained.body";

    private static final String NICKNAME = "kasl.comment.retained.nickname";

    private static final String GUEST_EMAIL = "kasl.comment.retained.guest-email";

    private static final String OWNER = "kasl.comment.retained.owner";

    private static final String OWNER_PATH = "kasl.comment.retained.owner-path";

    private static final String OWNER_PURGED_AT = "kasl.comment.retained.owner-purged-at";

    private static final String RECORD = "kasl.retention.field.record";

    private final JdbcClient jdbcClient;

    private final Sealer emailSealer;

    private final BooleanSupplier membersInstalled;

    /**
     * @param jdbcClient
     *            DB
     * @param emailSealer
     *            비회원의 통지용 이메일을 푼다
     * @param membersInstalled
     *            회원 모듈이 함께 있는지(회원 댓글의 작성자 연결 테이블 {@code kasl.comment_member_author}가 있다)
     */
    public CommentHoldSnapshots(JdbcClient jdbcClient, Sealer emailSealer, BooleanSupplier membersInstalled) {
        this.jdbcClient = jdbcClient;
        this.emailSealer = emailSealer;
        this.membersInstalled = membersInstalled;
    }

    @Override
    public Optional<HoldSnapshot> snapshot(long targetId) {
        String sql = membersInstalled.getAsBoolean()
                ? """
                        SELECT c.body, c.nickname, c.guest_email, c.created_at, a.member_id,
                               t.owner_type, t.owner_id, t.owner_path, t.owner_purged_at,
                               (to_jsonb(c) - 'password_hash' - 'guest_email')::text AS record
                          FROM kasl.comment c
                          JOIN kasl.comment_thread t ON t.id = c.thread_id
                          LEFT JOIN kasl.comment_member_author a ON a.comment_id = c.id
                         WHERE c.id = :id
                        """
                : """
                        SELECT c.body, c.nickname, c.guest_email, c.created_at, NULL::bigint AS member_id,
                               t.owner_type, t.owner_id, t.owner_path, t.owner_purged_at,
                               (to_jsonb(c) - 'password_hash' - 'guest_email')::text AS record
                          FROM kasl.comment c
                          JOIN kasl.comment_thread t ON t.id = c.thread_id
                         WHERE c.id = :id
                        """;
        return jdbcClient.sql(sql)
                .param("id", targetId)
                .query((result, rowNumber) -> {
                    List<RetainedField> fields = new ArrayList<>();
                    String body = result.getString("body");
                    if (body != null) {
                        fields.add(new RetainedField(BODY, body));
                    }
                    String nickname = result.getString("nickname");
                    if (nickname != null) {
                        fields.add(new RetainedField(NICKNAME, nickname));
                    }
                    String guestEmail = result.getString("guest_email");
                    if (guestEmail != null) {
                        emailSealer.open(Comments.emailContext(targetId), guestEmail)
                                .ifPresent(email -> fields.add(RetainedField.secret(GUEST_EMAIL, email)));
                    }
                    fields.add(new RetainedField(OWNER, result.getString("owner_type") + " #" + result.getLong(
                            "owner_id")));
                    String ownerPath = result.getString("owner_path");
                    if (ownerPath != null) {
                        fields.add(new RetainedField(OWNER_PATH, ownerPath));
                    }
                    Timestamp ownerPurgedAt = result.getTimestamp("owner_purged_at");
                    if (ownerPurgedAt != null) {
                        fields.add(new RetainedField(OWNER_PURGED_AT, ownerPurgedAt.toInstant()
                                .toString()));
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
        if (!membersInstalled.getAsBoolean()) {
            return MemberAuthored.none("회원 모듈이 없는 사이트에서는 비회원만 댓글을 쓴다");
        }
        // 내용이 남아 있는 댓글만(지운 뒤 비운 행은 뜰 것이 없다. 신고로 잠가 둔 내용은 남아 있어 뜬다)
        return MemberAuthored.by((memberId, from, until) -> jdbcClient.sql("""
                SELECT c.id
                  FROM kasl.comment c
                  JOIN kasl.comment_member_author a ON a.comment_id = c.id
                 WHERE a.member_id = :member AND c.body IS NOT NULL
                   AND (CAST(:from AS timestamptz) IS NULL OR c.created_at >= :from)
                   AND c.created_at < :until
                 ORDER BY c.id
                """)
                .param("member", memberId)
                .param("from", from == null ? null : Timestamp.from(from), Types.TIMESTAMP)
                .param("until", Timestamp.from(until))
                .query((result, rowNumber) -> result.getLong(1))
                .list());
    }
}
