package org.example.demo.openpost;

import dev.isaacwell.kasl.files.StoredFiles;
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
 * 회원 이야기의 보류 시점 사본: 제목, 글자로 읽는 본문(대표 이미지의 설명 포함), 글 행 그대로, 본문과 대표 이미지의 파일. 보류를 등록할 때 코어가 호출한다.
 */
final class OpenPostHoldSnapshots implements HoldSnapshotSource {

    private final JdbcClient jdbcClient;

    private final StoredFiles files;

    private final OpenPostContents contents;

    OpenPostHoldSnapshots(JdbcClient jdbcClient, StoredFiles files, OpenPostContents contents) {
        this.jdbcClient = jdbcClient;
        this.contents = contents;
        this.files = files;
    }

    @Override
    public Optional<HoldSnapshot> snapshot(long targetId) {
        return jdbcClient.sql("""
                SELECT p.title, p.body, p.member_id, p.created_at, to_jsonb(p)::text AS record
                  FROM site.open_post p
                 WHERE p.id = :id
                """)
                .param("id", targetId)
                .query((result, rowNumber) -> {
                    long member = result.getLong("member_id");
                    Long memberId = result.wasNull() ? null : member;
                    return new HoldSnapshot(List.of(new RetainedField("kasl.retention.field.title", result.getString(
                            "title")), new RetainedField("kasl.retention.field.body",
                                    contents.reviewText(targetId, String.valueOf(result.getString("body")),
                                            LocaleContextHolder.getLocale())),
                            new RetainedField("kasl.retention.field.record", result.getString("record"))),
                            HoldSnapshot.FileRef.allOf(files.links(OpenPostContents.owner(targetId))),
                            memberId, result.getTimestamp("created_at")
                                    .toInstant());
                })
                .optional();
    }

    @Override
    public MemberAuthored memberAuthored() {
        return MemberAuthored.by((memberId, from, until) -> jdbcClient.sql("""
                SELECT id
                  FROM site.open_post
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
