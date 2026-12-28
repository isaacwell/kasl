package org.example.demo.examplepost;

import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.comment.CommentableView;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.PublishStatus;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 견본 게시물에 댓글을 붙인다(선택 모듈 {@code kasl-comment}, {@code docs/recipes/post.md} "댓글"). 종류 이름·관리자 메뉴·공개 범위는 콘텐츠 종류의 것을 읽는다:
 * 여기 다시 적지 않는다. 공개된 글만 돌려준다: 임시 글, 휴지통의 글은 댓글 목록도 쓰기도 404다(계약 테스트 {@code ExamplePostCommentTest}가 본다).
 *
 * <p>
 * 기본값: 회원과 비회원이 모두 쓰고, 회원 댓글은 바로 공개, 비회원 댓글은 관리자가 승인한 뒤 공개한다. 관리자 화면의 "댓글 설정"에서 바꾼다.
 */
@Configuration(proxyBeanMethods = false)
public class ExamplePostComments {

    @Bean
    CommentTarget examplePostCommentTarget(ContentType<ExamplePost> examplePostContent,
            ExamplePostRepository repository) {
        return CommentTarget.of(examplePostContent)
                .lookup(id -> published(repository, id))
                .defaults(CommentAudience.BOTH, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
                .build();
    }

    private static Optional<CommentableView> published(ExamplePostRepository repository, long id) {
        return repository.findById(id)
                .filter(post -> post.getStatus() == PublishStatus.PUBLISHED)
                .map(post -> CommentableView.of(post.getLocale(), ExamplePostPublicPages.LIST_PATH + "/" + id,
                        post.getTitle()));
    }
}
