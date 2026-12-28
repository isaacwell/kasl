package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 보류 등록과 기관·개인 요청 등록에서 댓글을 글쓴이의 닉네임·본문·번호로 찾는다. 본문 앞부분, 글쓴이, 쓴 날, 상태를 보인다. 비회원의 이메일은 암호문이라 찾지 않는다. 회원 댓글의 글쓴이는 회원 모듈이
 * 있을 때만 안다.
 */
public final class CommentHoldTargetSearch implements RetentionHoldTargetSearch {

    /** 본문 앞부분, 쓴 날과 상태. 신고에 따른 조치가 숨김·삭제보다 앞선다(댓글 관리 화면과 같다). */
    private static final String SHOWN = """
            left(regexp_replace(c.body, '\\s+', ' ', 'g'), 60) AS label, c.created_at AS date,
            'kasl.comment.target.status.' || CASE
                WHEN c.report_removed THEN 'REPORT_REMOVED'
                WHEN c.report_blocked THEN 'REPORT_BLOCKED'
                WHEN c.delete_held_at IS NOT NULL THEN 'DELETE_REQUESTED'
                WHEN c.author_hidden OR c.detached THEN 'HIDDEN'
                ELSE c.status END AS status
            """;

    private final RetentionHoldTargetSearch guests;

    private final RetentionHoldTargetSearch withMembers;

    private final BooleanSupplier membersAvailable;

    /**
     * @param jdbcClient
     *            DB
     * @param membersAvailable
     *            회원 모듈이 있는지(회원 댓글의 글쓴이를 읽을 수 있는지)
     */
    public CommentHoldTargetSearch(JdbcClient jdbcClient, BooleanSupplier membersAvailable) {
        this.membersAvailable = membersAvailable;
        this.guests = RetentionHoldTargetSearch.sql(jdbcClient, "SELECT c.id, c.nickname AS author, " + SHOWN + """
                  FROM kasl.comment c
                 WHERE c.nickname ILIKE :pattern ESCAPE '\\' OR c.body ILIKE :pattern ESCAPE '\\' OR c.id = :id
                """);
        this.withMembers = RetentionHoldTargetSearch.sql(jdbcClient,
                "SELECT c.id, coalesce(c.nickname, m.nickname) AS author, " + SHOWN + """
                          FROM kasl.comment c
                          LEFT JOIN kasl.comment_member_author a ON a.comment_id = c.id
                          LEFT JOIN kasl.member m ON m.id = a.member_id
                         WHERE c.nickname ILIKE :pattern ESCAPE '\\' OR m.nickname ILIKE :pattern ESCAPE '\\'
                            OR c.body ILIKE :pattern ESCAPE '\\' OR c.id = :id
                        """);
    }

    @Override
    public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
        return current().search(query, page);
    }

    @Override
    public Optional<RetentionHoldCandidate> find(long id) {
        return current().find(id);
    }

    @Override
    public void verify() {
        current().verify();
    }

    private RetentionHoldTargetSearch current() {
        return membersAvailable.getAsBoolean() ? withMembers : guests;
    }
}
