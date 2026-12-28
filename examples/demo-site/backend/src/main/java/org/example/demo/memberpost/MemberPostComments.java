package org.example.demo.memberpost;

import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.comment.CommentableView;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 회원 글에 댓글을 붙인다: <b>회원만 보는 콘텐츠의 댓글</b>의 견본({@code docs/recipes/post.md} "회원만 보는 글의 댓글"). 회원 글은 콘텐츠 종류가 아닌 방문자의 글이라 종류
 * 이름과 공개 범위를 신고 대상({@link MemberPostService#visibility})에서 읽는다: 여기 다시 적지 않는다. 회원 전용이므로 댓글의 목록·쓰기·고치기·지우기·신고가 로그인한 회원에게만
 * 되고, 회원 영역({@code /api/member/comments})으로만 나가며, 공개 API는 이 종류를 모르는 종류처럼 404로 답한다. 비회원 댓글은 받지 않는다.
 *
 * <ul>
 * <li>{@code lookup}: 회원에게 내용이 보이는 글만(조치한 글, 가린 글은 404).
 * <li>권한 판단: 공개 범위의 것({@link MemberPostService#visibility}). 견본의 회원 글은 모든 회원이 본다.
 * <li>글쓴이 알림: 신고 대상의 글쓴이({@link MemberPostService#authorMemberId})에게 새 댓글을 메일로 알린다. 따로 적을 것이 없다.
 * <li>관리자 메뉴가 없는 기능이라 댓글 메뉴의 권한만으로 관리자 화면에 보인다.
 * <li>콘텐츠 종류({@code ContentType})가 아니므로 글을 지울 때 {@code ContentPurges.purged}를 불러 댓글 묶음을 함께
 * 지운다({@link MemberPostService}).
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class MemberPostComments {

    @Bean
    CommentTarget memberPostCommentTarget(MemberPostService posts) {
        return CommentTarget.of(posts, CommentFeature.MENU)
                .lookup(id -> posts.commentableTitle(id)
                        .map(title -> CommentableView.ofAnyLocale(MemberPostFeature.PAGE + "/" + id, title)))
                .defaults(CommentAudience.MEMBERS, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
                .build();
    }
}
