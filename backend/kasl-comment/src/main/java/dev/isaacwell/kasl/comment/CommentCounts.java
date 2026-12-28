package dev.isaacwell.kasl.comment;

import java.util.Collection;
import java.util.Map;

/**
 * 글 목록의 "댓글 n". 공개 댓글만 센다(승인 대기·숨김·자리만 남은 댓글은 넣지 않는다). 조회수의 {@code get(종류, id들)}처럼 여러 글을 한 번에 읽는다.
 *
 * <p>
 * 보는 사람을 따지지 않는다(HTTP로 나가는 길이 아니라 기능이 부르는 서비스다). <b>회원만 보는 콘텐츠의 수는 그 글의 목록을 내보내는 회원 영역의 API에서만</b> 쓰고, 그 회원이 볼 수 있는 글의
 * id만 넘긴다. 공개 응답·첫 HTML·RSS·sitemap에 넣지 않는다.
 */
public interface CommentCounts {

    /**
     * 글마다의 공개 댓글 수. 공개 댓글이 없는 글과 관리자가 기존 댓글까지 숨긴 글은 결과에 없다(0으로 본다).
     *
     * @param type
     *            소유자 종류
     * @param ids
     *            글의 id들
     */
    Map<Long, Integer> get(String type, Collection<Long> ids);
}
