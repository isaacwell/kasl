package dev.isaacwell.kasl.board;

import dev.isaacwell.kasl.board.BoardDtos.BoardPostSummary;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import java.util.Locale;

/**
 * 게시판의 공개 글을 사이트 코드가 읽는 곳. 첫 화면처럼 게시판 밖의 화면이 최근 글을 첫 HTML에 넣을 때 사용한다. 공개 API({@link BoardFeature#postsApiPath})와 같은 값을
 * 돌려준다.
 */
public interface BoardPosts {

    /**
     * 게시판 하나의 그 언어의 공개 글을 상단 고정 먼저, 그다음 최근에 게시한 순서로.
     *
     * @param slug
     *            설정({@code kasl.board.boards})에 적은 게시판의 주소 이름
     * @throws dev.isaacwell.kasl.core.NotFoundException
     *             설정에 그 게시판이 없을 때
     */
    PageResponse<BoardPostSummary> findPublished(String slug, Locale locale, PageRequestParams page);
}
