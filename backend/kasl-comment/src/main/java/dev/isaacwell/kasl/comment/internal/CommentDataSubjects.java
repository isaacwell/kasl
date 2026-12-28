package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.DataSubjectSearch;
import dev.isaacwell.kasl.privacy.SubjectCount;
import dev.isaacwell.kasl.privacy.SubjectExistence;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 댓글 모듈의 정보주체 종류 {@code comment}: 비회원 댓글. 비회원은 사람이 아니라 그 사람의 댓글 한 건으로 이어진다. 닉네임과 결과에 보이는 본문 앞부분(40자)에서만 찾고, 암호문으로 둔
 * 이메일은 찾지 않는다. 묶음은 두지 않는다(댓글 전체를 제공하는 일은 드물다). 댓글이 지워지거나 비회원의 정보가 비워지면(닉네임이 없으면) 연결이 정리된다. 회원의 댓글은 회원 종류로 고른다.
 */
public final class CommentDataSubjects {

    /** 이름표의 메시지 키. */
    public static final String LABEL_KEY = "kasl.comment.data-subject.kind";

    /** 결과에 보이는 본문 앞부분. 찾기도 여기에서만 해서 보이지 않는 뒷부분의 내용을 알아낼 수 없다. */
    private static final String SHOWN_BODY = "left(regexp_replace(body, '\\s+', ' ', 'g'), 40)";

    private static final String COLUMNS = "id, nickname AS label, " + SHOWN_BODY + """
             AS secondary,
            created_at AS date
            """;

    private CommentDataSubjects() {
    }

    /**
     * 종류를 만든다.
     *
     * @param jdbcClient
     *            DB
     */
    public static DataSubjectKind kind(JdbcClient jdbcClient) {
        return DataSubjectKind.of(CommentFeature.TYPE, LABEL_KEY,
                DataSubjectSearch.sql(jdbcClient, "SELECT " + COLUMNS + """
                        FROM kasl.comment
                        WHERE author_kind = 'GUEST' AND nickname IS NOT NULL
                          AND (nickname ILIKE :pattern ESCAPE '\\' OR id = :id
                               OR\s""" + SHOWN_BODY + """
                                 ILIKE :pattern ESCAPE '\\')
                        """, "SELECT " + COLUMNS + """
                         FROM kasl.comment
                         WHERE id IN (:ids) AND author_kind = 'GUEST' AND nickname IS NOT NULL ORDER BY id
                        """), SubjectExistence.sql(jdbcClient,
                        """
                                SELECT id FROM kasl.comment WHERE id IN (:ids) AND author_kind = 'GUEST' AND nickname IS NOT NULL
                                """),
                SubjectCount.records(jdbcClient,
                        "SELECT count(*) FROM kasl.comment WHERE author_kind = 'GUEST' AND nickname IS NOT NULL"));
    }
}
