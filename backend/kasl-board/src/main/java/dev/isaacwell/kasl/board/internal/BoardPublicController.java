package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.board.BoardDtos.BoardPostDetail;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostSummary;
import dev.isaacwell.kasl.board.BoardDtos.BoardView;
import dev.isaacwell.kasl.board.BoardService;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 기본 게시판의 공개 API. 조회만 있다({@code /api/public/**}는 GET만 받는다). 언어는 쿼리 {@code locale}이 정하고 코어가 {@link Locale} 인자로 넘겨준다.
 */
@RestController
public class BoardPublicController {

    /** 게시판의 공개 API 주소. */
    public static final String BOARDS = "/api/public/boards";

    /** 게시글의 공개 API 주소. */
    public static final String POSTS = "/api/public/board-posts";

    /** 게시판을 고르는 쿼리의 이름(값은 주소 이름). */
    public static final String BOARD_PARAMETER = "board";

    /** 분류를 고르는 쿼리의 이름(값은 분류의 id). */
    public static final String CATEGORY_PARAMETER = "category";

    private final BoardService boards;

    private final BoardPostService posts;

    public BoardPublicController(BoardService boards, BoardPostService posts) {
        this.boards = boards;
        this.posts = posts;
    }

    /** 게시판 하나: 이름, 설명, 분류 목록. 값은 그 언어의 것이고, 없으면 기본 언어의 것이다. */
    @GetMapping(BOARDS + "/{slug}")
    BoardView board(@PathVariable String slug, Locale locale) {
        return boards.getPublic(slug, locale);
    }

    /** 공개 글의 목록. {@code board}가 없으면 모든 게시판의 글이다. */
    @GetMapping(POSTS)
    PageResponse<BoardPostSummary> list(Locale locale,
            @RequestParam(name = BOARD_PARAMETER, required = false) @Nullable String board,
            @RequestParam(name = CATEGORY_PARAMETER, required = false) @Nullable Long category,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return posts.findPublished(locale, board, category, q, page);
    }

    @GetMapping(POSTS + "/{id}")
    BoardPostDetail get(@PathVariable long id, Locale locale) {
        return posts.getPublished(id, locale);
    }
}
