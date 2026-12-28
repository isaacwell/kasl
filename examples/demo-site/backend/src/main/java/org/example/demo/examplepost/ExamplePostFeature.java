package org.example.demo.examplepost;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.TranslationSource;
import dev.isaacwell.kasl.security.PermissionAction;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 견본 게시물을 코어에 알리는 등록: 관리자 메뉴, 콘텐츠 종류(휴지통·예약 공개·다시 적용이 이 정보로 테이블을 다룬다), 파일 소유자 종류.
 *
 * <p>
 * 이름 셋은 같은 값({@link #TYPE})을 쓴다: 메뉴 키, 콘텐츠 종류, 파일 소유자 종류({@code Owner.of(TYPE, id)}).
 */
@Configuration(proxyBeanMethods = false)
public class ExamplePostFeature {

    /** 기능 이름. 메뉴 키, 콘텐츠 종류, 파일 소유자 종류에 함께 쓴다. */
    public static final String TYPE = "example-post";

    /** 첨부 문서가 연결되는 자리. */
    public static final String ATTACHMENT_ROLE = "attachment";

    /**
     * 관리자 메뉴. 셋째 인자는 메뉴가 들어갈 업무 묶음이다(왼쪽 메뉴와 역할 권한 표가 함께 쓴다): 글·콘텐츠는 CONTENT, 방문자의 신청·접수는 ENGAGEMENT, 설정은 SETTINGS.
     */
    @Bean
    AdminMenu examplePostMenu() {
        return AdminMenu.site(TYPE, "site.example-post.menu", AdminMenuGroup.CONTENT, PermissionAction.VIEW,
                PermissionAction.CREATE, PermissionAction.UPDATE, PermissionAction.DELETE)
                // 메뉴의 순서. 정하지 않은 메뉴는 0이고 같은 값끼리는 키의 글자 순이다
                .withOrder(10);
    }

    /**
     * 콘텐츠 종류. 글 종류에 대한 사실(공개 범위, 공개 검색, 번역 만들기)은 여기 한 곳에 붙이고 댓글·번역은 이것을 읽는다. 서비스는 이 종류에 기대므로 {@code ObjectProvider}로 늦게
     * 꺼낸다(바로 받으면 순환이 생긴다).
     */
    @Bean
    ContentType<ExamplePost> examplePostContent(ObjectProvider<ExamplePostService> posts) {
        return ContentType.of(TYPE, ExamplePost.class, TYPE, "site.example-post.label", ExamplePost::getTitle)
                // 공개 범위는 반드시 고른다: publicContent(), publicContentWithSearch(), membersOnly(권한 판단).
                // 공개된 글은 로그인 없이 누구나 읽는 종류라 공개 검색(방문자 AI의 지식)에 넣는다
                .publicContentWithSearch()
                .withHtmlColumns("body")
                // "번역 만들기"를 지원한다
                .withTranslation(TranslationSource.of(id -> posts.getObject()
                        .translationText(id),
                        (admin, sourceId, target, title, body) -> posts.getObject()
                                .createTranslationDraft(admin, sourceId, target, title, body)));
    }

    @Bean
    FileOwnerType examplePostFiles() {
        return FileOwnerType.of(TYPE, TYPE);
    }
}
