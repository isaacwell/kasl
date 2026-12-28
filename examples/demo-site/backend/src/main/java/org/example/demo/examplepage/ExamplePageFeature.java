package org.example.demo.examplepage;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.security.PermissionAction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 견본 페이지를 코어에 알리는 등록: 관리자 메뉴(조회와 수정만), 콘텐츠 종류(HTML 열을 알린다), 파일 소유자 종류.
 */
@Configuration(proxyBeanMethods = false)
public class ExamplePageFeature {

    /** 기능 이름. 메뉴 키, 콘텐츠 종류, 파일 소유자 종류에 함께 쓴다. */
    public static final String TYPE = "example-page";

    /**
     * 관리자 메뉴. 셋째 인자는 메뉴가 들어갈 업무 묶음이다(왼쪽 메뉴와 역할 권한 표가 함께 쓴다): 글·콘텐츠는 CONTENT, 방문자의 신청·접수는 ENGAGEMENT, 설정은 SETTINGS.
     */
    @Bean
    AdminMenu examplePageMenu() {
        return AdminMenu.site(TYPE, "site.example-page.menu", AdminMenuGroup.CONTENT, PermissionAction.VIEW,
                PermissionAction.UPDATE)
                // 메뉴의 순서. 정하지 않은 메뉴는 0이고 같은 값끼리는 키의 글자 순이다
                .withOrder(30);
    }

    @Bean
    ContentType<ExamplePage> examplePageContent() {
        return ContentType.of(TYPE, ExamplePage.class, TYPE, "site.example-page.label", ExamplePage::getTitle)
                // 공개 범위는 반드시 고른다. 누구나 보는 페이지다
                .publicContent()
                .withHtmlColumns("body");
    }

    @Bean
    FileOwnerType examplePageFiles() {
        return FileOwnerType.of(TYPE, TYPE);
    }
}
