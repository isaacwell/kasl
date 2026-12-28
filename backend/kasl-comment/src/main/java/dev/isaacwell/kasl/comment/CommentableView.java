package dev.isaacwell.kasl.comment;

/**
 * 댓글을 받을 수 있는 글의 정보. {@link CommentTarget}의 {@code lookup}이 <b>지금 보이는 글</b>(공개 상태이고 휴지통에 없음. 회원만 보는 콘텐츠면 회원에게 보이는 글)일
 * 때만 돌려준다.
 *
 * @param locale
 *            글의 언어(BCP 47). 방문자가 고른 언어와 다르면 댓글 API가 404다. 빈 글자면 언어를 가리지 않는다({@link #ofAnyLocale}: 회원이 쓴 글처럼 언어가 없는 글)
 * @param publicPath
 *            글을 보는 공개 화면의 경로(언어 접두어 없이 {@code /}로 시작). 신고의 유통 위치와 관리자 큐의 링크에 쓴다
 * @param title
 *            글의 제목(관리자 큐)
 * @param scope
 *            설정을 고르는 단위. 기능 전체가 하나면 {@link CommentTarget#ALL_SCOPES}, 게시판처럼 묶음마다 고르면 그 묶음의 id
 */
public record CommentableView(String locale, String publicPath, String title, String scope) {

    /**
     * 기능 전체가 한 설정을 쓰는 글.
     */
    public static CommentableView of(String locale, String publicPath, String title) {
        return new CommentableView(locale, publicPath, title, CommentTarget.ALL_SCOPES);
    }

    /**
     * 언어가 없는 글(회원이 쓴 글 등): 어느 언어의 화면에서도 같은 댓글 묶음을 보인다. 메일의 링크는 받는 사람의 언어로 만든다.
     */
    public static CommentableView ofAnyLocale(String publicPath, String title) {
        return new CommentableView("", publicPath, title, CommentTarget.ALL_SCOPES);
    }
}
