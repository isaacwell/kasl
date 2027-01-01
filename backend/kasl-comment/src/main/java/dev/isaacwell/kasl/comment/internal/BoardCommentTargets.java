package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.board.BoardFeature;
import dev.isaacwell.kasl.board.DeclaredBoards;
import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.comment.CommentTarget.CommentScope;
import dev.isaacwell.kasl.comment.CommentableView;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 기본 게시판({@code kasl-board})의 글에 댓글을 붙인다. 게시판마다 고르고(묶음 = 게시판 id), 기본값은 받지 않음이다. 사이트 설정에서 빠진 게시판의 글에는 댓글을 읽거나 쓸 수 없다.
 * 게시판 모듈은 댓글 모듈을 모른다.
 */
public final class BoardCommentTargets {

    private BoardCommentTargets() {
    }

    /**
     * 게시판 글의 댓글 대상. 종류 이름·메뉴·공개 범위는 게시판 모듈이 등록한 콘텐츠 종류의 것이다.
     *
     * @param contentTypes
     *            등록된 콘텐츠 종류(게시판 글의 종류를 찾는다)
     * @param jdbcClient
     *            DB 연결(게시판 테이블을 읽기만 한다)
     * @param declared
     *            사이트 설정에 있는 게시판(이름과 순서, 방문자에게 보이는지)
     * @throws IllegalStateException
     *             게시판 모듈의 콘텐츠 종류가 없을 때(게시판 모듈이 켜지지 않았다)
     */
    public static CommentTarget target(ContentTypes contentTypes, JdbcClient jdbcClient, DeclaredBoards declared) {
        ContentType<?> posts = contentTypes.find(BoardFeature.POST_TYPE)
                .orElseThrow(
                        () -> new IllegalStateException("게시판 글의 콘텐츠 종류가 없습니다. 게시판 모듈(kasl-board)이 활성화되어 있는지 확인하세요"));
        return CommentTarget.of(posts)
                .lookup(id -> lookup(jdbcClient, declared, id))
                .defaults(CommentAudience.OFF, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
                .scopes(() -> scopes(jdbcClient, declared), id -> scopeOf(jdbcClient, id))
                .build();
    }

    private static Optional<CommentableView> lookup(JdbcClient jdbcClient, DeclaredBoards declared, long id) {
        return jdbcClient
                .sql("""
                        SELECT p.locale, b.slug, p.title, p.board_id FROM kasl.board_post p JOIN kasl.board b ON b.id = p.board_id
                         WHERE p.id = :id AND p.status = 'PUBLISHED' AND p.deleted_at IS NULL
                        """)
                .param("id", id)
                .query((result, rowNumber) -> new PublishedPost(String.valueOf(result.getString(1)),
                        String.valueOf(result.getString(2)), String.valueOf(result.getString(3)), result.getLong(4)))
                .optional()
                .filter(post -> declared.contains(post.boardSlug()))
                .map(post -> new CommentableView(post.locale(), "/boards/" + post.boardSlug() + "/" + id,
                        post.title(), String.valueOf(post.boardId())));
    }

    private static Optional<String> scopeOf(JdbcClient jdbcClient, long id) {
        return jdbcClient.sql("SELECT board_id FROM kasl.board_post WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .optional()
                .map(String::valueOf);
    }

    private static List<CommentScope> scopes(JdbcClient jdbcClient, DeclaredBoards declared) {
        Map<String, Long> ids = new HashMap<>();
        jdbcClient.sql("SELECT id, slug FROM kasl.board")
                .query((RowCallbackHandler) result -> ids.put(String.valueOf(result.getString(2)), result.getLong(1)));
        return declared.slugs()
                .stream()
                .filter(ids::containsKey)
                .map(slug -> new CommentScope(String.valueOf(ids.get(slug)), declared.defaultNameOf(slug)))
                .toList();
    }

    private record PublishedPost(String locale, String boardSlug, String title, long boardId) {
    }
}
