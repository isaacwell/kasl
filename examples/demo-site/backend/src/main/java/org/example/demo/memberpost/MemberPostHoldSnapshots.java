package org.example.demo.memberpost;

import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.member.MemberBodies;
import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원 글의 보류 시점 사본: 제목, 본문의 글자, 글 행 그대로(본문의 HTML 저장본이 들어 있다)와 글의 이미지. 회원 보류가 그 회원이 보류 기간에 쓴 글을 함께 뜬다. 보류를 등록하는 순간 코어가
 * 부른다: 그 뒤의 수정·삭제는 평소대로 처리된다.
 */
final class MemberPostHoldSnapshots implements HoldSnapshotSource {

    private final JdbcClient jdbcClient;

    private final StoredFiles files;

    private final MemberBodies bodies;

    MemberPostHoldSnapshots(JdbcClient jdbcClient, StoredFiles files, MemberBodies bodies) {
        this.jdbcClient = jdbcClient;
        this.bodies = bodies;
        this.files = files;
    }

    @Override
    public Optional<HoldSnapshot> snapshot(long targetId) {
        return jdbcClient.sql("""
                SELECT p.title, p.body, p.member_id, p.created_at, to_jsonb(p)::text AS record
                  FROM site.member_post p
                 WHERE p.id = :id
                """)
                .param("id", targetId)
                .query((result, rowNumber) -> {
                    long member = result.getLong("member_id");
                    Long memberId = result.wasNull() ? null : member;
                    return new HoldSnapshot(List.of(new RetainedField("kasl.retention.field.title", result.getString(
                            "title")), new RetainedField("kasl.retention.field.body",
                                    bodies.reviewText(
                                            Owner.of(MemberPostFeature.TYPE, targetId),
                                            String.valueOf(result.getString("body")),
                                            LocaleContextHolder.getLocale())),
                            new RetainedField("kasl.retention.field.record", result.getString("record"))),
                            HoldSnapshot.FileRef.allOf(files.links(Owner.of(MemberPostFeature.TYPE, targetId))),
                            memberId, result.getTimestamp("created_at")
                                    .toInstant());
                })
                .optional();
    }

    @Override
    public MemberAuthored memberAuthored() {
        return MemberAuthored.by((memberId, from, until) -> jdbcClient.sql("""
                SELECT id
                  FROM site.member_post
                 WHERE member_id = :member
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
}
